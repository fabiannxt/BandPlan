package io.github.fabiannxt.bandplan.data

import android.content.Context
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.net.Uri
import java.io.File

/**
 * Audiodateien vorbereiten: prüfen, ob Android sie abspielen kann, und große oder
 * unkomprimierte Dateien (WAV, FLAC, …) in M4A (AAC, 256 kbit/s) umwandeln.
 * Nur mit den eingebauten Android-Werkzeugen, ohne zusätzliche Bibliothek.
 */
object Audio {
    /** Formate, die Android abspielen kann (Endungen). */
    val PLAYABLE = setOf("mp3", "m4a", "aac", "mp4", "wav", "flac", "ogg", "oga", "opus", "3gp", "amr", "mka", "webm")

    /** Diese werden immer umgewandelt (unkomprimiert oder verlustfrei = sehr groß). */
    private val CONVERT = setOf("wav", "flac")

    /** Ab dieser Größe wird auch ein komprimiertes Format umgewandelt. */
    private const val CONVERT_ABOVE = 20L * 1024 * 1024

    sealed interface Result {
        data class Ok(val bytes: ByteArray, val ext: String, val durationMs: Long) : Result
        /** Format kann Android nicht abspielen (z. B. AIFF, WMA). */
        data object Unsupported : Result
        /** Auch umgewandelt noch zu groß. */
        data object TooLarge : Result
        data object Failed : Result
    }

