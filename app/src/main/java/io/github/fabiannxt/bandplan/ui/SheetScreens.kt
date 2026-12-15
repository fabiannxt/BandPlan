package io.github.fabiannxt.bandplan.ui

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
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import java.util.UUID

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
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Sheets.forEach { (id, name, icon) ->
            val count = demo.sheet(id).size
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
                    Text(
                        if (count == 0) "leer" else "$count Teile",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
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
fun SheetScreen(app: UiActions, band: Band, demo: DemoView, sheet: String, onBack: () -> Unit) {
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
        SheetView(
            app, name, demo, sheet, saved, scale, onScale = { scale = it }, onEdit = ::startEdit, onBack = onBack,
            instrument = instrument, onInstrument = ::selectInstrument,
        )
        return
    }
    var adding by remember { mutableStateOf(false) }
    /** Tab-Teil, für den gerade „Aus Akkorden erzeugen“ offen ist */
    var generateFor by remember { mutableStateOf<String?>(null) }
    val confirm = rememberConfirm()
    /** Takt in Bearbeitung: Abschnitt, Progression, Takt-Nummer */
    var editingBar by remember { mutableStateOf<Triple<String, String, Int>?>(null) }

    fun leave() {
        when {
            changed -> confirmLeave = true
            saved.isNotEmpty() -> edit = false // zurück zur Ansicht
            else -> onBack()
        }
    }
    androidx.activity.compose.BackHandler { leave() }
    fun update(id: String, change: (SheetSection) -> SheetSection) {
        val i = draft.indexOfFirst { it.id == id }
        if (i >= 0) draft[i] = change(draft[i])
    }
    /** Progressionen bzw. Tab-Spuren setzen (ältere Felder dabei leeren). */
    fun setParts(id: String, parts: List<SheetPart>) =
        update(id) { it.copy(parts = parts, bars = emptyList(), text = if (sheet == "tabs") "" else it.text, repeat = 1) }
    fun add(kind: String) {
        draft += SheetSection(
            id = UUID.randomUUID().toString(), sheet = sheet, kind = kind,
            label = if (kind == "custom") "Eigener Teil" else "", order = draft.size.toDouble(),
            // Akkorde: gleich eine leere Progression; Tabs: Instrument wählt man selbst
            parts = if (sheet == "chords") listOf(SheetPart(UUID.randomUUID().toString())) else emptyList(),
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

        val chordSections = demo.sheet("chords").filter { c -> c.allParts.any { it.bars.isNotEmpty() } }

        // Leeres Akkord- oder Tab-Blatt: Aufbau aus dem Songtext übernehmen
        val lyrics = demo.sheet("lyrics")
        if (draft.isEmpty() && sheet != "lyrics" && lyrics.isNotEmpty()) {
            OutlinedButton(onClick = {
                lyrics.forEach { l ->
                    draft += l.copy(
                        id = UUID.randomUUID().toString(), sheet = sheet, text = "",
                        bars = emptyList(), repeat = 1, at = 0,
                        parts = if (sheet == "chords") listOf(SheetPart(UUID.randomUUID().toString())) else emptyList(),
                    )
                }
            }, modifier = Modifier.fillMaxWidth()) { Text("Aufbau vom Songtext übernehmen") }
        }
        if (draft.isEmpty()) {
            Text(
                "Noch leer. Tippe unten auf „+ Teil“.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        // Songtext: ein durchgehendes Blatt ohne Kästen, damit man beim Singen gut lesen kann
        if (sheet == "lyrics" && draft.isNotEmpty()) {
            LyricsSheet(
                sections = draft,
                onText = { id, t -> update(id) { it.copy(text = t) } },
                onKind = { id, kind -> update(id) { it.copy(kind = kind, label = if (kind == "custom") it.label.ifBlank { "Eigener Teil" } else "") } },
                onLabel = { id, label -> update(id) { it.copy(label = label.take(40)) } },
                onMove = { from, to -> draft.add(to, draft.removeAt(from)) },
                onDelete = { i -> confirm.ask("„${Demos.title(draft, draft[i])}“ löschen?") { draft.removeAt(i) } },
            )
        }

        if (sheet != "lyrics") draft.forEachIndexed { index, s ->
            SectionCard(
                title = Demos.title(draft, s),
                section = s,
                canUp = index > 0,
                canDown = index < draft.lastIndex,
                onUp = { draft.add(index - 1, draft.removeAt(index)) },
                onDown = { draft.add(index + 1, draft.removeAt(index)) },
                onDelete = { confirm.ask("„${Demos.title(draft, s)}“ löschen?") { draft.remove(s) } },
                onKind = { kind -> update(s.id) { it.copy(kind = kind, label = if (kind == "custom") it.label.ifBlank { "Eigener Teil" } else "") } },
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
                        // Nur Teile mit Tabs für dieses Instrument als Quelle anbieten
                        CopyFrom(draft.filter { d -> d.id == s.id || d.allParts.any { it.instrument == instrument } }, s) { from ->
                            setParts(
                                s.id,
                                s.allParts.filter { it.instrument != instrument } +
                                    from.allParts.filter { it.instrument == instrument }.map { it.copy(id = UUID.randomUUID().toString()) },
                            )
                        }
                        if (instrument != "lead" && chordSections.isNotEmpty()) {
                            TextButton(onClick = { generateFor = s.id }) {
                                Icon(Instruments.Chords, contentDescription = null, modifier = Modifier.size(18.dp))
                                Text(" Aus Akkorden erzeugen")
                            }
                        }
                        // Anschlagmuster des gleichnamigen Akkord-Teils (zum Übernehmen)
                        val chordStrum = chordSections.firstOrNull { Demos.title(demo.sheet("chords"), it) == Demos.title(draft, s) }
                            ?.allParts?.firstOrNull { it.strum.isNotEmpty() }?.strum
                        TabParts(s.allParts, instrument, confirm, chordStrum) { parts -> setParts(s.id, parts) }
                    }
                    else -> {
                        CopyFrom(draft, s) { from -> setParts(s.id, from.allParts.map { it.copy(id = UUID.randomUUID().toString()) }) }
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
                Demos.KINDS.forEach { (kind, label) ->
                    DropdownMenuItem(text = { Text(label) }, onClick = { adding = false; add(kind) })
                }
            }
        }
        Button(
            onClick = ::save,
            enabled = changed,
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Speichern") }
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
                instrument = instrument,
                sources = sources.map { it.id to Demos.title(chords, it) },
                initial = (same ?: sources.first()).id,
                replacing = target.allParts.any { it.instrument == instrument && it.text.any(Char::isDigit) },
            ) { choice ->
                generateFor = null
                val (sourceId, style) = choice ?: return@GenerateDialog
                val source = sources.first { it.id == sourceId }
                val part = SheetPart(
                    UUID.randomUUID().toString(), instrument = instrument,
                    text = io.github.fabiannxt.bandplan.data.TabTools.fromChords(source.allParts, instrument, style),
                    strum = if (instrument == "rhythm") source.allParts.firstOrNull { it.strum.isNotEmpty() }?.strum.orEmpty() else "",
                )
                setParts(id, target.allParts.filter { it.instrument != instrument } + part)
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
 * Songtext als ein durchgehendes Blatt: kleine Überschrift („Verse 1“), darunter der Text
 * ohne Rahmen. Art ändern, verschieben, umbenennen und löschen über das ⋮-Menü.
 */
@Composable
private fun LyricsSheet(
    sections: List<SheetSection>,
    onText: (String, String) -> Unit,
    onKind: (String, String) -> Unit,
    onLabel: (String, String) -> Unit,
    onMove: (Int, Int) -> Unit,
    onDelete: (Int) -> Unit,
) {
    var renaming by remember { mutableStateOf<SheetSection?>(null) }
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(start = 20.dp, end = 4.dp, top = 8.dp, bottom = 16.dp)) {
            sections.forEachIndexed { i, s ->
                var menu by remember(s.id) { mutableStateOf(false) }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = if (i == 0) 0.dp else 10.dp)) {
                    Text(
                        Demos.title(sections, s),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f),
                    )
                    Box {
                        IconButton(onClick = { menu = true }, modifier = Modifier.size(36.dp)) {
                            Icon(
                                Icons.Default.MoreVert,
                                contentDescription = "Teil bearbeiten",
                                modifier = Modifier.size(18.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            Demos.KINDS.forEach { (kind, label) ->
                                DropdownMenuItem(
                                    text = { Text(label, fontWeight = if (kind == s.kind) FontWeight.Bold else null) },
                                    onClick = {
                                        menu = false
                                        onKind(s.id, kind)
                                        if (kind == "custom") renaming = s
                                    },
                                )
                            }
                            androidx.compose.material3.HorizontalDivider()
                            if (s.kind == "custom") {
                                DropdownMenuItem(text = { Text("Umbenennen") }, onClick = { menu = false; renaming = s })
                            }
                            if (i > 0) DropdownMenuItem(text = { Text("Nach oben") }, onClick = { menu = false; onMove(i, i - 1) })
                            if (i < sections.lastIndex) {
                                DropdownMenuItem(text = { Text("Nach unten") }, onClick = { menu = false; onMove(i, i + 1) })
                            }
                            DropdownMenuItem(
                                text = { Text("Löschen", color = MaterialTheme.colorScheme.error) },
                                onClick = { menu = false; onDelete(i) },
                            )
                        }
                    }
                }
                Box(Modifier.padding(end = 16.dp)) {
                    if (s.text.isEmpty()) {
                        Text(
                            "Text …",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                        )
                    }
                    BasicTextField(
                        value = s.text,
                        onValueChange = { onText(s.id, it) },
                        textStyle = MaterialTheme.typography.bodyLarge.copy(
                            color = MaterialTheme.colorScheme.onSurface,
                            lineHeight = 26.sp,
                        ),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
    renaming?.let { s ->
        var name by remember(s.id) { mutableStateOf(s.label.ifBlank { "Eigener Teil" }) }
        AlertDialog(
            onDismissRequest = { renaming = null },
            title = { Text("Name des Teils") },
            text = {
                OutlinedTextField(value = name, onValueChange = { name = it.take(40) }, singleLine = true)
            },
            confirmButton = {
                TextButton(onClick = { onLabel(s.id, name.trim()); renaming = null }, enabled = name.isNotBlank()) {
                    Text("OK")
                }
            },
            dismissButton = { TextButton(onClick = { renaming = null }) { Text("Abbrechen") } },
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
    val view = androidx.compose.ui.platform.LocalView.current
    androidx.compose.runtime.DisposableEffect(Unit) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
    val body = (if (sheet == "lyrics") 18f else 16f) * scale
    // Transponieren (Akkorde und Tabs): nur Anzeige, das Original bleibt gespeichert
    var steps by remember(demo.id) { mutableStateOf(app.transpose(demo.id)) }
    fun setSteps(n: Int) {
        steps = n
        app.setTranspose(demo.id, n)
    }
    var settingsOpen by remember { mutableStateOf(false) }
    var expandRepeats by remember { mutableStateOf(app.expandRepeats()) }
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
      // Einklappbare Einstellungszeile oben (Transponieren, Wiederholungen, Spur)
      if (sheet != "lyrics") {
        val summary = listOfNotNull(
            io.github.fabiannxt.bandplan.data.Transpose.label(steps).takeIf { steps != 0 }?.let { "Transponiert $it" },
            if (sheet == "chords" && expandRepeats) "Wiederholungen ausgeschrieben" else null,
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
      Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(scrollState), verticalArrangement = Arrangement.spacedBy(12.dp)) {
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
                            val line = p.bars.joinToString("  |  ", prefix = "|  ", postfix = "  |") { b ->
                                b.joinToString("  ") { io.github.fabiannxt.bandplan.data.Transpose.chord(it, steps) }.ifEmpty { "–" }
                            }
                            // Ausgeschrieben: jede Wiederholung eine eigene Zeile; sonst einmal mit „×n“
                            val lines = if (expandRepeats) List(p.repeat) { line }
                            else listOf(line + if (p.repeat > 1) "   ×${p.repeat}" else "")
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
                            Box(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
                                Text(
                                    io.github.fabiannxt.bandplan.data.Transpose.tab(p.text, steps),
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = (body * 0.9f).sp,
                                    lineHeight = (body * 1.15f).sp,
                                    softWrap = false,
                                )
                            }
                        }
                    }
                }
            }
        }
      }
        if (scrollState.maxValue > 0) {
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
                        modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                    )
                }
            }
        }
    }
}

/** Rahmen eines Abschnitts: Überschrift mit Art-Auswahl, Verschieben, Löschen. */
@Composable
private fun SectionCard(
    title: String,
    section: SheetSection,
    canUp: Boolean,
    canDown: Boolean,
    onUp: () -> Unit,
    onDown: () -> Unit,
    onDelete: () -> Unit,
    onKind: (String) -> Unit,
    onLabel: (String) -> Unit,
    content: @Composable () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    Card(colors = CardDefaults.cardColors(MaterialTheme.colorScheme.surfaceContainerLow)) {
        Column(Modifier.padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) {
                    TextButton(onClick = { menu = true }) {
                        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Art ändern")
                    }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        Demos.KINDS.forEach { (kind, label) ->
                            DropdownMenuItem(text = { Text(label) }, onClick = { menu = false; onKind(kind) })
                        }
                    }
                }
                IconButton(onClick = onUp, enabled = canUp) { Icon(Icons.Default.KeyboardArrowUp, contentDescription = "Nach oben") }
                IconButton(onClick = onDown, enabled = canDown) { Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Nach unten") }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Default.Delete, contentDescription = "Teil löschen", tint = MaterialTheme.colorScheme.error)
                }
            }
            Column(Modifier.padding(end = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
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

/** Tabs: Spuren je Instrument, Festbreiten-Schrift ohne Zeilenumbruch (seitlich wischen). */
@Composable
private fun TabParts(
    parts: List<SheetPart>,
    instrument: String,
    confirm: Confirm,
    chordStrum: String?,
    onParts: (List<SheetPart>) -> Unit,
) {
    fun change(id: String, f: (SheetPart) -> SheetPart) = onParts(parts.map { if (it.id == id) f(it) else it })
    val label = Demos.TAB_PARTS.firstOrNull { it.first == instrument }?.second ?: "Gitarre"
    val mine = parts.filter { it.instrument == instrument }
    /** Spur, für die gerade das Griffbrett offen ist */
    var board by remember { mutableStateOf<String?>(null) }
    if (mine.isEmpty()) {
        OutlinedButton(
            onClick = {
                val p = SheetPart(UUID.randomUUID().toString(), instrument = instrument, text = Demos.tabTemplate(instrument))
                onParts(parts + p)
                board = p.id
            },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Icon(Icons.Default.Add, contentDescription = null)
            Text("  $label-Tab für diesen Teil")
        }
    }
    mine.forEach { p ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
            IconButton(onClick = { confirm.ask("$label-Tab entfernen?") { onParts(parts.filter { it.id != p.id }) } }) {
                Icon(Icons.Default.Close, contentDescription = "Tab entfernen")
            }
        }
        if (instrument == "rhythm") {
            StrumEditor(p.strum, confirm, fromChords = chordStrum) { st -> change(p.id) { it.copy(strum = st) } }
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
        Row {
            TextButton(onClick = { board = if (board == p.id) null else p.id }) {
                Icon(Instruments.Tabs, contentDescription = null, modifier = Modifier.size(18.dp))
                Text(if (board == p.id) " Griffbrett schließen" else " Griffbrett")
            }
            TextButton(onClick = { change(p.id) { it.copy(text = it.text.trimEnd() + "\n\n" + Demos.tabTemplate(it.instrument)) } }) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Text(" Zeile")
            }
        }
        if (board == p.id) {
            Fretboard(p.instrument, p.text) { t -> change(p.id) { it.copy(text = t) } }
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
    val frets = if (instrument == "bass") 15 else 17
    var chord by remember { mutableStateOf(false) }
    var chordCol by remember { mutableStateOf<Int?>(null) }
    /** Letzter Ton (Saite, Spalte, Länge) – für Hammer-on, Slide usw. */
    var last by remember { mutableStateOf<Triple<Int, Int, Int>?>(null) }
    var pauses by remember { mutableStateOf(0) }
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
            // Griffbrett: links die Saitennamen, rechts die Bünde (seitlich wischbar)
            Row {
                Column {
                    Box(Modifier.size(width = 22.dp, height = 18.dp))
                    names.forEach { n ->
                        Box(Modifier.size(width = 22.dp, height = 38.dp), contentAlignment = Alignment.Center) {
                            Text(n, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                        }
                    }
                }
                Row(Modifier.horizontalScroll(rememberScrollState())) {
                    (0..frets).forEach { fret ->
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            // Bundnummer, Markierung bei 3, 5, 7, 9, 12, 15, 17
                            Text(
                                fret.toString() + if (fret in setOf(3, 5, 7, 9, 15, 17)) "•" else if (fret == 12) "••" else "",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(width = 42.dp, height = 18.dp),
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            )
                            names.indices.forEach { string ->
                                Box(
                                    Modifier
                                        .size(width = 42.dp, height = 38.dp)
                                        .padding(1.dp)
                                        .background(
                                            if (fret == 0) MaterialTheme.colorScheme.secondaryContainer
                                            else MaterialTheme.colorScheme.surface,
                                            MaterialTheme.shapes.extraSmall,
                                        )
                                        .clickable { note(string, fret.toString()) },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    // Saite als dünne Linie, Bund als Zahl
                                    androidx.compose.foundation.layout.Spacer(
                                        Modifier.fillMaxWidth().height(1.dp)
                                            .background(MaterialTheme.colorScheme.outlineVariant),
                                    )
                                    Text(
                                        fret.toString(),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                                    )
                                }
                            }
                        }
                    }
                    // Gedämpft (x)
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("x", style = MaterialTheme.typography.labelSmall, modifier = Modifier.size(width = 42.dp, height = 18.dp),
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                        names.indices.forEach { string ->
                            Box(
                                Modifier.size(width = 42.dp, height = 38.dp).padding(1.dp)
                                    .background(MaterialTheme.colorScheme.errorContainer, MaterialTheme.shapes.extraSmall)
                                    .clickable { note(string, "x") },
                                contentAlignment = Alignment.Center,
                            ) { Text("x", fontWeight = FontWeight.Bold) }
                        }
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

/** „Aus Akkorden erzeugen“ für einen Tab-Teil: welcher Akkord-Teil, welcher Stil. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GenerateDialog(
    instrument: String,
    sources: List<Pair<String, String>>,
    initial: String,
    replacing: Boolean,
    onDone: (Pair<String, String>?) -> Unit,
) {
    var source by remember { mutableStateOf(initial) }
    val styles = if (instrument == "bass") listOf("root" to "Grundton", "octave" to "Grundton + Oktave")
    else listOf("open" to "Offene Griffe", "barre" to "Barré-Griffe")
    var style by remember { mutableStateOf(styles.first().first) }
    AlertDialog(
        onDismissRequest = { onDone(null) },
        title = { Text("${Demos.TAB_SHORT[instrument]}-Tab aus Akkorden") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Akkorde aus", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    sources.forEach { (id, title) ->
                        FilterChip(selected = source == id, onClick = { source = id }, label = { Text(title) })
                    }
                }
                Text("Stil", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    styles.forEach { (id, label) ->
                        FilterChip(selected = style == id, onClick = { style = id }, label = { Text(label) })
                    }
                }
                if (instrument != "bass") {
                    Text(
                        "Hat der Akkord-Teil ein Anschlagmuster, wird es mit übernommen (Pfeile über dem Tab).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (replacing) {
                    Text(
                        "Ersetzt die vorhandenen ${Demos.TAB_SHORT[instrument]}-Tabs dieses Teils.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = { onDone(source to style) }) { Text(if (replacing) "Ersetzen" else "Erzeugen") } },
        dismissButton = { TextButton(onClick = { onDone(null) }) { Text("Abbrechen") } },
    )
}

/** Umschalter Rhythmus / Lead / Bass für die Tabs (wie Tag/Woche/Monat im Kalender). */
@Composable
private fun InstrumentSwitch(selected: String, onSelect: (String) -> Unit) {
    androidx.compose.material3.SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        Demos.TAB_PARTS.forEachIndexed { i, (id, _) ->
            SegmentedButton(
                selected = selected == id,
                onClick = { onSelect(id) },
                shape = androidx.compose.material3.SegmentedButtonDefaults.itemShape(i, Demos.TAB_PARTS.size),
            ) { Text(Demos.TAB_SHORT[id] ?: id) }
        }
    }
}

/**
 * Anschlagmuster bearbeiten: Pfeile ab ↓ / auf ↑, Pause ·, gedämpft ✕, Vorlagen.
 * [fromChords]: Muster aus dem Akkord-Teil zum Übernehmen (bei Tabs).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StrumEditor(pattern: String, confirm: Confirm, fromChords: String? = null, onChange: (String) -> Unit) {
    var presets by remember { mutableStateOf(false) }
    val tools = io.github.fabiannxt.bandplan.data.TabTools
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Anschlag", style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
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
            Box {
                AssistChip(onClick = { presets = true }, label = { Text("Vorlage ▾") })
                DropdownMenu(expanded = presets, onDismissRequest = { presets = false }) {
                    tools.STRUM_PRESETS.forEach { (name, p) ->
                        DropdownMenuItem(
                            text = { Text("$name   ${tools.strumText(p)}") },
                            onClick = { presets = false; onChange(p) },
                        )
                    }
                }
            }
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
                }
                Row {
                    TextButton(onClick = { change(p.id) { it.copy(bars = it.bars + listOf(emptyList())) } }) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Text(" Takt")
                    }
                    if (p.bars.isNotEmpty()) {
                        TextButton(onClick = { change(p.id) { it.copy(bars = it.bars + listOf(it.bars.last())) } }) {
                            Text("Takt wiederholen")
                        }
                    }
                }
                StrumEditor(p.strum, confirm) { st -> change(p.id) { it.copy(strum = st) } }
            }
        }
    }
    TextButton(onClick = { onParts(parts + SheetPart(UUID.randomUUID().toString())) }) {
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
