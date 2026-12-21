package io.github.fabiannxt.bandplan.desktop

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import io.github.fabiannxt.bandplan.AppCore
import io.github.fabiannxt.bandplan.data.AudioResult
import io.github.fabiannxt.bandplan.data.CoreConfig
import io.github.fabiannxt.bandplan.data.Crypto
import io.github.fabiannxt.bandplan.data.Sign
import io.github.fabiannxt.bandplan.ui.AppRoot
import io.github.fabiannxt.bandplan.ui.BandPlanTheme
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.widthIn
import io.github.fabiannxt.bandplan.ui.DesktopBack
import io.github.fabiannxt.bandplan.ui.PickedFile
import io.github.fabiannxt.bandplan.ui.Undo
import io.github.fabiannxt.bandplan.ui.decodeImage
import kotlinx.coroutines.delay
import java.io.File
import kotlin.math.PI
import kotlin.math.sin
import kotlin.system.exitProcess

/** Feste Einstellungen der Windows-App ([offline]: Fenstertest ohne Server). */
private fun config(offline: Boolean = false) = CoreConfig(
    supabaseUrl = if (offline) "https://offline.invalid" else DesktopConfig.SUPABASE_URL,
    supabaseKey = DesktopConfig.SUPABASE_KEY,
    // Spotify/TIDAL am PC (seit 18.12.2026): Anmeldung über die lokale Rücksprung-Adresse
    spotifyClientId = if (offline) "" else DesktopConfig.SPOTIFY_CLIENT_ID,
    tidalClientId = if (offline) "" else DesktopConfig.TIDAL_CLIENT_ID,
    scheme = "bandplan",
    version = DesktopConfig.VERSION,
    isTestApp = false,
    isComputer = true,
)

/**
 * Start der Windows-App. „--selbsttest DATEI“: prüft Verschlüsselung und Ton (für GitHub)
 * und schreibt das Ergebnis in DATEI, ohne Fenster.
 */
