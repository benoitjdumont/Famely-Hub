package studio.gyrorider.familyhub

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OcrOfferTest {
    private fun line(text: String, top: Int, left: Int = 20, height: Int = 30) =
        OcrLine(text, left, top, left + 300, top + height)

    @Test
    fun singleOfferGivesOneCandidateWithNamePriceStoreAndQuantity() {
        val lines = listOf(
            line("Doritos Nacho 235 g", 100),
            line("3,49 $ chez IGA", 140)
        )
        val candidates = OcrOfferParser.candidates(lines)
        assertEquals(1, candidates.size)
        val draft = candidates.single().draft
        assertEquals("Doritos Nacho 235 g", draft.name)
        assertEquals("3,49 $", draft.price)
        assertEquals("IGA", draft.store)
        assertEquals("235 g", draft.quantity)
        assertEquals(ImportSource.SCREENSHOT, draft.source)
        assertEquals("", draft.sourceUrl)
    }

    @Test
    fun twoOffersFarApartGiveTwoCandidatesWithoutMixingThem() {
        val lines = listOf(
            line("Beurre 454 g", 100),
            line("4,25 $", 140),
            line("Lait 2 % 4 L", 600),
            line("4,99 $", 640)
        )
        val candidates = OcrOfferParser.candidates(lines)
        assertEquals(2, candidates.size)
        assertEquals("Beurre 454 g", candidates[0].draft.name)
        assertEquals("4,25 $", candidates[0].draft.price)
        assertEquals("Lait 2 % 4 L", candidates[1].draft.name)
        assertEquals("4,99 $", candidates[1].draft.price)
    }

    @Test
    fun noPriceMeansNoCandidate() {
        val candidates = OcrOfferParser.candidates(listOf(line("Doritos Nacho 235 g", 100)))
        assertTrue(candidates.isEmpty())
    }

    @Test
    fun genericFlippSentenceIsNeverTheName() {
        val lines = listOf(
            line("Découvrez cette offre sur Flipp!", 100),
            line("2,99 $", 140)
        )
        val draft = OcrOfferParser.candidates(lines).single().draft
        assertEquals("", draft.name)
        assertEquals("2,99 $", draft.price)
    }

    @Test
    fun zoneKeepsOnlyLinesWhoseCentreIsInside() {
        val lines = listOf(
            line("Doritos", 100),
            line("3,49 $", 500),
            line("Autre produit", 900)
        )
        val inside = OcrOfferParser.linesInZone(lines, left = 0, top = 50, right = 1000, bottom = 600)
        assertEquals(listOf("Doritos", "3,49 $"), inside.map { it.text })
    }

    @Test
    fun zoneThenCandidatesGivesOnlyTheSelectedProduct() {
        val lines = listOf(
            line("Beurre 454 g", 100),
            line("4,25 $", 140),
            line("Lait 2 % 4 L", 600),
            line("4,99 $", 640)
        )
        val zone = OcrOfferParser.linesInZone(lines, left = 0, top = 0, right = 1000, bottom = 300)
        val candidates = OcrOfferParser.candidates(zone)
        assertEquals(1, candidates.size)
        assertEquals("Beurre 454 g", candidates.single().draft.name)
    }
}
