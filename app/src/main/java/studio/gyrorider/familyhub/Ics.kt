package studio.gyrorider.familyhub

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

// One occurrence of an event, in the time zone of this device.
data class IcsEvent(val date: String, val time: String, val end: String, val title: String)

// Reads an iCalendar (.ics) feed: the read-only link Google, Outlook and iCloud provide.
// Understood: single and all-day events (all-day ones show at 08:00), and repeats that are
// daily, weekly or monthly, with INTERVAL, BYDAY, COUNT and UNTIL. Other repeat rules show
// only their first occurrence, so nothing is guessed.
object Ics {
    private const val DAY_MS = 86_400_000L
    private const val LOOK_BACK_DAYS = 14
    private const val LOOK_AHEAD_DAYS = 120

    private class Prop(val name: String, val params: String, val value: String)

    // Keeps only occurrences from 14 days ago to 120 days ahead, to keep the grid light.
    fun parse(text: String): List<IcsEvent> {
        val now = System.currentTimeMillis()
        val windowStart = now - LOOK_BACK_DAYS * DAY_MS
        val windowEnd = now + LOOK_AHEAD_DAYS * DAY_MS
        val out = mutableListOf<IcsEvent>()
        var current: MutableList<Prop>? = null
        for (line in unfold(text)) {
            val prop = parseProp(line) ?: continue
            if (prop.name == "BEGIN" && prop.value == "VEVENT") {
                current = mutableListOf()
            } else if (prop.name == "END" && prop.value == "VEVENT") {
                current?.let { out += expand(it, windowStart, windowEnd) }
                current = null
            } else {
                current?.add(prop)
            }
        }
        return out
    }

    private fun expand(props: List<Prop>, windowStart: Long, windowEnd: Long): List<IcsEvent> {
        fun find(name: String): Prop? = props.firstOrNull { it.name == name }

        val startProp = find("DTSTART") ?: return emptyList()
        val start = moment(startProp.value, startProp.params) ?: return emptyList()
        val allDay = startProp.params.contains("VALUE=DATE", ignoreCase = true) ||
            startProp.value.length == 8
        val title = unescape(find("SUMMARY")?.value ?: "(sans titre)")
        val duration = find("DTEND")
            ?.let { moment(it.value, it.params) }
            ?.let { it.timeInMillis - start.timeInMillis } ?: 0L

        val rule = (find("RRULE")?.value ?: "").split(";").mapNotNull { part ->
            val eq = part.indexOf('=')
            if (eq < 0) null else part.substring(0, eq).uppercase(Locale.US) to part.substring(eq + 1)
        }.toMap()
        val until = rule["UNTIL"]?.let { moment(it, "")?.timeInMillis }
        val count = rule["COUNT"]?.toIntOrNull()
        val interval = (rule["INTERVAL"]?.toIntOrNull() ?: 1).coerceAtLeast(1)
        val freq = rule["FREQ"]
        val days = rule["BYDAY"]?.split(",")?.mapNotNull { weekday(it) }?.toSet()

        // Walk day by day from the first occurrence (needed to count COUNT), or from the window start.
        val firstDay = dayOf(start.timeInMillis)
        val fromDay = if (count != null) firstDay else maxOf(firstDay, dayOf(windowStart))
        val lastDay = dayOf(windowEnd)
        val found = mutableListOf<Long>()
        var seen = 0
        var day = fromDay
        while (day <= lastDay) {
            val occurrence = Calendar.getInstance().apply {
                timeInMillis = start.timeInMillis
                add(Calendar.DAY_OF_MONTH, (day - firstDay).toInt())
            }
            if (until != null && occurrence.timeInMillis > until) break
            if (matches(freq, interval, days, start, occurrence, day - firstDay)) {
                seen++
                if (occurrence.timeInMillis in windowStart..windowEnd) found += occurrence.timeInMillis
                if (count != null && seen >= count) break
            }
            day++
        }

        fun format(millis: Long, pattern: String): String =
            SimpleDateFormat(pattern, Locale.US).format(Date(millis))

        return found.map { millis ->
            val date = format(millis, "yyyy-MM-dd")
            if (allDay) {
                IcsEvent(date, "08:00", "08:30", "Toute la journée : $title")
            } else {
                IcsEvent(
                    date,
                    format(millis, "HH:mm"),
                    if (duration > 0) format(millis + duration, "HH:mm") else "",
                    title
                )
            }
        }
    }

