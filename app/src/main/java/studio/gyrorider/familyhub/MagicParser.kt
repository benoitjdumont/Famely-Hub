package studio.gyrorider.familyhub

import java.util.Calendar
import java.util.GregorianCalendar
import java.util.Locale

// One event found in a text, waiting for the family to tick it.
data class Candidate(val date: String, val time: String, val end: String, val title: String)

// Finds events in a text: the words read from a photo, or text pasted from an email or a PDF.
// A line counts when it has a date: "3 décembre", "3/12" or "2026-12-03". A time such as
// "18h", "18h30" or "18:30" on the same line is used, and a second one becomes the end.
// Without a time the event goes at 08:00. Lines without a date are ignored.
object MagicParser {
    private class DateHit(val matched: String, val key: String)

    private val isoDate = Regex("(\\d{4})-(\\d{2})-(\\d{2})")
    private val slashDate = Regex("(\\d{1,2})/(\\d{1,2})(?:/(\\d{2,4}))?")
    private val wordDate = Regex("(\\d{1,2})\\s+([\\p{L}]+)\\.?(?:\\s+(\\d{4}))?")
    private val timeOf = Regex(
        "(\\d{1,2})(?::(\\d{2})|\\s?h(?![\\p{L}])\\s?(\\d{2})?)",
        RegexOption.IGNORE_CASE
    )

    private val months = mapOf(
        "janvier" to 1, "janv" to 1, "fevrier" to 2, "fevr" to 2, "mars" to 3,
        "avril" to 4, "avr" to 4, "mai" to 5, "juin" to 6, "juillet" to 7, "juil" to 7,
        "aout" to 8, "septembre" to 9, "sept" to 9, "octobre" to 10, "oct" to 10,
        "novembre" to 11, "nov" to 11, "decembre" to 12, "dec" to 12
    )

    fun candidates(source: String, now: Calendar = Calendar.getInstance()): List<Candidate> {
        val year = now.get(Calendar.YEAR)
        val result = mutableListOf<Candidate>()
        source.lines().forEach { raw ->
            val line = raw.trim()
            val hit = dateIn(line, year) ?: return@forEach
            val rest = line.replaceFirst(hit.matched, " ")
            val times = timeOf.findAll(rest).mapNotNull { toTime(it) }.toList()
            var title = timeOf.replace(rest, " ")
                .replace(Regex("\\s+"), " ")
                .trim(' ', '-', '–', ',', ':', '|', '•', '.')
            if (title.isEmpty()) title = "Événement"
            if (title.length > 60) title = title.take(60)
            result += Candidate(
                hit.key,
                times.getOrElse(0) { "08:00" },
                times.getOrElse(1) { "" },
                title
            )
        }
        return result
    }

    private fun dateIn(line: String, year: Int): DateHit? {
        isoDate.find(line)?.let { m ->
            val normalized = key(
                m.groupValues[3].toInt(),
                m.groupValues[2].toInt(),
                m.groupValues[1].toInt()
            ) ?: return null
            return DateHit(m.value, normalized)
        }
        slashDate.find(line)?.let { m ->
            val day = m.groupValues[1].toInt()
            val month = m.groupValues[2].toInt()
            val raw = m.groupValues[3]
            val y = when {
                raw.isEmpty() -> year
                raw.toInt() < 100 -> 2000 + raw.toInt()
                else -> raw.toInt()
            }
            return key(day, month, y)?.let { DateHit(m.value, it) }
        }
        for (m in wordDate.findAll(line)) {
            val month = monthNumber(m.groupValues[2]) ?: continue
            val day = m.groupValues[1].toInt()
            val y = m.groupValues[3].toIntOrNull() ?: year
            val found = key(day, month, y) ?: continue
            return DateHit(m.value, found)
        }
        return null
    }

    private fun key(day: Int, month: Int, year: Int): String? {
        if (year !in 1..9999 || day !in 1..31 || month !in 1..12) return null
        return try {
            // Strict calendar validation rejects dates such as 31 February and 30 February.
            GregorianCalendar(year, month - 1, day).apply {
                isLenient = false
                timeInMillis
            }
            String.format(Locale.US, "%04d-%02d-%02d", year, month, day)
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    // Month names with and without accents, in full or abbreviated form.
    private fun monthNumber(word: String): Int? {
        val plain = word.lowercase(Locale.FRENCH)
            .replace('é', 'e').replace('è', 'e').replace('ê', 'e')
            .replace('û', 'u').replace('â', 'a').replace('ô', 'o')
            .trimEnd('.')
        return months[plain]
    }

    private fun toTime(m: MatchResult): String? {
        val hour = m.groupValues[1].toIntOrNull() ?: return null
        val minutes = (m.groups[2]?.value ?: m.groups[3]?.value)?.toIntOrNull() ?: 0
        return if (hour in 0..23 && minutes in 0..59) {
            String.format(Locale.US, "%02d:%02d", hour, minutes)
        } else {
            null
        }
    }
}
