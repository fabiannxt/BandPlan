package io.github.fabiannxt.bandplan.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import java.io.ByteArrayOutputStream
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.IsoFields
import java.util.Base64
import java.util.Locale

// Android-Teile der Bausteine (Datum mit java.time, Foto-Auswahl).
// Ziehen mit den jeweiligen Bildschirmen in den gemeinsamen Teil um.

@Composable
fun WeekSwitcher(monday: LocalDate, week: Int, maxWeek: Int, onChange: (Int) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = { onChange(week - 1) }, enabled = week > 0) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Woche zurück")
        }
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                "${monday.format(SHORT_DATE)} – ${monday.plusDays(6).format(SHORT_DATE)}",
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                if (week == 0) "Diese Woche" else "KW ${monday.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        IconButton(onClick = { onChange(week + 1) }, enabled = week < maxWeek) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Woche vor")
        }
    }
}

// ───────────────────────── Zeit und Datum ─────────────────────────

val DAY_TITLE: DateTimeFormatter = DateTimeFormatter.ofPattern("EEEE, d. MMMM", Locale.GERMAN)
val DAY_SHORT: DateTimeFormatter = DateTimeFormatter.ofPattern("EE d.M.", Locale.GERMAN)
val SHORT_DATE: DateTimeFormatter = DateTimeFormatter.ofPattern("d.M.", Locale.GERMAN)
private val DATE_TIME = DateTimeFormatter.ofPattern("d.M. 'um' HH:mm", Locale.GERMAN)
private val TIME = DateTimeFormatter.ofPattern("HH:mm", Locale.GERMAN)

fun mondayOf(week: Int): LocalDate =
    LocalDate.now().with(java.time.DayOfWeek.MONDAY).plusWeeks(week.toLong())

fun LocalDate.startMs(zone: ZoneId = ZoneId.systemDefault()): Long =
    atStartOfDay(zone).toInstant().toEpochMilli()

fun LocalDate.atMs(hour: Int, zone: ZoneId = ZoneId.systemDefault()): Long =
    atTime(hour, 0).atZone(zone).toInstant().toEpochMilli()

/** Zeitpunkt [hour] Uhr an diesem Tag; 24 = Beginn des nächsten Tages. */
fun LocalDate.hourMs(hour: Int, zone: ZoneId = ZoneId.systemDefault()): Long =
    if (hour >= 24) plusDays(1).startMs(zone) else atMs(hour, zone)

fun localDate(ms: Long): LocalDate =
    Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalDate()

fun timeText(ms: Long, isEnd: Boolean = false): String {
    val t = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalTime()
    return if (isEnd && t == LocalTime.MIDNIGHT) "24:00" else t.format(TIME)
}

fun dateTimeText(ms: Long): String =
    Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).format(DATE_TIME)

/** „gerade eben“, „vor 5 Min.“, „vor 3 Std.“, „vor 2 Tagen“ oder Datum. */
fun relativeText(ms: Long, now: Long = System.currentTimeMillis()): String {
    val minutes = (now - ms) / 60_000
    return when {
        minutes < 1 -> "gerade eben"
        minutes < 60 -> "vor $minutes Min."
        minutes < 24 * 60 -> "vor ${minutes / 60} Std."
        minutes < 2 * 24 * 60 -> "gestern"
        minutes < 7 * 24 * 60 -> "vor ${minutes / (24 * 60)} Tagen"
        else -> "am " + Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).format(SHORT_DATE)
    }
}

// ───────────────────────── Profilbilder auswählen ─────────────────────────

/** Bild vom Handy: gedreht (EXIF), quadratisch, 160 × 160, JPEG als Base64. */
object PhotoPicker {
    fun fromUri(context: Context, uri: Uri): String? = try {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= 320) sample *= 2
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        val source = context.contentResolver.openInputStream(uri)
            ?.use { BitmapFactory.decodeStream(it, null, options) }
        if (source == null) {
            null
        } else {
            // Handyfotos sind oft nur per EXIF-Angabe gedreht → hier wirklich drehen
            val degrees = context.contentResolver.openInputStream(uri)?.use {
                when (android.media.ExifInterface(it).getAttributeInt(
                    android.media.ExifInterface.TAG_ORIENTATION, android.media.ExifInterface.ORIENTATION_NORMAL,
                )) {
                    android.media.ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                    android.media.ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                    android.media.ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                    else -> 0f
                }
            } ?: 0f
            val source = if (degrees == 0f) source else Bitmap.createBitmap(
                source, 0, 0, source.width, source.height,
                android.graphics.Matrix().apply { postRotate(degrees) }, true,
            )
            val side = minOf(source.width, source.height)
            val square = Bitmap.createBitmap(
                source, (source.width - side) / 2, (source.height - side) / 2, side, side,
            )
            val small = Bitmap.createScaledBitmap(square, 160, 160, true)
            val out = ByteArrayOutputStream()
            small.compress(Bitmap.CompressFormat.JPEG, 80, out)
            Base64.getEncoder().encodeToString(out.toByteArray())
        }
    } catch (e: Exception) {
        null
    }
}
