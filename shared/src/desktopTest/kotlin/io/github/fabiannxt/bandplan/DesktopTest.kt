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

    /** Das Skript in der App und die geprüfte Datei im Repository müssen gleich sein. */
    @Test
    fun einrichtungsSkriptIstAktuell() {
        val file = File("../supabase/eigene-datenbank/einrichten.sql").readText().replace("\r\n", "\n")
        assertEquals(file, io.github.fabiannxt.bandplan.data.OwnServer.SETUP_SQL)
    }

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

    /** Nach einem Sprung ist der Ton sofort voll da – sonst beginnt jeder Loop leise. */
    @Test
    fun jumpStartsAtFullLevel() {
        val wav = File(dir, "sprung.wav")
        writeSineWav(wav, seconds = 3)
        val m4a = File(dir, "sprung.m4a")
        assertTrue(DesktopAudio.toM4a(wav.path, m4a.path))
        fun samples(fromMs: Long): List<Int> {
            val p = DesktopAudio.decoder(m4a.path, fromMs)!!
            val b = p.inputStream.readBytes()
            p.waitFor()
            return (0 until b.size / 4).map { ((b[it * 4 + 1].toInt() shl 8) or (b[it * 4].toInt() and 0xff)).toShort().toInt() }
        }
        val all = samples(0)
        for (ms in listOf(100L, 1_000L, 1_370L)) {
            val part = samples(ms)
            val at = (ms * 441 / 10).toInt()
            val diff = (0 until 3_000).maxOf { kotlin.math.abs(part[it] - all[at + it]) }
            assertTrue(diff < 50, "Ab $ms ms weicht der Anfang um $diff ab")
        }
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
        // Feiner Verlauf für die Wellenform: 200 Werte je Sekunde
        val fine = io.github.fabiannxt.bandplan.ui.Loudness.wave(wav.path) ?: error("keine Wellenform")
        assertTrue(fine.size in 395..405, "${fine.size} Werte")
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

    @Test
    fun outlookAboLinkLesen() {
        // Künstliche ICS-Datei wie von Outlook: Einzeltermin, ganztägig, frei, wöchentliche Serie mit Ausnahme
        val ics = """
            BEGIN:VCALENDAR
            BEGIN:VEVENT
            UID:a
            SUMMARY:Arzt
            DTSTART;TZID=W. Europe Standard Time:20270104T100000
            DTEND;TZID=W. Europe Standard Time:20270104T110000
            END:VEVENT
            BEGIN:VEVENT
            UID:b
            SUMMARY:Urlaub
            DTSTART;VALUE=DATE:20270105
            DTEND;VALUE=DATE:20270107
            END:VEVENT
            BEGIN:VEVENT
            UID:c
            SUMMARY:Frei
            TRANSP:TRANSPARENT
            DTSTART:20270104T120000Z
            DTEND:20270104T130000Z
            END:VEVENT
            BEGIN:VEVENT
            UID:d
            SUMMARY:Kurs
            RRULE:FREQ=WEEKLY;BYDAY=MO,WE;COUNT=4
            EXDATE;TZID=Europe/Berlin:20270106T180000
            DTSTART;TZID=Europe/Berlin:20270104T180000
            DTEND;TZID=Europe/Berlin:20270104T190000
            END:VEVENT
            END:VCALENDAR
        """.trimIndent().replace("\n", "\r\n")
        val events = io.github.fabiannxt.bandplan.desktop.Ics.parse(ics)
        assertEquals(4, events.size)
        val berlin = java.time.ZoneId.of("Europe/Berlin")
        fun ms(y: Int, m: Int, d: Int, h: Int) = java.time.ZonedDateTime.of(y, m, d, h, 0, 0, 0, berlin).toInstant().toEpochMilli()
        val all = io.github.fabiannxt.bandplan.desktop.Ics.expand(events, ms(2027, 1, 1, 0), ms(2027, 2, 1, 0))
        assertEquals(ms(2027, 1, 4, 10), all.first { it.title == "Arzt" }.start)
        assertTrue(all.first { it.title == "Urlaub" }.allDay)
        assertTrue(!all.first { it.title == "Frei" }.busy)
        // Mo 4., Mi 6. (Ausnahme), Mo 11., Mi 13. → 3 Termine
        assertEquals(listOf(ms(2027, 1, 4, 18), ms(2027, 1, 11, 18), ms(2027, 1, 13, 18)), all.filter { it.title == "Kurs" }.map { it.start })
        // Nur Outlook-Adressen
        assertEquals(null, io.github.fabiannxt.bandplan.desktop.DesktopIcs.normalize("https://example.com/cal.ics"))
        assertEquals(
            "https://outlook.live.com/owa/calendar/x/calendar.ics",
            io.github.fabiannxt.bandplan.desktop.DesktopIcs.normalize("webcal://outlook.live.com/owa/calendar/x/calendar.ics"),
        )
    }

    @Test
    fun fotoLageErkennen() {
        // Kleinster JPEG-Kopf mit EXIF (Motorola-Reihenfolge) und Lage 6
        fun head(orientation: Int) = byteArrayOf(
            0xff.toByte(), 0xd8.toByte(), 0xff.toByte(), 0xe1.toByte(), 0, 34,
            'E'.code.toByte(), 'x'.code.toByte(), 'i'.code.toByte(), 'f'.code.toByte(), 0, 0,
            0x4d, 0x4d, 0, 42, 0, 0, 0, 8, 0, 1,
            0x01, 0x12, 0, 3, 0, 0, 0, 1, 0, orientation.toByte(), 0, 0, 0, 0, 0, 0,
        )
        val d = io.github.fabiannxt.bandplan.desktop.DesktopDialogs
        assertEquals(6, d.exifOrientation(head(6)))
        assertEquals(3, d.exifOrientation(head(3)))
        assertEquals(1, d.exifOrientation(byteArrayOf(1, 2, 3)))
    }
}
