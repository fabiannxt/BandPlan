package io.github.fabiannxt.bandplan.ui

import kotlin.math.pow
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import kotlinx.coroutines.launch
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.BorderStroke
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.drawText
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.fabiannxt.bandplan.data.Band
import io.github.fabiannxt.bandplan.data.DemoView
import io.github.fabiannxt.bandplan.data.Demos
import io.github.fabiannxt.bandplan.data.SheetPart
import io.github.fabiannxt.bandplan.data.SheetSection

/** Die drei Notenblätter eines Demos. */
val Sheets = listOf(
    Triple("lyrics", "Songtext", Instruments.Lyrics),
    Triple("chords", "Akkorde", Instruments.Chords),
    Triple("tabs", "Tabs", Instruments.Tabs),
)

/** Knöpfe auf der Demo-Seite: Songtext, Akkorde, Tabs. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun SheetButtons(demo: DemoView, onOpen: (String) -> Unit) {
    if (isTeDesign) {
        // TE: drei Tasten wie auf der Startseite
        val keys = teKeyColors()
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Sheets.forEachIndexed { i, (id, name, icon) ->
                val (bg, fg) = keys[i % keys.size]
                KeyTile(pad2(i + 1), name, icon, "", "", bg, fg, Modifier.weight(1f)) { onOpen(id) }
            }
        }
        return
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Sheets.forEach { (id, name, icon) ->
            Card(
                onClick = { onOpen(id) },
                colors = CardDefaults.cardColors(MaterialTheme.colorScheme.surfaceContainerLow),
                modifier = Modifier.weight(1f),
            ) {
                Column(
                    Modifier.fillMaxWidth().padding(vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(icon, contentDescription = null, modifier = Modifier.size(26.dp))
                    Text(name, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 4.dp))
                }
            }
        }
    }
}

/**
 * Ein Notenblatt bearbeiten (Songtext, Akkorde oder Tabs): Abschnitte anlegen,
 * Art wählen (Verse, Chorus …), Inhalt eintragen, mit „Speichern“ für alle übernehmen.
 */
