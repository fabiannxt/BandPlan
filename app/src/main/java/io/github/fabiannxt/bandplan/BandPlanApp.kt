package io.github.fabiannxt.bandplan

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import io.github.fabiannxt.bandplan.data.AppPlatform
import io.github.fabiannxt.bandplan.data.Audio
import io.github.fabiannxt.bandplan.data.AudioResult
import io.github.fabiannxt.bandplan.data.CalendarAccess
import io.github.fabiannxt.bandplan.data.CalendarReader
import io.github.fabiannxt.bandplan.data.CoreConfig
import io.github.fabiannxt.bandplan.ui.PickedFile
import java.io.File

/** Android-App: startet die gemeinsame Steuerung ([AppCore]) mit den Android-Bausteinen. */
class BandPlanApp : Application() {
    lateinit var core: AppCore
        private set

    override fun onCreate() {
        super.onCreate()
        core = AppCore(
            AndroidPlatform(this),
            CoreConfig(
                supabaseUrl = BuildConfig.SUPABASE_URL,
                supabaseKey = BuildConfig.SUPABASE_KEY,
                spotifyClientId = BuildConfig.SPOTIFY_CLIENT_ID,
                tidalClientId = BuildConfig.TIDAL_CLIENT_ID,
                scheme = BuildConfig.SCHEME,
                version = BuildConfig.VERSION_NAME,
                isTestApp = BuildConfig.DEBUG,
            ),
        )
    }
}

/** Android-Umsetzung der Gerätefunktionen für die Steuerung. */
private class AndroidPlatform(private val app: Application) : AppPlatform {
    override val dataDir: String = app.filesDir.path
    override val calendar: CalendarAccess = CalendarReader(app)

    override fun prepareAudio(file: PickedFile): AudioResult {
        val uri = Uri.parse(file.uri)
        val name = runCatching {
            app.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull() ?: uri.lastPathSegment // Aufnahme aus der App (file://…/aufnahme.m4a)
        return Audio.prepare(app, uri, name)
    }

    override fun readText(file: PickedFile): String? = runCatching {
        app.contentResolver.openInputStream(Uri.parse(file.uri))?.use { it.readBytes().decodeToString() }
    }.getOrNull()

    override fun writeText(file: PickedFile, text: String): Boolean = runCatching {
        app.contentResolver.openOutputStream(Uri.parse(file.uri))?.use { it.write(text.toByteArray()) }
            ?: error("kein Zugriff")
    }.isSuccess

    /** Datei in einen selbst gewählten Ordner kopieren (über Androids Ordnerauswahl). */
    override fun exportFile(path: String, folder: PickedFile, name: String, mime: String): Boolean = runCatching {
        val tree = Uri.parse(folder.uri)
        val parent = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        val target = DocumentsContract.createDocument(app.contentResolver, parent, mime, name) ?: return false
        app.contentResolver.openOutputStream(target)?.use { out -> File(path).inputStream().use { it.copyTo(out) } }
            ?: return false
        true
    }.getOrDefault(false)

    override fun shareText(text: String, title: String) {
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
        app.startActivity(Intent.createChooser(send, title).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    override fun openUrl(url: String): Boolean = runCatching {
        app.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }.isSuccess

    override fun notify(
        key: String, title: String, text: String, target: String, hideOnLock: Boolean, lockText: String,
        accent: Int, delayMs: Long,
    ) {
        val show = { io.github.fabiannxt.bandplan.data.AndroidNotify.show(app, key, title, text, target, hideOnLock, lockText, accent) }
        if (delayMs > 0) android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(show, delayMs) else show()
    }

    override fun scheduleBackground(on: Boolean, minutes: Int) =
        io.github.fabiannxt.bandplan.data.AndroidNotify.schedule(app, on, minutes)
}
