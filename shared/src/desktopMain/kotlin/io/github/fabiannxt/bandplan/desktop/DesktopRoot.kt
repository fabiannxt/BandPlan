package io.github.fabiannxt.bandplan.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.fabiannxt.bandplan.AppCore
import io.github.fabiannxt.bandplan.data.Band
import io.github.fabiannxt.bandplan.data.Crypto
import io.github.fabiannxt.bandplan.data.Demos
import io.github.fabiannxt.bandplan.data.Ideas
import io.github.fabiannxt.bandplan.data.Sign
import io.github.fabiannxt.bandplan.data.TrackDef
import io.github.fabiannxt.bandplan.ui.AudioHub
import io.github.fabiannxt.bandplan.ui.AudioHubTicker
import io.github.fabiannxt.bandplan.ui.Avatar
import io.github.fabiannxt.bandplan.ui.DemoScreen
import io.github.fabiannxt.bandplan.ui.DemosScreen
import io.github.fabiannxt.bandplan.ui.Folds
import io.github.fabiannxt.bandplan.ui.JoinScreen
import io.github.fabiannxt.bandplan.ui.KeepScroll
import io.github.fabiannxt.bandplan.ui.LocalFolds
import io.github.fabiannxt.bandplan.ui.MiniPlayer
import io.github.fabiannxt.bandplan.ui.NowPlaying
import io.github.fabiannxt.bandplan.ui.Page
import io.github.fabiannxt.bandplan.ui.PickedFile
import io.github.fabiannxt.bandplan.ui.ProfileScreen
import io.github.fabiannxt.bandplan.ui.SheetScreen
import io.github.fabiannxt.bandplan.ui.Undo
import io.github.fabiannxt.bandplan.ui.UndoHost
import io.github.fabiannxt.bandplan.ui.TakeScreen
import io.github.fabiannxt.bandplan.ui.TogetherBar
import io.github.fabiannxt.bandplan.ui.TogetherScreen
import io.github.fabiannxt.bandplan.ui.showTogether
import io.github.fabiannxt.bandplan.ui.takeIdOf
import io.github.fabiannxt.bandplan.ui.responsiveWidth
import io.github.fabiannxt.bandplan.ui.demoBadge
import io.github.fabiannxt.bandplan.ui.dropFiles
import io.github.fabiannxt.bandplan.ui.IdeaScreen
import io.github.fabiannxt.bandplan.ui.IdeasScreen
import io.github.fabiannxt.bandplan.ui.ideasBadge
import io.github.fabiannxt.bandplan.ui.newId
import io.github.fabiannxt.bandplan.ui.submitOnEnter
import java.io.File

/** Seiten der Windows-App (nur Demos, abgesprochen 17.12.2026). */
private sealed interface DPage {
    data object Start : DPage
    data object Profile : DPage
    data class Join(val text: String = "") : DPage
    data class Demos(val bandId: String) : DPage
    data class Demo(val bandId: String, val demoId: String) : DPage
    data class IdeaList(val bandId: String) : DPage
    data class Idea(val bandId: String, val ideaId: String) : DPage
    data class Together(val bandId: String) : DPage
    data class TakePage(val bandId: String, val takeId: String) : DPage
    data class Sheet(val bandId: String, val demoId: String, val sheet: String) : DPage
}

