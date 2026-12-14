package io.github.fabiannxt.bandplan.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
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
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.IsoFields
import java.util.Locale

private enum class CalView(val label: String) { DAY("Tag"), WEEK("Woche"), MONTH("Monat") }

private const val HOUR = 60 * 60 * 1000L
/** Platzhalter-Name für feste Proben in der Berechnung (wird nie angezeigt). */
private const val REHEARSAL = "\u0000Probe"
private val MONTH_TITLE = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.GERMAN)
private val DAY_LABEL_WIDTH = 56.dp

/** Alles, was die Ansichten zum Zeichnen brauchen. */
private class CalModel(
    val band: Band,
    val people: List<Pair<String, List<Busy>>>,
    val events: List<Pair<ProposalView, Occurrence>>,
    val now: Long,
    /** Bis hierhin gibt es geteilte Kalenderdaten. */
    val lastDay: LocalDate,
) {
    fun segments(day: LocalDate): List<Segment> =
        FreeTime.segments(day.hourMs(band.dayStart), day.hourMs(band.dayEnd), people)

    fun eventsOn(day: LocalDate) = events.filter {
        it.second.s < day.plusDays(1).startMs() && it.second.e > day.startMs()
    }

    fun hasData(day: LocalDate) = !day.isAfter(lastDay)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SharedCalendarScreen(
    band: Band,
    me: Profile,
    onBack: () -> Unit,
    onOpen: (ProposalView, Int) -> Unit,
    onPropose: (start: Long, end: Long) -> Unit,
) {
    var view by rememberSaveable { mutableStateOf(CalView.WEEK) }
    var dateText by rememberSaveable { mutableStateOf(LocalDate.now().toString()) }
    val date = LocalDate.parse(dateText)
    fun show(d: LocalDate) {
        dateText = d.toString()
    }

    val today = LocalDate.now()
    val now = System.currentTimeMillis()
    val lastDay = today.plusDays(BandPlanApp.SHARE_DAYS - 1L)
    // Termine für einen großzügigen Bereich (Monatsansicht) auffächern
    val rangeFrom = minOf(date.withDayOfMonth(1), date.with(DayOfWeek.MONDAY)).minusDays(7)
    val rangeTo = date.withDayOfMonth(1).plusMonths(1).plusDays(14)
    val events = Proposals.views(band, me)
        .filter { it.status != ProposalStatus.DECLINED }
        .flatMap { v -> Proposals.occurrences(v.proposal, rangeFrom.startMs(), rangeTo.startMs()).map { v to it } }
    val rehearsals = events.filter { it.first.status == ProposalStatus.ACCEPTED }.map { Busy(it.second.s, it.second.e) }
    val people = listOf(me.name to band.myBusy) + band.members.values.map { it.name to it.busy } +
        listOf(REHEARSAL to rehearsals)
    val model = CalModel(band, people, events, now, lastDay)

    var zoom by rememberSaveable { mutableFloatStateOf(1f) }
    Page(
        title = "Gemeinsamer Kalender",
        onBack = onBack,
        scroll = view != CalView.DAY,
        actions = {
            IconButton(onClick = {
                // Vorschlag: gewählter Tag (oder der nächste), 18–20 Uhr im Zeitfenster der Band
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
                "Tag, Woche oder Monat oben umschalten, nach links/rechts wischen zum Blättern. " +
                    "In der Tagesansicht mit zwei Fingern zoomen. Grün: alle haben Zeit. Rot: mindestens " +
                    "eine Person kann nicht. Akzentfarbe: feste Probe. Grau: vorbei oder (weiter " +
                    "als 8 Wochen voraus) noch keine Kalenderdaten. In Woche und Monat führt ein " +
                    "Tipp auf einen Tag zur Tagesansicht; dort kannst du eine Zeit antippen, " +
                    "um sie als Probe vorzuschlagen.",
            )
        },
    ) {
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            CalView.entries.forEachIndexed { i, v ->
                SegmentedButton(
                    selected = view == v,
                    onClick = { view = v },
                    shape = SegmentedButtonDefaults.itemShape(i, CalView.entries.size),
                ) { Text(v.label) }
            }
        }

        // Kopfzeile mit Blättern
        val (title, subtitle) = when (view) {
            CalView.DAY -> date.format(DAY_TITLE) to (if (date == today) "Heute" else "")
            CalView.WEEK -> {
                val m = date.with(DayOfWeek.MONDAY)
                "${m.format(SHORT_DATE)} – ${m.plusDays(6).format(SHORT_DATE)}" to
                    "KW ${m.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR)}"
            }
            CalView.MONTH -> date.format(MONTH_TITLE) to ""
        }
        val step: (Int) -> LocalDate = { dir ->
            when (view) {
                CalView.DAY -> date.plusDays(dir.toLong())
                CalView.WEEK -> date.plusWeeks(dir.toLong())
                CalView.MONTH -> date.withDayOfMonth(1).plusMonths(dir.toLong())
            }
        }
        val canBack = when (view) {
            CalView.DAY -> date.isAfter(today)
            CalView.WEEK -> date.with(DayOfWeek.MONDAY).isAfter(today.with(DayOfWeek.MONDAY))
            CalView.MONTH -> date.withDayOfMonth(1).isAfter(today.withDayOfMonth(1))
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { show(step(-1).let { if (it.isBefore(today)) today else it }) }, enabled = canBack) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Zurück")
            }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                if (subtitle.isNotEmpty()) {
                    Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            IconButton(onClick = { show(step(1)) }) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Weiter")
            }
        }
        if (canBack) {
            TextButton(onClick = { show(today) }, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                Text("Heute")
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

        // Wischen: links = weiter, rechts = zurück
        val swipe = Modifier.pointerInput(view, dateText, canBack) {
            var total = 0f
            detectHorizontalDragGestures(
                onDragStart = { total = 0f },
                onDragEnd = {
                    if (total < -80.dp.toPx()) show(step(1))
                    if (total > 80.dp.toPx() && canBack) show(step(-1).let { if (it.isBefore(today)) today else it })
                },
            ) { change, dx ->
                total += dx
                change.consume()
            }
        }
        when (view) {
            CalView.DAY -> DayView(
                model, date, zoom, { zoom = it }, onOpen, onPropose,
                Modifier.weight(1f).then(swipe),
            )
            CalView.WEEK -> Box(swipe) {
                WeekView(model, date.with(DayOfWeek.MONDAY), onOpen) { show(it); view = CalView.DAY }
            }
            CalView.MONTH -> Box(swipe) {
                MonthView(model, date.withDayOfMonth(1)) { show(it); view = CalView.DAY }
            }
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

// ───────────────────────── Tag ─────────────────────────

private val HOUR_LABEL_WIDTH = 44.dp

/**
 * Tagesansicht wie bei Google: alle 24 Stunden mit feinen Stundenlinien, scrollbar.
 * Im Zeitfenster der Band farbige Flächen (frei/belegt), darüber Proben und Vorschläge.
 * Mit zwei Fingern zoomen ändert den Abstand zwischen den Stunden.
 */
@Composable
private fun DayView(
    model: CalModel,
    day: LocalDate,
    zoom: Float,
    onZoom: (Float) -> Unit,
    onOpen: (ProposalView, Int) -> Unit,
    onPropose: (Long, Long) -> Unit,
    modifier: Modifier,
) {
    val density = LocalDensity.current
    val hour = (52 * zoom).dp
    val scroll = rememberScrollState()
    val dayStartMs = day.startMs()
    fun y(ms: Long) = hour * ((ms - dayStartMs) / HOUR.toFloat())
    val currentZoom by rememberUpdatedState(zoom)

    // Beim Öffnen eines Tages: zur aktuellen Uhrzeit (heute) bzw. zum Beginn der Probenzeit scrollen
    LaunchedEffect(day) {
        val target = if (day == LocalDate.now()) maxOf(model.now - HOUR, day.hourMs(model.band.dayStart))
        else day.hourMs(model.band.dayStart)
        scroll.scrollTo(with(density) { y(target).toPx() }.toInt())
    }

    val segments = model.segments(day)
    val events = model.eventsOn(day)
    val lineColor = MaterialTheme.colorScheme.outlineVariant
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant

    Box(
        modifier
            .fillMaxWidth()
            .pointerInput(Unit) {
                // Zwei Finger: zoomen; ein Finger bleibt für Bildlauf und Wischen frei
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val event = awaitPointerEvent()
                        if (event.changes.count { it.pressed } >= 2) {
                            val factor = event.calculateZoom()
                            if (factor != 1f) {
                                onZoom((currentZoom * factor).coerceIn(0.5f, 3f))
                                event.changes.forEach { it.consume() }
                            }
                        }
                    } while (event.changes.any { it.pressed })
                }
            }
            .verticalScroll(scroll),
    ) {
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

            // Frei/belegt im Zeitfenster der Band
            segments.forEach { seg ->
                if (REHEARSAL in seg.blocked) return@forEach
                val past = seg.end <= model.now
                val top = y(seg.start)
                val height = y(seg.end) - top
                Box(
                    Modifier
                        .padding(start = HOUR_LABEL_WIDTH + 4.dp, end = 2.dp)
                        .offset(y = top + 1.dp)
                        .fillMaxWidth()
                        .height(height - 2.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(segmentColor(seg, model, day).copy(alpha = if (past) 0.5f else 0.7f))
                        .clickable(enabled = !past && model.hasData(day)) {
                            onPropose(maxOf(seg.start, model.now - model.now % (15 * 60_000)), seg.end)
                        }
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                ) {
                    if (height >= 22.dp && !past) {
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

            // Proben und Vorschläge als Karten darüber
            events.forEach { (v, occ) ->
                val accepted = v.status == ProposalStatus.ACCEPTED
                val top = y(maxOf(occ.s, dayStartMs))
                val height = (y(minOf(occ.e, day.plusDays(1).startMs())) - top).coerceAtLeast(24.dp)
                Surface(
                    color = if (accepted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                    contentColor = if (accepted) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .padding(start = HOUR_LABEL_WIDTH + if (accepted) 4.dp else 40.dp, end = 2.dp)
                        .offset(y = top + 1.dp)
                        .fillMaxWidth()
                        .height(height - 2.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .then(
                            if (accepted) Modifier
                            else Modifier.border(1.5.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(8.dp)),
                        )
                        .clickable { onOpen(v, occ.index) },
                ) {
                    Column(Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) {
                        Text(
                            (if (accepted) "♪ " else "Vorschlag · ") + occ.title,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (height >= 40.dp) {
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
                Row(
                    Modifier.padding(start = HOUR_LABEL_WIDTH - 4.dp).offset(y = y(model.now) - 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(8.dp).clip(CircleShape).background(MaterialTheme.colorScheme.error))
                    Box(Modifier.fillMaxWidth().height(2.dp).background(MaterialTheme.colorScheme.error))
                }
            }
        }
    }
}

// ───────────────────────── Woche ─────────────────────────

/** Eine Woche: pro Tag ein ruhiger Balken; Proben direkt im Balken. */
@Composable
private fun WeekView(
    model: CalModel,
    monday: LocalDate,
    onOpen: (ProposalView, Int) -> Unit,
    onDay: (LocalDate) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth()) {
            Spacer(Modifier.width(DAY_LABEL_WIDTH))
            val b = model.band
            Text("${b.dayStart}", style = MaterialTheme.typography.labelSmall)
            Spacer(Modifier.weight(1f))
            Text("${(b.dayStart + b.dayEnd) / 2}", style = MaterialTheme.typography.labelSmall)
            Spacer(Modifier.weight(1f))
            Text("${b.dayEnd}", style = MaterialTheme.typography.labelSmall)
        }
        for (i in 0..6) {
            val day = monday.plusDays(i.toLong())
            val isToday = day == LocalDate.now()
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable { onDay(day) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Row(Modifier.width(DAY_LABEL_WIDTH), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            day.format(DAY_SHORT),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal,
                            color = if (isToday) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    DayBar(model, day, Modifier.weight(1f).height(30.dp))
                }
                model.eventsOn(day).forEach { (v, occ) ->
                    EventChip(v, occ, Modifier.padding(start = DAY_LABEL_WIDTH, top = 4.dp)) { onOpen(v, occ.index) }
                }
            }
        }
    }
}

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

@Composable
private fun EventChip(v: ProposalView, p: Occurrence, modifier: Modifier, onClick: () -> Unit) {
    val accepted = v.status == ProposalStatus.ACCEPTED
    Surface(
        color = if (accepted) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
        contentColor = if (accepted) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
        shape = MaterialTheme.shapes.small,
        modifier = modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.small)
            .then(
                if (accepted) Modifier
                else Modifier.border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.small),
            )
            .clickable(onClick = onClick),
    ) {
        Text(
            (if (accepted) "♪ " else "Vorschlag · ") + p.title + " · " +
                "${timeText(p.s)}–${timeText(p.e, isEnd = true)}" +
                if (p.place.isNotBlank()) " · ${p.place}" else "",
            style = MaterialTheme.typography.labelMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
        )
    }
}

// ───────────────────────── Monat ─────────────────────────

/** Ein Monat als Raster: Datum, Mini-Balken und Punkt für Proben. */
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
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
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
                    val events = model.eventsOn(day)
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
