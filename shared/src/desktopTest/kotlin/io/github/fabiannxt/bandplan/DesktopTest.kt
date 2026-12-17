package io.github.fabiannxt.bandplan

import io.github.fabiannxt.bandplan.data.AudioResult
import io.github.fabiannxt.bandplan.data.LocalFiles
import io.github.fabiannxt.bandplan.data.readText
import io.github.fabiannxt.bandplan.data.writeText
import io.github.fabiannxt.bandplan.desktop.DesktopAudio
import io.github.fabiannxt.bandplan.desktop.writeSineWav
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Windows-App: Ton und Dateien (läuft auf Linux bei GitHub). Testdaten künstlich erzeugt. */
class DesktopTest {
    private val dir = Files.createTempDirectory("bandplan-test").toFile()

    @Test
    fun wavBecomesM4a() {
        val wav = File(dir, "test.wav")
        writeSineWav(wav, seconds = 3)
        assertTrue(DesktopAudio.available(), "FFmpeg fehlt: ${DesktopAudio.loadError}")
        val r = DesktopAudio.prepare(wav.path, dir.path) as? AudioResult.Ok
            ?: error("nicht umgewandelt")
        assertEquals("m4a", r.ext)
        assertTrue(r.durationMs in 2900..3100, "Länge ${r.durationMs}")
        // deutlich kleiner als die WAV-Datei
        assertTrue(r.bytes.size < wav.length() / 3, "${r.bytes.size} von ${wav.length()}")
    }

    @Test
    fun m4aStaysAsIs() {
        val wav = File(dir, "a.wav")
        writeSineWav(wav, seconds = 1)
        val m4a = File(dir, "a.m4a")
        assertTrue(DesktopAudio.toM4a(wav.path, m4a.path))
        val r = DesktopAudio.prepare(m4a.path, dir.path) as? AudioResult.Ok ?: error("nicht gelesen")
        assertEquals("m4a", r.ext)
        assertTrue(r.bytes.contentEquals(m4a.readBytes()))
    }

    @Test
    fun decodeFromPosition() {
        val wav = File(dir, "b.wav")
        writeSineWav(wav, seconds = 2)
        val p = DesktopAudio.decoder(wav.path, 1000)!!
        val bytes = p.inputStream.readBytes().size
        p.waitFor()
        // 1 s × 44100 Bilder × 4 Byte
        assertTrue(bytes in 170_000..182_000, "$bytes Byte")
    }

    @Test
    fun notAudio() {
        val txt = File(dir, "kein-ton.wav").apply { writeText("Hallo") }
        assertEquals(AudioResult.Unsupported, DesktopAudio.prepare(txt.path, dir.path))
    }

    @Test
    fun loudnessEnvelope() {
        // 2 s Ton: etwa 20 Werte, alle deutlich hörbar; gemerkt neben der Datei
        val wav = File(dir, "pegel.wav")
        writeSineWav(wav, seconds = 2)
        val env = io.github.fabiannxt.bandplan.ui.Loudness.envelope(wav.path) ?: error("kein Verlauf")
        assertTrue(env.size in 19..21, "${env.size} Werte")
        assertTrue(env.all { !io.github.fabiannxt.bandplan.ui.Loudness.silent(it) })
        assertTrue(File(wav.path + ".pegel").exists())
        assertTrue(io.github.fabiannxt.bandplan.ui.Loudness.silent(0.05f))
    }

    @Test
    fun updateVersions() {
        val u = io.github.fabiannxt.bandplan.desktop.DesktopUpdater
        assertTrue(u.newer("0.16.0", "0.15.0"))
        assertTrue(u.newer("0.15.1", "0.15.0"))
        assertTrue(u.newer("1.0", "0.99.9"))
        assertTrue(!u.newer("0.15.0", "0.15.0"))
        assertTrue(!u.newer("0.14.9", "0.15.0"))
    }

    @Test
    fun overwriteFile() {
        // Windows: Ersetzen einer vorhandenen Datei muss klappen (Speicherstand der App)
        val path = File(dir, "daten.json").path
        LocalFiles.writeText(path, "eins")
        LocalFiles.writeText(path, "zwei")
        assertEquals("zwei", LocalFiles.readText(path))
    }

    @Test
    fun alteDatenWandernUmProgrammBleibt() {
        // Bis 0.16.0: Daten neben dem Programm – beim ersten Start in den eigenen Ordner schieben
        val old = File(dir, "BandPlan").apply { mkdirs() }
        val new = File(dir, "BandPlan-Daten").apply { mkdirs() }
        File(old, "app").mkdirs()
        File(old, "BandPlan.exe").writeText("programm")
        File(old, "zustand.json").writeText("band")
        File(old, "dateien").mkdirs()
        File(old, "dateien/a.m4a").writeText("ton")
        io.github.fabiannxt.bandplan.desktop.DesktopPaths.moveOldData(old, new)
        assertEquals("band", File(new, "zustand.json").readText())
        assertEquals("ton", File(new, "dateien/a.m4a").readText())
        assertTrue(File(old, "BandPlan.exe").exists() && File(old, "app").exists())
        assertTrue(!File(new, "BandPlan.exe").exists())
        // Ein zweites Mal ändert nichts (neue Daten haben Vorrang)
        File(old, "zustand.json").writeText("alt")
        io.github.fabiannxt.bandplan.desktop.DesktopPaths.moveOldData(old, new)
        assertEquals("band", File(new, "zustand.json").readText())
    }

    @Test
    fun mischpultSpurLiestUndSpringt() {
        // Eine Spur über FFmpeg: 2 s → ~88200 Frames; nach Sprung auf 1,5 s noch ~22050
        val wav = File(dir, "spur.wav")
        writeSineWav(wav, seconds = 2)
        val src = io.github.fabiannxt.bandplan.ui.DesktopPcmSource.open(wav.path) ?: error("nicht geöffnet")
        assertTrue(src.lengthMs in 1990..2010, "${src.lengthMs} ms")
        val buf = ShortArray(4096 * 2)
        fun rest(): Int {
            var total = 0
            while (true) {
                val n = src.read(buf, 4096)
                if (n == 0) break
                total += n
            }
            return total
        }
        src.seek(0)
        assertTrue(rest() in 88_000..88_400)
        src.seek(1500)
        assertTrue(rest() in 21_900..22_200)
        src.close()
    }
}