    fun prepare(context: Context, uri: Uri, displayName: String?): Result {
        val ext = displayName?.substringAfterLast('.', "")?.lowercase().orEmpty()
            .ifBlank { extFromMime(context.contentResolver.getType(uri)) }
        if (ext !in PLAYABLE) return Result.Unsupported
        val size = runCatching {
            context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length }
        }.getOrNull() ?: -1L
        val durationMs = duration(context, uri)
        if (ext in CONVERT || size < 0 || size > CONVERT_ABOVE) {
            val out = File(context.cacheDir, "umwandeln.m4a")
            return try {
                if (!toM4a(context, uri, out)) return Result.Failed
                val bytes = out.readBytes()
                if (bytes.size + 28 > FileStore.MAX_BYTES) Result.TooLarge else Result.Ok(bytes, "m4a", durationMs)
            } catch (e: Exception) {
                Result.Failed
            } finally {
                out.delete()
            }
        }
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return Result.Failed
        return Result.Ok(bytes, ext, durationMs)
    }

    private fun extFromMime(mime: String?): String = when (mime) {
        "audio/mpeg" -> "mp3"
        "audio/mp4", "audio/x-m4a", "audio/m4a" -> "m4a"
        "audio/aac" -> "aac"
        "audio/wav", "audio/x-wav", "audio/wave" -> "wav"
        "audio/flac", "audio/x-flac" -> "flac"
        "audio/ogg", "application/ogg" -> "ogg"
        "audio/opus" -> "opus"
        "audio/webm" -> "webm"
        else -> ""
    }

    fun duration(context: Context, uri: Uri): Long = runCatching {
        MediaMetadataRetriever().run {
            try {
                setDataSource(context, uri)
                extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0
            } finally {
                release()
            }
        }
    }.getOrDefault(0)

    /** Audio dekodieren und als AAC in eine M4A-Datei schreiben. */
    private fun toM4a(context: Context, uri: Uri, out: File): Boolean {
        val extractor = MediaExtractor()
        extractor.setDataSource(context, uri, null)
        val trackIndex = (0 until extractor.trackCount).firstOrNull {
            extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
        } ?: run { extractor.release(); return false }
        extractor.selectTrack(trackIndex)
        val inFormat = extractor.getTrackFormat(trackIndex)
        var sampleRate = inFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
        var channels = inFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)

        val decoder = MediaCodec.createDecoderByType(inFormat.getString(MediaFormat.KEY_MIME)!!)
        decoder.configure(inFormat, null, null, 0)
        decoder.start()

        var encoder: MediaCodec? = null
        var muxer: MediaMuxer? = null
        var muxTrack = -1
        var muxStarted = false
        val info = MediaCodec.BufferInfo()
        var inputDone = false
        var decodeDone = false
        var encodeDone = false
        var eosSent = false
        var pcmFrames = 0L
        // PCM, das noch nicht in den Encoder passte
        var pending: ByteArray? = null
        var pendingPos = 0

        fun startEncoder() {
            val f = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, sampleRate, channels)
            f.setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
            f.setInteger(MediaFormat.KEY_BIT_RATE, if (channels == 1) 160_000 else 256_000)
            f.setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 64 * 1024)
            encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC).apply {
                configure(f, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                start()
            }
            muxer = MediaMuxer(out.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        }

        try {
            if (channels !in 1..2) return false
            startEncoder()
            while (!encodeDone) {
                // 1. Datei → Decoder
                if (!inputDone) {
                    val i = decoder.dequeueInputBuffer(10_000)
                    if (i >= 0) {
                        val buf = decoder.getInputBuffer(i)!!
                        val n = extractor.readSampleData(buf, 0)
                        if (n < 0) {
                            decoder.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            decoder.queueInputBuffer(i, 0, n, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }
                // 2. Decoder → PCM-Zwischenspeicher
                if (!decodeDone && pending == null) {
                    val o = decoder.dequeueOutputBuffer(info, 10_000)
                    if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        val f = decoder.outputFormat
                        val sr = f.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        val ch = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                        if ((sr != sampleRate || ch != channels) && !muxStarted && pcmFrames == 0L) {
                            if (ch !in 1..2) return false
                            sampleRate = sr
                            channels = ch
                            encoder?.stop(); encoder?.release()
                            muxer?.release()
                            startEncoder()
                        }
                    } else if (o >= 0) {
                        if (info.size > 0) {
                            val buf = decoder.getOutputBuffer(o)!!
                            buf.position(info.offset)
                            pending = ByteArray(info.size).also { buf.get(it) }
                            pendingPos = 0
                        }
                        decoder.releaseOutputBuffer(o, false)
                        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) decodeDone = true
                    }
                }
                // 3. PCM → Encoder
                val enc = encoder!!
                if (pending != null || (decodeDone && !eosSent)) {
                    val i = enc.dequeueInputBuffer(10_000)
                    if (i >= 0) {
                        val buf = enc.getInputBuffer(i)!!
                        val p = pending
                        val time = pcmFrames * 1_000_000L / sampleRate
                        if (p != null) {
                            val n = minOf(buf.remaining(), p.size - pendingPos)
                            buf.put(p, pendingPos, n)
                            pendingPos += n
                            pcmFrames += n / (2 * channels)
                            if (pendingPos >= p.size) pending = null
                            enc.queueInputBuffer(i, 0, n, time, 0)
                        } else {
                            enc.queueInputBuffer(i, 0, 0, time, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            eosSent = true
                        }
                    }
                }
                // 4. Encoder → Datei
                while (true) {
                    val o = enc.dequeueOutputBuffer(info, 0)
                    if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        muxTrack = muxer!!.addTrack(enc.outputFormat)
                        muxer!!.start()
                        muxStarted = true
                    } else if (o >= 0) {
                        val buf = enc.getOutputBuffer(o)!!
                        val config = info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0
                        if (info.size > 0 && muxStarted && !config) muxer!!.writeSampleData(muxTrack, buf, info)
                        enc.releaseOutputBuffer(o, false)
                        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
                            encodeDone = true
                            break
                        }
                    } else {
                        break
                    }
                }
            }
            return muxStarted
        } finally {
            runCatching { decoder.stop() }
            decoder.release()
            encoder?.let { runCatching { it.stop() }; it.release() }
            muxer?.let { m -> if (muxStarted) runCatching { m.stop() }; m.release() }
            extractor.release()
        }
    }
}
