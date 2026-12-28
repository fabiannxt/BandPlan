package io.github.fabiannxt.bandplan.ui

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import java.nio.ByteOrder

/** Android: Spuren mit MediaCodec entschlüsseln, gemeinsam mischen, über einen AudioTrack ausgeben. */
actual class MixEngine actual constructor() {
    private val core = PcmMixEngineCore(
        openSource = { AndroidPcmSource.open(it) },
        openSink = { AndroidPcmSink() },
        startThread = { name, block ->
            Thread(block, name).apply {
                isDaemon = true
                priority = Thread.MAX_PRIORITY
            }.start()
        },
        sleep = { Thread.sleep(it) },
    )

    actual fun load(paths: List<String>, offsets: List<Long>, onReady: (List<Long>) -> Unit) =
        core.load(paths, offsets, onReady)
    actual fun setOffset(index: Int, ms: Long) = core.setOffset(index, ms)
    actual fun setLoop(startMs: Long, endMs: Long) = core.setLoop(startMs, endMs)
    actual fun setVolume(index: Int, volume: Float) = core.setVolume(index, volume)
    actual fun setPan(index: Int, pan: Float) = core.setPan(index, pan)
    actual fun setFx(index: Int, fx: io.github.fabiannxt.bandplan.data.TrackFx, bleed: io.github.fabiannxt.bandplan.together.BleedCurve?) =
        core.setFx(index, fx, bleed)
    actual fun level(index: Int, input: Boolean): Float = core.level(index, input)
    actual fun play() = core.play()
    actual fun pause() = core.pause()
    actual fun seekTo(ms: Long) = core.seekTo(ms)
    actual fun position(): Long = core.position()
    actual fun release() = core.release()
}

/** Spur-Leser auch für „Zusammen aufnehmen“ */
internal fun openAndroidPcm(path: String): PcmSource? = AndroidPcmSource.open(path)

/** Tonausgabe: ein AudioTrack (Stereo, 16 Bit, 44,1 kHz), schreibt ohne zu warten. */
private class AndroidPcmSink : PcmSink {
    private val track: AudioTrack

    init {
        val min = AudioTrack.getMinBufferSize(
            MIX_RATE, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_16BIT,
        )
        // ~0,25 s Puffer: genug Luft für 8 Spuren, Pause/Springen reagieren trotzdem sofort
        val size = maxOf(min * 2, MIX_RATE * 4 / 4)
        track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build(),
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setSampleRate(MIX_RATE)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .build(),
            )
            .setTransferMode(AudioTrack.MODE_STREAM)
            .setBufferSizeInBytes(size)
            .build()
    }

    override fun write(buf: ShortArray, offsetFrames: Int, frames: Int): Int {
        val n = track.write(buf, offsetFrames * 2, frames * 2, AudioTrack.WRITE_NON_BLOCKING)
        return if (n > 0) n / 2 else 0
    }

    override fun play() = track.play()
    override fun pause() = track.pause()
    override fun flush() = track.flush()
    override fun playedFrames(): Long = track.playbackHeadPosition.toLong() and 0xffffffffL
    override fun close() {
        runCatching { track.stop() }
        track.release()
    }
}

/**
 * Eine Spur: MediaExtractor + MediaCodec, nach Bedarf entschlüsselt (wenig Speicher).
 * Springen ist auf den Frame genau: Gelesen wird ab [PREROLL_US] vor der Zielstelle, der Vorlauf
 * wird verworfen – AAC und MP3 blenden nach einem Sprung sonst kurz ein (leiser Loop-Anfang).
 * Die Einschwing-Stille am Anfang und Ende ([delay], [padding], wenn die Datei sie angibt) schneiden
 * wir selbst weg: Android macht das nur beim Abspielen ab Anfang, nicht nach einem Sprung.
 */
