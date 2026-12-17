package io.github.fabiannxt.bandplan.ui

import androidx.compose.ui.graphics.ImageBitmap
import java.util.Base64

actual object Photos {
    actual fun decode(data: String): ImageBitmap? =
        runCatching { decodeImage(Base64.getDecoder().decode(data)) }.getOrNull()
}
