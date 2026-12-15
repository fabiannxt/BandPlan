package io.github.fabiannxt.bandplan.ui

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import org.jetbrains.skia.Image
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

@OptIn(ExperimentalEncodingApi::class)
actual object Photos {
    actual fun decode(data: String): ImageBitmap? = try {
        Image.makeFromEncoded(Base64.Default.decode(data)).toComposeImageBitmap()
    } catch (e: Exception) {
        null
    }
}