@Composable
fun SheetScreen(
    app: UiActions,
    band: Band,
    demo: DemoView,
    sheet: String,
    onBack: () -> Unit,
    /** Zu einem anderen Blatt wechseln (Wischen, am PC Pfeiltasten); null = nicht möglich */
    onSwitch: ((String) -> Unit)? = null,
) {
    val name = Sheets.first { it.first == sheet }.second
    // Aktueller Stand der Band (aktualisiert sich live, wenn jemand anderes speichert)
    val saved = demo.sheet(sheet)
    // Ansehen (zum Singen/Spielen) oder Bearbeiten; leeres Blatt startet im Bearbeiten
    var edit by remember(demo.id, sheet) { mutableStateOf(saved.isEmpty()) }
    // Stand beim Beginn des Bearbeitens und der Entwurf
    var base by remember(demo.id, sheet) { mutableStateOf(saved) }
    val draft = remember(demo.id, sheet) { mutableStateListOf<SheetSection>().apply { addAll(saved) } }
    val changed = edit && draft.toList() != base
    var confirmLeave by remember { mutableStateOf(false) }
    var scale by remember { androidx.compose.runtime.mutableFloatStateOf(1f) }
    // Tabs: gewähltes Instrument, gilt für Ansicht und Bearbeiten
    var instrument by remember { mutableStateOf(app.tabInstrument()) }
    fun selectInstrument(i: String) {
        instrument = i
        app.setTabInstrument(i)
    }
    fun startEdit() {
        base = saved
        draft.clear()
        draft.addAll(saved)
        edit = true
    }
    fun save() {
        app.saveSheet(band, demo.id, base, draft.toList())
        edit = false
    }

    if (!edit) {
        // Ansehen: Wischen wechselt zwischen Songtext, Akkorde und Tabs
        val i = Sheets.indexOfFirst { it.first == sheet }
        val next = { if (i < Sheets.lastIndex) onSwitch?.invoke(Sheets[i + 1].first) }
        val prev = { if (i > 0) onSwitch?.invoke(Sheets[i - 1].first) }
        if (onSwitch != null) SideKeys.Register(onLeft = prev, onRight = next)
        Box(if (onSwitch != null) Modifier.onSwipeSides(onLeft = next, onRight = prev) else Modifier) {
        SheetView(
            app, band, name, demo, sheet, saved, scale, onScale = { scale = it }, onEdit = ::startEdit, onBack = onBack,
            instrument = instrument, onInstrument = ::selectInstrument,
        )
        }
        return
    }
    var adding by remember { mutableStateOf(false) }
    /** Vorschläge: eigene Teil-Namen aus allen Songs der Band und aus diesem Entwurf */
    val customLabels = Demos.customLabels(band, draft.toList())
    /** Tab-Teil, für den gerade „Aus Akkorden erzeugen“ offen ist */
    var generateFor by remember { mutableStateOf<String?>(null) }
    val confirm = rememberConfirm()
    /** Aufgeklappte Teile (gefüllte Teile starten zugeklappt, leere offen) */
    val open = remember(demo.id, sheet) { androidx.compose.runtime.mutableStateMapOf<String, Boolean>() }
    val folds = LocalFolds.current
    fun isOpen(s: SheetSection) = open[s.id] ?: folds.get("section.${s.id}")
        ?: (sheet == "lyrics" || (s.allParts.isEmpty() && s.text.isBlank()))
    fun setOpen(id: String, v: Boolean) {
        open[id] = v
        folds.set("section.$id", v)
    }
    /** „Übernehmen aus …“: mögliche Quellen und was beim Wählen passiert */
    var copying by remember { mutableStateOf<Pair<List<SheetSection>, (SheetSection) -> Unit>?>(null) }
    /** Takt in Bearbeitung: Abschnitt, Progression, Takt-Nummer */
    var editingBar by remember { mutableStateOf<Triple<String, String, Int>?>(null) }

    fun leave() {
        when {
            changed -> confirmLeave = true
            saved.isNotEmpty() -> edit = false // zurück zur Ansicht
            else -> onBack()
        }
    }
    BackHandler { leave() }
    fun update(id: String, change: (SheetSection) -> SheetSection) {
        val i = draft.indexOfFirst { it.id == id }
        if (i >= 0) draft[i] = change(draft[i])
    }
    /** Progressionen bzw. Tab-Spuren setzen (ältere Felder dabei leeren). */
    fun setParts(id: String, parts: List<SheetPart>) =
        update(id) { it.copy(parts = parts, bars = emptyList(), text = if (sheet == "tabs") "" else it.text, repeat = 1) }
    fun add(kind: String, label: String = "") {
        draft += SheetSection(
            id = newId(), sheet = sheet, kind = kind,
            label = if (kind == "custom") label.ifBlank { Demos.CUSTOM_DEFAULT } else "", order = draft.size.toDouble(),
            // Akkorde: gleich eine leere Progression; Tabs: Instrument wählt man selbst
            parts = if (sheet == "chords") listOf(SheetPart(newId())) else emptyList(),
        )
    }

    Page(
        title = "$name · ${demo.title}",
        onBack = ::leave,
        actions = {
            InfoButton(
                name,
                when (sheet) {
                    "lyrics" -> "Lege Teile an (Verse, Chorus …) und trage den Text ein. Gleiche Teile werden " +
                        "automatisch nummeriert. „Speichern“ übernimmt alles für die ganze Band und " +
                        "zeigt die Ansicht zum Singen."
                    "chords" -> "Jeder Teil kann mehrere Progressionen haben, jede mit eigener Wiederholung " +
                        "(− / +). Tippe auf einen Takt, um Akkorde zu wählen; lange drücken entfernt ihn."
                    else -> "Oben Rhythmus, Lead oder Bass wählen – dann schreibst du nur die Tabs für dieses " +
                        "Instrument. Mit „Griffbrett“ tippst du Saite und Bund an; „Tabs aus Akkorden erzeugen“ " +
                        "macht einen Entwurf für Rhythmus und Bass."
                },
            )
        },
    ) {
        if (sheet == "tabs") InstrumentSwitch(instrument, ::selectInstrument)
        if (sheet == "chords") SongKeyRow(app, band, demo, steps = 0)

        val chordSections = demo.sheet("chords").filter { c -> c.allParts.any { it.bars.isNotEmpty() } }

        // Leeres Blatt: Aufbau (Verse, Chorus …) aus einem anderen Blatt übernehmen
        if (draft.isEmpty()) {
            Sheets.filter { it.first != sheet }.forEach { (other, otherName) ->
                val src = demo.sheet(other)
                if (src.isEmpty()) return@forEach
                OutlinedButton(onClick = {
                    src.forEach { l ->
                        draft += l.copy(
                            id = newId(), sheet = sheet, text = "",
                            bars = emptyList(), repeat = 1, at = 0, deleted = false,
                            parts = if (sheet == "chords") listOf(SheetPart(newId())) else emptyList(),
                        )
                    }
                }, modifier = Modifier.fillMaxWidth()) { Text("Aufbau von „$otherName“ übernehmen") }
            }
        }
        if (draft.isEmpty()) {
            Text(
                "Noch leer. Tippe unten auf „+ Teil“.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        if (sheet != "lyrics" && draft.size > 1) {
            val allOpen = draft.all { isOpen(it) }
            TextButton(onClick = { draft.forEach { setOpen(it.id, !allOpen) } }) {
                Icon(
                    if (allOpen) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Text(if (allOpen) " Alle zuklappen" else " Alle aufklappen")
            }
        }

        draft.forEachIndexed { index, s ->
            // Weitere Aktionen dieses Teils (im ⋮-Menü)
            val more = buildList<Pair<String, () -> Unit>> {
                when (sheet) {
                    "tabs" -> {
                        val src = draft.filter { d -> d.id != s.id && d.allParts.any { it.instrument == instrument } }
                        if (src.isNotEmpty()) add("Übernehmen aus …" to {
                            copying = src to { from: SheetSection ->
                                setParts(
                                    s.id,
                                    s.allParts.filter { it.instrument != instrument } +
                                        from.allParts.filter { it.instrument == instrument }
                                            .map { it.copy(id = newId()) },
                                )
                            }
                        })
                        if (chordSections.isNotEmpty()) add("Aus Akkorden erzeugen …" to { generateFor = s.id })
                    }
                    "chords" -> {
                        val src = draft.filter { it.id != s.id && it.allParts.isNotEmpty() }
                        if (src.isNotEmpty()) add("Übernehmen aus …" to {
                            copying = src to { from: SheetSection ->
                                setParts(s.id, from.allParts.map { it.copy(id = newId()) })
                            }
                        })
                    }
                }
            }
            SectionCard(
                title = Demos.title(draft, s),
                section = s,
                open = isOpen(s),
                summary = sectionSummary(sheet, s, instrument),
                onToggle = { setOpen(s.id, !isOpen(s)) },
                more = more,
                canUp = index > 0,
                canDown = index < draft.lastIndex,
                onUp = { draft.add(index - 1, draft.removeAt(index)) },
                onDown = { draft.add(index + 1, draft.removeAt(index)) },
                onDelete = { confirm.ask("„${Demos.title(draft, s)}“ löschen?") { draft.remove(s) } },
                customLabels = customLabels,
                onKind = { kind, label ->
                    update(s.id) {
                        it.copy(
                            kind = kind,
                            label = if (kind == "custom") label.ifBlank { it.label.ifBlank { Demos.CUSTOM_DEFAULT } } else "",
                        )
                    }
                },
                onLabel = { label -> update(s.id) { it.copy(label = label.take(40)) } },
            ) {
                when (sheet) {
                    "lyrics" -> OutlinedTextField(
                        value = s.text,
                        onValueChange = { t -> update(s.id) { it.copy(text = t) } },
                        placeholder = { Text("Text …") },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    "tabs" -> {
                        // Anschlagmuster des gleichnamigen Akkord-Teils (zum Übernehmen)
                        val chordSec = chordSections.firstOrNull { Demos.title(demo.sheet("chords"), it) == Demos.title(draft, s) }
                        val chordStrum = chordSec?.allParts?.firstOrNull { it.strum.isNotEmpty() }?.strum
                        TabParts(s.allParts, instrument, confirm, chordStrum, chordSec?.allParts) { parts -> setParts(s.id, parts) }
                    }
                    else -> {
                        Progressions(
                            parts = s.allParts,
                            confirm = confirm,
                            onParts = { parts -> setParts(s.id, parts) },
                            onEditBar = { partId, i -> editingBar = Triple(s.id, partId, i) },
                        )
                    }
                }
            }
        }

        Box {
            OutlinedButton(onClick = { adding = true }, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.Add, contentDescription = null)
                Text("  Teil")
            }
            DropdownMenu(expanded = adding, onDismissRequest = { adding = false }) {
                Demos.KINDS.filter { it.first != "custom" }.forEach { (kind, label) ->
                    DropdownMenuItem(text = { Text(label) }, onClick = { adding = false; add(kind) })
                }
                // Eigene Namen, die es in der Band schon gibt
                customLabels.forEach { label ->
                    DropdownMenuItem(text = { Text(label) }, onClick = { adding = false; add("custom", label) })
                }
                DropdownMenuItem(text = { Text("Eigener Name …") }, onClick = { adding = false; add("custom") })
            }
        }
        Button(
            onClick = ::save,
            enabled = changed,
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Speichern") }
    }

    copying?.let { (sources, apply) ->
        AlertDialog(
            onDismissRequest = { copying = null },
            title = { Text("Übernehmen aus …") },
            text = {
                Column {
                    sources.forEach { src ->
                        TextButton(onClick = { copying = null; apply(src) }, modifier = Modifier.fillMaxWidth()) {
                            Text(Demos.title(draft, src), modifier = Modifier.fillMaxWidth())
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { copying = null }) { Text("Abbrechen") } },
        )
    }

    generateFor?.let { id ->
        val target = draft.firstOrNull { it.id == id }
        if (target == null) {
            generateFor = null
        } else {
            val chords = demo.sheet("chords")
            val sources = chords.filter { c -> c.allParts.any { it.bars.isNotEmpty() } }
            val same = sources.firstOrNull { Demos.title(chords, it) == Demos.title(draft, target) }
            GenerateDialog(
                current = instrument,
                sources = sources.map { it.id to Demos.title(chords, it) },
                initial = (same ?: sources.first()).id,
                existing = target.allParts.filter { it.text.any(Char::isDigit) }.map { it.instrument }.toSet(),
            ) { choice ->
                generateFor = null
                val (sourceId, picks) = choice ?: return@GenerateDialog
                val source = sources.first { it.id == sourceId }
                var parts = target.allParts
                picks.forEach { (inst, style) ->
                    val part = SheetPart(
                        newId(), instrument = inst,
                        text = io.github.fabiannxt.bandplan.data.TabTools.fromChords(source.allParts, inst, style),
                        strum = if (inst == "rhythm") source.allParts.firstOrNull { it.strum.isNotEmpty() }?.strum.orEmpty() else "",
                    )
                    parts = parts.filter { it.instrument != inst } + part
                }
                setParts(id, parts)
            }
        }
    }
    editingBar?.let { (id, partId, i) ->
        val s = draft.firstOrNull { it.id == id }
        val part = s?.allParts?.firstOrNull { it.id == partId }
        if (s == null || part == null || i !in part.bars.indices) {
            editingBar = null
        } else {
            ChordPicker(
                initial = part.bars[i],
                onDone = { chords ->
                    editingBar = null
                    if (chords != null) {
                        setParts(id, s.allParts.map { p ->
                            if (p.id == partId) p.copy(bars = p.bars.mapIndexed { j, b -> if (j == i) chords else b }) else p
                        })
                    }
                },
            )
        }
    }
    if (confirmLeave) {
        AlertDialog(
            onDismissRequest = { confirmLeave = false },
            title = { Text("Änderungen verwerfen?") },
            text = { Text("Du hast noch nicht gespeichert.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmLeave = false
                    if (saved.isNotEmpty()) edit = false else onBack()
                }) {
                    Text("Verwerfen", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    confirmLeave = false
                    save()
                }) { Text("Speichern") }
            },
        )
    }
}

/**
 * Ansicht zum Singen und Spielen: alles als durchgehender Text, Überschriften klein,
 * wenig Abstand, Bildschirm bleibt an, Schrift größer/kleiner.
 */
@Composable
private fun SheetView(
    app: UiActions,
    band: Band,
    name: String,
    demo: DemoView,
    sheet: String,
    sections: List<SheetSection>,
    scale: Float,
    onScale: (Float) -> Unit,
    onEdit: () -> Unit,
    onBack: () -> Unit,
    instrument: String = "rhythm",
    onInstrument: (String) -> Unit = {},
) {
    KeepScreenOn()
    val body = (if (sheet == "lyrics") 18f else 16f) * scale
    // Transponieren (Akkorde und Tabs): nur Anzeige, das Original bleibt gespeichert
    var steps by remember(demo.id) { mutableStateOf(app.transpose(demo.id)) }
    fun setSteps(n: Int) {
        steps = n
        app.setTranspose(demo.id, n)
    }
    var settingsOpen by rememberFold("sheet.settings", false)
    var expandRepeats by remember { mutableStateOf(app.expandRepeats()) }
    /** Akkorde: Griffbilder oben einblenden (gemerkt) */
    var showDiagrams by rememberFold("sheet.diagrams", false)
    // Tabs: nur eine Spur anzeigen (z. B. nur Bass); null = alle

    // Automatisch scrollen (nur wenn der Inhalt länger als der Bildschirm ist)
    val scrollState = rememberScrollState()
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var playing by remember { mutableStateOf(false) }
    /** Geschwindigkeit in dp pro Sekunde */
    var speed by remember { androidx.compose.runtime.mutableFloatStateOf(25f) }
    val density = androidx.compose.ui.platform.LocalDensity.current
    androidx.compose.runtime.LaunchedEffect(playing) {
        var last = 0L
        while (playing) {
            androidx.compose.runtime.withFrameNanos { now ->
                if (last != 0L) {
                    val px = with(density) { speed.dp.toPx() } * (now - last) / 1_000_000_000f
                    scrollState.dispatchRawDelta(px)
                }
                last = now
            }
            if (scrollState.value >= scrollState.maxValue) playing = false
        }
    }
    Page(
        title = "$name · ${demo.title}",
        onBack = onBack,
        scroll = false,
        actions = {
            TextButton(onClick = { onScale((scale - 0.15f).coerceAtLeast(0.7f)) }) { Text("A−") }
            TextButton(onClick = { onScale((scale + 0.15f).coerceAtMost(2.2f)) }) { Text("A+") }
            IconButton(onClick = onEdit) { Icon(Icons.Default.Edit, contentDescription = "Bearbeiten") }
        },
    ) {
      if (sheet != "lyrics") SongKeyRow(app, band, demo, steps = steps)
      // Einklappbare Einstellungszeile oben (Transponieren, Wiederholungen, Spur)
      if (sheet != "lyrics") {
        val summary = listOfNotNull(
            io.github.fabiannxt.bandplan.data.Transpose.label(steps).takeIf { steps != 0 }?.let { "Transponiert $it" },
            if (expandRepeats) "Wiederholungen ausgeschrieben" else null,
            if (sheet == "chords" && showDiagrams) "Griffbilder" else null,
        ).joinToString(" · ")
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.fillMaxWidth(),
        ) {
          Column(Modifier.padding(horizontal = 8.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().clickable { settingsOpen = !settingsOpen }.padding(vertical = 6.dp),
            ) {
                Text(
                    "Einstellungen" + if (summary.isNotEmpty() && !settingsOpen) " · $summary" else "",
                    style = MaterialTheme.typography.labelLarge,
                    color = if (summary.isNotEmpty()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    modifier = Modifier.weight(1f).padding(start = 8.dp),
                )
                Icon(
                    if (settingsOpen) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                    contentDescription = if (settingsOpen) "Einklappen" else "Ausklappen",
                )
            }
            androidx.compose.animation.AnimatedVisibility(settingsOpen) {
              Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Transponieren", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f).padding(start = 8.dp))
                    IconButton(onClick = { setSteps((steps - 1).coerceAtLeast(-11)) }) { Text("−", style = MaterialTheme.typography.titleLarge) }
                    TextButton(onClick = { setSteps(0) }, enabled = steps != 0) {
                        Text(
                            io.github.fabiannxt.bandplan.data.Transpose.label(steps),
                            fontWeight = FontWeight.Bold,
                            color = if (steps == 0) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.primary,
                        )
                    }
                    IconButton(onClick = { setSteps((steps + 1).coerceAtMost(11)) }) { Text("+", style = MaterialTheme.typography.titleLarge) }
                }
                if (sheet == "chords") {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "Griffbilder (Gitarre)",
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f).padding(start = 8.dp),
                        )
                        androidx.compose.material3.Switch(checked = showDiagrams, onCheckedChange = { showDiagrams = it })
                    }
                }
                // Akkorde und Tabs: „×n“ einmal zeigen oder n-mal ausschreiben
                run {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "Wiederholungen ausschreiben",
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f).padding(start = 8.dp),
                        )
                        androidx.compose.material3.Switch(checked = expandRepeats, onCheckedChange = {
                            expandRepeats = it
                            app.setExpandRepeats(it)
                        })
                    }
                }
              }
            }
          }
        }
      }
      if (sheet == "tabs") InstrumentSwitch(instrument, onInstrument)
      if (sheet == "chords" && showDiagrams) {
          // Griffbilder aller Akkorde (transponiert), Antippen wechselt die Variante
          ChordDiagramStrip(
              distinctChords(sections.flatMap { s -> s.allParts.flatMap { it.bars } })
                  .map { io.github.fabiannxt.bandplan.data.Transpose.chord(it, steps) }.distinct(),
              app,
          )
      }
      Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(scrollState), verticalArrangement = Arrangement.spacedBy(12.dp)) {
      androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) {
        // Wie viele Festbreiten-Zeichen passen in eine Zeile? (für Akkorde und Tabs)
        val measurer = androidx.compose.ui.text.rememberTextMeasurer()
        val chordStyle = androidx.compose.ui.text.TextStyle(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.SemiBold, fontSize = body.sp)
        val tabStyle = androidx.compose.ui.text.TextStyle(fontFamily = FontFamily.Monospace, fontSize = (body * 0.9f).sp)
        val widthPx = constraints.maxWidth
        val chordChars = (widthPx / (measurer.measure("0000000000", chordStyle).size.width / 10f)).toInt().coerceAtLeast(10)
        val tabChars = (widthPx / (measurer.measure("0000000000", tabStyle).size.width / 10f)).toInt().coerceAtLeast(10)
        Column {
        // Tabs: nur Teile mit Tabs für das gewählte Instrument
        val shown = if (sheet == "tabs") sections.filter { s -> s.allParts.any { it.instrument == instrument } } else sections
        if (sheet == "tabs" && shown.isEmpty()) {
            Text(
                "Noch keine Tabs für ${Demos.TAB_PARTS.firstOrNull { it.first == instrument }?.second}. " +
                    "Tippe oben auf den Stift, um welche zu schreiben.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Column(Modifier.fillMaxWidth()) {
            shown.forEachIndexed { i, s ->
                Text(
                    Demos.title(sections, s),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    fontSize = (13f * scale).sp,
                    modifier = Modifier.padding(top = if (i == 0) 0.dp else (14f * scale).dp, bottom = 2.dp),
                )
                when (sheet) {
                    "lyrics" -> Text(
                        s.text.ifBlank { "…" },
                        fontSize = body.sp,
                        lineHeight = (body * 1.35f).sp,
                    )
                    "chords" -> {
                        val parts = s.allParts.filter { it.bars.isNotEmpty() }
                        if (parts.isEmpty()) Text("…", fontSize = body.sp)
                        parts.forEach { p ->
                            val bars = p.bars.map { b ->
                                b.joinToString("  ") { io.github.fabiannxt.bandplan.data.Transpose.chord(it, steps) }.ifEmpty { "–" }
                            }
                            // Nie über den Rand: Takte auf Zeilen verteilen
                            val tools = io.github.fabiannxt.bandplan.data.TabTools
                            // Ausgeschrieben: jede Wiederholung beginnt eine neue Zeile; sonst einmal mit „×n“
                            val lines = if (expandRepeats) List(p.repeat) { tools.wrapBars(bars, "", chordChars) }.flatten()
                            else tools.wrapBars(bars, if (p.repeat > 1) "   ×${p.repeat}" else "", chordChars)
                            lines.forEach { l ->
                                Text(
                                    l,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = body.sp,
                                    lineHeight = (body * 1.6f).sp,
                                )
                            }
                            if (p.strum.isNotEmpty()) {
                                Text(
                                    "Anschlag  " + io.github.fabiannxt.bandplan.data.TabTools.strumText(p.strum),
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = (body * 0.85f).sp,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                    }
                    else -> {
                        s.allParts.filter { it.instrument == instrument }.forEach { p ->
                            if (p.strum.isNotEmpty() && "↓" !in p.text && "↑" !in p.text) {
                                Text(
                                    "Anschlag  " + io.github.fabiannxt.bandplan.data.TabTools.strumText(p.strum),
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = (body * 0.85f).sp,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                            // Nie über den Rand: an Taktstrichen bzw. Lücken umbrechen
                            val tabText = if (expandRepeats) io.github.fabiannxt.bandplan.data.TabTools.expandRepeats(p.text) else p.text
                            Text(
                                io.github.fabiannxt.bandplan.data.TabTools.wrapTab(
                                    io.github.fabiannxt.bandplan.data.Transpose.tab(
                                        // Ausgeschrieben: der ganze Tab so oft, wie er gespielt wird
                                        if (expandRepeats && p.repeat > 1) List(p.repeat) { tabText.trimEnd() }.joinToString("\n\n")
                                        else tabText,
                                        steps,
                                    ),
                                    tabChars,
                                ),
                                fontFamily = FontFamily.Monospace,
                                fontSize = (body * 0.9f).sp,
                                lineHeight = (body * 1.15f).sp,
                                softWrap = false,
                            )
                            if (!expandRepeats && p.repeat > 1) {
                                Text(
                                    "×${p.repeat}",
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = body.sp,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                    }
                }
            }
        }
        }
      }
      }
        // Vor dem ersten Messen ist maxValue „unendlich“ – dann noch nichts zeigen
        if (scrollState.maxValue in 1 until Int.MAX_VALUE) {
            // Leiste unten: automatisch scrollen mit einstellbarer Geschwindigkeit
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                shape = MaterialTheme.shapes.large,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(Modifier.padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = {
                        if (!playing && scrollState.value >= scrollState.maxValue) {
                            // Am Ende: von vorne beginnen
                            scope.launch { scrollState.scrollTo(0) }
                        }
                        playing = !playing
                    }) {
                        Icon(
                            if (playing) Instruments.Pause else Icons.Default.PlayArrow,
                            contentDescription = if (playing) "Scrollen anhalten" else "Automatisch scrollen",
                        )
                    }
                    Text("Tempo", style = MaterialTheme.typography.labelMedium)
                    androidx.compose.material3.Slider(
                        value = speed,
                        onValueChange = { speed = it },
                        valueRange = 5f..120f,
                        modifier = with(SwipeGuard) { Modifier.weight(1f).padding(horizontal = 8.dp).blocksPageSwipe() },
                    )
                }
            }
        }
    }
}

/** Rahmen eines Abschnitts: Überschrift mit Art-Auswahl, Verschieben, Löschen. */
/** Kurzfassung eines zugeklappten Teils, z. B. „C G Am F ×2“ oder „Rhythmus, Bass“. */
private fun sectionSummary(sheet: String, s: SheetSection, instrument: String): String = when (sheet) {
    "lyrics" -> s.text.lineSequence().firstOrNull { it.isNotBlank() }?.trim() ?: "leer"
    "chords" -> s.allParts.filter { it.bars.isNotEmpty() }.joinToString("  |  ") { p ->
        p.bars.joinToString(" ") { b -> if (b.isEmpty()) "–" else b.joinToString("/") } +
            if (p.repeat > 1) " ×${p.repeat}" else ""
    }.ifBlank { "leer" }
    else -> {
        val names = s.allParts.filter { it.text.any(Char::isDigit) }
            .mapNotNull { p ->
                Demos.TAB_PARTS.firstOrNull { it.first == p.instrument }?.second
                    ?.let { n -> if (p.repeat > 1) "$n ×${p.repeat}" else n }
            }.distinct()
        if (names.isEmpty()) "leer" else names.joinToString(", ")
    }
}

/**
 * Ein Teil im Bearbeiten: Kopf mit Auf-/Zuklappen und ⋮-Menü (Art, verschieben,
 * übernehmen, erzeugen, löschen), darunter der Inhalt – zugeklappt nur eine Zeile.
 */
@Composable
private fun SectionCard(
    title: String,
    section: SheetSection,
    open: Boolean,
    summary: String,
    onToggle: () -> Unit,
    more: List<Pair<String, () -> Unit>>,
    canUp: Boolean,
    canDown: Boolean,
    onUp: () -> Unit,
    onDown: () -> Unit,
    onDelete: () -> Unit,
    /** Eigene Namen, die es schon gibt (Vorschläge) */
    customLabels: List<String>,
    onKind: (kind: String, label: String) -> Unit,
    onLabel: (String) -> Unit,
    content: @Composable () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    var kinds by remember { mutableStateOf(false) }
    Card(colors = CardDefaults.cardColors(MaterialTheme.colorScheme.surfaceContainerLow)) {
        Column(Modifier.padding(start = 4.dp, end = 4.dp, top = 4.dp, bottom = if (open) 12.dp else 4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Row(
                    Modifier
                        .weight(1f)
                        .clip(MaterialTheme.shapes.small)
                        .clickable(onClick = onToggle)
                        .padding(horizontal = 8.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        if (open) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                        contentDescription = if (open) "Zuklappen" else "Aufklappen",
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Column(Modifier.padding(start = 8.dp)) {
                        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        if (!open) {
                            Text(
                                summary,
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
                Box {
                    IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, contentDescription = "Mehr") }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(text = { Text("Art ändern …") }, onClick = { menu = false; kinds = true })
                        more.forEach { (label, action) ->
                            DropdownMenuItem(text = { Text(label) }, onClick = { menu = false; action() })
                        }
                        if (canUp) DropdownMenuItem(text = { Text("Nach oben") }, onClick = { menu = false; onUp() })
                        if (canDown) DropdownMenuItem(text = { Text("Nach unten") }, onClick = { menu = false; onDown() })
                        DropdownMenuItem(
                            text = { Text("Teil löschen", color = MaterialTheme.colorScheme.error) },
                            onClick = { menu = false; onDelete() },
                        )
                    }
                    DropdownMenu(expanded = kinds, onDismissRequest = { kinds = false }) {
                        Demos.KINDS.filter { it.first != "custom" }.forEach { (kind, label) ->
                            DropdownMenuItem(text = { Text(label) }, onClick = { kinds = false; onKind(kind, "") })
                        }
                        customLabels.forEach { label ->
                            DropdownMenuItem(text = { Text(label) }, onClick = { kinds = false; onKind("custom", label) })
                        }
                        DropdownMenuItem(text = { Text("Eigener Name …") }, onClick = { kinds = false; onKind("custom", "") })
                    }
                }
            }
            if (open) {
                Column(Modifier.padding(start = 8.dp, end = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (section.kind == "custom") {
                        OutlinedTextField(
                            value = section.label,
                            onValueChange = onLabel,
                            label = { Text("Name des Teils") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    content()
                }
            }
        }
    }
}

/** Tabs: Spuren je Instrument, Festbreiten-Schrift ohne Zeilenumbruch (seitlich wischen). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TabParts(
    parts: List<SheetPart>,
    instrument: String,
    confirm: Confirm,
    chordStrum: String?,
    /** Akkorde des gleichnamigen Teils – zum Anpassen des Tabs an das Anschlagmuster */
    chordParts: List<SheetPart>?,
    onParts: (List<SheetPart>) -> Unit,
) {
    /** Rhythmus-Tab, der gerade neu ans Anschlagmuster angepasst werden soll */
    var adapting by remember { mutableStateOf<SheetPart?>(null) }
    fun change(id: String, f: (SheetPart) -> SheetPart) = onParts(parts.map { if (it.id == id) f(it) else it })
    val label = Demos.TAB_PARTS.firstOrNull { it.first == instrument }?.second ?: "Gitarre"
    val mine = parts.filter { it.instrument == instrument }
    /** Spur, für die gerade das Griffbrett offen ist */
    var board by remember { mutableStateOf<String?>(null) }
    if (mine.isEmpty()) {
        OutlinedButton(
            onClick = {
                val p = SheetPart(newId(), instrument = instrument, text = Demos.tabTemplate(instrument))
                onParts(parts + p)
                board = p.id
            },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Icon(Icons.Default.Add, contentDescription = null)
            Text(" $label-Tab für diesen Teil")
        }
    }
    mine.forEach { p ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
            // Wiederholung: − ×n +
            IconButton(onClick = { change(p.id) { it.copy(repeat = (it.repeat - 1).coerceAtLeast(1)) } }, enabled = p.repeat > 1) {
                Text("−", style = MaterialTheme.typography.titleLarge)
            }
            Text("×${p.repeat}", fontWeight = FontWeight.Bold)
            IconButton(onClick = { change(p.id) { it.copy(repeat = (it.repeat + 1).coerceAtMost(16)) } }) {
                Text("+", style = MaterialTheme.typography.titleLarge)
            }
            IconButton(onClick = { confirm.ask("$label-Tab entfernen?") { onParts(parts.filter { it.id != p.id }) } }) {
                Icon(Icons.Default.Close, contentDescription = "Tab entfernen")
            }
        }
        if (instrument == "rhythm") {
            StrumEditor(p.strum, confirm, fromChords = chordStrum) { st -> change(p.id) { it.copy(strum = st) } }
            if (p.strum.isNotEmpty() && chordParts?.any { it.bars.isNotEmpty() } == true) {
                TextButton(onClick = { adapting = p }) {
                    Icon(Instruments.Chords, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text(" Akkorde an dieses Anschlagmuster anpassen")
                }
            }
        }
        Surface(color = MaterialTheme.colorScheme.surface, shape = MaterialTheme.shapes.small, modifier = Modifier.fillMaxWidth()) {
            Box(Modifier.horizontalScroll(rememberScrollState()).padding(12.dp)) {
                BasicTextField(
                    value = p.text,
                    onValueChange = { t -> change(p.id) { it.copy(text = t) } },
                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 15.sp,
                    ),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    modifier = Modifier.widthIn(min = 280.dp),
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilledTonalButton(
                onClick = { board = if (board == p.id) null else p.id },
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
            ) {
                Icon(Instruments.Tabs, contentDescription = null, modifier = Modifier.size(18.dp))
                Text(if (board == p.id) " Griffbrett zu" else " Griffbrett", maxLines = 1)
            }
            OutlinedButton(
                onClick = { change(p.id) { it.copy(text = it.text.trimEnd() + "\n\n" + Demos.tabTemplate(it.instrument)) } },
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
            ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Text(" Zeile", maxLines = 1)
            }
        }
        if (board == p.id) {
            Fretboard(p.instrument, p.text) { t -> change(p.id) { it.copy(text = t) } }
        }
    }
    adapting?.let { p ->
        var style by remember { mutableStateOf("open") }
        AlertDialog(
            onDismissRequest = { adapting = null },
            title = { Text("An Anschlag anpassen") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Der Rhythmus-Tab wird neu aus den Akkorden erzeugt – im Muster " +
                            io.github.fabiannxt.bandplan.data.TabTools.strumText(p.strum) +
                            ". Der bisherige Tab dieses Teils wird ersetzt.",
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("open" to "Offene Griffe", "barre" to "Barré-Griffe").forEach { (id, label) ->
                            FilterChip(selected = style == id, onClick = { style = id }, label = { Text(label) })
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val src = chordParts.orEmpty().map { it.copy(strum = p.strum) }
                    change(p.id) { it.copy(text = io.github.fabiannxt.bandplan.data.TabTools.fromChords(src, "rhythm", style)) }
                    adapting = null
                }) { Text("Anpassen") }
            },
            dismissButton = { TextButton(onClick = { adapting = null }) { Text("Abbrechen") } },
        )
    }
}

private val ROW_H = 30.dp

/** Breite eines Bundes – wird zum Korpus hin schmaler, wie auf einer echten Gitarre. */
private fun fretWidth(fret: Int) = if (fret == 0) 34f else (48f * 0.97.pow(fret.toDouble())).toFloat().coerceAtLeast(32f)

/**
 * Gezeichnetes Griffbrett: Holz, Sattel, Bundstäbchen, Saiten (unten dicker), Punkte bei
 * 3, 5, 7, 9, 15, 17 und Doppelpunkt bei 12. Tippen auf ein Feld = Saite + Bund.
 */
@Composable
private fun FretboardCanvas(strings: Int, frets: Int, last: Pair<Int, Int>?, onTap: (string: Int, fret: Int) -> Unit) {
    val widths = (0..frets).map { fretWidth(it) }
    val total = widths.sum()
    // Immer die aktuelle Aktion verwenden (sonst würde ein alter Stand des Tabs überschrieben)
    val tap by androidx.compose.runtime.rememberUpdatedState(onTap)
    val height = ROW_H * strings
    // TE-Stil: Graphit statt Holz, Aluminium-Bünde, Punkte in Tastenblau
    val wood = androidx.compose.ui.graphics.Color(0xFF2B2B2A)
    val head = androidx.compose.ui.graphics.Color(0xFF1C1C1B)
    val fretWire = androidx.compose.ui.graphics.Color(0xFF8E8E87)
    val nut = androidx.compose.ui.graphics.Color(0xFFDCDCD6)
    val stringColor = androidx.compose.ui.graphics.Color(0xFFD2D2CB)
    val inlay = MaterialTheme.colorScheme.tertiary
    val mark = MaterialTheme.colorScheme.primary
    val numberColor = MaterialTheme.colorScheme.onSurfaceVariant
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    val density = androidx.compose.ui.platform.LocalDensity.current
    Column {
        androidx.compose.foundation.Canvas(
            Modifier
                .size(width = total.dp, height = height)
                .pointerInput(strings, frets) {
                    detectTapGestures { pos ->
                        val string = (pos.y / ROW_H.toPx()).toInt().coerceIn(0, strings - 1)
                        var x = 0f
                        var fret = frets
                        for ((f, w) in widths.withIndex()) {
                            x += w.dp.toPx()
                            if (pos.x < x) { fret = f; break }
                        }
                        tap(string, fret)
                    }
                },
        ) {
            val rowH = ROW_H.toPx()
            val starts = widths.runningFold(0f) { acc, w -> acc + w.dp.toPx() }
            // Kopf (leere Saiten) und Holz
            drawRect(head, size = androidx.compose.ui.geometry.Size(starts[1], size.height))
            drawRect(wood, topLeft = androidx.compose.ui.geometry.Offset(starts[1], 0f),
                size = androidx.compose.ui.geometry.Size(size.width - starts[1], size.height))
            // Punkte (zwischen den Saiten, mittig im Bund)
            fun dot(f: Int, y: Float) {
                if (f > frets) return
                drawCircle(inlay.copy(alpha = 0.85f), radius = 6.dp.toPx(),
                    center = androidx.compose.ui.geometry.Offset((starts[f] + starts[f + 1]) / 2, y))
            }
            listOf(3, 5, 7, 9, 15, 17, 19).forEach { dot(it, size.height / 2) }
            dot(12, size.height * 0.27f)
            dot(12, size.height * 0.73f)
            // Bundstäbchen und Sattel
            for (f in 2..frets + 1) {
                drawLine(fretWire, androidx.compose.ui.geometry.Offset(starts[f], 0f),
                    androidx.compose.ui.geometry.Offset(starts[f], size.height), strokeWidth = 2.5.dp.toPx())
            }
            drawLine(nut, androidx.compose.ui.geometry.Offset(starts[1], 0f),
                androidx.compose.ui.geometry.Offset(starts[1], size.height), strokeWidth = 6.dp.toPx())
            // Saiten: oben dünn (hohe e), unten dick
            for (i in 0 until strings) {
                val y = rowH * i + rowH / 2
                val thick = (1f + 2.2f * i / (strings - 1).coerceAtLeast(1)).dp.toPx()
                drawLine(stringColor, androidx.compose.ui.geometry.Offset(0f, y),
                    androidx.compose.ui.geometry.Offset(size.width, y), strokeWidth = thick)
            }
            // Zuletzt getippter Ton
            last?.let { (s, f) ->
                if (f in 0..frets) {
                    val c = androidx.compose.ui.geometry.Offset((starts[f] + starts[f + 1]) / 2, rowH * s + rowH / 2)
                    drawCircle(mark, radius = 10.dp.toPx(), center = c)
                    val t = measurer.measure(f.toString(), androidx.compose.ui.text.TextStyle(
                        color = androidx.compose.ui.graphics.Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold))
                    drawText(t, topLeft = androidx.compose.ui.geometry.Offset(c.x - t.size.width / 2f, c.y - t.size.height / 2f))
                }
            }
        }
        // Bundnummern unter dem Griffbrett
        Row {
            widths.forEachIndexed { f, w ->
                Text(
                    f.toString(),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (f in setOf(3, 5, 7, 9, 12, 15, 17, 19)) FontWeight.Bold else null,
                    color = numberColor,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    modifier = Modifier.size(width = w.dp, height = 16.dp),
                )
            }
        }
    }
}

/**
 * Griffbrett zum Antippen: Saite + Bund tippen → Ton wird ans Tab angehängt, Spalten und
 * Striche setzt die App selbst. Akkord-Modus setzt mehrere Töne übereinander.
 */
@Composable
private fun Fretboard(instrument: String, text: String, onText: (String) -> Unit) {
    val names = io.github.fabiannxt.bandplan.data.TabTools.strings(instrument)
    // Bis zum 20. Bund (für alle Instrumente, gewünscht 17.12.2026)
    val frets = 20
    var chord by remember { mutableStateOf(false) }
    var chordCol by remember { mutableStateOf<Int?>(null) }
    /** Letzter Ton (Saite, Spalte, Länge) – für Hammer-on, Slide usw. */
    var last by remember { mutableStateOf<Triple<Int, Int, Int>?>(null) }
    var pauses by remember { mutableStateOf(0) }
    /** Zuletzt getippter Bund (für die Markierung auf dem Griffbrett) */
    var lastFret by remember { mutableStateOf(0) }
    val undo = remember { mutableStateListOf<String>() }
    val tools = io.github.fabiannxt.bandplan.data.TabTools

    fun apply(new: String) {
        undo += text
        if (undo.size > 50) undo.removeAt(0)
        onText(new)
    }
    fun note(string: Int, token: String) {
        val col = chordCol ?: (tools.cursor(text, instrument) + pauses * 2)
        apply(tools.write(text, instrument, col, mapOf(string to token)))
        last = Triple(string, col, token.length)
        pauses = 0
        if (chord) chordCol = col
    }
    fun technique(c: String) {
        val (string, col, len) = last ?: return
        apply(tools.write(text, instrument, col + len, mapOf(string to c)))
        last = null
    }

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            // Werkzeuge
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FilterChip(
                    selected = chord,
                    onClick = { chord = !chord; chordCol = null },
                    label = { Text("Akkord") },
                )
                if (chord && chordCol != null) {
                    AssistChip(onClick = { chordCol = null }, label = { Text("Weiter →") })
                }
                listOf("h" to "Hammer-on", "p" to "Pull-off", "/" to "Slide hoch", "\\" to "Slide runter", "b" to "Bending", "~" to "Vibrato")
                    .forEach { (c, desc) ->
                        AssistChip(onClick = { technique(c) }, enabled = last != null, label = { Text(c, fontFamily = FontFamily.Monospace) })
                    }
                AssistChip(onClick = { pauses++ }, label = { Text(if (pauses > 0) "Pause ×$pauses" else "Pause") })
                AssistChip(onClick = { apply(tools.bar(text, instrument, tools.cursor(text, instrument) + pauses * 2)); pauses = 0; chordCol = null; last = null }, label = { Text("| Takt") })
                AssistChip(
                    onClick = { if (undo.isNotEmpty()) { onText(undo.removeAt(undo.lastIndex)); chordCol = null; last = null } },
                    enabled = undo.isNotEmpty(),
                    label = { Text("↶ Zurück") },
                )
            }
            // Griffbrett: links Saitennamen und „x“ (gedämpft), rechts das gezeichnete Griffbrett
            Row {
                Column {
                    names.forEachIndexed { string, n ->
                        Row(Modifier.size(width = 48.dp, height = ROW_H), verticalAlignment = Alignment.CenterVertically) {
                            Text(n, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace, modifier = Modifier.size(width = 16.dp, height = 20.dp))
                            Box(
                                Modifier.size(26.dp).background(MaterialTheme.colorScheme.primary, MaterialTheme.shapes.small)
                                    .clickable { note(string, "x") },
                                contentAlignment = Alignment.Center,
                            ) { Text("x", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimary) }
                        }
                    }
                }
                Box(Modifier.horizontalScroll(rememberScrollState())) {
                    FretboardCanvas(strings = names.size, frets = frets, last = last?.let { (s, _, _) -> s to lastFret }) { string, fret ->
                        lastFret = fret
                        note(string, fret.toString())
                    }
                }
            }
            Text(
                if (chord) "Akkord: Töne übereinander setzen, dann „Weiter →“." else "Saite + Bund antippen – der Ton wird hinten angehängt.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * „Aus Akkorden erzeugen“ für einen Tab-Teil: welcher Akkord-Teil, welche Instrumente
 * (das gerade offene ist vorausgewählt), welcher Stil.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GenerateDialog(
    current: String,
    sources: List<Pair<String, String>>,
    initial: String,
    existing: Set<String>,
    onDone: (Pair<String, List<Pair<String, String>>>?) -> Unit,
) {
    var source by remember { mutableStateOf(initial) }
    // Lead lässt sich nicht sinnvoll aus Akkorden erzeugen
    // Nur das gerade gewählte Instrument anbieten
    val options = listOf(
        "rhythm" to listOf("open" to "Offene Griffe", "barre" to "Barré-Griffe"),
        "bass" to listOf("root" to "Grundton", "octave" to "Grundton + Oktave"),
    ).filter { it.first == current }
    val picked = remember { mutableStateMapOf<String, Boolean>().apply { options.forEach { (i, _) -> put(i, i == current) } } }
    val styles = remember { mutableStateMapOf<String, String>().apply { options.forEach { (i, st) -> put(i, st.first().first) } } }
    val replacing = options.map { it.first }.filter { picked[it] == true && it in existing }
    AlertDialog(
        onDismissRequest = { onDone(null) },
        title = { Text("Tabs aus Akkorden") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Akkorde aus", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    sources.forEach { (id, title) ->
                        FilterChip(selected = source == id, onClick = { source = id }, label = { Text(title) })
                    }
                }
                options.forEach { (inst, st) ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        androidx.compose.material3.Checkbox(checked = picked[inst] == true, onCheckedChange = { picked[inst] = it })
                        Text(Demos.TAB_PARTS.first { it.first == inst }.second)
                    }
                    if (picked[inst] == true) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(start = 12.dp)) {
                            st.forEach { (id, label) ->
                                FilterChip(selected = styles[inst] == id, onClick = { styles[inst] = id }, label = { Text(label) })
                            }
                        }
                    }
                }
                if (current == "lead") {
                    Text(
                        "Lead-Tabs lassen sich nicht aus Akkorden erzeugen – dafür ist das Griffbrett da.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (replacing.isNotEmpty()) {
                    Text(
                        "Ersetzt die vorhandenen " + replacing.joinToString(" und ") { Demos.TAB_SHORT[it] ?: it } +
                            "-Tabs dieses Teils.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onDone(source to options.map { it.first }.filter { picked[it] == true }.map { it to styles.getValue(it) }) },
                enabled = picked.values.any { it },
            ) { Text(if (replacing.isNotEmpty()) "Ersetzen" else "Erzeugen") }
        },
        dismissButton = { TextButton(onClick = { onDone(null) }) { Text("Abbrechen") } },
    )
}

/** Umschalter Rhythmus / Lead / Bass für die Tabs (wie Tag/Woche/Monat im Kalender). */
@Composable
private fun InstrumentSwitch(selected: String, onSelect: (String) -> Unit) {
    ModeSwitch(
        Demos.TAB_PARTS.map { (id, _) -> Demos.TAB_SHORT[id] ?: id },
        Demos.TAB_PARTS.indexOfFirst { it.first == selected },
    ) { onSelect(Demos.TAB_PARTS[it].first) }
}

/**
 * Anschlagmuster bearbeiten: Pfeile ab ↓ / auf ↑, Pause ·, gedämpft ✕.
 * [fromChords]: Muster aus dem Akkord-Teil zum Übernehmen (bei Tabs).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StrumEditor(pattern: String, confirm: Confirm, fromChords: String? = null, onChange: (String) -> Unit) {
    val tools = io.github.fabiannxt.bandplan.data.TabTools
    // Zugeklappt: nur das Muster (oder „+ Anschlag“); Tasten erst beim Antippen
    var editing by remember { mutableStateOf(false) }
    if (!editing) {
        TextButton(onClick = { editing = true }, contentPadding = PaddingValues(horizontal = 4.dp)) {
            if (pattern.isEmpty()) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Text(" Anschlag")
            } else {
                Text("Anschlag  ", style = MaterialTheme.typography.labelLarge)
                Text(tools.strumText(pattern), fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                Icon(Icons.Default.Edit, contentDescription = "Anschlag bearbeiten", modifier = Modifier.padding(start = 6.dp).size(16.dp))
            }
        }
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Anschlag", style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
            TextButton(onClick = { editing = false }) { Text("Fertig") }
            if (pattern.isNotEmpty()) {
                IconButton(onClick = { confirm.ask("Anschlagmuster entfernen?") { onChange("") } }) {
                    Icon(Icons.Default.Close, contentDescription = "Anschlag entfernen", modifier = Modifier.size(18.dp))
                }
            }
        }
        if (pattern.isNotEmpty()) {
            Text(
                tools.strumText(pattern),
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                fontSize = 20.sp,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            listOf("D" to "↓", "U" to "↑", "-" to "·", "x" to "✕").forEach { (c, sym) ->
                AssistChip(onClick = { onChange((pattern + c).take(32)) }, label = { Text(sym, fontSize = 18.sp) })
            }
            AssistChip(
                onClick = { onChange(pattern.dropLast(1)) },
                enabled = pattern.isNotEmpty(),
                label = { Text("⌫") },
            )
            if (fromChords != null && fromChords != pattern) {
                AssistChip(onClick = { onChange(fromChords) }, label = { Text("Aus Akkorden übernehmen") })
            }
        }
    }
}

/** „Übernehmen aus …“: Akkorde bzw. Tabs eines anderen Teils (z. B. Verse 1) hierher kopieren. */
@Composable
private fun CopyFrom(all: List<SheetSection>, target: SheetSection, onCopy: (SheetSection) -> Unit) {
    val sources = all.filter { it.id != target.id && it.allParts.isNotEmpty() }
    if (sources.isEmpty()) return
    var open by remember(target.id) { mutableStateOf(false) }
    Box {
        TextButton(onClick = { open = true }) {
            Text("Übernehmen aus …")
            Icon(Icons.Default.KeyboardArrowDown, contentDescription = null, modifier = Modifier.size(18.dp))
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            sources.forEach { src ->
                DropdownMenuItem(text = { Text(Demos.title(all, src)) }, onClick = { open = false; onCopy(src) })
            }
        }
    }
}

/** Akkorde: mehrere Progressionen je Teil, jede mit Takten und eigener Wiederholung. */
@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
private fun Progressions(
    parts: List<SheetPart>,
    confirm: Confirm,
    onParts: (List<SheetPart>) -> Unit,
    onEditBar: (partId: String, index: Int) -> Unit,
) {
    fun change(id: String, f: (SheetPart) -> SheetPart) = onParts(parts.map { if (it.id == id) f(it) else it })
    parts.forEachIndexed { n, p ->
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (parts.size > 1) "Progression ${n + 1}" else "Progression",
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.weight(1f),
                    )
                    // Wiederholung: − ×n +
                    IconButton(onClick = { change(p.id) { it.copy(repeat = (it.repeat - 1).coerceAtLeast(1)) } }, enabled = p.repeat > 1) {
                        Text("−", style = MaterialTheme.typography.titleLarge)
                    }
                    Text("×${p.repeat}", fontWeight = FontWeight.Bold)
                    IconButton(onClick = { change(p.id) { it.copy(repeat = (it.repeat + 1).coerceAtMost(16)) } }) {
                        Text("+", style = MaterialTheme.typography.titleLarge)
                    }
                    IconButton(onClick = {
                        confirm.ask(if (parts.size > 1) "Progression ${n + 1} entfernen?" else "Progression entfernen?") {
                            onParts(parts.filter { it.id != p.id })
                        }
                    }) {
                        Icon(Icons.Default.Close, contentDescription = "Progression entfernen")
                    }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    p.bars.forEachIndexed { i, chords ->
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier.combinedClickable(
                                onClick = { onEditBar(p.id, i) },
                                onLongClick = {
                                    confirm.ask("Takt ${i + 1} entfernen?") {
                                        change(p.id) { it.copy(bars = it.bars.filterIndexed { j, _ -> j != i }) }
                                    }
                                },
                            ),
                        ) {
                            Text(
                                if (chords.isEmpty()) "  –  " else chords.joinToString("  "),
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                fontSize = 17.sp,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp).widthIn(min = 36.dp),
                            )
                        }
                    }
                    // Neuer Takt / letzten Takt wiederholen – direkt hinter den Takten
                    Surface(
                        onClick = { change(p.id) { it.copy(bars = it.bars + listOf(emptyList())) } },
                        shape = MaterialTheme.shapes.small,
                        color = Color.Transparent,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    ) {
                        Text(
                            "+ Takt",
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        )
                    }
                    if (p.bars.isNotEmpty()) {
                        Surface(
                            onClick = { change(p.id) { it.copy(bars = it.bars + listOf(it.bars.last())) } },
                            shape = MaterialTheme.shapes.small,
                            color = Color.Transparent,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        ) {
                            Text(
                                "⟳ wiederholen",
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            )
                        }
                    }
                }

                StrumEditor(p.strum, confirm) { st -> change(p.id) { it.copy(strum = st) } }
            }
        }
    }
    TextButton(onClick = { onParts(parts + SheetPart(newId())) }) {
        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
        Text(" Progression")
    }
}

private val ROOTS = listOf("C", "C#", "D", "Eb", "E", "F", "F#", "G", "Ab", "A", "Bb", "B")
private val QUALITIES = listOf(
    "" to "Dur", "m" to "Moll", "7" to "7", "maj7" to "maj7", "m7" to "m7", "sus2" to "sus2",
    "sus4" to "sus4", "add9" to "add9", "6" to "6", "9" to "9", "dim" to "dim", "aug" to "aug",
)

/** Akkorde für einen Takt wählen: Grundton + Art (+ optional Bass), bis zu 4 je Takt. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChordPicker(initial: List<String>, onDone: (List<String>?) -> Unit) {
    val chords = remember { mutableStateListOf<String>().apply { addAll(initial) } }
    var root by remember { mutableStateOf<String?>(null) }
    var quality by remember { mutableStateOf("") }
    var bass by remember { mutableStateOf<String?>(null) }
    var showBass by remember { mutableStateOf(false) }
    val preview = root?.let { it + quality + (bass?.let { b -> "/$b" } ?: "") }

    AlertDialog(
        onDismissRequest = { onDone(null) },
        title = { Text("Takt") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                // Akkorde im Takt (antippen = entfernen)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (chords.isEmpty()) Text("Noch kein Akkord", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    chords.forEachIndexed { i, c ->
                        InputChip(
                            selected = true,
                            onClick = { chords.removeAt(i) },
                            label = { Text(c, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold) },
                            trailingIcon = { Icon(Icons.Default.Close, contentDescription = "Entfernen", Modifier.size(16.dp)) },
                        )
                    }
                }
                Text("Grundton", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    ROOTS.forEach { r ->
                        FilterChip(selected = root == r, onClick = { root = r }, label = { Text(r) })
                    }
                }
                Text("Art", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    QUALITIES.forEach { (q, label) ->
                        FilterChip(selected = quality == q, onClick = { quality = q }, label = { Text(label) })
                    }
                }
                TextButton(onClick = { showBass = !showBass }) { Text(if (showBass) "Ohne anderen Basston" else "Anderer Basston (z. B. C/E)") }
                if (showBass) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        ROOTS.forEach { r ->
                            FilterChip(selected = bass == r, onClick = { bass = if (bass == r) null else r }, label = { Text("/$r") })
                        }
                    }
                }
                Button(
                    onClick = {
                        preview?.let { chords += it }
                        root = null; quality = ""; bass = null; showBass = false
                    },
                    enabled = preview != null && chords.size < 4,
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(preview?.let { "„$it“ hinzufügen" } ?: "Grundton wählen") }
            }
        },
        confirmButton = { TextButton(onClick = { onDone(chords.toList()) }) { Text("Fertig") } },
        dismissButton = { TextButton(onClick = { onDone(null) }) { Text("Abbrechen") } },
    )
}


/** Tonart als lesbarer Text: "G" → „G-Dur“, "Em" → „E-Moll“. */
fun keyText(key: String): String =
    if (key.endsWith("m")) key.dropLast(1) + "-Moll" else "$key-Dur"

private val KEY_ROOTS = listOf("C", "C#", "D", "Eb", "E", "F", "F#", "G", "Ab", "A", "Bb", "B")

/**
 * Tonart des Songs: zeigt sie (transponiert, wenn die Ansicht transponiert ist) und lässt sie
 * festlegen (Tippen).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SongKeyRow(app: UiActions, band: Band, demo: DemoView, steps: Int) {
    var choosing by remember { mutableStateOf(false) }
    val key = demo.songKey
    val shown = if (key.isBlank()) "" else io.github.fabiannxt.bandplan.data.Transpose.chord(key, steps)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.small)
            .clickable { choosing = true }
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("TONART", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            if (key.isBlank()) "  nicht festgelegt" else "  " + keyText(shown) +
                if (steps % 12 != 0) " (Original ${keyText(key)})" else "",
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (key.isBlank()) FontWeight.Normal else FontWeight.Bold,
            color = if (key.isBlank()) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary,
            modifier = Modifier.weight(1f),
        )
        Icon(Icons.Default.Edit, contentDescription = "Tonart festlegen", modifier = Modifier.size(16.dp))
    }
    if (choosing) KeyDialog(key) { picked ->
        choosing = false
        if (picked != null) app.setDemoKey(band, demo.id, picked)
    }
}

/** Tonart wählen; [onDone] bekommt „G“, „Em“ …, "" = entfernen, null = abgebrochen. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun KeyDialog(key: String, onDone: (String?) -> Unit) {
    run {
        var root by remember { mutableStateOf(key.removeSuffix("m").ifBlank { "C" }) }
        var minor by remember { mutableStateOf(key.endsWith("m")) }
        AlertDialog(
            onDismissRequest = { onDone(null) },
            title = { Text("Tonart") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        KEY_ROOTS.forEach { r ->
                            androidx.compose.material3.FilterChip(
                                selected = r == root,
                                onClick = { root = r },
                                label = { Text(r, fontWeight = FontWeight.Bold) },
                            )
                        }
                    }
                    ModeSwitch(listOf("Dur", "Moll"), if (minor) 1 else 0) { minor = it == 1 }
                    Text(
                        keyText(root + if (minor) "m" else ""),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    onDone(root + if (minor) "m" else "")
                }) { Text("Übernehmen") }
            },
            dismissButton = {
                Row {
                    if (key.isNotBlank()) {
                        TextButton(onClick = { onDone("") }) {
                            Text("Entfernen", color = MaterialTheme.colorScheme.error)
                        }
                    }
                    TextButton(onClick = { onDone(null) }) { Text("Abbrechen") }
                }
            },
        )
    }
}