@Composable
internal fun DesktopRoot(app: AppCore, testStep: Int = 0) {
    val data by app.store.data.collectAsState()
    val stack = remember { mutableStateListOf<DPage>(DPage.Start) }
    fun go(p: DPage) { stack.add(p) }
    fun back() { if (stack.size > 1) stack.removeAt(stack.lastIndex) }
    fun home() { stack.clear(); stack.add(DPage.Start) }
    io.github.fabiannxt.bandplan.ui.BackHandler(enabled = stack.size > 1) { back() }

    val me = data.profile
    if (me == null) {
        // Seit 18.12.2026 kann die Windows-App alles; „nur Demos“ bleibt für Zweitgeräte wählbar
        var onlyDemos by remember { mutableStateOf(false) }
        Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            Card(Modifier.fillMaxWidth().padding(16.dp)) {
                Column(Modifier.padding(16.dp)) {
                    Text(
                        "Dieser Computer tritt deiner Band als eigenes Mitglied bei. Gib ihm deinen " +
                            "Namen, z. B. „Lena“ – oder „Fabian (PC)“, wenn es nur ein Zweitgerät ist.",
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = onlyDemos, onCheckedChange = { onlyDemos = it })
                        Text(
                            "Zweitgerät nur für Demos (du bist schon mit dem Handy in der Band; " +
                                "dieser PC zählt dann nicht im Kalender)",
                        )
                    }
                }
            }
            Box(Modifier.weight(1f)) {
                ProfileScreen(initial = null, onBack = null) { profile ->
                    val (priv, pub) = Sign.newKeyPair()
                    app.store.update { it.copy(
                            profile = profile.copy(priv = priv, pub = pub, demosOnly = onlyDemos),
                            // Neu dabei: nicht gleich „Was ist neu“ zeigen
                            appNewsSeen = io.github.fabiannxt.bandplan.data.AppConfig.version,
                        )
                    }
                }
            }
        }
        return
    }

    // Nur eine Band: gleich ihre Demos zeigen
    LaunchedEffect(data.bands.size) {
        if (stack.size == 1 && data.bands.size == 1) go(DPage.Demos(data.bands.single().id))
    }

    // Nur Fenstertest (GitHub): ersten Song öffnen, dann zurück
    LaunchedEffect(testStep) {
        val band = data.bands.firstOrNull() ?: return@LaunchedEffect
        when (testStep) {
            2 -> Demos.merge(band, me).firstOrNull()?.let { go(DPage.Demo(band.id, it.id)) }
            3 -> back()
            4 -> go(DPage.IdeaList(band.id))
            5 -> go(DPage.Idea(band.id, "idea-test"))
        }
    }

    /** Datei ins Fenster gezogen → fragen, wohin sie soll. */
    var dropped by remember { mutableStateOf<List<File>>(emptyList()) }
    val bandOfPage = when (val top = stack.last()) {
        is DPage.Demos -> top.bandId
        is DPage.Demo -> top.bandId
        is DPage.IdeaList -> top.bandId
        is DPage.Idea -> top.bandId
        is DPage.Together -> top.bandId
        is DPage.TakePage -> top.bandId
        is DPage.Sheet -> top.bandId
        else -> null
    }
    val dropBand = data.bands.firstOrNull { it.id == bandOfPage } ?: data.bands.singleOrNull()
    val dropDemo = (stack.last() as? DPage.Demo)?.demoId ?: (stack.last() as? DPage.Sheet)?.demoId

    val pageContent: @Composable () -> Unit = body@{
        when (val page = stack.last()) {
            DPage.Start -> StartPage(
                app = app,
                bands = data.bands,
                onOpen = { go(DPage.Demos(it.id)) },
                onJoin = { go(DPage.Join()) },
                onProfile = { go(DPage.Profile) },
            )

            DPage.Profile -> ProfileScreen(me, ::back) { profile ->
                app.store.update { it.copy(profile = profile.copy(demosOnly = me.demosOnly)) }
                app.publish()
                back()
            }

            is DPage.Join -> JoinScreen(page.text, data.bands, ::back) { inv ->
                val band = Band(id = Crypto.roomId(inv.key), name = inv.name, key = inv.key, founderKey = inv.founderKey, server = inv.server)
                app.store.update { it.copy(bands = it.bands + band, currentBand = band.id) }
                app.joined(band)
                app.liveStart()
                home()
                go(DPage.Demos(band.id))
            }

            is DPage.Demos -> {
                val band = data.bands.firstOrNull { it.id == page.bandId }
                if (band == null) {
                    LaunchedEffect(Unit) { home() }
                    return@body
                }
                val ideas = Ideas.merge(band, me).filter { it.id !in Undo.hidden }
                DemosScreen(
                    app, band, Demos.merge(band, me).filter { it.id !in Undo.hidden },
                    canDelete = { d -> d.creatorId == me.id || me.pub in band.admins },
                    onBack = ::home,
                    badge = { d -> demoBadge(data, me, d, band) },
                    ideas = ideas,
                    ideasBadge = ideasBadge(data, me, ideas, band),
                    onIdeas = { go(DPage.IdeaList(band.id)) },
                    onTogether = if (showTogether(app)) ({ go(DPage.Together(band.id)) }) else null,
                ) { demoId -> go(DPage.Demo(band.id, demoId)) }
            }

            is DPage.Together -> {
                val band = data.bands.firstOrNull { it.id == page.bandId }
                if (band == null) {
                    LaunchedEffect(Unit) { home() }
                    return@body
                }
                TogetherScreen(app, band, me, ::back) { takeId -> go(DPage.TakePage(band.id, takeId)) }
            }

            is DPage.TakePage -> {
                val band = data.bands.firstOrNull { it.id == page.bandId }
                if (band == null) {
                    LaunchedEffect(Unit) { back() }
                    return@body
                }
                TakeScreen(app, band, me, page.takeId, ::back)
            }

            is DPage.IdeaList -> {
                val band = data.bands.firstOrNull { it.id == page.bandId }
                if (band == null) {
                    LaunchedEffect(Unit) { home() }
                    return@body
                }
                IdeasScreen(
                    app, band, me, Ideas.merge(band, me).filter { it.id !in Undo.hidden },
                    canDelete = { d -> d.creatorId == me.id || me.pub in band.admins },
                    onBack = ::back,
                    badge = { d -> demoBadge(data, me, d, band) },
                ) { ideaId -> go(DPage.Idea(band.id, ideaId)) }
            }

            is DPage.Idea -> {
                val band = data.bands.firstOrNull { it.id == page.bandId }
                val idea = band?.let { Ideas.merge(it, me).firstOrNull { d -> d.id == page.ideaId } }
                if (band == null || idea == null) {
                    LaunchedEffect(Unit) { back() }
                    return@body
                }
                IdeaScreen(app, band, me, idea, canDelete = idea.creatorId == me.id || me.pub in band.admins, onBack = ::back)
            }

            is DPage.Demo -> {
                val band = data.bands.firstOrNull { it.id == page.bandId }
                val demo = band?.let { Demos.merge(it, me).firstOrNull { d -> d.id == page.demoId } }
                if (band == null || demo == null) {
                    LaunchedEffect(Unit) { back() }
                    return@body
                }
                DemoScreen(app, band, me, demo, ::back) { sheet -> go(DPage.Sheet(band.id, demo.id, sheet)) }
            }

            is DPage.Sheet -> {
                val band = data.bands.firstOrNull { it.id == page.bandId }
                val demo = band?.let { Demos.merge(it, me).firstOrNull { d -> d.id == page.demoId } }
                if (band == null || demo == null) {
                    LaunchedEffect(Unit) { back() }
                    return@body
                }
                SheetScreen(app, band, demo, page.sheet, ::back) { other ->
                    stack[stack.lastIndex] = DPage.Sheet(band.id, demo.id, other)
                }
            }
        }
    }

    data.notice?.let { text ->
        AlertDialog(
            onDismissRequest = { app.store.update { it.copy(notice = null) } },
            text = { Text(text) },
            confirmButton = { TextButton(onClick = { app.store.update { it.copy(notice = null) } }) { Text("OK") } },
        )
    }

    DesktopUpdateDialogs()

    if (dropped.isNotEmpty()) {
        val band = dropBand
        if (band == null) {
            AlertDialog(
                onDismissRequest = { dropped = emptyList() },
                text = { Text("Öffne zuerst die Demos einer Band und ziehe die Datei dann ins Fenster.") },
                confirmButton = { TextButton(onClick = { dropped = emptyList() }) { Text("OK") } },
            )
        } else {
            DropDialog(app, band, me.id, dropped, preselected = dropDemo) { dropped = emptyList() }
        }
    }

    val body: @Composable () -> Unit = {
        KeepScroll(stack, isForm = { it is DPage.Profile || it is DPage.Join }) { pageContent() }
    }

    CompositionLocalProvider(LocalFolds provides remember { Folds(app::fold, app::setFold) }) {
        AudioHubTicker()
        val top = stack.last()
        val onPlayingSong = ((top as? DPage.Demo)?.demoId ?: (top as? DPage.Idea)?.ideaId) == AudioHub.now?.demoId
        val openPlaying: (NowPlaying) -> Unit = { n ->
            if (!onPlayingSong && data.bands.any { it.id == n.bandId }) {
                val take = takeIdOf(n)
                if (take != null) {
                    if ((top as? DPage.TakePage)?.takeId != take) go(DPage.TakePage(n.bandId, take))
                } else go(if (Ideas.isIdea(n.demoId)) DPage.Idea(n.bandId, n.demoId) else DPage.Demo(n.bandId, n.demoId))
            }
        }
        Box(
            Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).fileDrop { dropped = it },
            contentAlignment = Alignment.TopCenter,
        ) {
            // Responsiv: Seiten füllen das Fenster, Inhalt mittig (Page/responsiveWidth);
            // Leisten unten mittig und nicht zu breit
            Column(Modifier.fillMaxSize()) {
                Box(Modifier.weight(1f)) {
                    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onBackground) { body() }
                }
                Column(Modifier.responsiveWidth()) {
                    UndoHost()
                    TogetherBar(app, data.bands, hidden = top is DPage.Together) { go(DPage.Together(it)) }
                    if (AudioHub.now != null) MiniPlayer(openPlaying)
                }
            }
        }
    }
}

