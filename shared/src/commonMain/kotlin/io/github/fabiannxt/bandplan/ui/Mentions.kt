package io.github.fabiannxt.bandplan.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AssistChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.fabiannxt.bandplan.data.AppData
import io.github.fabiannxt.bandplan.data.Band
import io.github.fabiannxt.bandplan.data.DemoView
import io.github.fabiannxt.bandplan.data.Demos
import io.github.fabiannxt.bandplan.data.Profile

/*
 * „NEU“-Markierungen und Erwähnungen (@Name) in Kommentaren und Notizen.
 */

/** Ab wann für diesen Song etwas „neu“ ist. */
fun seenSince(data: AppData, demoId: String): Long = data.seenDemos[demoId] ?: data.newSince

/** Eine Erwähnung von mir in einem Song (Kommentar oder Notiz). */
data class Mention(val band: Band, val demo: DemoView, val by: String, val text: String, val at: Long)

/** Erwähnungen von mir, die ich noch nicht gesehen habe (Song seitdem nicht geöffnet). */
fun newMentions(data: AppData, band: Band, me: Profile, demos: List<DemoView>): List<Mention> =
    demos.flatMap { d ->
        val since = seenSince(data, d.id)
        d.comments.filter { it.by != me.id && it.created > since && io.github.fabiannxt.bandplan.data.Persons.mentionsMe(band, me, it.text) }
            .map { Mention(band, d, it.by, it.text, it.created) } +
            d.notes.filter { it.by != me.id && it.created > since && io.github.fabiannxt.bandplan.data.Persons.mentionsMe(band, me, it.text) }
                .map { Mention(band, d, it.by, it.text, it.created) }
    }.sortedByDescending { it.at }

/** Markierung für die Demo-Kachel: „@DICH“ (erwähnt) vor „NEU“ (etwas Neues von anderen). */
fun demoBadge(data: AppData, me: Profile, d: DemoView, band: Band? = null): String? {
    val since = seenSince(data, d.id)
    val mentioned = (d.comments.map { Triple(it.by, it.created, it.text) } + d.notes.map { Triple(it.by, it.created, it.text) })
        .any { (by, at, text) ->
            by != me.id && at > since &&
                (if (band != null) io.github.fabiannxt.bandplan.data.Persons.mentionsMe(band, me, text) else Demos.mentions(text, me.name))
        }
    val n = d.newCountBy({ it != me.id }, since)
    return when {
        mentioned -> "@DICH"
        n > 0 -> "● $n NEU"
        else -> null
    }
}

/** Text mit hervorgehobenen Erwähnungen (@Name fett in Signalfarbe). */
fun mentionText(text: String, names: List<String>, color: Color): AnnotatedString = buildAnnotatedString {
    append(text)
    names.filter { it.isNotBlank() }.forEach { name ->
        Demos.mentionRanges(text, name).forEach { r ->
            addStyle(SpanStyle(color = color, fontWeight = FontWeight.Bold), r.first, r.last + 1)
        }
    }
}

/** Alle Namen der Band (ich zuerst), zum Hervorheben. */
fun bandNames(band: Band, me: Profile): List<String> = listOf(me.name) + band.members.values.map { it.name }

/** Leiste unter dem Eingabefeld: „Erwähnen:“ und ein Knopf je Mitglied – zeigt, dass es das gibt. */
@Composable
fun MentionChips(names: List<String>, onPick: (String) -> Unit) {
    if (names.isEmpty()) return
    Row(
        Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("Erwähnen:", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        names.forEach { n -> AssistChip(onClick = { onPick(n) }, label = { Text("@$n") }) }
    }
}

/** „@Name “ an den Text anhängen (mit Leerzeichen davor, falls nötig). */
fun appendMention(text: String, name: String): String =
    (if (text.isEmpty() || text.endsWith(" ") || text.endsWith("\n")) text else "$text ") + "@$name "
