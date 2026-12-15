package io.github.fabiannxt.bandplan.ui

import io.github.fabiannxt.bandplan.data.nowMs
import kotlinx.datetime.Clock
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.daysUntil
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.minus
import kotlinx.datetime.monthsUntil
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.datetime.todayIn
import kotlinx.datetime.toLocalDateTime

// Datum und Uhrzeit für Android und iPhone (kotlinx-datetime), Texte auf Deutsch.

private val zone get() = TimeZone.currentSystemDefault()

fun today(): LocalDate = Clock.System.todayIn(zone)

fun LocalDate.plusDays(n: Number): LocalDate = plus(n.toInt(), DateTimeUnit.DAY)
fun LocalDate.minusDays(n: Number): LocalDate = minus(n.toInt(), DateTimeUnit.DAY)
fun LocalDate.plusWeeks(n: Number): LocalDate = plus(n.toInt(), DateTimeUnit.WEEK)
fun LocalDate.plusMonths(n: Number): LocalDate = plus(n.toInt(), DateTimeUnit.MONTH)
fun LocalDate.withDayOfMonth(day: Int): LocalDate = LocalDate(year, monthNumber, day)
fun LocalDate.isBefore(other: LocalDate) = this < other
fun LocalDate.isAfter(other: LocalDate) = this > other

/** Montag derselben Woche. */
fun LocalDate.monday(): LocalDate = minus(dayOfWeek.isoDayNumber - 1, DateTimeUnit.DAY)

/** Kalenderwoche nach ISO (wie in Deutschland üblich). */
fun LocalDate.isoWeek(): Int {
    val thursday = plus(4 - dayOfWeek.isoDayNumber, DateTimeUnit.DAY)
    return LocalDate(thursday.year, 1, 1).daysUntil(thursday) / 7 + 1
}

fun daysBetween(a: LocalDate, b: LocalDate): Long = a.daysUntil(b).toLong()
fun weeksBetween(a: LocalDate, b: LocalDate): Long = (a.monday().daysUntil(b.monday()) / 7).toLong()
fun monthsBetween(a: LocalDate, b: LocalDate): Long = a.withDayOfMonth(1).monthsUntil(b.withDayOfMonth(1)).toLong()

fun mondayOf(week: Int): LocalDate = today().monday().plusWeeks(week)

fun LocalDate.startMs(tz: TimeZone = zone): Long = atStartOfDayIn(tz).toEpochMilliseconds()

fun LocalDate.atMs(hour: Int, tz: TimeZone = zone): Long =
    LocalDateTime(year, monthNumber, dayOfMonth, hour, 0).toInstant(tz).toEpochMilliseconds()

/** Zeitpunkt [hour] Uhr an diesem Tag; 24 = Beginn des nächsten Tages. */
fun LocalDate.hourMs(hour: Int, tz: TimeZone = zone): Long =
    if (hour >= 24) plusDays(1).startMs(tz) else atMs(hour, tz)

fun localDate(ms: Long, tz: TimeZone = zone): LocalDate = Instant.fromEpochMilliseconds(ms).toLocalDateTime(tz).date
fun localDateTime(ms: Long): LocalDateTime = Instant.fromEpochMilliseconds(ms).toLocalDateTime(zone)

/** Minuten seit Mitternacht. */
fun minuteOfDay(ms: Long): Int = localDateTime(ms).let { it.hour * 60 + it.minute }

fun nowHour(): Int = localDateTime(nowMs()).hour

/** Datum in UTC-Millisekunden (für die Datumsauswahl). */
fun LocalDate.utcMs(): Long = startMs(TimeZone.UTC)
fun utcDate(ms: Long): LocalDate = localDate(ms, TimeZone.UTC)

// ── Texte ──

private val WEEKDAYS = listOf("Montag", "Dienstag", "Mittwoch", "Donnerstag", "Freitag", "Samstag", "Sonntag")
private val MONTHS = listOf(
    "Januar", "Februar", "März", "April", "Mai", "Juni",
    "Juli", "August", "September", "Oktober", "November", "Dezember",
)

fun pad2(n: Int) = n.toString().padStart(2, '0')
fun pad2(n: Long) = n.toString().padStart(2, '0')

fun weekdayName(d: DayOfWeek) = WEEKDAYS[d.isoDayNumber - 1]
fun weekdayShort(d: DayOfWeek) = WEEKDAYS[d.isoDayNumber - 1].take(2) + "."
fun monthName(month: Int) = MONTHS[month - 1]

/** Ein Datumsformat (wie früher DateTimeFormatter). */
class DateFmt(val f: (LocalDate) -> String)

fun LocalDate.format(fmt: DateFmt) = fmt.f(this)

/** „Montag, 14. Dezember“ */
val DAY_TITLE = DateFmt { "${weekdayName(it.dayOfWeek)}, ${it.dayOfMonth}. ${monthName(it.monthNumber)}" }
/** „Mo. 14.12.“ */
val DAY_SHORT = DateFmt { "${weekdayShort(it.dayOfWeek)} ${it.dayOfMonth}.${it.monthNumber}." }
/** „14.12.“ */
val SHORT_DATE = DateFmt { "${it.dayOfMonth}.${it.monthNumber}." }
/** „Dezember 2026“ */
val MONTH_TITLE = DateFmt { "${monthName(it.monthNumber)} ${it.year}" }
/** „Mo.“ */
val WEEKDAY_SHORT = DateFmt { weekdayShort(it.dayOfWeek) }
/** „Montag“ */
val WEEKDAY = DateFmt { weekdayName(it.dayOfWeek) }

fun timeText(ms: Long, isEnd: Boolean = false): String {
    val t = localDateTime(ms)
    return if (isEnd && t.hour == 0 && t.minute == 0) "24:00" else "${pad2(t.hour)}:${pad2(t.minute)}"
}

/** „14.12. um 18:00“ */
fun dateTimeText(ms: Long): String = "${localDate(ms).format(SHORT_DATE)} um ${timeText(ms)}"

/** „14.12.26, 18:00“ */
fun shortDateTimeText(ms: Long): String {
    val t = localDateTime(ms)
    return "${t.dayOfMonth}.${t.monthNumber}.${pad2(t.year % 100)}, ${pad2(t.hour)}:${pad2(t.minute)}"
}

/** „gerade eben“, „vor 5 Min.“, „vor 3 Std.“, „vor 2 Tagen“ oder Datum. */
fun relativeText(ms: Long, now: Long = nowMs()): String {
    val minutes = (now - ms) / 60_000
    return when {
        minutes < 1 -> "gerade eben"
        minutes < 60 -> "vor $minutes Min."
        minutes < 24 * 60 -> "vor ${minutes / 60} Std."
        minutes < 2 * 24 * 60 -> "gestern"
        minutes < 7 * 24 * 60 -> "vor ${minutes / (24 * 60)} Tagen"
        else -> "am " + localDate(ms).format(SHORT_DATE)
    }
}

/** Zahl mit einer Nachkommastelle, deutsches Komma: „1,5“. */
fun oneDecimal(x: Double): String {
    val tenths = kotlin.math.round(x * 10).toLong()
    return "${tenths / 10},${kotlin.math.abs(tenths % 10)}"
}
