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
    actual fun play() = core.play()
    actual fun pause() = core.pause()
    actual fun seekTo(ms: Long) = core.seekTo(ms)
    actual fun position(): Long = core.position()
    actual fun release() = core.release()
}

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
 * Springen ist auf den Frame genau: alles vor der Zielstelle wird verworfen (nach Zeitstempel –
 * so fällt auch die Einschwing-Stille von AAC weg, wenn die Datei sie angibt).
 */
private class AndroidPcmSource private constructor(
    private val extractor: MediaExtractor,
    private val codec: MediaCodec,
    override val lengthMs: Long,
    inRate: Int,
    inChannels: Int,
) : PcmSource {
    private val info = MediaCodec.BufferInfo()
    private val queue = PcmQueue()
    private var rate = inRate
    private var channels = inChannels
    private var resampler = PcmResampler(rate, channels)
    private var inputDone = false
    private var outputDone = false
    /** Ausgabe vor dieser Stelle (µs) wird verworfen */
    private var skipUntilUs = 0L
    private var shorts = ShortArray(0)

    override fun read(buf: ShortArray, frames: Int): Int {
        var idle = 0
        while (queue.frames < frames && !outputDone && idle < 200) {
            if (pump()) idle = 0 else idle++
        }
        return queue.take(buf, frames)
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
        if (info.presentationTimeUs < skipUntilUs) {
            from = ((skipUntilUs - info.presentationTimeUs) * rate / 1_000_000L).toInt().coerceAtMost(frames)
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
        val us = ms * 1000
        extractor.seekTo(us, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
        codec.flush()
        queue.clear()
        resampler.reset()
        inputDone = false
        outputDone = false
        skipUntilUs = us
    }

    override fun close() {
        runCatching { codec.stop() }
        runCatching { codec.release() }
        runCatching { extractor.release() }
    }

    companion object {
        fun open(path: String): AndroidPcmSource? {
            val ex = MediaExtractor()
            return try {
                ex.setDataSource(path)
                val track = (0 until ex.trackCount).first {
                    ex.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
                }
                ex.selectTrack(track)
                val format = ex.getTrackFormat(track)
                val codec = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME)!!)
                codec.configure(format, null, null, 0)
                codec.start()
                val length = if (format.containsKey(MediaFormat.KEY_DURATION)) format.getLong(MediaFormat.KEY_DURATION) / 1000 else 0L
                AndroidPcmSource(
                    ex, codec, length,
                    format.getInteger(MediaFormat.KEY_SAMPLE_RATE),
                    format.getInteger(MediaFormat.KEY_CHANNEL_COUNT),
                )
            } catch (e: Exception) {
                ex.release()
                null
            }
        }
    }
}
