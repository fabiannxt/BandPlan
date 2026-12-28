package io.github.fabiannxt.bandplan.together

import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder

actual class PcmFile actual constructor(path: String) {
    private val file = RandomAccessFile(path, "rw")
    private var room = ByteBuffer.allocate(0)

    actual val size: Long get() = file.length() / 2

    private fun room(n: Int): ByteBuffer {
        if (room.capacity() < n) room = ByteBuffer.allocate(n).order(ByteOrder.LITTLE_ENDIAN)
        room.clear()
        return room
    }

    @Synchronized
    actual fun append(buf: ShortArray, count: Int) {
        if (count <= 0) return
        val b = room(count * 2)
        b.asShortBuffer().put(buf, 0, count)
        file.seek(file.length() / 2 * 2)
        file.write(b.array(), 0, count * 2)
    }

    @Synchronized
    actual fun read(from: Long, buf: ShortArray, count: Int): Int {
        val n = minOf(count.toLong(), size - from).toInt()
        if (from < 0 || n <= 0) return 0
        val b = room(n * 2)
        file.seek(from * 2)
        file.readFully(b.array(), 0, n * 2)
        b.asShortBuffer().get(buf, 0, n)
        return n
    }

    actual val bytes: Long get() = file.length()

    @Synchronized
    actual fun appendBytes(data: ByteArray, count: Int) {
        file.seek(file.length())
        file.write(data, 0, count)
    }

    @Synchronized
    actual fun readBytes(from: Long, data: ByteArray): Int {
        file.seek(from)
        var at = 0
        while (at < data.size) {
            val n = file.read(data, at, data.size - at)
            if (n < 0) break
            at += n
        }
        return at
    }

    @Synchronized
    actual fun close() = file.close()
}

internal fun deleteFolder(dir: String) { File(dir).deleteRecursively() }

internal fun folderNames(dir: String): List<String> =
    File(dir).listFiles()?.filter { it.isDirectory }?.map { it.name }.orEmpty()
