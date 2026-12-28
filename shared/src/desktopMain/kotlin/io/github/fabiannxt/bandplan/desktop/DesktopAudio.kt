package io.github.fabiannxt.bandplan.desktop

import io.github.fabiannxt.bandplan.data.AudioResult
import io.github.fabiannxt.bandplan.data.FileStore
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Ton in der Windows-App: FFmpeg (freie Software, steckt in der App, läuft nur auf dem PC,
 * keine Verbindung ins Internet). Liest jedes übliche Format (WAV, AIFF, FLAC, MP3, M4A …),
 * wandelt in M4A (AAC, 256 kbit/s wie auf Android) und liefert Rohdaten zum Abspielen.
 */
object DesktopAudio {
    /** Bleiben unverändert, wenn sie nicht zu groß sind (spielen auf Android und iPhone). */
    private val KEEP = setOf("mp3", "m4a", "aac")

    /** Ab dieser Größe wird auch ein komprimiertes Format umgewandelt (wie auf dem Handy). */
    private const val CONVERT_ABOVE = 20L * 1024 * 1024

    /** Format zum Abspielen: 44,1 kHz, 16 Bit, Stereo. */
    const val RATE = 44_100
    const val CHANNELS = 2

    /** Vorlauf beim Springen, siehe [decoder] */
    private const val PREROLL_MS = 200L

    /** Pfad zum Programm (beim ersten Mal von JavaCPP aus der App entpackt). */
    private val program: String? by lazy {
        runCatching { org.bytedeco.javacpp.Loader.load(org.bytedeco.ffmpeg.ffmpeg::class.java) }
            .onFailure { loadError = it.toString() + (it.cause?.let { c -> " / $c" } ?: "") }
            .getOrNull()
    }

    /** Warum FFmpeg nicht geladen werden konnte (für den Selbsttest). */
    var loadError: String? = null
        private set

    fun available() = program != null

    /** FFmpeg ausführen; Ergebnis: Rückgabewert und Ausgabe (Text). */
    private fun run(args: List<String>, timeoutSec: Long = 900): Pair<Int, String> {
        val exe = program ?: return -1 to ""
        val p = ProcessBuilder(listOf(exe, "-hide_banner", "-nostdin") + args)
            .redirectErrorStream(true)
            .start()
        val out = StringBuilder()
        val reader = Thread { runCatching { p.inputStream.bufferedReader().forEachLine { out.appendLine(it) } } }
        reader.isDaemon = true
        reader.start()
        if (!p.waitFor(timeoutSec, TimeUnit.SECONDS)) {
            p.destroyForcibly()
            return -1 to ""
        }
        reader.join(2_000)
        return p.exitValue() to out.toString()
    }

    private val DURATION = Regex("""Duration: (\d+):(\d{2}):(\d{2})\.(\d+)""")

    /** Länge in ms; -1 = keine lesbare Tonspur. */
    fun durationMs(path: String): Long {
        val (_, text) = run(listOf("-i", path), 60)
        if (!Regex("""Stream #.*Audio""").containsMatchIn(text)) return -1
        val m = DURATION.find(text) ?: return 0
        val (h, min, s, frac) = m.destructured
        return ((h.toLong() * 60 + min.toLong()) * 60 + s.toLong()) * 1000 +
            (frac.padEnd(3, '0').take(3).toLong())
    }

    /** In M4A (AAC, 256 kbit/s) umwandeln. */
    fun toM4a(input: String, output: String): Boolean {
        File(output).delete()
        val (code, _) = run(
            listOf(
                "-y", "-loglevel", "error", "-i", input,
                "-map", "0:a:0", "-vn", "-c:a", "aac", "-b:a", "256k", "-movflags", "+faststart", output,
            ),
        )
        return code == 0 && File(output).length() > 0
    }

