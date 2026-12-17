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

    private fun extensionsFor(mimeTypes: List<String>): List<String>? = when {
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

    /** Bild → klein, quadratisch, 160 × 160, JPEG als Base64 (wie auf dem Handy). */
    fun photo(path: String): String? = runCatching {
        val src = ImageIO.read(File(path)) ?: return null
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
