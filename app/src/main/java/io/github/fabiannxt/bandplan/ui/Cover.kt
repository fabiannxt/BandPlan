package io.github.fabiannxt.bandplan.ui

import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * Album-Cover laden. Nur von den Bild-Servern von Spotify und Tidal (abgesprochen),
 * nur im Arbeitsspeicher zwischengespeichert, ohne Logging.
 */
private object Covers {
    private val client = OkHttpClient()
    val cache = LruCache<String, ImageBitmap>(300)
    private val allowedHosts = listOf("scdn.co", "spotifycdn.com", "tidal.com")

    fun load(url: String): ImageBitmap? {
        val host = runCatching { java.net.URI(url).host }.getOrNull() ?: return null
        if (!url.startsWith("https://") || allowedHosts.none { host == it || host.endsWith(".$it") }) return null
        return runCatching {
            client.newCall(Request.Builder().url(url).build()).execute().use { r ->
                val bytes = r.body?.bytes() ?: return null
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
            }
        }.getOrNull()?.also { cache.put(url, it) }
    }
}

@Composable
fun Cover(url: String?, size: Dp = 44.dp) {
    var image by remember(url) { mutableStateOf(url?.let { Covers.cache.get(it) }) }
    LaunchedEffect(url) {
        if (image == null && url != null) image = withContext(Dispatchers.IO) { Covers.load(url) }
    }
    Box(
        Modifier.size(size).clip(RoundedCornerShape(6.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh),
        contentAlignment = Alignment.Center,
    ) {
        val img = image
        if (img != null) {
            Image(img, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else {
            Icon(Icons.Default.PlayArrow, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
