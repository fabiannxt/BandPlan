package io.github.fabiannxt.bandplan.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.ui.graphics.Shape
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.Shapes
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.fabiannxt.bandplan.res.Res
import io.github.fabiannxt.bandplan.res.doto_bold
import io.github.fabiannxt.bandplan.res.space_grotesk_bold
import io.github.fabiannxt.bandplan.res.space_grotesk_medium
import io.github.fabiannxt.bandplan.res.space_grotesk_regular
import io.github.fabiannxt.bandplan.res.space_mono_bold
import io.github.fabiannxt.bandplan.res.space_mono_regular
import org.jetbrains.compose.resources.Font

/*
 * Design „Neu“ – angelehnt an Nothing und Teenage Engineering:
 * hellgraues „Papier“ mit Punktraster, weiße Karten mit großen Rundungen,
 * schwarze Pillen, Punktmatrix-Schrift für Überschriften,
 * kleine Mono-Beschriftungen und genau eine kräftige Signalfarbe.
 *
 * Das alte Design („Klassisch“) steht unverändert in Common.kt
 * und lässt sich in den Einstellungen jederzeit wieder einschalten.
 */

/** true = eines der neuen Designs (Nothing oder TE), false = klassisch. */
val LocalNewDesign = staticCompositionLocalOf { true }

/** true = Teenage-Engineering-Design. */
val LocalTeDesign = staticCompositionLocalOf { true }

val isNewDesign: Boolean @Composable get() = LocalNewDesign.current
val isTeDesign: Boolean @Composable get() = LocalTeDesign.current

/** Eine Signalfarbe für das neue Design. [on]: Schrift auf der Farbe. */
class Signal(
    val id: String,
    val label: String,
    val color: Color,
    val on: Color,
    val dark: Color,
    val darkOn: Color,
)

private val Ink = Color(0xFF111111)
private val Paper = Color(0xFFEAEAE5)

val Signals = listOf(
    Signal("rot", "Rot", Color(0xFFD71921), Color.White, Color(0xFFFF3B3B), Color.Black),
    Signal("orange", "Orange", Color(0xFFFF5F00), Ink, Color(0xFFFF7A2E), Color.Black),
    Signal("gelb", "Gelb", Color(0xFFF2B200), Ink, Color(0xFFFFC72C), Color.Black),
    Signal("blau", "Blau", Color(0xFF1463FF), Color.White, Color(0xFF5B93FF), Color.Black),
    Signal("gruen", "Grün", Color(0xFF00A36C), Ink, Color(0xFF2ED193), Color.Black),
    Signal("mono", "Schwarz-Weiß", Ink, Color.White, Color(0xFFF2F2F2), Color.Black),
)

/** Punktmatrix-Schrift (Doto) für große Überschriften und Zahlen. */
val DotFont: FontFamily @Composable get() = FontFamily(Font(Res.font.doto_bold, FontWeight.Bold))

/** Klare Grotesk-Schrift für Fließtext. */
val GroteskFont: FontFamily @Composable get() = FontFamily(
    Font(Res.font.space_grotesk_regular, FontWeight.Normal),
    Font(Res.font.space_grotesk_medium, FontWeight.Medium),
    Font(Res.font.space_grotesk_medium, FontWeight.SemiBold),
    Font(Res.font.space_grotesk_bold, FontWeight.Bold),
)

/** Mono-Schrift für kleine Beschriftungen wie auf einem Gerät. */
val MonoFont: FontFamily @Composable get() = FontFamily(
    Font(Res.font.space_mono_regular, FontWeight.Normal),
    Font(Res.font.space_mono_bold, FontWeight.Bold),
)

@Composable
internal fun newTypography(): Typography = Typography().let { t ->
    val grotesk = GroteskFont
    val dotFont = DotFont
    val monoFont = MonoFont
    fun TextStyle.g() = copy(fontFamily = grotesk)
    fun TextStyle.dot() = copy(fontFamily = dotFont, fontWeight = FontWeight.Bold)
    fun TextStyle.mono() = copy(fontFamily = monoFont, letterSpacing = 0.8.sp)
    t.copy(
        displayLarge = t.displayLarge.dot(),
        displayMedium = t.displayMedium.dot(),
        displaySmall = t.displaySmall.dot(),
        headlineLarge = t.headlineLarge.dot(),
        headlineMedium = t.headlineMedium.dot(),
        headlineSmall = t.headlineSmall.g().copy(fontWeight = FontWeight.Bold),
        titleLarge = t.titleLarge.dot().copy(fontSize = 24.sp, letterSpacing = 0.5.sp),
        titleMedium = t.titleMedium.g().copy(fontWeight = FontWeight.Bold),
        titleSmall = t.titleSmall.g().copy(fontWeight = FontWeight.Bold),
        bodyLarge = t.bodyLarge.g(),
        bodyMedium = t.bodyMedium.g(),
        bodySmall = t.bodySmall.g(),
        labelLarge = t.labelLarge.g().copy(fontWeight = FontWeight.Bold),
        labelMedium = t.labelMedium.mono(),
        labelSmall = t.labelSmall.mono(),
    )
}