private class AndroidPcmSource private constructor(
    private val extractor: MediaExtractor,
    private val codec: MediaCodec,
    override val lengthMs: Long,
    inRate: Int,
    inChannels: Int,
    /** Frames Einschwing-Stille am Anfang bzw. Auffüllung am Ende */
    private val delay: Int,
    private val padding: Int,
    /** Zeitstempel des ersten Stücks der Datei */
    private val firstUs: Long,
) : PcmSource {
    private val info = MediaCodec.BufferInfo()
    private val queue = PcmQueue()
    private var rate = inRate
    private var channels = inChannels
    private var resampler = PcmResampler(rate, channels)
    private var inputDone = false
    private var outputDone = false
    /** Zielstelle des letzten Sprungs */
    private var targetMs = 0L
    /** So viele Frames noch verwerfen; −1 = steht erst beim ersten Stück nach dem Sprung fest */
    private var skip = -1L
    private var shorts = ShortArray(0)

    override fun read(buf: ShortArray, frames: Int): Int {
        var idle = 0
        // Die Auffüllung am Ende bleibt immer in der Warteschlange und wird nie ausgegeben
        val keep = (padding.toLong() * MIX_RATE / rate).toInt()
        while (queue.frames < frames + keep && !outputDone && idle < 200) {
            if (pump()) idle = 0 else idle++
        }
        return queue.take(buf, minOf(frames, maxOf(0, queue.frames - keep)))
    }

    /** Einmal füttern und abholen. true = es ist etwas passiert. */
    private fun pump(): Boolean {
        var progress = false
        if (!inputDone) {
            val i = codec.dequeueInputBuffer(2_000)
            if (i >= 0) {
                val n = extractor.readSampleData(codec.getInputBuffer(i)!!, 0)
                if (n < 0) {
                    codec.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                    inputDone = true
                } else {
                    codec.queueInputBuffer(i, 0, n, extractor.sampleTime, 0)
                    extractor.advance()
                }
                progress = true
            }
        }
        val o = codec.dequeueOutputBuffer(info, 2_000)
        if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
            val f = codec.outputFormat
            rate = f.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            channels = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            resampler = PcmResampler(rate, channels)
            return true
        }
        if (o < 0) return progress
        val buffer = codec.getOutputBuffer(o)!!
        buffer.position(info.offset)
        buffer.limit(info.offset + info.size)
        val sb = buffer.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
        val count = sb.remaining()
        if (shorts.size < count) shorts = ShortArray(count)
        sb.get(shorts, 0, count)
        val ch = channels.coerceAtLeast(1)
        var frames = count / ch
        var from = 0
        if (frames > 0) {
            // Nur das erste Stück nach dem Sprung nach Zeitstempel einordnen, danach Frames zählen
            if (skip < 0) {
                val at = ((info.presentationTimeUs - firstUs) * rate + 500_000L) / 1_000_000L
                skip = maxOf(0L, targetMs * rate / 1000 + delay - at)
            }
            from = minOf(skip, frames.toLong()).toInt()
            skip -= from
        }
        if (from > 0) {
            shorts.copyInto(shorts, 0, from * ch, frames * ch)
            frames -= from
        }
        if (frames > 0) resampler.process(shorts, frames, queue)
        codec.releaseOutputBuffer(o, false)
        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) outputDone = true
        return true
    }

    override fun seek(ms: Long) {
        val us = firstUs + ms * 1000 + delay * 1_000_000L / rate - PREROLL_US
        extractor.seekTo(maxOf(0L, firstUs, us), MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
        codec.flush()
        queue.clear()
        resampler.reset()
        inputDone = false
        outputDone = false
        targetMs = ms
        skip = -1
    }

    override fun close() {
        runCatching { codec.stop() }
        runCatching { codec.release() }
        runCatching { extractor.release() }
    }

    companion object {
        /** 0,2 s – reicht für AAC und MP3 */
        private const val PREROLL_US = 200_000L
        private const val DELAY = "encoder-delay"
        private const val PADDING = "encoder-padding"

        fun open(path: String): AndroidPcmSource? {
            val ex = MediaExtractor()
            return try {
                ex.setDataSource(path)
                val track = (0 until ex.trackCount).first {
                    ex.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
                }
                ex.selectTrack(track)
                val format = ex.getTrackFormat(track)
                fun frames(key: String) = if (format.containsKey(key)) maxOf(0, format.getInteger(key)) else 0
                val delay = frames(DELAY)
                val padding = frames(PADDING)
                // Android soll nichts abschneiden, das machen wir selbst
                if (format.containsKey(DELAY)) format.setInteger(DELAY, 0)
                if (format.containsKey(PADDING)) format.setInteger(PADDING, 0)
                val firstUs = ex.sampleTime.let { if (it == -1L) 0L else it }
                val codec = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME)!!)
                codec.configure(format, null, null, 0)
                codec.start()
                val length = if (format.containsKey(MediaFormat.KEY_DURATION)) format.getLong(MediaFormat.KEY_DURATION) / 1000 else 0L
                AndroidPcmSource(
                    ex, codec, length,
                    format.getInteger(MediaFormat.KEY_SAMPLE_RATE),
                    format.getInteger(MediaFormat.KEY_CHANNEL_COUNT),
                    delay, padding, firstUs,
                )
            } catch (e: Exception) {
                ex.release()
                null
            }
        }
    }
}
