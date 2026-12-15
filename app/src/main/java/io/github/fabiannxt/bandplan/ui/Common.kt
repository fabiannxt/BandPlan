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

// ───────────────────────── Farben ─────────────────────────

/**
 * Farben für „frei“ und „belegt“ im Bandkalender: gedämpfte Töne,
 * die in der App noch leicht mit der Akzentfarbe gemischt werden.
 */
class SlotColors(
    val id: String,
    val label: String,
    val free: Color,
    val busy: Color,
    val freeDark: Color,
    val busyDark: Color,
)

val SlotColorSets = listOf(
    SlotColors(
        "gruenrot", "Grün / Rot",
        free = Color(0xFFA5D4B4), busy = Color(0xFFEBB0A9),
        freeDark = Color(0xFF3F7656), busyDark = Color(0xFF8E4D48),
    ),
    // Für Menschen mit Rot-Grün-Schwäche gut unterscheidbar
    SlotColors(
        "blauorange", "Blau / Orange",
        free = Color(0xFFA9C7EA), busy = Color(0xFFF1C394),
        freeDark = Color(0xFF3D6893), busyDark = Color(0xFF8F6133),
    ),
    // Passend zum TE-Design: Tastenblau für frei, Signalorange für belegt
    SlotColors(
        "te", "TE Blau / Orange",
        free = Color(0xFF8DB0F0), busy = Color(0xFFFF9C5B),
        freeDark = Color(0xFF2F5DB5), busyDark = Color(0xFFB4531C),
    ),
)

class ResolvedSlots(val free: Color, val busy: Color)

val LocalSlotColors = staticCompositionLocalOf {
    ResolvedSlots(SlotColorSets.first().free, SlotColorSets.first().busy)
}

val FreeColor @Composable get() = LocalSlotColors.current.free
val BusyColor @Composable get() = LocalSlotColors.current.busy

/** Feste Farbauswahl für Kalender ohne eigene Farbliste (z. B. reine Handy-Kalender). */
val FallbackColors = listOf(
    0xFFD50000, 0xFFF4511E, 0xFFF6BF26, 0xFF33B679,
    0xFF0B8043, 0xFF039BE5, 0xFF3F51B5, 0xFF8E24AA, 0xFF616161,
).map { io.github.fabiannxt.bandplan.data.EventColor(null, it.toInt()) }

/** [mode]: "system", "light" oder "dark"; [signal]: siehe [Signals]; Design: Teenage-Engineering-Stil. */
@Composable
fun BandPlanTheme(
    mode: String = "system",
    slotColors: String = "te",
    signal: String = "orange",
    content: @Composable () -> Unit,
) {
    val dark = when (mode) {
        "light" -> false
        "dark" -> true
        else -> isSystemInDarkTheme()
    }
    val set = SlotColorSets.firstOrNull { it.id == slotColors } ?: SlotColorSets.last()
    val colors = teScheme(Signals.firstOrNull { it.id == signal } ?: Signals[1], dark)
    val slots = ResolvedSlots(
        free = if (dark) set.freeDark else set.free,
        busy = if (dark) set.busyDark else set.busy,
    )
    CompositionLocalProvider(LocalSlotColors provides slots) {
        MaterialTheme(colorScheme = colors, typography = TeTypography, shapes = TeShapes, content = content)
    }
}

// ───────────────────────── Bausteine ─────────────────────────

/** Grundgerüst jeder Unterseite: Titelleiste mit Zurück-Pfeil, scrollbarer Inhalt. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Page(
    title: String,
    onBack: (() -> Unit)?,
    actions: @Composable RowScope.() -> Unit = {},
    /** false: Inhalt scrollt nicht selbst (z. B. wenn ein Teil eigenen Bildlauf hat). */
    scroll: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    Scaffold(
        modifier = Modifier.background(MaterialTheme.colorScheme.background).dotGrid(),
        containerColor = if (isNewDesign) Color.Transparent else MaterialTheme.colorScheme.background,
        // Bei durchsichtigem Hintergrund würde Android sonst schwarze Schrift wählen
        contentColor = MaterialTheme.colorScheme.onBackground,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        title,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(start = if (isNewDesign && onBack != null) 12.dp else 0.dp),
                    )
                },
                colors = if (isNewDesign) {
                    TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
                } else {
                    TopAppBarDefaults.topAppBarColors()
                },
                navigationIcon = {
                    if (onBack != null) {
                        IconButton(onClick = onBack, modifier = Modifier.padding(start = 4.dp).roundOutline()) {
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
                .then(if (scroll) Modifier.verticalScroll(rememberScrollState()) else Modifier)
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(if (scroll) 16.dp else 8.dp),
            content = content,
        )
    }
}

/** Rückfrage vor jedem Entfernen (Mülleimer oder ✕). */
class Confirm {
    var pending by mutableStateOf<Pair<String, () -> Unit>?>(null)
    /** [what] z. B. „Verse 2 löschen?“ */
    fun ask(what: String, action: () -> Unit) {
        pending = what to action
    }
}

@Composable
fun rememberConfirm(): Confirm {
    val c = remember { Confirm() }
    c.pending?.let { (what, action) ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { c.pending = null },
            title = { Text(what) },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = { c.pending = null; action() }) {
                    Text("Entfernen", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { androidx.compose.material3.TextButton(onClick = { c.pending = null }) { Text("Abbrechen") } },
        )
    }
    return c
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
        if (isTeDesign) {
            SignalDot()
            Text(
                text.uppercase(),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Box(
                Modifier
                    .weight(1f)
                    .padding(horizontal = 10.dp)
                    .height(1.dp)
                    .background(MaterialTheme.colorScheme.outline),
            )
        } else if (isNewDesign) {
            SignalDot()
            Text(
                text.uppercase(),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
        } else Text(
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

    fun decode(data: String): ImageBitmap? = try {
        val bytes = Base64.getDecoder().decode(data)
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
    } catch (e: Exception) {
        null
    }
}

// ───────────────────────── Zuklappen merken ─────────────────────────

/** Gemerkte Auf-/Zu-Zustände (z. B. „Spuren zu“), bleiben auch nach Verlassen der Seite. */
class Folds(val get: (String) -> Boolean?, val set: (String, Boolean) -> Unit)

private val memoryFolds = mutableMapOf<String, Boolean>()
val LocalFolds = staticCompositionLocalOf { Folds({ memoryFolds[it] }, { k, v -> memoryFolds[k] = v }) }

/** Wie `remember { mutableStateOf(default) }`, aber der Wert wird dauerhaft gemerkt. */
@Composable
fun rememberFold(key: String, default: Boolean): androidx.compose.runtime.MutableState<Boolean> {
    val folds = LocalFolds.current
    val state = remember(key) { mutableStateOf(folds.get(key) ?: default) }
    return remember(key) {
        object : androidx.compose.runtime.MutableState<Boolean> {
            override var value: Boolean
                get() = state.value
                set(v) {
                    state.value = v
                    folds.set(key, v)
                }
            override fun component1() = value
            override fun component2(): (Boolean) -> Unit = { value = it }
        }
    }
}