    /** Rohdaten (16 Bit, 44,1 kHz) als M4A – für „Zusammen aufnehmen“ */
    fun encodePcm(input: String, channels: Int, output: String, bitrate: Int): Boolean {
        File(output).delete()
        val (code, _) = run(
            listOf(
                "-y", "-loglevel", "error", "-f", "s16le", "-ar", "$RATE", "-ac", "$channels", "-i", input,
                "-c:a", "aac", "-b:a", "$bitrate", "-movflags", "+faststart", output,
            ),
        )
        return code == 0 && File(output).length() > 0
    }

    /**
     * Läuft im Hintergrund: Rohdaten (16 Bit, Stereo, 44,1 kHz) ab Stelle [fromMs] auf stdout.
     * AAC und MP3 blenden nach einem Sprung kurz ein (das vorige Stück fehlt). Deshalb beginnt FFmpeg
     * [PREROLL_MS] früher (erstes -ss) und verwirft den Vorlauf nach dem Entschlüsseln (zweites -ss).
     */
    fun decoder(path: String, fromMs: Long): Process? {
        val exe = program ?: return null
        val args = buildList {
            addAll(listOf(exe, "-hide_banner", "-nostdin", "-loglevel", "error"))
            fun seconds(ms: Long) = "%.3f".format(java.util.Locale.ROOT, ms / 1000.0)
            val preroll = fromMs.coerceIn(0, PREROLL_MS)
            if (fromMs > preroll) addAll(listOf("-ss", seconds(fromMs - preroll)))
            addAll(listOf("-i", path))
            if (preroll > 0) addAll(listOf("-ss", seconds(preroll)))
            addAll(listOf("-vn", "-f", "s16le", "-acodec", "pcm_s16le", "-ac", "$CHANNELS", "-ar", "$RATE", "-"))
        }
        return runCatching {
            ProcessBuilder(args).redirectError(ProcessBuilder.Redirect.DISCARD).start()
        }.getOrNull()
    }

    /** Spitzenwert (0..1), [perSecond] Werte je Sekunde (Teiler von 8000), für Mischpult und Wellenform. */
    fun envelope(path: String, perSecond: Int = 10): FloatArray? {
        val exe = program ?: return null
        return runCatching {
            val p = ProcessBuilder(
                exe, "-hide_banner", "-nostdin", "-loglevel", "error", "-i", path,
                "-vn", "-f", "s16le", "-acodec", "pcm_s16le", "-ac", "1", "-ar", "8000", "-",
            ).redirectError(ProcessBuilder.Redirect.DISCARD).start()
            val bytes = p.inputStream.readBytes()
            p.waitFor()
            val window = 8_000 / perSecond * 2
            FloatArray(bytes.size / window) { w ->
                var peak = 0
                var i = w * window
                while (i + 1 < (w + 1) * window) {
                    val s = (bytes[i + 1].toInt() shl 8) or (bytes[i].toInt() and 0xff)
                    peak = maxOf(peak, kotlin.math.abs(s.toShort().toInt()))
                    i += 2
                }
                peak / 32768f
            }
        }.getOrNull()
    }

    /** Tonspur zum Hochladen vorbereiten (wie auf dem Handy). */
    fun prepare(path: String, tempDir: String): AudioResult {
        val file = File(path)
        if (!file.isFile) return AudioResult.Failed
        val ext = file.extension.lowercase()
        val duration = durationMs(path)
        if (duration < 0) return if (available()) AudioResult.Unsupported else AudioResult.Failed
        if (ext in KEEP && file.length() <= CONVERT_ABOVE) {
            return runCatching { AudioResult.Ok(file.readBytes(), ext, duration) }.getOrDefault(AudioResult.Failed)
        }
        val out = File(tempDir, "umwandeln.m4a")
        return try {
            if (!toM4a(path, out.path)) return AudioResult.Failed
            val bytes = out.readBytes()
            if (bytes.size + 28 > FileStore.MAX_BYTES) AudioResult.TooLarge else AudioResult.Ok(bytes, "m4a", duration)
        } catch (e: Exception) {
            AudioResult.Failed
        } finally {
            out.delete()
        }
    }
}