// ───────────────────────── Design „TE“ ─────────────────────────
// Angelehnt an Teenage Engineering (OP-1, EP-133, TP-7): Aluminium-Grau statt Weiß,
// Graphit-Tasten, Orange als Signal, Blau als zweite Tastenfarbe, kleine Ecken,
// technische Mono-Beschriftungen, Haarlinien und Passkreuze im Hintergrund.

private val Graphite = Color(0xFF2B2B2A)
private val Alu = Color(0xFFDCDCD6)
private val AluLight = Color(0xFFE9E9E4)
private val TeBlue = Color(0xFF2E6BE6)

internal fun teScheme(signal: Signal, dark: Boolean) = if (dark) {
    darkColorScheme(
        primary = signal.dark,
        onPrimary = signal.darkOn,
        // Dunkel: Tasten in hellerem Graphit statt grellem Weiß
        primaryContainer = Color(0xFF3A3A37),
        onPrimaryContainer = Color(0xFFF0F0EA),
        secondary = Color(0xFFE6E6E0),
        onSecondary = Color.Black,
        secondaryContainer = Color(0xFF3A3A37),
        onSecondaryContainer = Color(0xFFF0F0EA),
        tertiary = Color(0xFF6B98F2),
        onTertiary = Color.Black,
        tertiaryContainer = Color(0xFF6B98F2),
        onTertiaryContainer = Color.Black,
        background = Color(0xFF121212),
        onBackground = Color(0xFFE6E6E0),
        surface = Color(0xFF121212),
        onSurface = Color(0xFFE6E6E0),
        onSurfaceVariant = Color(0xFFA3A39C),
        surfaceVariant = Color(0xFF262624),
        surfaceContainerLowest = Color(0xFF191918),
        surfaceContainerLow = Color(0xFF1E1E1C),
        surfaceContainer = Color(0xFF21211F),
        surfaceContainerHigh = Color(0xFF242422),
        surfaceContainerHighest = Color(0xFF282826),
        outline = Color(0xFF4A4A46),
        outlineVariant = Color(0xFF30302D),
        inverseSurface = Color(0xFFE6E6E0),
        inverseOnSurface = Color.Black,
    )
} else {
    lightColorScheme(
        primary = signal.color,
        onPrimary = signal.on,
        primaryContainer = Graphite,
        onPrimaryContainer = AluLight,
        secondary = Graphite,
        onSecondary = AluLight,
        secondaryContainer = Graphite,
        onSecondaryContainer = AluLight,
        tertiary = TeBlue,
        onTertiary = Color.White,
        tertiaryContainer = TeBlue,
        onTertiaryContainer = Color.White,
        background = Alu,
        onBackground = Color(0xFF1B1B1B),
        surface = Alu,
        onSurface = Color(0xFF1B1B1B),
        onSurfaceVariant = Color(0xFF52524C),
        surfaceVariant = Color(0xFFCFCFC8),
        surfaceContainerLowest = Color(0xFFEFEFEA),
        surfaceContainerLow = AluLight,
        surfaceContainer = AluLight,
        surfaceContainerHigh = Color(0xFFECECE7),
        surfaceContainerHighest = Color(0xFFEDEDE8),
        outline = Color(0xFF9B9B94),
        outlineVariant = Color(0xFFC2C2BB),
        inverseSurface = Graphite,
        inverseOnSurface = AluLight,
    )
}

@Composable
internal fun teTypography(): Typography = newTypography().let { t ->
    val grotesk = GroteskFont
    val monoFont = MonoFont
    fun TextStyle.g() = copy(fontFamily = grotesk, fontWeight = FontWeight.Bold, letterSpacing = 0.sp)
    t.copy(
        headlineLarge = t.headlineLarge.g(),
        headlineMedium = t.headlineMedium.g(),
        titleLarge = t.titleLarge.g().copy(fontSize = 22.sp),
        labelLarge = t.labelLarge.copy(fontFamily = monoFont, fontWeight = FontWeight.Bold, letterSpacing = 0.5.sp),
    )
}

