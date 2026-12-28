package io.github.fabiannxt.bandplan.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.fabiannxt.bandplan.data.BleedFx
import io.github.fabiannxt.bandplan.data.CompFx
import io.github.fabiannxt.bandplan.data.EqFx
import io.github.fabiannxt.bandplan.data.GateFx
import io.github.fabiannxt.bandplan.data.LowCutFx
import io.github.fabiannxt.bandplan.data.TrackFx
import io.github.fabiannxt.bandplan.together.FxAdvice
import kotlin.math.round

/*
 * „Klang“ einer Spur (gewünscht 28.12.2026): Fenster von unten mit fünf Werkzeugen. Jedes ist eine Karte mit Schalter;
 * es ist immer nur eine aufgeklappt, die anderen zeigen ihre Werte in Kurzform – so bleibt es übersichtlich.
 */

/** Knopf „Klang“ in der Spurzeile; gefüllt mit Anzahl, wenn Werkzeuge an sind */
@Composable
internal fun SoundPill(active: Int, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(if (isTeDesign) 6.dp else 14.dp)
    Box(Modifier.width(92.dp).clickable(onClick = onClick).padding(end = 14.dp, top = 4.dp, bottom = 4.dp)) {
        Text(
            if (active > 0) "Klang · $active" else "Klang",
            style = MaterialTheme.typography.labelMedium,
            color = if (active > 0) c.onPrimary else c.onSurface,
            textAlign = TextAlign.Center,
            maxLines = 1,
            modifier = Modifier.fillMaxWidth().clip(shape)
                .then(if (active > 0) Modifier.background(c.primary) else Modifier.border(1.dp, c.outline, shape))
                .padding(vertical = 4.dp),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SoundSheet(mixer: MixPlayer, ch: MixPlayer.Channel, onClose: () -> Unit) {
    fun close() {
        // Der Vergleich gilt nur, solange das Fenster offen ist
        ch.original = false
        mixer.applyFx()
        mixer.remember()
        onClose()
    }
    ModalBottomSheet(onDismissRequest = ::close, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        SoundPanel(mixer, ch, Modifier.navigationBarsPadding())
    }
}

@Composable
internal fun SoundPanel(mixer: MixPlayer, ch: MixPlayer.Channel, modifier: Modifier = Modifier, startOpen: Int = -1) {
    val c = MaterialTheme.colorScheme
    val fx = ch.fx
    fun set(next: TrackFx) {
        ch.fx = next
        mixer.applyFx()
    }
    val done = { mixer.remember() }
    /** Aufgeklapptes Werkzeug */
    var open by remember(ch) { mutableStateOf(startOpen) }
    @Composable
    fun tool(no: Int, title: String, what: String, short: String, on: Boolean, toggle: (Boolean) -> TrackFx, content: @Composable () -> Unit) =
        FxCard(title, if (on && open != no) short else what, on, open == no, onOpen = { open = if (open == no) -1 else no }, onToggle = {
            set(toggle(it))
            done()
            // Einschalten klappt auf, Ausschalten zu
            if (it) open = no else if (open == no) open = -1
        }, content)
    Column(
        modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Klang · ${FxAdvice.nameOf(ch.name)}", style = MaterialTheme.typography.labelLarge, color = c.onSurfaceVariant)
                Text(ch.name, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            FilterChip(
                selected = ch.solo,
                onClick = { ch.solo = !ch.solo; mixer.applyVolumes() },
                label = { Text("Solo") },
            )
            IconButton(onClick = { mixer.toggle() }) {
                Icon(if (mixer.paused) Icons.Default.PlayArrow else Instruments.Pause, contentDescription = if (mixer.paused) "Abspielen" else "Pause")
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Button(
                onClick = {
                    set(FxAdvice.forTrack(ch.name, ch.envelope).copy(bleed = fx.bleed))
                    done()
                    open = -1
                },
                enabled = ch.envelope != null, modifier = Modifier.weight(1f),
            ) { Text("Vorschlag") }
            FilterChip(
                selected = ch.original, enabled = fx.active > 0,
                onClick = { ch.original = !ch.original; mixer.applyFx() },
                label = { Text("Original hören") },
            )
        }

        tool(0, "Tiefen-Filter", "Entfernt Brummen und Trittschall", "Alles unter ${fx.lowCut.hz.toInt()} Hz weg", fx.lowCut.on, { fx.copy(lowCut = fx.lowCut.copy(on = it)) }) {
            FxSlider("Alles weg unter", "${fx.lowCut.hz.toInt()} Hz", fx.lowCut.hz, 30f..300f, 5f, LowCutFx().hz, done) { set(fx.copy(lowCut = fx.lowCut.copy(hz = it))) }
        }
        tool(1, "Hintergrund absenken", "Macht Spielpausen leiser", "Unter ${minus(fx.gate.limit)} dB um ${fx.gate.cut.toInt()} dB leiser", fx.gate.on, { fx.copy(gate = fx.gate.copy(on = it)) }) {
            GateMeter(mixer, ch)
            FxSlider("Grenze", "${minus(fx.gate.limit)} dB", fx.gate.limit, -70f..-10f, 1f, FxAdvice.gateLimit(ch.envelope) ?: GateFx().limit, done) { set(fx.copy(gate = fx.gate.copy(limit = it))) }
            FxSlider("Darunter leiser um", "${fx.gate.cut.toInt()} dB", fx.gate.cut, 3f..40f, 1f, GateFx().cut, done) { set(fx.copy(gate = fx.gate.copy(cut = it))) }
        }
        tool(
            2, "Übersprechen mindern", "Macht andere Instrumente auf dieser Spur leiser",
            if (mixer.bleedBusy) "Spuren werden verglichen …" else "Stärke ${(fx.bleed.amount * 100).toInt()} %", fx.bleed.on, { fx.copy(bleed = fx.bleed.copy(on = it)) },
        ) {
            when {
                mixer.channels.size < 2 -> Hint("Dafür braucht es mindestens zwei Spuren.")
                mixer.bleedFailed -> Hint("Die Spuren konnten nicht verglichen werden.")
                mixer.bleedBusy -> Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                    Text("  Spuren werden verglichen …", style = MaterialTheme.typography.bodySmall)
                }
            }
            FxSlider("Stärke", "${(fx.bleed.amount * 100).toInt()} %", fx.bleed.amount * 100, 10f..100f, 5f, BleedFx().amount * 100, done) { set(fx.copy(bleed = fx.bleed.copy(amount = it / 100))) }
            Hint("Klingt es künstlich, nimm weniger.")
        }
        fun signed(v: Float) = (if (v > 0) "+" else "") + minus(v)
        tool(
            3, "Klangregler", "Bässe, Mitten und Höhen", "Bässe ${signed(fx.eq.low)} · Mitten ${signed(fx.eq.mid)} · Höhen ${signed(fx.eq.high)} dB",
            fx.eq.on, { fx.copy(eq = fx.eq.copy(on = it)) },
        ) {
            @Composable
            fun band(name: String, v: Float, change: (Float) -> EqFx) =
                FxSlider(name, signed(v) + " dB", v, -12f..12f, 1f, 0f, done) { set(fx.copy(eq = change(it))) }
            band("Bässe", fx.eq.low) { fx.eq.copy(low = it) }
            band("Mitten", fx.eq.mid) { fx.eq.copy(mid = it) }
            band("Höhen", fx.eq.high) { fx.eq.copy(high = it) }
        }
        val ratio = "${fx.comp.ratio.toString().removeSuffix(".0").replace('.', ',')} : 1"
        tool(
            4, "Gleichmäßiger", "Gleicht laute und leise Stellen an (Kompressor)", "Ab ${minus(fx.comp.limit)} dB · Stärke $ratio",
            fx.comp.on, { fx.copy(comp = fx.comp.copy(on = it)) },
        ) {
            FxSlider("Greift ab", "${minus(fx.comp.limit)} dB", fx.comp.limit, -45f..-3f, 1f, CompFx().limit, done) { set(fx.copy(comp = fx.comp.copy(limit = it))) }
            FxSlider("Stärke", ratio, fx.comp.ratio, 1.5f..10f, 0.5f, CompFx().ratio, done) { set(fx.copy(comp = fx.comp.copy(ratio = it))) }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Hint("Wert antippen = zurücksetzen. Die Aufnahme selbst bleibt unverändert.", Modifier.weight(1f))
            TextButton(onClick = { ch.original = false; set(TrackFx()); done() }, enabled = fx != TrackFx()) { Text("Alles aus") }
        }
    }
}

@Composable
private fun Hint(text: String, modifier: Modifier = Modifier) =
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = modifier)

/** Ein Werkzeug: Name, Erklärung oder Kurzfassung, Schalter; Antippen klappt die Regler auf */
@Composable
private fun FxCard(
    title: String, text: String, on: Boolean, open: Boolean, onOpen: () -> Unit, onToggle: (Boolean) -> Unit, content: @Composable () -> Unit,
) {
    val c = MaterialTheme.colorScheme
    Surface(
        color = if (on) c.surfaceContainerHigh else c.surfaceContainerLow, contentColor = c.onSurface,
        shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth(),
    ) {
        Column {
            Row(
                Modifier.fillMaxWidth().clickable { if (on) onOpen() else onToggle(true) }.padding(start = 14.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f).padding(end = 12.dp)) {
                    Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Text(text, style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
                }
                if (on) Icon(
                    if (open) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                    contentDescription = if (open) "Regler ausblenden" else "Regler zeigen", tint = c.onSurfaceVariant,
                    modifier = Modifier.padding(end = 10.dp),
                )
                Switch(checked = on, onCheckedChange = onToggle)
            }
            AnimatedVisibility(on && open) {
                Column(Modifier.padding(start = 14.dp, end = 14.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) { content() }
            }
        }
    }
}

/** Beschrifteter Regler; der Wert rechts setzt beim Antippen auf [normal] zurück */
@Composable
private fun FxSlider(
    name: String, text: String, value: Float, range: ClosedFloatingPointRange<Float>, step: Float, normal: Float,
    onDone: () -> Unit, onChange: (Float) -> Unit,
) {
    val c = MaterialTheme.colorScheme
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(name, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Text(
            text, style = MaterialTheme.typography.labelLarge, color = c.primary,
            modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable { onChange(normal); onDone() }.padding(horizontal = 8.dp, vertical = 6.dp),
        )
    }
    Slider(
        value = value.coerceIn(range), onValueChange = { onChange(round(it / step) * step) }, onValueChangeFinished = onDone,
        valueRange = range, modifier = with(SwipeGuard) { Modifier.fillMaxWidth().height(32.dp).blocksPageSwipe() },
    )
}

/** Pegel der Aufnahme mit der eingestellten Grenze als Strich: links davon wird abgesenkt */
@Composable
private fun GateMeter(mixer: MixPlayer, ch: MixPlayer.Channel) {
    val c = MaterialTheme.colorScheme
    var level by remember { mutableStateOf(0f) }
    LaunchedEffect(mixer.paused, ch) {
        while (!mixer.paused) {
            level = mixer.level(mixer.channels.indexOf(ch), input = true)
            kotlinx.coroutines.delay(60)
        }
        level = 0f
    }
    fun part(db: Float) = ((db + 72) / 72).coerceIn(0f, 1f)
    val now = if (level <= 0f) -99f else 20 * kotlin.math.log10(level)
    val open = now >= ch.fx.gate.limit
    BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 4.dp).height(22.dp), contentAlignment = Alignment.CenterStart) {
        Box(Modifier.fillMaxWidth().height(12.dp).clip(RoundedCornerShape(6.dp)).background(c.outlineVariant)) {
            Box(Modifier.fillMaxWidth(part(now)).height(12.dp).background(if (open) c.primary else c.onSurfaceVariant))
        }
        Box(Modifier.offset(x = maxWidth * part(ch.fx.gate.limit) - 1.dp).width(3.dp).height(22.dp).background(c.onSurface))
    }
    Hint(
        if (mixer.paused) "Abspielen, dann siehst du hier den Pegel. Der Strich ist die Grenze."
        else if (open) "Über der Grenze: normal zu hören" else "Unter der Grenze: wird abgesenkt",
    )
}
