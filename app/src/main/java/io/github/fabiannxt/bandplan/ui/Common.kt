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
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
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

// ───────────────────────── Farben ─────────────────────────

val FreeColor = Color(0xFF5CB176)
val BusyColor = Color(0xFFE0736B)

private val Light = lightColorScheme(
    primary = Color(0xFF6B3FA0),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFEDDCFF),
    onPrimaryContainer = Color(0xFF270058),
    secondaryContainer = Color(0xFFEBDEF5),
    onSecondaryContainer = Color(0xFF231531),
    background = Color(0xFFFCF8FD),
    surface = Color(0xFFFCF8FD),
    surfaceContainerLow = Color(0xFFF6F1F8),
    surfaceContainer = Color(0xFFF1EBF3),
    surfaceContainerHigh = Color(0xFFEBE5ED),
)

private val Dark = darkColorScheme(
    primary = Color(0xFFD7BAFF),
    onPrimary = Color(0xFF3E0F72),
    primaryContainer = Color(0xFF55288A),
    onPrimaryContainer = Color(0xFFEDDCFF),
    secondaryContainer = Color(0xFF4A3D57),
    onSecondaryContainer = Color(0xFFEBDEF5),
    background = Color(0xFF151218),
    surface = Color(0xFF151218),
    surfaceContainerLow = Color(0xFF1D1A20),
    surfaceContainer = Color(0xFF221E24),
    surfaceContainerHigh = Color(0xFF2C292F),
)

@Composable
fun BandPlanTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) Dark else Light, content = content)
}

// ───────────────────────── Bausteine ─────────────────────────

/** Grundgerüst jeder Unterseite: Titelleiste mit Zurück-Pfeil, scrollbarer Inhalt. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Page(
    title: String,
    onBack: (() -> Unit)?,
    actions: @Composable RowScope.() -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title) },
                navigationIcon = {
                    if (onBack != null) {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Zurück")
                        }
                    }
                },
                actions = actions,
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            content = content,
        )
    }
}

/** Kleines ⓘ-Symbol, das bei Tipp eine Erklärung zeigt. */
@Composable
fun InfoButton(title: String, text: String) {
    var open by remember { mutableStateOf(false) }
    IconButton(onClick = { open = true }) {
        Icon(
            Icons.Outlined.Info,
            contentDescription = "Erklärung",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    if (open) {
        AlertDialog(
            onDismissRequest = { open = false },
            title = { Text(title) },
            text = { Text(text) },
            confirmButton = { TextButton(onClick = { open = false }) { Text("Verstanden") } },
        )
    }
}

/** Abschnitts-Überschrift, optional mit Symbolen rechts. */
@Composable
fun SectionTitle(text: String, trailing: @Composable RowScope.() -> Unit = {}) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.weight(1f),
        )
        trailing()
    }
}

@Composable
fun Avatar(name: String, photo: String?, size: Dp = 48.dp) {
    val bitmap = remember(photo) { photo?.let(Photos::decode) }
    if (bitmap != null) {
        Image(
            bitmap = bitmap,
            contentDescription = null,
            modifier = Modifier.size(size).clip(CircleShape),
            contentScale = ContentScale.Crop,
        )
    } else {
        Box(
            modifier = Modifier
                .size(size)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = name.take(1).uppercase(),
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                style = if (size >= 64.dp) MaterialTheme.typography.headlineMedium
                else MaterialTheme.typography.titleMedium,
            )
        }
    }
}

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

// ───────────────────────── Profilbilder ─────────────────────────

/** Profilbilder werden klein (160 × 160) und quadratisch gespeichert. */
object Photos {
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

    fun decode(data: String): ImageBitmap? = try {
        val bytes = Base64.getDecoder().decode(data)
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
    } catch (e: Exception) {
        null
    }
}
