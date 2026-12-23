package io.github.fabiannxt.bandplan.data

import kotlin.concurrent.Volatile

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
    url: String,
    key: String,
    /** App-Ordner; heruntergeladene Dateien liegen in „demos“ darunter. */
    private val cacheDir: String,
) {
    private val bucket = "bp-files"
    /** BandPlan-Datenbank; Bands mit eigener Datenbank nutzen [Band.server]. */
    private val main = DbServer(url, key)

    /** Grund des letzten Fehlers beim Hoch-/Herunterladen (verständlich). */
    @Volatile var lastProblem: String? = null
        private set

    private fun problem(e: NetException) = when {
        e.noInternet -> "Keine Internetverbindung."
        e.timeout -> "Zeitüberschreitung – die Verbindung ist zu langsam oder bricht ab."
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
        val s = band.server ?: main
        val ok = try {
            val r = Net.request(
                "POST", "${s.url}/storage/v1/object/$bucket/${band.id}/$id", supabaseHeaders(s.key),
                secret, "application/octet-stream", long = true,
            )
            lastProblem = if (r.ok) null else problem(r.code)
            r.ok
        } catch (e: NetException) {
            lastProblem = problem(e)
            false
        }
        if (!ok) return null
        // Eigene Datei gleich im Zwischenspeicher ablegen, dann muss sie nie geladen werden
        runCatching { LocalFiles.writeAtomic(local(id, ext), plain) }
        return DemoFile(id, secret.size.toLong(), ext, durationMs)
    }

    /** Datei zum Abspielen (Pfad): aus dem Zwischenspeicher oder herunterladen und entschlüsseln. */
    fun get(band: Band, file: DemoFile): String? {
        val target = local(file.id, file.ext)
        if (LocalFiles.exists(target) && LocalFiles.length(target) > 0) return target
        val s = band.server ?: main
        val secret = try {
            val r = Net.request(
                "GET", "${s.url}/storage/v1/object/public/$bucket/${band.id}/${file.id}",
                mapOf("apikey" to s.key), long = true,
            )
            lastProblem = if (r.ok) null else problem(r.code)
            if (r.ok) r.body else null
        } catch (e: NetException) {
            lastProblem = problem(e)
            null
        } ?: return null
        val plain = Crypto.decryptBytes(band.key, secret) ?: run {
            lastProblem = "Die Datei ließ sich nicht entschlüsseln (beschädigt oder aus einer anderen Band)."
            return null
        }
        LocalFiles.writeAtomic(target, plain)
        return target
    }

    /**
     * Datei vom Server löschen (abgesprochen am 16.12.2026: gelöschte Aufnahmen geben ihren
     * Platz frei). true = gelöscht, false = (noch) nicht – später nochmal versuchen.
     */
    fun remove(roomId: String, fileId: String, server: DbServer? = null): Boolean = try {
        val s = server ?: main
        // „remove“-Schnittstelle (Vorgang object.delete_many – nur dafür gibt es eine Regel)
        val r = Net.request(
            "DELETE", "${s.url}/storage/v1/object/$bucket", supabaseHeaders(s.key),
            """{"prefixes":["$roomId/$fileId"]}""".encodeToByteArray(), "application/json",
        )
        // Antwort: Liste der gelöschten Dateien; leer = nichts gelöscht
        r.ok && r.text().contains(fileId)
    } catch (e: NetException) {
        false
    }

    /** Verbindungstest: winzige Testdatei hochladen. Gibt ihre ID zurück oder null. */
    fun probe(roomId: String): String? {
        val id = Crypto.randomHex()
        return try {
            Net.request(
                "POST", "${main.url}/storage/v1/object/$bucket/$roomId/$id", supabaseHeaders(main.key),
                "test".encodeToByteArray(), "application/octet-stream",
            ).ok.let { if (it) id else null }
        } catch (e: NetException) {
            null
        }
    }

    fun isLocal(file: DemoFile) = LocalFiles.exists(local(file.id, file.ext))

    /**
     * Aufräumen: heruntergeladene Dateien löschen, die zu keinem Song mehr gehören
     * (Song gelöscht, Band verlassen oder aufgelöst).
     */
    fun cleanup(keep: Set<String>) {
        val dir = "$cacheDir/demos"
        LocalFiles.list(dir).forEach { (name, modified) ->
            val id = name.substringBefore('.')
            // Halb geschriebene Dateien nur aufräumen, wenn sie alt sind
            val stale = name.endsWith(".tmp") && nowMs() - modified > 3_600_000
            if (stale || (!name.endsWith(".tmp") && id !in keep)) LocalFiles.delete("$dir/$name")
        }
    }

    /** MIME-Typ für eine Dateiendung (z. B. zum Speichern in einen Ordner). */
    fun mime(ext: String) = when (ext) {
        "mp3" -> "audio/mpeg"
        "m4a", "mp4", "aac" -> "audio/mp4"
        "wav" -> "audio/wav"
        "flac" -> "audio/flac"
        "ogg", "oga" -> "audio/ogg"
        "opus" -> "audio/opus"
        "webm" -> "audio/webm"
        else -> "application/octet-stream"
    }

    private fun local(id: String, ext: String): String {
        val dir = "$cacheDir/demos"
        LocalFiles.mkdirs(dir)
        return "$dir/$id.${ext.filter { it.isLetterOrDigit() }.take(5)}"
    }

    companion object {
        /** Grenze des kostenlosen Supabase-Tarifs pro Datei. */
        const val MAX_BYTES = 50L * 1024 * 1024
    }
}
