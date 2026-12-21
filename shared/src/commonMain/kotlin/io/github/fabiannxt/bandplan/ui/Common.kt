package io.github.fabiannxt.bandplan.ui

import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.ui.input.pointer.pointerInput
import kotlinx.datetime.LocalDate
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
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
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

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
    design: String = "te",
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
    if (design == "classic") {
        // Klassisches Design (Material): runde Formen, normale Schrift, Signalfarbe als Akzent
        val sig = Signals.firstOrNull { it.id == signal } ?: Signals[1]
        // Eigene, weiche Material-Palette aus der Signalfarbe – sichtbar anders als TE
        val white = Color.White
        val black = Color.Black
        val classic = if (dark) {
            androidx.compose.material3.darkColorScheme(
                primary = sig.dark, onPrimary = sig.darkOn,
                primaryContainer = androidx.compose.ui.graphics.lerp(sig.dark, black, 0.55f), onPrimaryContainer = androidx.compose.ui.graphics.lerp(sig.dark, white, 0.75f),
                secondaryContainer = Color(0xFF2E3440), onSecondaryContainer = Color(0xFFDDE3EE),
                tertiary = Color(0xFF8FB8DE), onTertiary = Color(0xFF0F2A44),
            )
        } else {
            androidx.compose.material3.lightColorScheme(
                primary = sig.color, onPrimary = sig.on,
                primaryContainer = androidx.compose.ui.graphics.lerp(sig.color, white, 0.78f), onPrimaryContainer = androidx.compose.ui.graphics.lerp(sig.color, black, 0.55f),
                secondaryContainer = Color(0xFFE4E9F2), onSecondaryContainer = Color(0xFF1F2A3A),
                tertiary = Color(0xFF3A6EA5), onTertiary = Color.White,
                background = Color(0xFFF7F8FB), surface = Color(0xFFFFFFFF),
            )
        }
        CompositionLocalProvider(
            LocalSlotColors provides slots,
            LocalNewDesign provides false,
            LocalTeDesign provides false,
        ) {
            MaterialTheme(colorScheme = classic, content = content)
        }
        return
    }
    CompositionLocalProvider(LocalSlotColors provides slots) {
        MaterialTheme(colorScheme = colors, typography = teTypography(), shapes = TeShapes, content = content)
    }
}

// ───────────────────────── Bausteine ─────────────────────────

/** Grundgerüst jeder Unterseite: Titelleiste mit Zurück-Pfeil, scrollbarer Inhalt. */
@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun Page(
    title: String,
    onBack: (() -> Unit)?,
    actions: @Composable RowScope.() -> Unit = {},
    /** false: Inhalt scrollt nicht selbst (z. B. wenn ein Teil eigenen Bildlauf hat). */
    scroll: Boolean = true,
    modifier: Modifier = Modifier,
    /** Breiteste Inhaltsspalte; Kalender dürfen auf großen Bildschirmen breiter werden */
    maxWidth: androidx.compose.ui.unit.Dp = MAX_CONTENT_WIDTH,
    content: @Composable ColumnScope.() -> Unit,
) {
    Scaffold(
        modifier = modifier.background(MaterialTheme.colorScheme.background).dotGrid(),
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
                .consumeWindowInsets(padding)
                // Tastatur: Inhalt wird kürzer, das Feld mit dem Cursor rückt in den sichtbaren Bereich;
                // geht die Tastatur weg, sieht alles wieder aus wie vorher
                .imePadding()
                .fillMaxSize()
                .then(if (scroll) Modifier.verticalScroll(rememberScrollState()) else Modifier)
                .responsiveWidth(maxWidth)
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(if (scroll) 16.dp else 8.dp),
            content = content,
        )
    }
}

/** Breiteste Inhaltsspalte (Tablet, PC-Fenster): darüber bleibt der Inhalt mittig, gut lesbar. */
val MAX_CONTENT_WIDTH = 860.dp

/** Kalender-Ansichten (Woche/Monat) nutzen auf großen Bildschirmen mehr Breite */
val MAX_CALENDAR_WIDTH = 1400.dp

/**
 * Responsiv (gewünscht 21.12.2026): Auf schmalen Bildschirmen volle Breite, auf breiten
 * (PC, Tablet) eine mittige Spalte – Hintergrund und Bildlauf bleiben über die ganze Breite.
 */
fun Modifier.responsiveWidth(max: androidx.compose.ui.unit.Dp = MAX_CONTENT_WIDTH): Modifier =
    this.fillMaxWidth()
        .wrapContentWidth(Alignment.CenterHorizontally)
        .widthIn(max = max)