/**
 * Ganze App am PC: Tonspuren irgendwo ins Fenster ziehen → fragen, zu welchem Song der aktuellen Band.
 * Seiten mit eigenem Ziel (eine Spur, Songideen, Profilbild …) nehmen ihre Dateien selbst an.
 */
@Composable
internal fun DropHost(app: AppCore, content: @Composable () -> Unit) {
    val data by app.store.data.collectAsState()
    var dropped by remember { mutableStateOf<List<File>>(emptyList()) }
    val me = data.profile
    val band = data.bands.firstOrNull { it.id == data.currentBand } ?: data.bands.firstOrNull()
    Box(Modifier.fillMaxSize().fileDrop { dropped = it }) { content() }
    if (dropped.isNotEmpty() && band != null && me != null) {
        DropDialog(app, band, me.id, dropped, preselected = io.github.fabiannxt.bandplan.ui.OpenSong.id) { dropped = emptyList() }
    }
}

/** Dateien aus dem Explorer (z. B. ein Ableton-Export) ins Fenster ziehen. */
@Composable
private fun Modifier.fileDrop(onFiles: (List<File>) -> Unit): Modifier =
    dropFiles(listOf("audio/*")) { files -> onFiles(files.map { File(it.uri) }) }

@Composable
private fun StartPage(
    app: AppCore,
    bands: List<Band>,
    onOpen: (Band) -> Unit,
    onJoin: () -> Unit,
    onProfile: () -> Unit,
) {
    var leaving by remember { mutableStateOf<Band?>(null) }
    var full by remember { mutableStateOf(false) }
    Page(title = "BandPlan", onBack = null) {
        if (bands.isEmpty()) {
            Text(
                "Lass dir von einem Bandmitglied eine Einladung schicken (in der App: Start → Einladen) " +
                    "und füge sie hier ein. Danach kannst du Demos hören und hochladen.",
            )
        }
        bands.forEach { band ->
            Card(Modifier.fillMaxWidth().clickable { onOpen(band) }) {
                Row(
                    Modifier.padding(16.dp).fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Avatar(band.title, band.photo, 48.dp)
                    Column(Modifier.weight(1f)) {
                        Text(band.title, style = MaterialTheme.typography.titleMedium)
                        Text("Demos öffnen", style = MaterialTheme.typography.bodySmall)
                    }
                    TextButton(onClick = { leaving = band }) { Text("Verlassen") }
                }
            }
        }
        Button(onClick = onJoin, modifier = Modifier.fillMaxWidth()) { Text("Band beitreten") }
        OutlinedButton(onClick = onProfile, modifier = Modifier.fillMaxWidth()) { Text("Name und Bild") }
        OutlinedButton(onClick = { full = true }, modifier = Modifier.fillMaxWidth()) {
            Text("Ganze App nutzen (Kalender, Setlisten …)")
        }
        OutlinedButton(onClick = { DesktopUpdater.check(manual = true) }, modifier = Modifier.fillMaxWidth()) {
            Text("Nach Updates suchen")
        }
        Text(
            "Tipp: Exportierte Tonspuren (z. B. aus Ableton) einfach ins Fenster ziehen.\n" +
                "Windows-App, Version ${io.github.fabiannxt.bandplan.data.AppConfig.version} – nur Demos (Zweitgerät).",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    if (full) {
        AlertDialog(
            onDismissRequest = { full = false },
            title = { Text("Ganze App nutzen?") },
            text = {
                Text(
                    "Dieser Computer wird ein vollwertiges Mitglied: mit Kalender, Proben, Setlisten und " +
                        "Neuigkeiten. Er zählt dann im Kalender mit. Nur sinnvoll, wenn hier jemand ohne " +
                        "Handy-App mitmacht – nicht für ein Zweitgerät.",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    full = false
                    app.store.update { d -> d.copy(profile = d.profile?.copy(demosOnly = false)) }
                    app.publish()
                }) { Text("Ganze App nutzen") }
            },
            dismissButton = { TextButton(onClick = { full = false }) { Text("Abbrechen") } },
        )
    }
    leaving?.let { band ->
        AlertDialog(
            onDismissRequest = { leaving = null },
            title = { Text("„${band.title}“ verlassen?") },
            text = { Text("Dieser Computer ist dann kein Mitglied mehr. Hochgeladene Demos bleiben erhalten.") },
            confirmButton = {
                TextButton(onClick = {
                    leaving = null
                    app.leave(band)
                    app.store.update { d ->
                        d.copy(bands = d.bands.filterNot { it.id == band.id }, currentBand = d.currentBand.takeIf { it != band.id })
                    }
                }) { Text("Verlassen", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { leaving = null }) { Text("Abbrechen") } },
        )
    }
}

/**
 * Hereingezogene Dateien hochladen: Song wählen (oder neu anlegen), Spur wählen, Notiz.
 * Mehrere Dateien landen als neue Fassungen auf derselben Spur (in der gezogenen Reihenfolge).
 */
@Composable
private fun DropDialog(
    app: AppCore,
    band: Band,
    myId: String,
    files: List<File>,
    preselected: String?,
    onClose: () -> Unit,
) {
    val me = app.store.data.collectAsState().value.profile ?: return
    val demos = remember(band) { Demos.merge(band, me).filter { it.id !in Undo.hidden } }
    /** null = neuer Song */
    var demoId by remember { mutableStateOf(preselected?.takeIf { id -> demos.any { it.id == id } }) }
    var newTitle by remember { mutableStateOf(files.first().nameWithoutExtension.take(60)) }
    val demo = demos.firstOrNull { it.id == demoId }
    var trackId by remember(demoId) { mutableStateOf<String?>(Demos.MIX) }
    var newTrack by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }

    val tracks = demo?.tracks.orEmpty()
    val ok = (demo != null || newTitle.isNotBlank()) && (trackId != null || newTrack.isNotBlank())

    fun upload() {
        if (!ok) return
        onClose()
        val song = demoId ?: app.createDemo(band, newTitle.trim())
        // Frischen Stand der Band holen (der neue Song ist gerade erst angelegt)
        val fresh = app.store.data.value.bands.firstOrNull { it.id == band.id } ?: band
        val track = trackId ?: run {
            val current = Demos.merge(fresh, me).firstOrNull { it.id == song }?.tracks.orEmpty()
            val order = (current.maxOfOrNull { it.order } ?: 0.0) + 1
            val t = TrackDef(newId(), newTrack.trim(), guessIcon(newTrack), order, 0)
            app.saveTrack(fresh, song, t)
            t.id
        }
        val target = app.store.data.value.bands.firstOrNull { it.id == band.id } ?: fresh
        files.forEach { f -> app.uploadTrack(target, song, track, PickedFile(f.path), note) { } }
    }

    AlertDialog(
        onDismissRequest = onClose,
        title = {
            Text(if (files.size == 1) "„${files.first().name}“ hochladen" else "${files.size} Dateien hochladen")
        },
        text = {
            Column(
                Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text("Song", style = MaterialTheme.typography.labelLarge)
                Choice("Neuer Song", demoId == null) { demoId = null }
                if (demoId == null) {
                    OutlinedTextField(
                        value = newTitle,
                        onValueChange = { newTitle = it.take(60) },
                        label = { Text("Name des Songs") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().submitOnEnter(ok) { upload() },
                    )
                }
                demos.forEach { d -> Choice(d.title, demoId == d.id) { demoId = d.id } }
                HorizontalDivider(Modifier.padding(vertical = 8.dp))
                Text("Spur", style = MaterialTheme.typography.labelLarge)
                if (demo == null) {
                    Choice("Gesamt", trackId == Demos.MIX) { trackId = Demos.MIX }
                } else {
                    tracks.forEach { t -> Choice(t.name, trackId == t.id) { trackId = t.id } }
                }
                Choice("Neue Spur", trackId == null) { trackId = null }
                if (trackId == null) {
                    OutlinedTextField(
                        value = newTrack,
                        onValueChange = { newTrack = it.take(40) },
                        label = { Text("Name der Spur, z. B. Gitarre") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().submitOnEnter(ok) { upload() },
                    )
                }
                HorizontalDivider(Modifier.padding(vertical = 8.dp))
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it.take(200) },
                    label = { Text("Notiz (freiwillig)") },
                    placeholder = { Text("z. B. neuer Mix") },
                    modifier = Modifier.fillMaxWidth().submitOnEnter(ok) { upload() },
                )
                Text(
                    "WAV, AIFF und FLAC werden vorher in M4A umgewandelt (kleiner, spielt überall).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(enabled = ok, onClick = ::upload) { Text("Hochladen") }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("Abbrechen") } },
    )
}

/** Symbol für eine neue Spur aus ihrem Namen raten (sonst „Sonstiges“). */
private fun guessIcon(name: String): String {
    val n = name.lowercase()
    return when {
        "bass" in n -> "bass"
        "git" in n -> "guitar"
        "drum" in n || "schlag" in n -> "drums"
        "gesang" in n || "voc" in n || "stimme" in n -> "vocals"
        "key" in n || "piano" in n || "klavier" in n || "synth" in n || "orgel" in n -> "keys"
        "bläser" in n || "horn" in n || "trompete" in n || "sax" in n || "posaune" in n -> "horns"
        else -> "note"
    }
}

@Composable
private fun Choice(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().selectable(selected = selected, onClick = onClick).padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = onClick)
        Text(label)
    }
}

/** Hinweis auf eine neue Windows-Version (Demos- und Voll-Ansicht). */
@Composable
internal fun DesktopUpdateDialogs() {
    // Neue Version der Windows-App (beim Start und stündlich nachgeschaut)
    DesktopUpdater.available?.let { u ->
        AlertDialog(
            onDismissRequest = { if (!DesktopUpdater.busy) DesktopUpdater.later() },
            title = { Text("Version ${u.version} ist da") },
            text = {
                Text(
                    if (DesktopUpdater.busy) "Wird heruntergeladen (${u.sizeMb} MB) … Danach schließt sich BandPlan, " +
                        "aktualisiert sich und öffnet sich wieder. Du bleibst angemeldet."
                    else "Jetzt aktualisieren? BandPlan lädt die neue Version (${u.sizeMb} MB) von GitHub, " +
                        "schließt sich kurz und öffnet sich aktualisiert wieder. Du bleibst angemeldet.",
                )
            },
            confirmButton = {
                TextButton(enabled = !DesktopUpdater.busy, onClick = { DesktopUpdater.install(u) }) {
                    Text("Jetzt aktualisieren")
                }
            },
            dismissButton = {
                TextButton(enabled = !DesktopUpdater.busy, onClick = { DesktopUpdater.later() }) {
                    Text("Später")
                }
            },
        )
    }
    DesktopUpdater.message?.let { text ->
        AlertDialog(
            onDismissRequest = { DesktopUpdater.message = null },
            text = { Text(text) },
            confirmButton = { TextButton(onClick = { DesktopUpdater.message = null }) { Text("OK") } },
        )
    }
}
