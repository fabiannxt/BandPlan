package io.github.fabiannxt.bandplan.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.fabiannxt.bandplan.data.Band
import io.github.fabiannxt.bandplan.data.Crypto
import io.github.fabiannxt.bandplan.data.DbServer
import io.github.fabiannxt.bandplan.data.OpenResult
import io.github.fabiannxt.bandplan.data.OwnServer
import io.github.fabiannxt.bandplan.data.Role

/**
 * Band gründen: auf der BandPlan-Datenbank (mit Code) oder auf einer eigenen (seit 0.18.0).
 *
 * Die Auswahl „Eigene Datenbank“ ist vorerst ausgeblendet ([OWN_DB_UI] = false, 23.12.2026,
 * gewünscht). Der ganze Code dahinter bleibt stehen; zum Wiedereinschalten genügt der Schalter.
 */
private const val OWN_DB_UI = false

@Composable
fun CreateBandScreen(
    app: UiActions,
    onBack: () -> Unit,
    /** Paar gründen (gewünscht 28.12.2026) */
    onCreatePair: (name: String, key: String, server: DbServer?, partner: String) -> Unit = { _, _, _, _ -> },
    onCreate: (name: String, key: String, server: DbServer?) -> Unit,
) {
    var pair by rememberSaveable { mutableStateOf(false) }
    var partner by rememberSaveable { mutableStateOf("") }
    val myName = app.store.data.value.profile?.name.orEmpty()
    var name by rememberSaveable { mutableStateOf("") }
    // Bleibt bei einem zweiten Versuch gleich: Ein schon eingelöster Code gilt dann weiter
    val key = rememberSaveable { Crypto.newKey() }
    var own by rememberSaveable { mutableStateOf(false) }
    var askCode by rememberSaveable { mutableStateOf(false) }
    var code by rememberSaveable { mutableStateOf("") }
    var url by rememberSaveable { mutableStateOf("") }
    var dbKey by rememberSaveable { mutableStateOf("") }
    var problem by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    /** Fertig geprüft (kommt aus dem Hintergrund) → Band anlegen */
    var ready by remember { mutableStateOf(false) }
    val server = if (own) OwnServer.of(url, dbKey) else null
    val c = MaterialTheme.colorScheme

    LaunchedEffect(ready) {
        if (!ready) return@LaunchedEffect
        if (pair) onCreatePair(name.trim().ifEmpty { "$myName & ${partner.trim()}".take(40) }, key, server, partner.trim())
        else onCreate(name.trim(), key, server)
    }

    val canCreate = (if (pair) partner.isNotBlank() else name.isNotBlank()) && !busy && !ready && (if (own) server != null else !askCode || code.isNotBlank())
    fun create() {
        if (!canCreate) return
        problem = null
        busy = true
        if (server != null) {
            app.checkServer(server) { p ->
                problem = p
                ready = p == null
                busy = false
            }
        } else {
            app.openRoom(Crypto.roomId(key), code.takeIf { askCode }) { r ->
                when (r) {
                    OpenResult.OK -> ready = true
                    OpenResult.NEEDS_CODE -> askCode = true
                    OpenResult.WRONG_CODE -> problem = "Der Code stimmt nicht, ist abgelaufen oder wurde schon benutzt."
                    OpenResult.FAILED -> problem = "Zum Gründen braucht BandPlan kurz Internet. Bitte gleich noch einmal versuchen."
                }
                busy = false
            }
        }
    }

    Page(
        if (pair) "Neues Paar" else "Neue Band", onBack,
        actions = {
            InfoButton(
                "Wo liegen die Daten?",
                "Die Band wird über die BandPlan-Datenbank abgeglichen. Alles darin ist verschlüsselt, lesen kann es " +
                    "nur deine Band.\n\nDamit der Platz reicht, brauchst du zum Gründen einen Gründungscode. Er gilt " +
                    "für eine Band und 7 Tage." +
                    if (OWN_DB_UI) "\n\nEigene Datenbank: ein kostenloses Projekt bei Supabase, nur für deine Band. " +
                        "Die anderen merken davon nichts, die Angaben stecken in der Einladung." else "",
            )
        },
    ) {
        ModeSwitch(listOf("Band", "Paar"), if (pair) 1 else 0) { if (!busy) pair = it == 1 }
        if (pair) {
            Text(
                "Für zwei: gemeinsame Playlists und die Musik-Schnittmenge, ohne Kalender, Proben und Demos. BandPlan braucht " +
                    "nur eine Person von euch – beide verbinden ihr Spotify oder TIDAL auf diesem Gerät.",
                style = MaterialTheme.typography.bodyMedium,
            )
            Text("Person 1: $myName (du, aus deinem Profil)", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            OutlinedTextField(
                value = partner,
                onValueChange = { partner = it.take(30) },
                label = { Text("Person 2: Name") },
                singleLine = true,
                enabled = !busy,
                modifier = Modifier.fillMaxWidth().submitOnEnter(canCreate) { create() },
            )
        }
        OutlinedTextField(
            value = name,
            onValueChange = { name = it.take(40) },
            label = { Text(if (pair) "Name des Paars (freiwillig)" else "Name der Band") },
            singleLine = true,
            enabled = !busy,
            modifier = Modifier.fillMaxWidth().submitOnEnter(canCreate) { create() },
        )
        if (OWN_DB_UI) {
            Text("Wo sollen die Daten liegen?", style = MaterialTheme.typography.labelLarge)
            Choice("BandPlan-Datenbank", "Nichts einzurichten, aber nur mit Gründungscode", !own, !busy) { own = false; problem = null }
            Choice("Eigene Datenbank", "Kostenlos bei Supabase, einmal etwa 10 Minuten einrichten", own, !busy) { own = true; problem = null }
        }

        if (!own && askCode) {
            Text(
                "Zum Gründen brauchst du einen Gründungscode. Frag die Person, von der du BandPlan hast – als " +
                    "Gründer erstellt sie ihn unter Einstellungen → Band → „Datenbank“.",
                style = MaterialTheme.typography.bodyMedium,
            )
            OutlinedTextField(
                value = code,
                onValueChange = { code = it.take(40) },
                label = { Text("Gründungscode") },
                placeholder = { Text("XXXX-XXXX-XXXX") },
                singleLine = true,
                enabled = !busy,
                modifier = Modifier.fillMaxWidth().submitOnEnter(canCreate) { create() },
            )
        }
        if (own) {
            SetupStep(
                "1. Projekt anlegen",
                "Auf supabase.com kostenlos anmelden → „New project“. Als Region am besten Frankfurt (Central EU) wählen. " +
                    "Das Datenbank-Passwort brauchst du für BandPlan nicht.",
            )
            SetupStep(
                "2. Datenbank einrichten",
                "Skript kopieren, im Projekt links „SQL Editor“ öffnen, einfügen und auf „Run“ tippen. Fragt Supabase nach, " +
                    "bestätigen: Das Skript legt nur an, was BandPlan braucht.",
            ) { CopyScriptButton() }
            SetupStep(
                "3. Verbinden",
                "Adresse: „Project URL“ oder einfach die Adresse der Projektseite aus dem Browser. Schlüssel: „Project " +
                    "Settings“ → „API Keys“ → „Publishable key“ (beginnt mit sb_publishable_).",
            ) {
                val badUrl = url.isNotBlank() && OwnServer.url(url) == null
                val secret = OwnServer.isSecretKey(dbKey)
                val badKey = dbKey.isNotBlank() && !OwnServer.isPublicKey(dbKey)
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it.trim().take(300) },
                    label = { Text("Adresse des Projekts") },
                    placeholder = { Text("https://….supabase.co") },
                    singleLine = true,
                    enabled = !busy,
                    isError = badUrl,
                    supportingText = if (badUrl) { { Text("Das ist keine Supabase-Adresse.") } } else null,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = dbKey,
                    onValueChange = { dbKey = it.trim().take(1000) },
                    label = { Text("Öffentlicher Schlüssel") },
                    singleLine = true,
                    enabled = !busy,
                    isError = badKey,
                    supportingText = when {
                        secret -> { { Text("Das ist der geheime Schlüssel. Den darf niemand bekommen – bitte den „Publishable key“ nehmen.") } }
                        badKey -> { { Text("Das ist kein öffentlicher Supabase-Schlüssel.") } }
                        !badUrl && url.isNotBlank() && dbKey.isNotBlank() && server == null -> {
                            { Text("Dieser Schlüssel gehört zu einem anderen Projekt.") }
                        }
                        else -> null
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Text(
                "Gut zu wissen: Kostenlose Projekte pausieren nach einer Woche ohne Nutzung. Dann startest du sie auf " +
                    "supabase.com mit einem Klick wieder.",
                style = MaterialTheme.typography.bodySmall,
                color = c.onSurfaceVariant,
            )
        }
        problem?.let { Text(it, color = c.error) }
        Button(onClick = ::create, enabled = canCreate, modifier = Modifier.fillMaxWidth()) {
            Text(if (busy) "Moment …" else if (own) "Verbindung testen und gründen" else "Gründen")
        }
    }
}

@Composable
private fun Choice(title: String, text: String, selected: Boolean, enabled: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).clickable(enabled = enabled, onClick = onClick).padding(end = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = onClick, enabled = enabled)
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.Medium)
            Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun SetupStep(title: String, text: String, content: @Composable () -> Unit = {}) {
    Card(colors = CardDefaults.cardColors(MaterialTheme.colorScheme.surfaceContainerLow), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, fontWeight = FontWeight.Bold)
            Text(text, style = MaterialTheme.typography.bodyMedium)
            content()
        }
    }
}

