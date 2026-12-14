package io.github.fabiannxt.bandplan.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.FilledIconButton
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.fabiannxt.bandplan.BandPlanApp
import io.github.fabiannxt.bandplan.data.Band
import io.github.fabiannxt.bandplan.data.Busy
import io.github.fabiannxt.bandplan.data.FreeTime
import io.github.fabiannxt.bandplan.data.Occurrence
import io.github.fabiannxt.bandplan.data.Profile
import io.github.fabiannxt.bandplan.data.ProposalStatus
import io.github.fabiannxt.bandplan.data.ProposalView
import io.github.fabiannxt.bandplan.data.Proposals
import io.github.fabiannxt.bandplan.data.Segment
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.time.temporal.IsoFields
import java.util.Locale

/**
 * Zustand des gemeinsamen Kalenders, der das Verlassen der Seite überlebt
 * (Ansicht, angezeigtes Datum, Zoom, Scroll-Position). Lebt in [AppRoot].
 */
class CalendarUiState(initialView: String) {
    var view by mutableStateOf(initialView)
    var date by mutableStateOf(LocalDate.now())
    var zoom by mutableFloatStateOf(1f)
    /** Senkrechte Position aller Tages-/Wochenseiten in Pixeln, -1 = noch nicht gesetzt. */
    var scrollY by mutableIntStateOf(-1)
}

private enum class CalView(val label: String, val pages: Int) {
    DAY("Tag", 400), WEEK("Woche", 60), MONTH("Monat", 14),
}

private const val HOUR = 60 * 60 * 1000L
/** Platzhalter-Name für feste Proben in der Berechnung (wird nie angezeigt). */
private const val REHEARSAL = "\u0000Probe"
private val MONTH_TITLE = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.GERMAN)
private val WEEKDAY_SHORT = DateTimeFormatter.ofPattern("EE", Locale.GERMAN)
private val HOUR_LABEL_WIDTH = 44.dp

/** Daten für alle Ansichten; Termine und Abschnitte werden pro Tag berechnet. */
private class CalModel(
    val band: Band,
    val people: List<Pair<String, List<Busy>>>,
    val views: List<ProposalView>,
    val now: Long,
    /** Bis hierhin gibt es geteilte Kalenderdaten. */
    val lastDay: LocalDate,
) {
    fun eventsOn(day: LocalDate): List<Pair<ProposalView, Occurrence>> = views.flatMap { v ->
        Proposals.occurrences(v.proposal, day.startMs(), day.plusDays(1).startMs()).map { v to it }
    }

    fun segments(day: LocalDate): List<Segment> {
        val rehearsals = eventsOn(day).filter { it.first.status == ProposalStatus.ACCEPTED }
            .map { Busy(it.second.s, it.second.e) }
        return FreeTime.segments(
            day.hourMs(band.dayStart), day.hourMs(band.dayEnd),
            people + listOf(REHEARSAL to rehearsals),
        )
    }

    fun hasData(day: LocalDate) = !day.isAfter(lastDay)
}

private fun dateOf(view: CalView, page: Int, today: LocalDate): LocalDate = when (view) {
    CalView.DAY -> today.plusDays(page.toLong())
    CalView.WEEK -> today.with(DayOfWeek.MONDAY).plusWeeks(page.toLong())
    CalView.MONTH -> today.withDayOfMonth(1).plusMonths(page.toLong())
}

