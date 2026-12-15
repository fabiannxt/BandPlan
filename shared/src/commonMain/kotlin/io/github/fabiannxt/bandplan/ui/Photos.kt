package io.github.fabiannxt.bandplan.ui

import androidx.compose.ui.graphics.ImageBitmap

/** Profil- und Bandbilder: klein (160 × 160), als Base64-Text gespeichert. */
expect object Photos {
    /** Bild aus Base64-Text oder null. */
    fun decode(data: String): ImageBitmap?
}