    private fun matches(
        freq: String?,
        interval: Int,
        days: Set<Int>?,
        start: Calendar,
        occurrence: Calendar,
        diff: Long
    ): Boolean = when (freq) {
        "DAILY" -> diff % interval == 0L
        "WEEKLY" -> {
            val allowed = days ?: setOf(start.get(Calendar.DAY_OF_WEEK))
            occurrence.get(Calendar.DAY_OF_WEEK) in allowed &&
                (weekIndex(occurrence) - weekIndex(start)) % interval == 0L
        }
        "MONTHLY" -> occurrence.get(Calendar.DAY_OF_MONTH) == start.get(Calendar.DAY_OF_MONTH) &&
            (monthIndex(occurrence) - monthIndex(start)) % interval == 0L
        else -> diff == 0L
    }

    // Whole days since 1970 in this device's time zone: the same local day always gives the same number.
    private fun dayOf(millis: Long): Long {
        val local = Calendar.getInstance().apply { timeInMillis = millis }
        val midnight = Calendar.getInstance().apply {
            clear()
            set(local.get(Calendar.YEAR), local.get(Calendar.MONTH), local.get(Calendar.DAY_OF_MONTH))
        }
        return midnight.timeInMillis / DAY_MS
    }

    // Monday-based week number, so the weeks of an interval line up.
    private fun weekIndex(c: Calendar): Long = Math.floorDiv(dayOf(c.timeInMillis) - 3, 7L)

    private fun monthIndex(c: Calendar): Long = c.get(Calendar.YEAR).toLong() * 12 + c.get(Calendar.MONTH)

    private fun weekday(code: String): Int? = when (code.trim().takeLast(2).uppercase(Locale.US)) {
        "MO" -> Calendar.MONDAY
        "TU" -> Calendar.TUESDAY
        "WE" -> Calendar.WEDNESDAY
        "TH" -> Calendar.THURSDAY
        "FR" -> Calendar.FRIDAY
        "SA" -> Calendar.SATURDAY
        "SU" -> Calendar.SUNDAY
        else -> null
    }

    // The local moment of a DATE or DATE-TIME value, or null if it cannot be read.
    private fun moment(value: String, params: String): Calendar? = try {
        val allDay = params.contains("VALUE=DATE", ignoreCase = true) || value.length == 8
        val zone = when {
            allDay -> TimeZone.getDefault()
            value.endsWith("Z") -> TimeZone.getTimeZone("UTC")
            else -> zoneOf(params) ?: TimeZone.getDefault()
        }
        val parsed = if (allDay) {
            SimpleDateFormat("yyyyMMdd", Locale.US).apply { timeZone = zone }.parse(value.take(8))
        } else {
            SimpleDateFormat("yyyyMMdd'T'HHmmss", Locale.US).apply { timeZone = zone }
                .parse(value.trimEnd('Z').take(15))
        }
        parsed?.let { date -> Calendar.getInstance().apply { timeInMillis = date.time } }
    } catch (e: Exception) {
        null
    }

    private fun zoneOf(params: String): TimeZone? =
        Regex("TZID=([^;:]+)", RegexOption.IGNORE_CASE).find(params)
            ?.groupValues?.get(1)
            ?.let { TimeZone.getTimeZone(it) }

    // Long lines are folded: a line starting with a space or a tab continues the previous one.
    private fun unfold(text: String): List<String> {
        val lines = mutableListOf<String>()
        text.replace("\r\n", "\n").replace("\r", "\n").split("\n").forEach { line ->
            if ((line.startsWith(" ") || line.startsWith("\t")) && lines.isNotEmpty()) {
                lines[lines.size - 1] = lines[lines.size - 1] + line.substring(1)
            } else {
                lines += line
            }
        }
        return lines
    }

    private fun parseProp(line: String): Prop? {
        val colon = line.indexOf(':')
        if (colon < 0) return null
        val head = line.substring(0, colon)
        val semi = head.indexOf(';')
        val name = (if (semi < 0) head else head.substring(0, semi)).uppercase(Locale.US)
        val params = if (semi < 0) "" else head.substring(semi + 1)
        return Prop(name, params, line.substring(colon + 1))
    }

    private fun unescape(value: String): String = value
        .replace("\\n", " ", ignoreCase = true)
        .replace("\\,", ",")
        .replace("\\;", ";")
        .replace("\\\\", "\\")
}