internal val TeShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(6.dp),
    medium = RoundedCornerShape(10.dp),
    large = RoundedCornerShape(12.dp),
    extraLarge = RoundedCornerShape(16.dp),
)

/** Form der Tasten: TE eckig mit kleinen Rundungen, sonst Pille. */
val buttonShape: Shape @Composable get() = if (isTeDesign) RoundedCornerShape(8.dp) else CircleShape

/** Knopftext immer mittig – auch wenn er zweizeilig umbricht. */
private fun centered(content: @Composable RowScope.() -> Unit): @Composable RowScope.() -> Unit = {
    val scope = this
    androidx.compose.runtime.CompositionLocalProvider(
        androidx.compose.material3.LocalTextStyle provides androidx.compose.material3.LocalTextStyle.current.copy(
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        ),
    ) { scope.content() }
}

// Eigene Knöpfe: gleiche Bedienung wie Material, aber mit der Form des gewählten Designs.

@Composable
fun Button(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = buttonShape,
    colors: ButtonColors = ButtonDefaults.buttonColors(),
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
    content: @Composable RowScope.() -> Unit,
) = androidx.compose.material3.Button(
    onClick = onClick,
    modifier = modifier,
    enabled = enabled,
    shape = shape,
    colors = colors,
    contentPadding = contentPadding,
    content = centered(content),
)

@Composable
fun OutlinedButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = buttonShape,
    colors: ButtonColors = ButtonDefaults.outlinedButtonColors(),
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
    content: @Composable RowScope.() -> Unit,
) = androidx.compose.material3.OutlinedButton(
    onClick = onClick,
    modifier = modifier,
    enabled = enabled,
    shape = shape,
    colors = colors,
    border = if (isTeDesign) {
        BorderStroke(1.5.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = if (enabled) 0.8f else 0.25f))
    } else {
        ButtonDefaults.outlinedButtonBorder(enabled)
    },
    contentPadding = contentPadding,
    content = centered(content),
)

@Composable
fun FilledTonalButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = buttonShape,
    colors: ButtonColors = ButtonDefaults.filledTonalButtonColors(),
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
    content: @Composable RowScope.() -> Unit,
) = androidx.compose.material3.FilledTonalButton(
    onClick = onClick,
    modifier = modifier,
    enabled = enabled,
    shape = shape,
    colors = colors,
    contentPadding = contentPadding,
    content = centered(content),
)

/**
 * Große Taste wie auf einem TE-Gerät: Nummer oben links, Symbol oben rechts,
 * groß eine Zahl in Punktmatrix-Schrift, darunter der Name.
 */
@Composable
fun KeyTile(
    index: String,
    label: String,
    icon: ImageVector,
    value: String,
    unit: String,
    color: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    if (!isTeDesign) {
        // Klassisch: Karte, Symbol und Text mittig, normale Schrift
        androidx.compose.material3.ElevatedCard(onClick = onClick, modifier = modifier.aspectRatio(0.95f)) {
            Column(
                Modifier.fillMaxSize().padding(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Box(
                    Modifier.size(48.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.size(26.dp))
                }
                if (value.isNotEmpty()) {
                    Text("$value ${sentenceCase(unit)}", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 6.dp), maxLines = 1)
                }
                Text(
                    sentenceCase(label),
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
        return
    }
    Surface(
        onClick = onClick,
        color = color,
        contentColor = contentColor,
        shape = MaterialTheme.shapes.medium,
        modifier = modifier.aspectRatio(0.82f),
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(index, style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f))
                if (value.isNotEmpty()) Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp))
            }
            Column {
                // Ohne Zahl: großes Symbol statt der Anzeige
                if (value.isEmpty()) {
                    Icon(icon, contentDescription = null, modifier = Modifier.size(34.dp).padding(bottom = 4.dp))
                } else Row(verticalAlignment = Alignment.Bottom) {
                    Text(value, style = MaterialTheme.typography.displaySmall, maxLines = 1)
                    Text(
                        " $unit",
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(bottom = 6.dp),
                        maxLines = 1,
                    )
                }
                Text(
                    label.uppercase(),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                )
            }
        }
    }
}