private fun pageOf(view: CalView, date: LocalDate, today: LocalDate): Int = when (view) {
    CalView.DAY -> ChronoUnit.DAYS.between(today, date)
    CalView.WEEK -> ChronoUnit.WEEKS.between(today.with(DayOfWeek.MONDAY), date.with(DayOfWeek.MONDAY))
    CalView.MONTH -> ChronoUnit.MONTHS.between(today.withDayOfMonth(1), date.withDayOfMonth(1))
}.toInt().coerceIn(0, view.pages - 1)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun SharedCalendarScreen(
    band: Band,
    me: Profile,
    state: CalendarUiState,
    onViewChange: (String) -> Unit,
    onBack: () -> Unit,
    onOpen: (ProposalView, Int) -> Unit,
    /** Probe per Gedrückthalten verschoben: um [shift] Millisekunden. */
    onMove: (ProposalView, Occurrence, shift: Long) -> Unit,
    onPropose: (start: Long, end: Long) -> Unit,
) {
    val view = runCatching { CalView.valueOf(state.view) }.getOrDefault(CalView.WEEK)
    var todayRequest by remember { mutableIntStateOf(0) }
    var onFirstPage by remember { mutableStateOf(true) }
    val today = LocalDate.now()
    if (state.date.isBefore(today)) state.date = today
    val date = state.date
    val now = System.currentTimeMillis()
    val scope = rememberCoroutineScope()

    fun switchTo(v: CalView, d: LocalDate = date) {
        state.date = d
        state.view = v.name
        onViewChange(v.name)
    }

    val model = CalModel(
        band = band,
        people = listOf(me.name to band.myBusy) + band.members.values.map { it.name to it.busy },
        views = Proposals.views(band, me).filter { it.status != ProposalStatus.DECLINED },
        now = now,
        lastDay = today.plusDays(BandPlanApp.SHARE_DAYS - 1L),
    )

    Page(
        title = "Gemeinsamer Kalender",
        onBack = onBack,
        scroll = false,
        actions = {
            TextButton(onClick = { todayRequest++ }, enabled = !onFirstPage) { Text("Heute") }
            if (band.roomUrl.isNotBlank()) {
                val uri = androidx.compose.ui.platform.LocalUriHandler.current
                IconButton(onClick = {
                    runCatching { uri.openUri(io.github.fabiannxt.bandplan.data.Room.link(band.roomUrl, date.startMs())) }
                }) { Icon(Instruments.Door, contentDescription = "Proberaum-Plan öffnen") }
            }
            IconButton(onClick = {
                // Vorschlag: angezeigter Tag (oder der nächste), 18–20 Uhr im Zeitfenster der Band
                var d = if (date.isBefore(today)) today else date
                if (d.hourMs(18) <= now) d = d.plusDays(1)
                val from = d.hourMs(band.dayStart)
                val to = d.hourMs(band.dayEnd)
                val s = maxOf(from, minOf(d.hourMs(18), to - 2 * HOUR))
                onPropose(s, minOf(s + 2 * HOUR, to))
            }) {
                Icon(Icons.Default.Add, contentDescription = "Probe vorschlagen")
            }
            InfoButton(
                "So liest du den Kalender",
                "Tag, Woche oder Monat oben umschalten, nach links/rechts wischen zum Blättern, " +
                    "mit zwei Fingern zoomen. Eigene Proben lange gedrückt halten und verschieben. Grün: alle haben Zeit. Rot: mindestens eine Person " +
                    "kann nicht. Akzentfarbe: feste Probe, umrandet: Vorschlag. Grau: vorbei oder " +
                    "(weiter als 8 Wochen voraus) noch keine Kalenderdaten. Freie Zeit antippen, " +
                    "um sie als Probe vorzuschlagen.",
            )
        },
    ) {
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            CalView.entries.forEachIndexed { i, v ->
                SegmentedButton(
                    selected = view == v,
                    onClick = { switchTo(v) },
                    shape = SegmentedButtonDefaults.itemShape(i, CalView.entries.size),
                ) { Text(v.label) }
            }
        }

        if (band.mySynced == 0L) {
            Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = MaterialTheme.shapes.medium) {
                Text(
                    "Deine eigenen Zeiten fehlen noch – teile deinen Kalender auf der Band-Seite.",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(12.dp),
                )
            }
        }

        key(view) {
            val pager = rememberPagerState(initialPage = pageOf(view, date, today)) { view.pages }
            LaunchedEffect(pager) {
                snapshotFlow { pager.currentPage }.collect { page ->
                    // In Woche/Monat den genauen Tag behalten, solange er auf der Seite liegt
                    val pageDate = dateOf(view, page, today)
                    if (pageOf(view, state.date, today) != page) state.date = pageDate
                    onFirstPage = page == 0
                }
            }
            LaunchedEffect(todayRequest) { if (todayRequest > 0) pager.animateScrollToPage(0) }

            Header(view, dateOf(view, pager.currentPage, today), today, pager) { target ->
                scope.launch { pager.animateScrollToPage(target) }
            }

            val currentZoom by rememberUpdatedState(state.zoom)
            HorizontalPager(
                state = pager,
                beyondViewportPageCount = 1,
                modifier = Modifier
                    .weight(1f)
                    .pointerInput(view) {
                        if (view == CalView.MONTH) return@pointerInput
                        // Zwei Finger: zoomen; ein Finger bleibt für Bildlauf und Wischen frei
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false)
                            do {
                                val event = awaitPointerEvent()
                                if (event.changes.count { it.pressed } >= 2) {
                                    val factor = event.calculateZoom()
                                    if (factor != 1f) {
                                        val newZoom = (currentZoom * factor).coerceIn(0.5f, 3f)
                                        // Ausschnitt mitskalieren, damit man an der gleichen Stelle bleibt
                                        if (state.scrollY > 0) state.scrollY = (state.scrollY * newZoom / currentZoom).toInt()
                                        state.zoom = newZoom
                                        event.changes.forEach { it.consume() }
                                    }
                                }
                            } while (event.changes.any { it.pressed })
                        }
                    },
            ) { page ->
                val pageDate = dateOf(view, page, today)
                when (view) {
                    CalView.DAY -> TimeGrid(
                        model, listOf(pageDate), state.zoom, state.scrollY, { state.scrollY = it }, onOpen, onMove, onPropose,
                    ) { }
                    CalView.WEEK -> TimeGrid(
                        model, (0..6).map { pageDate.plusDays(it.toLong()) }, state.zoom, state.scrollY,
                        { state.scrollY = it }, onOpen, onMove, onPropose,
                    ) { switchTo(CalView.DAY, it) }
                    CalView.MONTH -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                        MonthView(model, pageDate) { switchTo(CalView.DAY, it) }
                    }
                }
            }
        }
    }
}

