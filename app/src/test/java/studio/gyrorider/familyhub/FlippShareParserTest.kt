package studio.gyrorider.familyhub

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FlippShareParserTest {
    @Test
    fun separatesLinkFromDescriptiveText() {
        val offer = FlippShareParser.parse(
            subject = null,
            texts = listOf("Doritos 200 g 3,49 $ chez IGA\nhttps://flipp.com/item/123"),
            dataUrl = null
        )
        assertEquals("https://flipp.com/item/123", offer.sourceUrl)
        assertEquals("3,49 $", offer.price)
        assertEquals("IGA", offer.store)
        assertTrue(offer.name.contains("Doritos"))
        assertFalse(offer.name.contains("http"))
    }

    @Test
    fun usesSubjectAsNameWhenItIsReal() {
        val offer = FlippShareParser.parse(
            subject = "Doritos 200 g",
            texts = listOf("Doritos 200 g 3,49 $ chez IGA"),
            dataUrl = null
        )
        assertEquals("Doritos 200 g", offer.name)
    }

    @Test
    fun ignoresGenericSubject() {
        val offer = FlippShareParser.parse(
            subject = "Flipp",
            texts = listOf("Beurre 454 g 4,25 $"),
            dataUrl = null
        )
        assertEquals("Beurre 454 g", offer.name)
        assertEquals("4,25 $", offer.price)
    }

    @Test
    fun emptyShareGivesBlankFields() {
        val offer = FlippShareParser.parse(subject = null, texts = emptyList(), dataUrl = null)
        assertEquals("", offer.name)
        assertEquals("", offer.price)
        assertEquals("", offer.store)
        assertEquals("", offer.sourceUrl)
    }

    @Test
    fun sameLinkIsSameGrocery() {
        assertTrue(
            isSameGrocery(
                existingName = "Lait", existingStore = "Maxi", existingSourceUrl = "https://a",
                name = "Lait 2 %", store = "Metro", sourceUrl = "https://a"
            )
        )
    }

    @Test
    fun sameNameAndStoreIgnoringCaseIsSameGrocery() {
        assertTrue(
            isSameGrocery(
                existingName = "Doritos", existingStore = "IGA", existingSourceUrl = "",
                name = "  doritos ", store = "iga", sourceUrl = ""
            )
        )
    }

    @Test
    fun sameNameDifferentStoreIsNotDuplicate() {
        assertFalse(
            isSameGrocery(
                existingName = "Doritos", existingStore = "IGA", existingSourceUrl = "",
                name = "Doritos", store = "Maxi", sourceUrl = ""
            )
        )
    }
}
