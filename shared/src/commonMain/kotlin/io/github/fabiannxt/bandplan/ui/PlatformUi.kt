package io.github.fabiannxt.bandplan.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.ImageBitmap

// Gerätefunktionen für die Oberfläche – Android und iPhone setzen sie jeweils selbst um.

/** Vom Nutzer gewählte Datei oder Ordner (Android: content://…, iPhone: Datei-Adresse). */
data class PickedFile(val uri: String)

/** Zurück-Taste bzw. Zurück-Geste abfangen. */
@Composable
expect fun BackHandler(enabled: Boolean = true, onBack: () -> Unit)

/** Bildschirm bleibt an, solange das Element sichtbar ist (z. B. beim Singen). */
@Composable
expect fun KeepScreenOn()

/** [block] im Haupt-Thread ausführen (für Rückmeldungen aus dem Hintergrund). */
expect fun runOnMain(block: () -> Unit)

/** Zufällige eindeutige Kennung. */
expect fun newId(): String

/** Datei öffnen (z. B. Tonspur, Sicherung). Gibt eine Funktion zum Starten zurück. */
@Composable
expect fun rememberOpenFile(mimeTypes: List<String>, onResult: (PickedFile?) -> Unit): () -> Unit

/** Neue Datei anlegen (z. B. Sicherung). Startfunktion bekommt den Vorschlag für den Namen. */
@Composable
expect fun rememberCreateFile(mimeType: String, onResult: (PickedFile?) -> Unit): (name: String) -> Unit

/** Ordner wählen (z. B. zum Speichern einer Tonspur). */
@Composable
expect fun rememberFolderPicker(onResult: (PickedFile?) -> Unit): () -> Unit

/** Foto wählen → klein, quadratisch, gedreht, als Base64 (oder null). */
@Composable
expect fun rememberPhotoPicker(onResult: (String?) -> Unit): () -> Unit

/** Kalender-Zugriff erfragen ([write] = auch eintragen). Ergebnis true = erlaubt. */
@Composable
expect fun rememberCalendarPermission(write: Boolean, onResult: (Boolean) -> Unit): () -> Unit

/** Benachrichtigungen erlauben lassen (Android 13+, iPhone). Ergebnis true = erlaubt. */
@Composable
expect fun rememberNotificationPermission(onResult: (Boolean) -> Unit): () -> Unit

/** Bild aus Bytes (PNG/JPEG) oder null. */
expect fun decodeImage(bytes: ByteArray): ImageBitmap?

/**
 * Lautstärkeverlauf einer Tondatei: Spitzenwert (0..1), [perSecond] Werte je Sekunde, oder null bei Fehlern.
 * Dauert (Datei wird einmal ganz gelesen) – nur im Hintergrund aufrufen. Siehe [Loudness].
 */
expect fun audioEnvelope(path: String, perSecond: Int = 10): FloatArray?

/** Abspieler für eine Tonspur. Rückmeldungen kommen im Haupt-Thread. */
expect class NativePlayer() {
    /**
     * Datei [path] laden und starten. [onReady] mit Länge (ms), [onEnd] bei Ende oder Fehler.
     * [autoPlay] false: nur laden (für das Mischpult, das alle Spuren gleichzeitig startet).
     */
    fun start(path: String, onReady: (Long) -> Unit, onEnd: () -> Unit, autoPlay: Boolean = true)
    /** Lautstärke 0..1 */
    fun setVolume(volume: Float)
    fun pause()
    fun resume()
    fun isPlaying(): Boolean
    fun seekTo(ms: Long)
    fun position(): Long
    fun release()
}

/** Öffnet die Konto-/Synchronisierungs-Einstellungen des Handys (für Kalender-Probleme). */
@Composable
expect fun rememberSystemSettings(): () -> Unit

/** Aufnahme über das Mikrofon – nur solange der Bildschirm offen ist. */
interface Recorder {
    /** Fragt bei Bedarf nach dem Mikrofon und startet; [onStarted] false = keine Erlaubnis oder Fehler. */
    fun start(onStarted: (Boolean) -> Unit)
    /** Beenden: die Aufnahme als Datei (M4A) oder null bei Fehler. */
    fun stop(): PickedFile?
    /** Abbrechen und verwerfen. */
    fun cancel()
    /** Aktuelle Lautstärke 0..1 (für die Anzeige). */
    fun level(): Float
}

@Composable
expect fun rememberRecorder(): Recorder

/** Mikrofon erlauben lassen (PC: immer erlaubt). Ergebnis true = erlaubt. */
@Composable
expect fun rememberMicPermission(onResult: (Boolean) -> Unit): () -> Unit

/**
 * Am PC: Outlook-Abo-Link ändern oder trennen (öffnet das Fenster dafür). null = gibt es hier nicht
 * (Handy: eigener Kalender) oder es ist noch kein Link eingetragen.
 */
@Composable
expect fun rememberCalendarLinkEditor(): (() -> Unit)?

/**
 * Am PC: Dateien aus dem Explorer hierher ziehen (gilt für alles, was sich hochladen lässt –
 * abgesprochen 22.12.2026). [onFiles] bekommt mindestens eine passende Datei. Am Handy ohne Wirkung.
 */
@Composable
expect fun androidx.compose.ui.Modifier.dropFiles(
    mimeTypes: List<String>, onFiles: (List<PickedFile>) -> Unit,
): androidx.compose.ui.Modifier

/** Gezogene Bilddatei als kleines Profilbild (nur PC). */
expect fun photoFromFile(file: PickedFile): String?

/** Song, der gerade offen ist (Ziel für Dateien, die neben eine Spur gezogen werden). */
object OpenSong {
    var id: String? = null
}
