package io.github.fabiannxt.bandplan.ui

import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import java.util.Base64

actual object Photos {
    actual fun decode(data: String): ImageBitmap? = try {
        val bytes = Base64.getDecoder().decode(data)
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
    } catch (e: Exception) {
        null
    }
}