@Composable
private fun CopyScriptButton() {
    val clipboard = LocalClipboardManager.current
    var copied by remember { mutableStateOf(false) }
    OutlinedButton(
        onClick = { clipboard.setText(AnnotatedString(OwnServer.SETUP_SQL)); copied = true },
        modifier = Modifier.fillMaxWidth(),
    ) { Text(if (copied) "✓ Skript kopiert" else "Skript kopieren") }
}

/** Band-Einstellungen → „Datenbank“: Gründungscode erstellen bzw. eigene Datenbank prüfen (nur Gründer). */
@Composable
fun DatabaseSection(app: UiActions, band: Band, myPub: String) {
    if (band.roleOf(myPub) != Role.FOUNDER) return
    val clipboard = LocalClipboardManager.current
    val server = band.server
    if (!foldTitle("Datenbank", "band.database", defaultOpen = false) {
            InfoButton(
                "Datenbank",
                if (server == null) "Diese Band liegt auf der BandPlan-Datenbank. Möchte jemand dort eine neue Band gründen, " +
                    "braucht die Person einen Code von dir. Er gilt für eine Band und 7 Tage. Ohne Code kann sie eine eigene " +
                    "Datenbank nehmen. Gründest du selbst, holt sich BandPlan den Code automatisch."
                else "Diese Band liegt auf einer eigenen Supabase-Datenbank. Hier prüfst du die Verbindung oder kopierst das " +
                    "Einrichtungs-Skript noch einmal, falls eine neue BandPlan-Version es braucht. Vorhandene Daten bleiben dabei erhalten.",
            )
        }
    ) return
    var busy by remember(band.id) { mutableStateOf(false) }
    var code by remember(band.id) { mutableStateOf<String?>(null) }
    var message by remember(band.id) { mutableStateOf<String?>(null) }
    Card(colors = CardDefaults.cardColors(MaterialTheme.colorScheme.surfaceContainerLow), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (server == null) {
                Text("Jemand möchte eine eigene Band auf der BandPlan-Datenbank gründen?", style = MaterialTheme.typography.bodyMedium)
                code?.let { value ->
                    Text(value, style = MaterialTheme.typography.headlineSmall)
                    Text("Gilt 7 Tage und für eine Band.", style = MaterialTheme.typography.bodySmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { clipboard.setText(AnnotatedString(value)); message = "Kopiert." },
                            modifier = Modifier.weight(1f),
                        ) { Text("Kopieren") }
                        OutlinedButton(
                            onClick = {
                                app.shareText(
                                    "Dein Gründungscode für BandPlan: $value\n\nBandPlan → „Band gründen“ → Code eingeben. " +
                                        "Er gilt 7 Tage und für eine Band.",
                                    "Gründungscode teilen",
                                )
                            },
                            modifier = Modifier.weight(1f),
                        ) { Text("Teilen") }
                    }
                }
                Button(
                    onClick = {
                        busy = true
                        message = null
                        app.foundingCode(band) { r ->
                            code = r
                            if (r == null) message = "Das hat nicht geklappt. Entweder fehlt gerade die Verbindung, oder diese Band " +
                                "wurde selbst mit einem Code gegründet und kann keine Codes erstellen."
                            busy = false
                        }
                    },
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(if (busy) "Moment …" else if (code == null) "Gründungscode erstellen" else "Noch einen Code erstellen") }
            } else {
                Text("Eigene Datenbank: ${server.ref}.supabase.co", style = MaterialTheme.typography.bodyMedium)
                Button(
                    onClick = {
                        busy = true
                        message = null
                        app.checkServer(server) { p ->
                            message = p ?: "✓ Alles in Ordnung."
                            busy = false
                        }
                    },
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(if (busy) "Moment …" else "Verbindung prüfen") }
                CopyScriptButton()
            }
            message?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
        }
    }
}