/** Kopfzeile: Pfeile und Titel. Immer gleich hoch, egal welcher Tag. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Header(view: CalView, date: LocalDate, today: LocalDate, pager: PagerState, onGo: (Int) -> Unit) {
    val title = when (view) {
        CalView.DAY -> date.format(DAY_TITLE)
        CalView.WEEK -> "${date.format(SHORT_DATE)} – ${date.plusDays(6).format(SHORT_DATE)}"
        CalView.MONTH -> date.format(MONTH_TITLE)
    }
    val subtitle = when (view) {
        CalView.DAY -> when (val d = ChronoUnit.DAYS.between(today, date)) {
            0L -> "Heute"
            1L -> "Morgen"
            2L -> "Übermorgen"
            else -> "in $d Tagen"
        }
        CalView.WEEK -> if (date == today.with(DayOfWeek.MONDAY)) "Diese Woche"
        else "KW ${date.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR)}"
        CalView.MONTH -> if (date == today.withDayOfMonth(1)) "Dieser Monat" else date.year.toString()
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = { onGo(pager.currentPage - 1) }, enabled = pager.currentPage > 0) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Zurück")
        }
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        IconButton(onClick = { onGo(pager.currentPage + 1) }, enabled = pager.currentPage < view.pages - 1) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Weiter")
        }
    }
}

/** Farbe eines Abschnitts. */
@Composable
private fun segmentColor(seg: Segment, model: CalModel, day: LocalDate): Color = when {
    REHEARSAL in seg.blocked -> MaterialTheme.colorScheme.primary
    seg.end <= model.now || !model.hasData(day) -> MaterialTheme.colorScheme.surfaceContainerHigh
    seg.free -> FreeColor
    else -> BusyColor
}

// ───────────────────────── Tag und Woche: Stundenraster ─────────────────────────

/**
 * Stundenraster wie bei Google: alle 24 Stunden mit feinen Linien, eine Spalte pro Tag.
 * Alle Seiten teilen sich [sharedY], damit die Uhrzeit beim Wischen nicht springt.
 */