/** Feines Punktraster im Hintergrund (nur im neuen Design). */
@Composable
fun Modifier.dotGrid(): Modifier {
    if (!isNewDesign) return this
    if (isTeDesign) {
        val mark = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.13f)
        return drawBehind {
            val step = 32.dp.toPx()
            val arm = 3.dp.toPx()
            val w = 1.dp.toPx()
            var y = step / 2
            while (y < size.height) {
                var x = step / 2
                while (x < size.width) {
                    drawLine(mark, Offset(x - arm, y), Offset(x + arm, y), w)
                    drawLine(mark, Offset(x, y - arm), Offset(x, y + arm), w)
                    x += step
                }
                y += step
            }
        }
    }
    val dot = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f)
    return drawBehind {
        val step = 18.dp.toPx()
        val r = 1.dp.toPx()
        var y = step / 2
        while (y < size.height) {
            var x = step / 2
            while (x < size.width) {
                drawCircle(dot, r, Offset(x, y))
                x += step
            }
            y += step
        }
    }
}

/** Runder Rahmen um Symbole in der Titelleiste (nur im neuen Design). */
@Composable
fun Modifier.roundOutline(): Modifier =
    if (!isNewDesign) this
    else {
        val shape = if (isTeDesign) RoundedCornerShape(10.dp) else CircleShape
        this
            .size(44.dp)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerLowest)
            .border(
                if (isTeDesign) 1.5.dp else 1.dp,
                if (isTeDesign) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.outlineVariant,
                shape,
            )
    }

/** Ein Eintrag der unteren Leiste. */
class NavTab(val label: String, val icon: ImageVector, val badge: Int = 0)

/**
 * Schwebende Leiste unten (neues Design): schwarze Pille,
 * der gewählte Reiter leuchtet in der Signalfarbe und zeigt seinen Namen.
 */