fun runDesktopApp(args: Array<String>) {
    val i = args.indexOf("--selbsttest")
    if (i >= 0) exitProcess(selfTest(File(args.getOrElse(i + 1) { "selbsttest.txt" })))
    val windowTest = args.contains("--fenstertest")
    // Fenstertest: eigener leerer Ordner, künstliche Testdaten, keine Verbindung zum Server
    if (windowTest) {
        val dir = File(System.getProperty("java.io.tmpdir"), "bandplan-fenstertest").apply { deleteRecursively() }
        System.setProperty("bandplan.data", dir.path)
    }

    DesktopPaths.clearTemp()
    val core = AppCore(DesktopPlatform, config(offline = windowTest))
    if (!windowTest) DesktopAuthListener.start(core)
    if (windowTest) fillTestData(core)
    val icon = DesktopApp::class.java.getResourceAsStream("/bandplan-icon.png")
        ?.use { it.readBytes() }?.let(::decodeImage)?.let(::BitmapPainter)

    application {
        // Höchstens so hoch wie der freie Bildschirm (Laptops), sonst 900
        val screen = runCatching { java.awt.GraphicsEnvironment.getLocalGraphicsEnvironment().maximumWindowBounds.height }
            .getOrDefault(900)
        val state = rememberWindowState(width = 560.dp, height = minOf(900, screen - 16).coerceAtLeast(480).dp)
        Window(
            onCloseRequest = {
                core.liveStop()
                Undo.commitNow()
                exitApplication()
            },
            state = state,
            title = "BandPlan",
            icon = icon,
            onPreviewKeyEvent = { e ->
                e.type == KeyEventType.KeyDown && e.key == Key.Escape && DesktopBack.back()
            },
            // Pfeiltasten ← → wie Wischen – nur wenn kein Eingabefeld sie verbraucht hat
            onKeyEvent = { e ->
                e.type == KeyEventType.KeyDown && when (e.key) {
                    Key.DirectionLeft -> io.github.fabiannxt.bandplan.ui.SideKeys.press(right = false)
                    Key.DirectionRight -> io.github.fabiannxt.bandplan.ui.SideKeys.press(right = true)
                    else -> false
                }
            },
        ) {
            DesktopDialogs.owner = window
            // Beliebig groß ziehen; nur nicht schmaler als ein kleines Handy
            androidx.compose.runtime.LaunchedEffect(Unit) { window.minimumSize = java.awt.Dimension(360, 480) }
            val data by core.store.data.collectAsState()
            // Solange das Fenster offen ist: Sofort-Signale empfangen und regelmäßig abgleichen
            // Neue Version? (höchstens einmal am Tag, nicht im Fenstertest)
            LaunchedEffect(Unit) {
                io.github.fabiannxt.bandplan.data.AppUpdate.computerCheck = { DesktopUpdater.check(manual = true) }
                if (!windowTest) DesktopUpdater.checkDaily()
            }
            LaunchedEffect(Unit) {
                core.liveStart()
                while (true) {
                    core.poll()
                    delay(30_000)
                }
            }
            var testStep by remember { mutableStateOf(0) }
            if (windowTest) {
                LaunchedEffect(Unit) {
                    // Start → Demos der Band (automatisch) → Song → zurück → Songideen → eine Idee
                    for (step in 1..5) {
                        delay(3_000)
                        testStep = step
                    }
                    delay(3_000)
                    // Dann die ganze App (wie am Handy) zeigen
                    core.store.update { d -> d.copy(profile = d.profile?.copy(demosOnly = false)) }
                    delay(4_000)
                    val out = System.getProperty("bandplan.fenstertest") ?: File(DesktopPaths.data, "fenstertest.txt").path
                    File(out).writeText("Fenster OK (Demos, Song, zurück, Songideen, ganze App)\n")
                    exitApplication()
                }
            }
            BandPlanTheme(mode = data.theme, slotColors = data.teSlotColors, signal = data.teSignal, design = data.design) {
                val profile = data.profile
                if (profile != null && !profile.demosOnly) {
                    // Vollwertige App (gewünscht 18.12.2026): dieselben Bildschirme wie am Handy,
                    // responsiv über die ganze Fensterbreite (Inhalt mittig, siehe responsiveWidth)
                    androidx.compose.foundation.layout.Box(
                        androidx.compose.ui.Modifier.fillMaxSize()
                            .background(androidx.compose.material3.MaterialTheme.colorScheme.background),
                    ) {
                        DropHost(core) { AppRoot(core, invite = null, onInviteHandled = {}) }
                    }
                    DesktopUpdateDialogs()
                } else {
                    DesktopRoot(core, testStep)
                }
            }
        }
    }
}

private object DesktopApp

/** Künstliche Testdaten für den Fenstertest: Profil, eine Band, ein Song. */
private fun fillTestData(core: AppCore) {
    val (priv, pub) = Sign.newKeyPair()
    val key = Crypto.newKey()
    val now = io.github.fabiannxt.bandplan.data.nowMs()
    val band = io.github.fabiannxt.bandplan.data.Band(
        id = Crypto.roomId(key), name = "Testband", key = key, founderKey = pub,
        myIdeas = io.github.fabiannxt.bandplan.data.Ideas.create(
            emptyList(), "idea-test", "Testriff", "t1",
            io.github.fabiannxt.bandplan.data.TrackUpload(
                "u1", "t1", io.github.fabiannxt.bandplan.data.DemoFile("0".repeat(32), 1000, "m4a", 5000), now, "test-pc",
            ),
            now,
        ),
        myDemos = io.github.fabiannxt.bandplan.data.Demos.create(emptyList(), "test-song", "Testsong", now),
    )
    core.store.update {
        it.copy(
            profile = io.github.fabiannxt.bandplan.data.Profile("test-pc", "Testperson (PC)", pub = pub, priv = priv, demosOnly = true),
            bands = listOf(band),
            currentBand = band.id,
        )
    }
}