@Composable
private fun TimeGrid(
    model: CalModel,
    days: List<LocalDate>,
    zoom: Float,
    sharedY: Int,
    onScrolled: (Int) -> Unit,
    onOpen: (ProposalView, Int) -> Unit,
    onMove: (ProposalView, Occurrence, Long) -> Unit,
    onPropose: (Long, Long) -> Unit,
    onDay: (LocalDate) -> Unit,
) {
    val density = LocalDensity.current
    val hour = (52 * zoom).dp
    val scroll = rememberScrollState()
    val compact = days.size > 1
    val today = LocalDate.now()
    val latestShared by rememberUpdatedState(sharedY)

    // Beim ersten Mal: zur aktuellen Uhrzeit bzw. zum Beginn der Probenzeit
    LaunchedEffect(Unit) {
        val target = if (latestShared >= 0) {
            latestShared
        } else {
            val h = if (days.contains(today)) {
                maxOf(java.time.LocalTime.now().hour - 1, 0)
            } else {
                model.band.dayStart
            }
            with(density) { (hour * h).toPx() }.toInt().also(onScrolled)
        }
        scroll.scrollTo(target)
    }
    // Nachbarseiten folgen der gemeinsamen Position …
    LaunchedEffect(scroll) {
        snapshotFlow { latestShared }.collect { y ->
            if (y >= 0 && !scroll.isScrollInProgress && scroll.value != y) scroll.scrollTo(y)
        }
    }
    // … und eigener Bildlauf setzt sie
    LaunchedEffect(scroll) {
        snapshotFlow { scroll.value }.collect { y -> if (scroll.isScrollInProgress) onScrolled(y) }
    }

    val lineColor = MaterialTheme.colorScheme.outlineVariant
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant
    /** Angetippter Rahmen (Beginn, Ende), rastet auf 15 Minuten ein. */
    var selection by remember { mutableStateOf<Pair<Long, Long>?>(null) }

    Column(Modifier.fillMaxSize()) {
        if (compact) {
            // Wochentage oben, antippen öffnet den Tag
            Row(Modifier.fillMaxWidth().padding(bottom = 4.dp)) {
                Spacer(Modifier.width(HOUR_LABEL_WIDTH))
                days.forEach { d ->
                    val isToday = d == today
                    Column(
                        Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).clickable { onDay(d) }.padding(vertical = 2.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            d.format(WEEKDAY_SHORT),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isToday) MaterialTheme.colorScheme.primary else labelColor,
                        )
                        Box(
                            Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(if (isToday) MaterialTheme.colorScheme.primary else Color.Transparent),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                "${d.dayOfMonth}",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = if (isToday) MaterialTheme.colorScheme.onPrimary
                                else MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
            }
        }

        Box(Modifier.fillMaxSize().verticalScroll(scroll)) {
            Box(Modifier.fillMaxWidth().height(hour * 24)) {
                // Stundenlinien und Uhrzeiten
                for (h in 0..23) {
                    Row(Modifier.offset(y = hour * h).fillMaxWidth(), verticalAlignment = Alignment.Top) {
                        Text(
                            if (h == 0) "" else "%02d:00".format(h),
                            style = MaterialTheme.typography.labelSmall,
                            color = labelColor,
                            modifier = Modifier.width(HOUR_LABEL_WIDTH).offset(y = (-7).dp),
                        )
                        Box(Modifier.weight(1f).height(1.dp).background(lineColor))
                    }
                }
                Row(Modifier.padding(start = HOUR_LABEL_WIDTH).fillMaxSize()) {
                    days.forEachIndexed { i, d ->
                        if (compact && i > 0) Box(Modifier.width(1.dp).fillMaxHeight().background(lineColor))
                        val dayStartMs = d.startMs()
                        val dayEndMs = d.plusDays(1).startMs()
                        Box(
                            Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .pointerInput(d, hour) {
                                    detectTapGestures { offset ->
                                        val ms = dayStartMs + (offset.y / hour.toPx() * HOUR).toLong()
                                        val start = (ms - (ms - dayStartMs) % QUARTER).coerceAtMost(dayEndMs - QUARTER)
                                        val end = minOf(start + HOUR, dayEndMs)
                                        selection = if (end <= model.now) null else start to end
                                    }
                                },
                        ) {
                            DayColumn(model, d, hour, compact, onOpen, onMove)
                            selection?.takeIf { it.first >= dayStartMs && it.first < dayEndMs }?.let { (s, e) ->
                                SelectionBox(s, e, dayStartMs, dayEndMs, hour, compact, { ns, ne -> selection = ns to ne }) {
                                    selection = null
                                    onPropose(s, e)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Eine Tagesspalte: frei/belegt als Flächen, Proben/Vorschläge als Karten, Jetzt-Linie. */
@Composable
private fun DayColumn(
    model: CalModel,
    day: LocalDate,
    hour: Dp,
    compact: Boolean,
    onOpen: (ProposalView, Int) -> Unit,
    onMove: (ProposalView, Occurrence, Long) -> Unit,
) {
    val dayStartMs = day.startMs()
    val density = LocalDensity.current
    fun y(ms: Long) = hour * ((ms - dayStartMs) / HOUR.toFloat())
    val gap = if (compact) 1.dp else 3.dp

    model.segments(day).forEach { seg ->
        if (REHEARSAL in seg.blocked) return@forEach
        val past = seg.end <= model.now
        val top = y(seg.start)
        val height = y(seg.end) - top
        Box(
            Modifier
                .padding(horizontal = gap)
                .offset(y = top + 1.dp)
                .fillMaxWidth()
                .height(height - 2.dp)
                .clip(RoundedCornerShape(if (compact) 4.dp else 6.dp))
                .background(segmentColor(seg, model, day).copy(alpha = if (past) 0.5f else 0.75f))
                .padding(horizontal = if (compact) 2.dp else 8.dp, vertical = 2.dp),
        ) {
            if (!compact && height >= 22.dp && !past) {
                Text(
                    when {
                        !model.hasData(day) -> "noch keine Kalenderdaten"
                        seg.free -> "alle frei"
                        else -> seg.blocked.joinToString(", ") +
                            (if (seg.blocked.size == 1) " kann nicht" else " können nicht")
                    },
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = if (height >= 40.dp) 2 else 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }

    model.eventsOn(day).forEach { (v, occ) ->
        val accepted = v.status == ProposalStatus.ACCEPTED
        val top = y(maxOf(occ.s, dayStartMs))
        val height = (y(minOf(occ.e, day.plusDays(1).startMs())) - top).coerceAtLeast(20.dp)
        val shape = RoundedCornerShape(if (compact) 4.dp else 8.dp)
        // Verschieben: lange drücken, dann ziehen (hoch/runter = Uhrzeit, in der Woche seitlich = Tag)
        val movable = v.mine && occ.s > model.now
        var drag by remember(v.proposal.id, occ.index) { mutableStateOf<Offset?>(null) }
        var width by remember(v.proposal.id, occ.index) { mutableIntStateOf(1) }
        val hourPx = with(density) { hour.toPx() }
        fun shiftOf(o: Offset): Long {
            val minutes = (o.y / hourPx * 60).toLong()
            val q = Math.round(minutes / 15.0) * QUARTER
            val days = if (compact) Math.round(o.x / width.toDouble()) else 0L
            return q + days * 24 * HOUR
        }
        val shift = drag?.let(::shiftOf) ?: 0L
        Surface(
            color = if (accepted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
            contentColor = if (accepted) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary,
            shape = shape,
            modifier = Modifier
                .padding(start = if (accepted || compact) gap else 40.dp, end = gap)
                .offset(y = top + 1.dp)
                .then(
                    if (!movable) Modifier
                    else Modifier
                        .onSizeChanged { width = it.width + with(density) { (gap * 2).roundToPx() } }
                        .pointerInput(v.proposal.id, occ.index, hour) {
                            detectDragGesturesAfterLongPress(
                                onDragStart = { drag = Offset.Zero },
                                onDrag = { change, amount ->
                                    change.consume()
                                    drag = (drag ?: Offset.Zero) + amount
                                },
                                onDragEnd = {
                                    val s = drag?.let(::shiftOf) ?: 0L
                                    drag = null
                                    if (s != 0L) onMove(v, occ, s)
                                },
                                onDragCancel = { drag = null },
                            )
                        },
                )
                .graphicsLayer {
                    // Während des Ziehens dem Finger folgen (eingerastet auf 15 Minuten bzw. Tage)
                    drag?.let { o ->
                        val days = if (compact) Math.round(o.x / width.toDouble()) else 0L
                        val time = shiftOf(o) - days * 24 * HOUR
                        translationX = days * width.toFloat()
                        translationY = time / HOUR.toFloat() * hourPx
                        shadowElevation = 16f
                        alpha = 0.9f
                    }
                }
                .fillMaxWidth()
                .height(height - 2.dp)
                .clip(shape)
                .then(if (accepted) Modifier else Modifier.border(1.5.dp, MaterialTheme.colorScheme.primary, shape))
                .clickable { onOpen(v, occ.index) },
        ) {
            Column(Modifier.padding(horizontal = if (compact) 3.dp else 8.dp, vertical = 2.dp)) {
                if (drag != null) {
                    Text(
                        (if (compact) localDate(occ.s + shift).format(WEEKDAY_SHORT) + " " else "") +
                            timeText(occ.s + shift),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Text(
                    if (compact) occ.title else (if (accepted) "♪ " else "Vorschlag · ") + occ.title,
                    style = if (compact) MaterialTheme.typography.labelSmall else MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = if (compact) 3 else 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!compact && height >= 40.dp) {
                    Text(
                        "${timeText(occ.s)}–${timeText(occ.e, isEnd = true)}" +
                            if (occ.place.isNotBlank()) " · ${occ.place}" else "",
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }

    // Jetzt-Linie
    if (day == LocalDate.now()) {
        Row(Modifier.offset(y = y(model.now) - 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(MaterialTheme.colorScheme.error))
            Box(Modifier.fillMaxWidth().height(2.dp).background(MaterialTheme.colorScheme.error))
        }
    }
}

private const val QUARTER = 15 * 60 * 1000L

/**
 * Rahmen um die angetippte Zeit (wie bei Google): Griffe oben und unten verschieben
 * Beginn und Ende in 15-Minuten-Schritten, der Haken übernimmt die Zeit.
 */
@Composable
private fun SelectionBox(
    start: Long,
    end: Long,
    dayStartMs: Long,
    dayEndMs: Long,
    hour: Dp,
    compact: Boolean,
    onChange: (Long, Long) -> Unit,
    onConfirm: () -> Unit,
) {
    fun y(ms: Long) = hour * ((ms - dayStartMs) / HOUR.toFloat())
    val primary = MaterialTheme.colorScheme.primary
    val top = y(start)
    val height = y(end) - top
    Box(Modifier.fillMaxWidth().offset(y = top).height(height)) {
        Box(
            Modifier
                .fillMaxSize()
                .padding(horizontal = 1.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(primary.copy(alpha = 0.15f))
                .border(2.dp, primary, RoundedCornerShape(6.dp))
                .padding(horizontal = 6.dp, vertical = 4.dp),
        ) {
            if (!compact) {
                Text(
                    "${timeText(start)}–${timeText(end, isEnd = true)}",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = primary,
                )
            }
        }
        SelectionHandle(true, start, end, dayStartMs, dayEndMs, hour, onChange, Modifier.align(Alignment.TopCenter).offset(y = (-12).dp))
        SelectionHandle(false, start, end, dayStartMs, dayEndMs, hour, onChange, Modifier.align(Alignment.BottomCenter).offset(y = 12.dp))
        FilledIconButton(
            onClick = onConfirm,
            modifier = Modifier
                .align(if (compact) Alignment.Center else Alignment.TopEnd)
                .padding(if (compact) 0.dp else 4.dp)
                .size(if (compact) 28.dp else 36.dp),
        ) {
            Icon(Icons.Default.Check, contentDescription = "Diese Zeit vorschlagen")
        }
    }
}

/** Griff zum Ziehen; Pixel werden in Viertelstunden umgerechnet. */
@Composable
private fun SelectionHandle(
    isTop: Boolean,
    start: Long,
    end: Long,
    dayStartMs: Long,
    dayEndMs: Long,
    hour: Dp,
    onChange: (Long, Long) -> Unit,
    modifier: Modifier,
) {
    val primary = MaterialTheme.colorScheme.primary
    val latestStart by rememberUpdatedState(start)
    val latestEnd by rememberUpdatedState(end)
    val latestChange by rememberUpdatedState(onChange)
    Box(
        modifier
            .size(width = 40.dp, height = 24.dp)
            .pointerInput(isTop, hour) {
                var dragged = 0f
                var base = 0L
                detectVerticalDragGestures(
                    onDragStart = {
                        dragged = 0f
                        base = if (isTop) latestStart else latestEnd
                    },
                ) { change, dy ->
                    change.consume()
                    dragged += dy
                    val quarters = Math.round(dragged / (hour.toPx() / 4))
                    val t = base + quarters * QUARTER
                    if (isTop) {
                        val ns = t.coerceIn(dayStartMs, latestEnd - QUARTER)
                        if (ns != latestStart) latestChange(ns, latestEnd)
                    } else {
                        val ne = t.coerceIn(latestStart + QUARTER, dayEndMs)
                        if (ne != latestEnd) latestChange(latestStart, ne)
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(12.dp).clip(CircleShape).background(primary).border(2.dp, Color.White, CircleShape))
    }
}

// ───────────────────────── Monat ─────────────────────────

@Composable
private fun DayBar(model: CalModel, day: LocalDate, modifier: Modifier) {
    Row(modifier.clip(RoundedCornerShape(6.dp))) {
        model.segments(day).forEach { seg ->
            Box(
                Modifier
                    .weight((seg.end - seg.start).toFloat())
                    .fillMaxHeight()
                    .background(segmentColor(seg, model, day)),
            )
        }
    }
}

/** Ein Monat als Raster: Datum, Punkte für Proben, Mini-Balken für frei/belegt. */
@Composable
private fun MonthView(model: CalModel, first: LocalDate, onDay: (LocalDate) -> Unit) {
    val start = first.with(DayOfWeek.MONDAY)
    val today = LocalDate.now()
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row {
            listOf("Mo", "Di", "Mi", "Do", "Fr", "Sa", "So").forEach {
                Text(
                    it,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Center,
                )
            }
        }
        var weekStart = start
        while (weekStart.isBefore(first.plusMonths(1))) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                for (i in 0..6) {
                    val day = weekStart.plusDays(i.toLong())
                    val inMonth = day.month == first.month
                    val past = day.isBefore(today)
                    val events = if (inMonth) model.eventsOn(day) else emptyList()
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .aspectRatio(0.8f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(
                                if (day == today) MaterialTheme.colorScheme.primaryContainer
                                else MaterialTheme.colorScheme.surfaceContainerLow,
                            )
                            .clickable(enabled = inMonth && !past) { onDay(day) }
                            .padding(4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            "${day.dayOfMonth}",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = if (day == today) FontWeight.Bold else FontWeight.Normal,
                            color = MaterialTheme.colorScheme.onSurface.copy(
                                alpha = if (!inMonth || past) 0.35f else 1f,
                            ),
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                            events.take(3).forEach { (v, _) ->
                                val accepted = v.status == ProposalStatus.ACCEPTED
                                Box(
                                    Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .then(
                                            if (accepted) Modifier.background(MaterialTheme.colorScheme.primary)
                                            else Modifier.border(1.dp, MaterialTheme.colorScheme.primary, CircleShape),
                                        ),
                                )
                            }
                        }
                        if (inMonth && !past && model.hasData(day)) {
                            DayBar(model, day, Modifier.fillMaxWidth().height(6.dp))
                        } else {
                            Spacer(Modifier.height(6.dp))
                        }
                    }
                }
            }
            weekStart = weekStart.plusWeeks(1)
        }
    }
}
