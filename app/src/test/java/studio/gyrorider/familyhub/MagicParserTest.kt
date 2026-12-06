package studio.gyrorider.familyhub

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MagicParserTest {
    @Test
    fun acceptsLeapDay() {
        val events = MagicParser.candidates("Sortie 2024-02-29 18h30")
        assertEquals(1, events.size)
        assertEquals("2024-02-29", events.single().date)
        assertEquals("18:30", events.single().time)
    }

    @Test
    fun rejectsImpossibleIsoDate() {
        assertTrue(MagicParser.candidates("Rendez-vous 2026-02-30 10h").isEmpty())
    }

    @Test
    fun rejectsImpossibleFrenchSlashDate() {
        assertTrue(MagicParser.candidates("Spectacle 31/02 19h").isEmpty())
    }

    @Test
    fun rejectsImpossibleFrenchMonthNameDate() {
        assertTrue(MagicParser.candidates("Fête 31 février 14h").isEmpty())
    }

    @Test
    fun acceptsFrenchSlashDate() {
        val events = MagicParser.candidates("Spectacle 3/12 18h30")
        assertEquals(1, events.size)
        assertEquals("2026-12-03", events.single().date)
        assertEquals("18:30", events.single().time)
    }
}
