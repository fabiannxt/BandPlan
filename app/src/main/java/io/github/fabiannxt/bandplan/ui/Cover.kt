package io.github.fabiannxt.bandplan.ui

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

/**
 * Album-Cover laden. Nur von den Bild-Servern von Spotify und Tidal (abgesprochen),
 * nur im Arbeitsspeicher zwischengespeichert, ohne Logging.
 */
private object Covers {
    private const val MAX = 300
    private val lock = kotlinx.atomicfu.locks.SynchronizedObject()
    private val map = LinkedHashMap<String, ImageBitmap>()
    private val allowedHosts = listOf("scdn.co", "spotifycdn.com", "tidal.com")

    fun cached(url: String): ImageBitmap? = kotlinx.atomicfu.locks.synchronized(lock) { map[url] }

    fun load(url: String): ImageBitmap? {
        if (!url.startsWith("https://")) return null
        val host = url.removePrefix("https://").substringBefore('/').substringBefore(':')
        if (allowedHosts.none { host == it || host.endsWith(".$it") }) return null
        val bytes = runCatching { io.github.fabiannxt.bandplan.data.Net.request("GET", url) }
            .getOrNull()?.takeIf { it.ok }?.body ?: return null
        return decodeImage(bytes)?.also { img ->
            kotlinx.atomicfu.locks.synchronized(lock) {
                map[url] = img
                if (map.size > MAX) map.remove(map.keys.first())
            }
        }
    }
}

@Composable
fun Cover(url: String?, size: Dp = 44.dp) {
    var image by remember(url) { mutableStateOf(url?.let { Covers.cached(it) }) }
    LaunchedEffect(url) {
        if (image == null && url != null) image = withContext(Dispatchers.Default) { Covers.load(url) }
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
