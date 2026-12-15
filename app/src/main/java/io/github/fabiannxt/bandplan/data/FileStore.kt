package io.github.fabiannxt.bandplan.data

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Verschlüsselte Audiodateien im Supabase-Dateispeicher (Bucket „bp-files“).
 *
 * - Jede Datei wird vor dem Hochladen auf dem Handy mit dem Bandschlüssel verschlüsselt.
 * - Pfad: Raum-Kennung/zufällige Datei-ID. Der Speicher ist nicht auflistbar; wer den Pfad
 *   nicht kennt, findet die Datei nicht. Lesen kann sie ohnehin nur, wer den Bandschlüssel hat.
 * - Dateien werden nie überschrieben. Heruntergeladene Dateien bleiben im App-Speicher
 *   (nur einmal laden, spart Datenvolumen).
 */
class FileStore(
    client: OkHttpClient,
    private val url: String,
    private val key: String,
    private val cacheDir: File,
) {
    // Große Dateien: längere Wartezeiten als bei den kleinen Abfragen
    private val client = client.newBuilder()
        .writeTimeout(5, TimeUnit.MINUTES)
        .readTimeout(5, TimeUnit.MINUTES)
        .build()

    private val bucket = "bp-files"

    /** Grund des letzten Fehlers beim Hoch-/Herunterladen (verständlich). */
    @Volatile var lastProblem: String? = null
        private set

    private fun problem(e: Exception) = when (e) {
        is java.net.UnknownHostException -> "Keine Internetverbindung."
        is java.net.SocketTimeoutException -> "Zeitüberschreitung – die Verbindung ist zu langsam oder bricht ab."
        else -> "Keine Verbindung zum Server."
    }

    private fun problem(code: Int) = when (code) {
        404 -> "Die Datei gibt es auf dem Server nicht (mehr) (Fehler 404)."
        413 -> "Die Datei ist zu groß für den Server (Fehler 413)."
        400, 403 -> "Der Server hat die Datei abgelehnt (Fehler $code)."
        in 500..599 -> "Der Server hat gerade ein Problem (Fehler $code). Bitte später nochmal versuchen."
        else -> "Fehler $code vom Server."
    }

    /** Hochladen. Gibt die Datei-Beschreibung zurück oder null bei Fehler. */
    fun upload(band: Band, plain: ByteArray, ext: String, durationMs: Long): DemoFile? {
        val id = Crypto.randomHex()
        val secret = Crypto.encryptBytes(band.key, plain)
        if (secret.size > MAX_BYTES) {
            lastProblem = "Die Datei ist größer als 50 MB."
            return null
        }
        val request = Request.Builder()
            .url("$url/storage/v1/object/$bucket/${band.id}/$id")
            .header("apikey", key)
            .apply { if (key.startsWith("eyJ")) header("Authorization", "Bearer $key") }
            .post(secret.toRequestBody("application/octet-stream".toMediaType()))
            .build()
        val ok = try {
            client.newCall(request).execute().use { r ->
                lastProblem = if (r.isSuccessful) null else problem(r.code)
                r.isSuccessful
            }
        } catch (e: Exception) {
            lastProblem = problem(e)
            false
        }
        if (!ok) return null
        // Eigene Datei gleich im Zwischenspeicher ablegen, dann muss sie nie geladen werden
        runCatching { local(id, ext).writeBytes(plain) }
        return DemoFile(id, secret.size.toLong(), ext, durationMs)
    }

    /** Datei zum Abspielen: aus dem Zwischenspeicher oder herunterladen und entschlüsseln. */
    fun get(band: Band, file: DemoFile): File? {
        val target = local(file.id, file.ext)
        if (target.exists() && target.length() > 0) return target
        val request = Request.Builder()
            .url("$url/storage/v1/object/public/$bucket/${band.id}/${file.id}")
            .header("apikey", key)
            .get()
            .build()
        val secret = try {
            client.newCall(request).execute().use { r ->
                lastProblem = if (r.isSuccessful) null else problem(r.code)
                if (r.isSuccessful) r.body?.bytes() else null
            }
        } catch (e: Exception) {
            lastProblem = problem(e)
            null
        } ?: return null
        val plain = Crypto.decryptBytes(band.key, secret) ?: run {
            lastProblem = "Die Datei ließ sich nicht entschlüsseln (beschädigt oder aus einer anderen Band)."
            return null
        }
        val tmp = File(target.parentFile, target.name + ".tmp")
        tmp.writeBytes(plain)
        tmp.renameTo(target)
        return target
    }

    fun isLocal(file: DemoFile) = local(file.id, file.ext).exists()

    /** Datei in einen selbst gewählten Ordner kopieren (über Androids Ordnerauswahl). */
    fun export(band: Band, file: DemoFile, resolver: android.content.ContentResolver, tree: android.net.Uri, name: String): Boolean {
        val source = get(band, file) ?: return false
        return runCatching {
            val parent = android.provider.DocumentsContract.buildDocumentUriUsingTree(
                tree, android.provider.DocumentsContract.getTreeDocumentId(tree),
            )
            val target = android.provider.DocumentsContract.createDocument(resolver, parent, mime(file.ext), name)
                ?: return false
            resolver.openOutputStream(target)?.use { out -> source.inputStream().use { it.copyTo(out) } } ?: return false
            true
        }.getOrDefault(false)
    }

    /**
     * Aufräumen: heruntergeladene Dateien löschen, die zu keinem Song mehr gehören
     * (Song gelöscht, Band verlassen oder aufgelöst).
     */
    fun cleanup(keep: Set<String>) {
        val dir = File(cacheDir, "demos")
        dir.listFiles()?.forEach { f ->
            val id = f.name.substringBefore('.')
            // Halb geschriebene Dateien nur aufräumen, wenn sie alt sind
            val stale = f.name.endsWith(".tmp") && System.currentTimeMillis() - f.lastModified() > 3_600_000
            if (stale || (!f.name.endsWith(".tmp") && id !in keep)) f.delete()
        }
    }

    private fun mime(ext: String) = when (ext) {
        "mp3" -> "audio/mpeg"
        "m4a", "mp4", "aac" -> "audio/mp4"
        "wav" -> "audio/wav"
        "flac" -> "audio/flac"
        "ogg", "oga" -> "audio/ogg"
        "opus" -> "audio/opus"
        "webm" -> "audio/webm"
        else -> "application/octet-stream"
    }

    private fun local(id: String, ext: String): File {
        val dir = File(cacheDir, "demos").apply { mkdirs() }
        return File(dir, "$id.${ext.filter { it.isLetterOrDigit() }.take(5)}")
    }

    companion object {
        /** Grenze des kostenlosen Supabase-Tarifs pro Datei. */
        const val MAX_BYTES = 50L * 1024 * 1024
    }
}