/** Selbsttest ohne Fenster: 0 = alles in Ordnung. */
private fun selfTest(out: File): Int {
    val lines = mutableListOf<String>()
    var failed = false
    fun check(name: String, ok: Boolean, detail: String = "") {
        lines += (if (ok) "OK     " else "FEHLER ") + name + if (detail.isNotEmpty()) " ($detail)" else ""
        if (!ok) failed = true
    }
    try {
        // Verschlüsselung und Unterschriften wie auf dem Handy
        val key = Crypto.newKey()
        check("Verschlüsselung", Crypto.decrypt(key, Crypto.encrypt(key, "Probe äöü")) == "Probe äöü")
        val (priv, pub) = Sign.newKeyPair()
        check("Unterschrift", Sign.verify(pub, "x", Sign.sign(priv, "x")))
        // Ton: künstliche WAV-Datei (2 s Sinuston) → M4A → wieder lesen
        val dir = File(DesktopPaths.temp).apply { mkdirs() }
        val wav = File(dir, "selbsttest.wav")
        writeSineWav(wav, seconds = 2)
        check("FFmpeg vorhanden", DesktopAudio.available(), DesktopAudio.loadError.orEmpty())
        val r = DesktopAudio.prepare(wav.path, dir.path)
        check("WAV → M4A", r is AudioResult.Ok && r.ext == "m4a" && r.bytes.size > 1000, r.toString())
        if (r is AudioResult.Ok) {
            check("Länge erkannt", r.durationMs in 1900..2100, "${r.durationMs} ms")
            val m4a = File(dir, "selbsttest.m4a").apply { writeBytes(r.bytes) }
            check("M4A lesbar", DesktopAudio.durationMs(m4a.path) in 1900..2200)
            val p = DesktopAudio.decoder(m4a.path, 500)
            val pcm = p?.inputStream?.readBytes()?.size ?: 0
            p?.waitFor()
            // ab 0,5 s: etwa 1,5 s × 44100 × 4 Byte
            check("Abspielen (Rohdaten)", pcm in 200_000..300_000, "$pcm Byte")
        }
        check("Fehlende Datei erkannt", DesktopAudio.prepare(File(dir, "fehlt.wav").path, dir.path) is AudioResult.Failed)
        check("Datei-Rechte", DesktopPlatform.prepareAudio(PickedFile(wav.path)) is AudioResult.Ok)
    } catch (e: Throwable) {
        check("Ablauf", false, e.toString())
    }
    out.parentFile?.mkdirs()
    out.writeText(lines.joinToString("\n") + "\n" + (if (failed) "ERGEBNIS: FEHLER" else "ERGEBNIS: OK") + "\n")
    return if (failed) 1 else 0
}

/** Künstliche Testdatei: Sinuston 440 Hz, 44,1 kHz, 16 Bit, Stereo. */
internal fun writeSineWav(file: File, seconds: Int) {
    val rate = 44_100
    val frames = rate * seconds
    val data = ByteArray(frames * 4)
    for (n in 0 until frames) {
        val v = (sin(2 * PI * 440 * n / rate) * 12_000).toInt()
        for (ch in 0 until 2) {
            data[n * 4 + ch * 2] = (v and 0xff).toByte()
            data[n * 4 + ch * 2 + 1] = ((v shr 8) and 0xff).toByte()
        }
    }
    val format = javax.sound.sampled.AudioFormat(rate.toFloat(), 16, 2, true, false)
    javax.sound.sampled.AudioInputStream(java.io.ByteArrayInputStream(data), format, frames.toLong()).use {
        javax.sound.sampled.AudioSystem.write(it, javax.sound.sampled.AudioFileFormat.Type.WAVE, file)
    }
}