@Composable
fun BottomNav(tabs: List<NavTab>, selected: Int, modifier: Modifier = Modifier, onSelect: (Int) -> Unit) {
    val c = MaterialTheme.colorScheme
    if (!isNewDesign) {
        // Klassisch: Material-Navigationsleiste mit Beschriftung unter jedem Symbol
        androidx.compose.material3.NavigationBar(modifier, windowInsets = androidx.compose.foundation.layout.WindowInsets(0)) {
            tabs.forEachIndexed { i, tab ->
                NavigationBarItem(
                    selected = i == selected,
                    onClick = { onSelect(i) },
                    icon = {
                        BadgedBox(badge = { if (tab.badge > 0) Badge { Text("${tab.badge}") } }) {
                            Icon(tab.icon, contentDescription = tab.label)
                        }
                    },
                    label = { Text(tab.label, maxLines = 1) },
                )
            }
        }
        return
    }
    val outer = if (isTeDesign) RoundedCornerShape(14.dp) else CircleShape
    val inner = if (isTeDesign) RoundedCornerShape(9.dp) else CircleShape
    // Volle Breite mit gleichem Rand wie die Abspiel-Leiste darüber
    Box(modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp), contentAlignment = Alignment.Center) {
        Surface(color = c.inverseSurface, contentColor = c.inverseOnSurface, shape = outer, modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                tabs.forEachIndexed { i, tab ->
                    val on = i == selected
                    Row(
                        modifier = Modifier
                            .height(48.dp)
                            .clip(inner)
                            .background(if (on) c.primary else Color.Transparent)
                            .clickable { onSelect(i) }
                            .padding(horizontal = if (on) 16.dp else 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        BadgedBox(badge = { if (tab.badge > 0) Badge { Text("${tab.badge}") } }) {
                            Icon(
                                tab.icon,
                                contentDescription = tab.label,
                                tint = if (on) c.onPrimary else c.inverseOnSurface.copy(alpha = 0.75f),
                                modifier = Modifier.size(22.dp),
                            )
                        }
                        if (on) {
                            Text(
                                tab.label.uppercase(),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = c.onPrimary,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Kleiner Punkt in der Signalfarbe vor Abschnittstiteln (Nothing-Stil). */
@Composable
fun SignalDot() {
    Box(
        Modifier
            .padding(end = 8.dp)
            .size(7.dp)
            .clip(if (isTeDesign) RoundedCornerShape(1.dp) else CircleShape)
            .background(MaterialTheme.colorScheme.primary),
    )
}

/** Kleines Etikett mit Rahmen (oder gefüllt), Mono-Schrift – wie ein Aufkleber am Gerät. */
@Composable
fun TeTag(text: String, color: Color, filled: Boolean = false, onFill: Color = color) {
    if (!isTeDesign) {
        // Klassisch: runde Pille, normale Groß-/Kleinschreibung, Fläche statt Rahmen
        val c = MaterialTheme.colorScheme
        Surface(
            color = if (filled) c.primary else c.secondaryContainer,
            contentColor = if (filled) c.onPrimary else c.onSecondaryContainer,
            shape = CircleShape,
        ) {
            Text(
                sentenceCase(text),
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
            )
        }
        return
    }
    val shape = RoundedCornerShape(4.dp)
    Text(
        text,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.Bold,
        color = if (filled) onFill else color,
        maxLines = 1,
        modifier = Modifier
            .clip(shape)
            .then(if (filled) Modifier.background(color) else Modifier.border(1.dp, color.copy(alpha = 0.6f), shape))
            .padding(horizontal = 6.dp, vertical = 2.dp),
    )
}

/** „3 NEU“ → „3 neu“, „ZÄHLT NICHT“ → „Zählt nicht“ (klassisches Design ohne Großbuchstaben-Etiketten). */
fun sentenceCase(text: String): String {
    if (text.any { it.isLowerCase() }) return text
    val low = text.lowercase()
    val i = low.indexOfFirst { it.isLetter() }
    return if (i < 0) low else low.substring(0, i) + low[i].uppercase() + low.substring(i + 1)
}

/**
 * Pegel aus einzelnen Segmenten (wie eine LED-Kette): [filled] von [total] leuchten.
 * [colors]: Farbe je Segment, sonst die Signalfarbe.
 */
@Composable
fun SegmentMeter(
    filled: Int,
    total: Int,
    modifier: Modifier = Modifier,
    colors: List<Color>? = null,
    height: androidx.compose.ui.unit.Dp = 14.dp,
) {
    val c = MaterialTheme.colorScheme
    if (!isTeDesign && colors == null) {
        // Klassisch: durchgehender runder Fortschrittsbalken
        androidx.compose.material3.LinearProgressIndicator(
            progress = { if (total > 0) filled.toFloat() / total else 0f },
            modifier = modifier.fillMaxWidth().height(height / 2).clip(CircleShape),
        )
        return
    }
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        repeat(total) { i ->
            val col = colors?.getOrNull(i) ?: c.primary
            // Durchsichtige Farbe = Segment aus
            val on = i < filled && col != Color.Transparent
            Box(
                Modifier
                    .weight(1f)
                    .height(height)
                    .clip(RoundedCornerShape(3.dp))
                    .then(
                        if (on) Modifier.background(col)
                        else Modifier.border(1.dp, c.outline, RoundedCornerShape(3.dp)),
                    ),
            )
        }
    }
}

/** Tastenfarben im TE-Stil, reihum: Orange, Blau, Graphit. */
@Composable
fun teKeyColors(): List<Pair<Color, Color>> {
    val c = MaterialTheme.colorScheme
    return listOf(c.primary to c.onPrimary, c.tertiary to c.onTertiary, c.secondaryContainer to c.onSecondaryContainer)
}

/**
 * Umschalter für eine Auswahl (z. B. Tag / Woche / Monat).
 * Klassisch: Material-Segmente wie bisher. Neue Designs: Wahlschalter wie an einem
 * Gerät – eine Leiste mit Tasten, die gewählte leuchtet in der Signalfarbe mit „LED“.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun ModeSwitch(options: List<String>, selected: Int, modifier: Modifier = Modifier, onSelect: (Int) -> Unit) {
    if (!isNewDesign) {
        androidx.compose.material3.SingleChoiceSegmentedButtonRow(modifier.fillMaxWidth()) {
            options.forEachIndexed { i, label ->
                SegmentedButton(
                    selected = i == selected,
                    onClick = { onSelect(i) },
                    shape = androidx.compose.material3.SegmentedButtonDefaults.itemShape(i, options.size),
                ) { Text(label) }
            }
        }
        return
    }
    val c = MaterialTheme.colorScheme
    val te = isTeDesign
    val outer = if (te) RoundedCornerShape(10.dp) else CircleShape
    val inner = if (te) RoundedCornerShape(7.dp) else CircleShape
    Row(
        modifier
            .fillMaxWidth()
            .clip(outer)
            .background(c.surfaceContainerLow)
            .border(1.dp, c.outlineVariant, outer)
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        options.forEachIndexed { i, label ->
            val on = i == selected
            Row(
                Modifier
                    .weight(1f)
                    .height(40.dp)
                    .clip(inner)
                    .background(if (on) c.primary else Color.Transparent)
                    .clickable { onSelect(i) },
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // kleine „LED“: leuchtet bei der gewählten Taste
                Box(
                    Modifier
                        .padding(end = 6.dp)
                        .size(6.dp)
                        .clip(if (te) RoundedCornerShape(1.dp) else CircleShape)
                        .background(if (on) c.onPrimary else c.outline),
                )
                Text(
                    label.uppercase(),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (on) c.onPrimary else c.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
    }
}