/** Rückfrage vor jedem Entfernen (Mülleimer oder ✕). */
class Confirm {
    var pending by mutableStateOf<Pair<String, () -> Unit>?>(null)
    /** Text des Bestätigen-Knopfs */
    var button by mutableStateOf("Entfernen")
    /** Erklärung unter der Frage (optional) */
    var detail by mutableStateOf<String?>(null)
    /** [what] z. B. „Verse 2 löschen?“ */
    fun ask(what: String, action: () -> Unit) {
        button = "Entfernen"
        detail = null
        pending = what to action
    }

    /**
     * Löschen mit Rückfrage UND danach „Rückgängig“: erst fragen, dann ausblenden und nach ein
     * paar Sekunden wirklich löschen ([Undo]).
     */
    fun delete(what: String, detail: String? = null, undoText: String, ids: Set<String>, action: () -> Unit) {
        button = "Löschen"
        this.detail = detail
        pending = what to { Undo.offer(undoText, ids, action) }
    }

    /** Wie [delete], aber mit eigenem Knopftext (z. B. „Zusammenlegen“); [then] läuft sofort nach dem Ja. */
    fun undoable(
        what: String, detail: String, button: String, undoText: String, ids: Set<String>,
        then: () -> Unit = {}, action: () -> Unit,
    ) {
        this.button = button
        this.detail = detail
        pending = what to {
            Undo.offer(undoText, ids, action)
            then()
        }
    }
}

@Composable
fun rememberConfirm(): Confirm {
    val c = remember { Confirm() }
    c.pending?.let { (what, action) ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { c.pending = null },
            title = { Text(what) },
            text = c.detail?.let { d -> { Text(d) } },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = { c.pending = null; action() }) {
                    Text(c.button, color = MaterialTheme.colorScheme.error)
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
                if (week == 0) "Diese Woche" else "KW ${monday.isoWeek()}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        IconButton(onClick = { onChange(week + 1) }, enabled = week < maxWeek) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Woche vor")
        }
    }
}

/** Kurze Meldung ganz unten („Song hinzugefügt“), verschwindet nach 2 Sekunden. */
class Toast {
    var text by mutableStateOf<String?>(null)
        private set
    private var count by mutableStateOf(0)
    val shown get() = count
    fun show(message: String) {
        text = message
        count++
    }
    fun hide() { text = null }
}

@Composable
fun ToastHost(toast: Toast, modifier: Modifier = Modifier) {
    val text = toast.text
    androidx.compose.runtime.LaunchedEffect(toast.shown) {
        if (text != null) {
            kotlinx.coroutines.delay(2_000)
            toast.hide()
        }
    }
    androidx.compose.animation.AnimatedVisibility(
        visible = text != null,
        modifier = modifier,
        enter = androidx.compose.animation.fadeIn() + androidx.compose.animation.slideInVertically { it },
        exit = androidx.compose.animation.fadeOut(),
    ) {
        androidx.compose.material3.Surface(
            color = MaterialTheme.colorScheme.inverseSurface,
            contentColor = MaterialTheme.colorScheme.inverseOnSurface,
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 24.dp),
        ) {
            Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                SignalDot()
                Text(text ?: "", style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}


/**
 * Bereiche, in denen Wischen etwas anderes bedeutet (z. B. Abspiel-Regler). Sie melden eine
 * Berührung hier, damit die Seiten-Wischgeste sie nicht als „nach links wischen“ deutet.
 */
object SwipeGuard {
    internal var blockedAt = -1L

    /** Für Regler und Ähnliches: Berührungen hier lösen keine Seiten-Wischgeste aus. */
    fun Modifier.blocksPageSwipe(): Modifier = pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = androidx.compose.ui.input.pointer.PointerEventPass.Initial)
            blockedAt = down.uptimeMillis
        }
    }
}

/**
 * Nach links wischen irgendwo auf der Seite löst [onSwipe] aus – egal ob der Finger auf einer
 * Karte, einem Text oder dem Hintergrund beginnt. Nur Bereiche mit [SwipeGuard] sind ausgenommen.
 */
fun Modifier.onSwipeLeft(onSwipe: () -> Unit): Modifier = pointerInput(onSwipe) {
    val far = 70.dp.toPx()
    awaitEachGesture {
        // Vor den Kindern mitlesen (Initial), ohne etwas zu verbrauchen
        val down = awaitFirstDown(requireUnconsumed = false, pass = androidx.compose.ui.input.pointer.PointerEventPass.Initial)
        var dx = 0f
        var dy = 0f
        while (true) {
            val change = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial).changes
                .firstOrNull { it.id == down.id } ?: break
            dx += change.position.x - change.previousPosition.x
            dy += change.position.y - change.previousPosition.y
            if (!change.pressed) break
        }
        val guarded = SwipeGuard.blockedAt == down.uptimeMillis
        if (!guarded && dx < -far && kotlin.math.abs(dx) > 1.5f * kotlin.math.abs(dy)) onSwipe()
    }
}

