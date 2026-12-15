package io.github.fabiannxt.bandplan.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material3.Shapes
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
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.fabiannxt.bandplan.R

/*
 * Design „Neu“ – angelehnt an Nothing und Teenage Engineering:
 * hellgraues „Papier“ mit Punktraster, weiße Karten mit großen Rundungen,
 * schwarze Pillen, Punktmatrix-Schrift für Überschriften,
 * kleine Mono-Beschriftungen und genau eine kräftige Signalfarbe.
 *
 * Das alte Design („Klassisch“) steht unverändert in Common.kt
 * und lässt sich in den Einstellungen jederzeit wieder einschalten.
 */

/** true = neues Design, false = klassisches Design. */
val LocalNewDesign = staticCompositionLocalOf { false }

val isNewDesign: Boolean @Composable get() = LocalNewDesign.current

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
private val Paper = Color(0xFFEDEDE8)

val Signals = listOf(
    Signal("rot", "Rot", Color(0xFFD71921), Color.White, Color(0xFFFF3B3B), Color.Black),
    Signal("orange", "Orange", Color(0xFFFF5F00), Ink, Color(0xFFFF7A2E), Color.Black),
    Signal("gelb", "Gelb", Color(0xFFF2B200), Ink, Color(0xFFFFC72C), Color.Black),
    Signal("blau", "Blau", Color(0xFF1463FF), Color.White, Color(0xFF5B93FF), Color.Black),
    Signal("gruen", "Grün", Color(0xFF00A36C), Ink, Color(0xFF2ED193), Color.Black),
    Signal("mono", "Schwarz-Weiß", Ink, Color.White, Color(0xFFF2F2F2), Color.Black),
)

internal fun newScheme(signal: Signal, dark: Boolean) = if (dark) {
    darkColorScheme(
        primary = signal.dark,
        onPrimary = signal.darkOn,
        primaryContainer = Color(0xFFF2F2F2),
        onPrimaryContainer = Color.Black,
        secondary = Color(0xFFF2F2F2),
        onSecondary = Color.Black,
        secondaryContainer = Color(0xFFF2F2F2),
        onSecondaryContainer = Color.Black,
        tertiary = signal.dark,
        onTertiary = signal.darkOn,
        background = Color.Black,
        onBackground = Color(0xFFF2F2F2),
        surface = Color.Black,
        onSurface = Color(0xFFF2F2F2),
        onSurfaceVariant = Color(0xFF9C9C9C),
        surfaceVariant = Color(0xFF1C1C1C),
        surfaceContainerLowest = Color(0xFF050505),
        surfaceContainerLow = Color(0xFF151515),
        surfaceContainer = Color(0xFF191919),
        surfaceContainerHigh = Color(0xFF1D1D1D),
        surfaceContainerHighest = Color(0xFF212121),
        outline = Color(0xFF3C3C3C),
        outlineVariant = Color(0xFF262626),
        inverseSurface = Color(0xFFF2F2F2),
        inverseOnSurface = Color.Black,
    )
} else {
    lightColorScheme(
        primary = signal.color,
        onPrimary = signal.on,
        primaryContainer = Ink,
        onPrimaryContainer = Color.White,
        secondary = Ink,
        onSecondary = Color.White,
        secondaryContainer = Ink,
        onSecondaryContainer = Color.White,
        tertiary = signal.color,
        onTertiary = signal.on,
        background = Paper,
        onBackground = Ink,
        surface = Paper,
        onSurface = Ink,
        onSurfaceVariant = Color(0xFF66665F),
        surfaceVariant = Color(0xFFE2E2DC),
        surfaceContainerLowest = Color.White,
        surfaceContainerLow = Color(0xFFF7F7F4),
        surfaceContainer = Color(0xFFFAFAF8),
        surfaceContainerHigh = Color(0xFFFCFCFA),
        surfaceContainerHighest = Color.White,
        outline = Color(0xFFBDBDB5),
        outlineVariant = Color(0xFFD9D9D2),
        inverseSurface = Ink,
        inverseOnSurface = Color.White,
    )
}

/** Punktmatrix-Schrift (Doto) für große Überschriften und Zahlen. */
val DotFont = FontFamily(Font(R.font.doto_bold, FontWeight.Bold))

/** Klare Grotesk-Schrift für Fließtext. */
val GroteskFont = FontFamily(
    Font(R.font.space_grotesk_regular, FontWeight.Normal),
    Font(R.font.space_grotesk_medium, FontWeight.Medium),
    Font(R.font.space_grotesk_medium, FontWeight.SemiBold),
    Font(R.font.space_grotesk_bold, FontWeight.Bold),
)

/** Mono-Schrift für kleine Beschriftungen wie auf einem Gerät. */
val MonoFont = FontFamily(
    Font(R.font.space_mono_regular, FontWeight.Normal),
    Font(R.font.space_mono_bold, FontWeight.Bold),
)

internal val NewTypography: Typography = Typography().let { t ->
    fun TextStyle.g() = copy(fontFamily = GroteskFont)
    fun TextStyle.dot() = copy(fontFamily = DotFont, fontWeight = FontWeight.Bold)
    fun TextStyle.mono() = copy(fontFamily = MonoFont, letterSpacing = 0.8.sp)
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

internal val NewShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(24.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(36.dp),
)

/** Feines Punktraster im Hintergrund (nur im neuen Design). */
@Composable
fun Modifier.dotGrid(): Modifier {
    if (!isNewDesign) return this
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
    else this
        .size(44.dp)
        .clip(CircleShape)
        .background(MaterialTheme.colorScheme.surfaceContainerLowest)
        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)

/** Ein Eintrag der unteren Leiste. */
class NavTab(val label: String, val icon: ImageVector, val badge: Int = 0)

/**
 * Schwebende Leiste unten (neues Design): schwarze Pille,
 * der gewählte Reiter leuchtet in der Signalfarbe und zeigt seinen Namen.
 */
@Composable
fun BottomNav(tabs: List<NavTab>, selected: Int, modifier: Modifier = Modifier, onSelect: (Int) -> Unit) {
    val c = MaterialTheme.colorScheme
    Box(modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), contentAlignment = Alignment.Center) {
        Surface(color = c.inverseSurface, contentColor = c.inverseOnSurface, shape = CircleShape) {
            Row(
                modifier = Modifier.padding(6.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                tabs.forEachIndexed { i, tab ->
                    val on = i == selected
                    Row(
                        modifier = Modifier
                            .height(48.dp)
                            .clip(CircleShape)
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
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primary),
    )
}
