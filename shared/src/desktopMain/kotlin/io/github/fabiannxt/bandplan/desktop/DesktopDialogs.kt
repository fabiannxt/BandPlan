package io.github.fabiannxt.bandplan.desktop

import java.awt.FileDialog
import java.awt.Frame
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Base64
import javax.imageio.ImageIO
import javax.swing.JFileChooser

/** Datei-Fenster von Windows (Öffnen, Speichern, Ordner wählen). */
object DesktopDialogs {
    /** Hauptfenster (für die richtige Lage der Dialoge). */
    var owner: Frame? = null

    /** Zuletzt benutzter Ordner (z. B. der Export-Ordner von Ableton). */
    private var lastDir: String? = null

    val AUDIO = listOf("wav", "aif", "aiff", "flac", "mp3", "m4a", "aac", "ogg", "opus", "wma", "mp4")
    private val IMAGES = listOf("jpg", "jpeg", "png", "bmp", "gif")

    internal fun extensionsFor(mimeTypes: List<String>): List<String>? = when {
        mimeTypes.any { it.startsWith("audio") } -> AUDIO
        mimeTypes.any { it.startsWith("image") } -> IMAGES
        mimeTypes.any { it.contains("json") } -> listOf("json")
        else -> null
    }

    /** Datei öffnen; Ergebnis: Pfad oder null. */
    fun openFile(mimeTypes: List<String>): String? {
        val exts = extensionsFor(mimeTypes)
        val d = FileDialog(owner, "Datei öffnen", FileDialog.LOAD)
        lastDir?.let { d.directory = it }
        if (exts != null) {
            d.setFilenameFilter { _, name -> name.substringAfterLast('.', "").lowercase() in exts }
            // Windows wertet nur das Muster im Dateinamen aus
            d.file = exts.joinToString(";") { "*.$it" }
        }
        d.isVisible = true
        val name = d.file ?: return null
        lastDir = d.directory
        return File(d.directory, name).path
    }

    /** Neue Datei anlegen; Ergebnis: Pfad oder null. */
    fun saveFile(suggested: String): String? {
        val d = FileDialog(owner, "Speichern unter", FileDialog.SAVE)
        lastDir?.let { d.directory = it }
        d.file = suggested
        d.isVisible = true
        val name = d.file ?: return null
        lastDir = d.directory
        return File(d.directory, name).path
    }

    /** Ordner wählen; Ergebnis: Pfad oder null. */
    fun chooseFolder(): String? {
        val c = JFileChooser(lastDir).apply {
            dialogTitle = "Ordner wählen"
            fileSelectionMode = JFileChooser.DIRECTORIES_ONLY
            isAcceptAllFileFilterUsed = false
        }
        if (c.showDialog(owner, "Auswählen") != JFileChooser.APPROVE_OPTION) return null
        return c.selectedFile?.path?.also { lastDir = it }
    }

    /** EXIF-Lage eines JPEG (1 = normal, 3 = kopfüber, 6 = 90° nach rechts drehen, 8 = 90° nach links). */
    internal fun exifOrientation(b: ByteArray): Int = runCatching {
        fun u8(i: Int) = b[i].toInt() and 0xff
        if (u8(0) != 0xff || u8(1) != 0xd8) return 1
        var p = 2
        while (p + 4 < b.size && u8(p) == 0xff && u8(p + 1) != 0xda) {
            val len = (u8(p + 2) shl 8) or u8(p + 3)
            val isExif = u8(p + 1) == 0xe1 && String(b, p + 4, 4, Charsets.US_ASCII) == "Exif"
            if (!isExif) {
                p += 2 + len
                continue
            }
            val t = p + 10
            val little = u8(t) == 0x49
            fun u16(i: Int) = if (little) u8(i) or (u8(i + 1) shl 8) else (u8(i) shl 8) or u8(i + 1)
            fun u32(i: Int) = if (little) u16(i) or (u16(i + 2) shl 16) else (u16(i) shl 16) or u16(i + 2)
            val dir = t + u32(t + 4)
            for (n in 0 until u16(dir)) {
                val e = dir + 2 + n * 12
                if (u16(e) == 0x0112) return u16(e + 8)
            }
            return 1
        }
        1
    }.getOrDefault(1)

    private fun turned(img: BufferedImage, orientation: Int): BufferedImage {
        val quarter = when (orientation) {
            3 -> 2
            6 -> 1
            8 -> 3
            else -> return img
        }
        val swap = quarter % 2 == 1
        val out = BufferedImage(if (swap) img.height else img.width, if (swap) img.width else img.height, BufferedImage.TYPE_INT_RGB)
        out.createGraphics().apply {
            translate(out.width / 2.0, out.height / 2.0)
            rotate(Math.PI / 2 * quarter)
            translate(-img.width / 2.0, -img.height / 2.0)
            drawImage(img, 0, 0, null)
            dispose()
        }
        return out
    }

    /** Bild → klein, quadratisch, 160 × 160, JPEG als Base64 (wie auf dem Handy). */
    fun photo(path: String): String? = runCatching {
        val bytes = File(path).readBytes()
        val raw = ImageIO.read(bytes.inputStream()) ?: return null
        // Handyfotos liegen oft gedreht in der Datei; die richtige Lage steht nur in den Bilddaten
        val src = turned(raw, exifOrientation(bytes))
        val side = minOf(src.width, src.height)
        val square = src.getSubimage((src.width - side) / 2, (src.height - side) / 2, side, side)
        val small = BufferedImage(160, 160, BufferedImage.TYPE_INT_RGB)
        small.createGraphics().apply {
            setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC)
            drawImage(square, 0, 0, 160, 160, null)
            dispose()
        }
        val out = ByteArrayOutputStream()
        ImageIO.write(small, "jpg", out)
        Base64.getEncoder().encodeToString(out.toByteArray())
    }.getOrNull()
}