/**
 * Nach links oder rechts wischen irgendwo auf der Seite (z. B. Woche vor/zurück).
 * Senkrechtes Scrollen bleibt frei; Bereiche mit [SwipeGuard] sind ausgenommen.
 */
fun Modifier.onSwipeSides(onLeft: () -> Unit, onRight: () -> Unit): Modifier = pointerInput(onLeft, onRight) {
    val far = 70.dp.toPx()
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = androidx.compose.ui.input.pointer.PointerEventPass.Initial)
        var dx = 0f
        var dy = 0f
        while (true) {
            val change = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial).changes
                .firstOrNull { it.id == down.id } ?: break
            dx += change.position.x - change.previousPosition.x
            dy += change.position.y - change.previousPosition.y
            if (!change.pressed) break
            // Zwei Finger (Zoomen) sind kein Wischen
            if (currentEvent.changes.count { it.pressed } >= 2) { dx = 0f; dy = Float.MAX_VALUE / 4; break }
        }
        val guarded = SwipeGuard.blockedAt == down.uptimeMillis
        if (!guarded && kotlin.math.abs(dx) > far && kotlin.math.abs(dx) > 1.5f * kotlin.math.abs(dy)) {
            if (dx < 0) onLeft() else onRight()
        }
    }
}

/**
 * Enter auf einer Tastatur (PC, Tastatur am Handy) speichert wie der Speichern-Knopf.
 * Umschalt+Enter bleibt ein Zeilenumbruch (z. B. in Kommentaren).
 */
fun Modifier.submitOnEnter(enabled: Boolean = true, onSubmit: () -> Unit): Modifier =
    onPreviewKeyEvent { e ->
        val enter = e.key == androidx.compose.ui.input.key.Key.Enter ||
            e.key == androidx.compose.ui.input.key.Key.NumPadEnter
        if (enter && !e.isShiftPressed) {
            // Erst beim Loslassen auslösen, aber beide Ereignisse verbrauchen (kein Zeilenumbruch)
            if (e.type == androidx.compose.ui.input.key.KeyEventType.KeyUp && enabled) onSubmit()
            true
        } else {
            false
        }
    }

/** Handy-Tastatur: „Fertig“ speichert (für Dialoge mit einem einzigen Feld). */
fun doneKeyboard(capitalize: Boolean = false) = androidx.compose.foundation.text.KeyboardOptions(
    capitalization = if (capitalize) androidx.compose.ui.text.input.KeyboardCapitalization.Sentences
    else androidx.compose.ui.text.input.KeyboardCapitalization.None,
    imeAction = androidx.compose.ui.text.input.ImeAction.Done,
)

fun doneAction(enabled: Boolean = true, onSubmit: () -> Unit) =
    androidx.compose.foundation.text.KeyboardActions(onDone = { if (enabled) onSubmit() })

/**
 * Pfeiltasten ← → (am PC) wie Wischen: Die zuletzt angemeldete Seite bekommt sie.
 * Die Windows-App leitet Tasten hierher, die kein Eingabefeld verbraucht hat.
 */
object SideKeys {
    private class Entry(val left: () -> Unit, val right: () -> Unit)
    private val entries = androidx.compose.runtime.mutableStateListOf<Entry>()

    /** [right] = Taste →, sonst ←. true = jemand hat die Taste übernommen. */
    fun press(right: Boolean): Boolean {
        val e = entries.lastOrNull() ?: return false
        if (right) e.right() else e.left()
        return true
    }

    @Composable
    fun Register(onLeft: () -> Unit, onRight: () -> Unit) {
        val l by androidx.compose.runtime.rememberUpdatedState(onLeft)
        val r by androidx.compose.runtime.rememberUpdatedState(onRight)
        androidx.compose.runtime.DisposableEffect(Unit) {
            val e = Entry({ l() }, { r() })
            entries.add(e)
            onDispose { entries.remove(e) }
        }
    }
}

/**
 * Einklappbare Überschrift (z. B. in den Einstellungen): Antippen klappt auf/zu, der Zustand
 * wird auf dem Gerät gemerkt. Gibt zurück, ob der Abschnitt offen ist.
 */
@Composable
fun foldTitle(
    text: String,
    key: String,
    defaultOpen: Boolean = true,
    trailing: @Composable RowScope.() -> Unit = {},
): Boolean {
    var open by rememberFold("fold.$key", defaultOpen)
    Box(Modifier.fillMaxWidth().clickable { open = !open }) {
        SectionTitle(text) {
            trailing()
            Icon(
                if (open) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                contentDescription = if (open) "Zuklappen" else "Aufklappen",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    return open
}
