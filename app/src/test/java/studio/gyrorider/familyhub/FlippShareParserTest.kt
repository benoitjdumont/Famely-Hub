package studio.gyrorider.familyhub

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FlippShareParserTest {
    private val captureLink = "https://click.flipp.com/aB3dE9xYz"

    // 1. The exact text of the captured share: a generic sentence and a link.
    @Test
    fun capturedGenericShareGivesNoName() {
        val offer = FlippShareParser.parse(
            subject = null,
            texts = listOf("Découvrez cette offre sur Flipp! $captureLink"),
            dataUrl = null
        )
        assertEquals("", offer.name)
        assertEquals("", offer.price)
        assertEquals("", offer.store)
        assertEquals(captureLink, offer.sourceUrl)
    }

    @Test
    fun capturedGenericShareWithGenericSubjectGivesNoName() {
        val offer = FlippShareParser.parse(
            subject = "Découvrez cette offre sur Flipp!",
            texts = listOf("Découvrez cette offre sur Flipp! $captureLink"),
            dataUrl = null
        )
        assertEquals("", offer.name)
        assertEquals(captureLink, offer.sourceUrl)
    }

    @Test
    fun genericShareSubjectsAreNeverNames() {
        listOf(
            "Partage de texte",
            "Offre partagée",
            "Offre partagée depuis Flipp",
            "Flipp",
            "Partagé depuis Flipp",
            "Découvrir cette offre",
            "Check out this deal on Flipp!"
        ).forEach { subject ->
            val offer = FlippShareParser.parse(subject = subject, texts = listOf(captureLink), dataUrl = null)
            assertEquals("subject '$subject' must not be a name", "", offer.name)
        }
    }

    @Test
    fun genericDetectionCoversVariants() {
        assertTrue(FlippShareParser.isGenericText("Découvrez cette offre sur Flipp!"))
        assertTrue(FlippShareParser.isGenericText("decouvrez cette offre sur flipp"))
        assertTrue(FlippShareParser.isGenericText("Partage de texte"))
        assertTrue(FlippShareParser.isGenericText("Offre partagée"))
        assertTrue(FlippShareParser.isGenericText(""))
        assertFalse(FlippShareParser.isGenericText("Doritos Nacho 235 g"))
        assertFalse(FlippShareParser.isGenericText("Store brand eggs"))
    }

    // 2. A real product name with a price and a store.
    @Test
    fun realProductWithPriceAndStore() {
        val offer = FlippShareParser.parse(
            subject = null,
            texts = listOf("Doritos Nacho 235 g\n3,49 $ chez IGA\n$captureLink"),
            dataUrl = null
        )
        assertEquals("Doritos Nacho 235 g", offer.name)
        assertEquals("3,49 $", offer.price)
        assertEquals("IGA", offer.store)
        assertEquals(captureLink, offer.sourceUrl)
    }

    @Test
    fun realSubjectIsKeptWhenNotGeneric() {
        val offer = FlippShareParser.parse(
            subject = "Doritos Nacho 235 g",
            texts = listOf("Découvrez cette offre sur Flipp! $captureLink"),
            dataUrl = null
        )
        assertEquals("Doritos Nacho 235 g", offer.name)
    }

    @Test
    fun genericSentenceBeforeProductIsSkipped() {
        val offer = FlippShareParser.parse(
            subject = "Partage de texte",
            texts = listOf("Beurre 454 g 4,25 $ chez Maxi\nDécouvrez cette offre sur Flipp! $captureLink"),
            dataUrl = null
        )
        assertEquals("Beurre 454 g", offer.name)
        assertEquals("4,25 $", offer.price)
        assertEquals("Maxi", offer.store)
    }

    @Test
    fun storeBrandIsNotTakenAsStore() {
        val offer = FlippShareParser.parse(
            subject = null,
            texts = listOf("Store brand eggs 12 unités 2,99 $"),
            dataUrl = null
        )
        assertEquals("", offer.store)
        assertEquals("Store brand eggs 12 unités", offer.name)
    }

    // 3. Only a link: nothing is invented.
    @Test
    fun linkOnlyGivesOnlyTheLink() {
        val offer = FlippShareParser.parse(subject = null, texts = listOf(captureLink), dataUrl = null)
        assertEquals("", offer.name)
        assertEquals("", offer.price)
        assertEquals("", offer.store)
        assertEquals(captureLink, offer.sourceUrl)
    }

    @Test
    fun linkFromDataUrlIsUsedWhenTextHasNoLink() {
        val offer = FlippShareParser.parse(subject = null, texts = listOf("Lait 2 % 4 L"), dataUrl = captureLink)
        assertEquals(captureLink, offer.sourceUrl)
        assertEquals("Lait 2 % 4 L", offer.name)
    }

    // 4. No text at all.
    @Test
    fun emptyShareGivesBlankFields() {
        val offer = FlippShareParser.parse(subject = null, texts = emptyList(), dataUrl = null)
        assertEquals("", offer.name)
        assertEquals("", offer.price)
        assertEquals("", offer.store)
        assertEquals("", offer.sourceUrl)
    }

    // 5. Duplicates.
    @Test
    fun sameLinkIsSameGrocery() {
        assertTrue(
            isSameGrocery(
                existingName = "Lait", existingStore = "Maxi", existingSourceUrl = captureLink,
                name = "Lait 2 %", store = "Metro", sourceUrl = captureLink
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

    @Test
    fun quantityIsReadFromOfferText() {
        assertEquals("235 g", FlippShareParser.quantityOf("Doritos Nacho 235 g"))
        assertEquals("4 L", FlippShareParser.quantityOf("Lait 2 % 4 L"))
        assertEquals("1,5 kg", FlippShareParser.quantityOf("Pain 1.5 kg"))
        assertEquals("12 unités", FlippShareParser.quantityOf("Oeufs 12 unités"))
        assertEquals("", FlippShareParser.quantityOf("Beurre 4,25 $"))
        assertEquals("", FlippShareParser.quantityOf("Lait chez Maxi"))
    }

    @Test
    fun offerQuantityIsPrefilled() {
        val offer = FlippShareParser.parse(
            subject = null,
            texts = listOf("Doritos Nacho 235 g 3,49 $ chez IGA"),
            dataUrl = null
        )
        assertEquals("235 g", offer.quantity)
        assertEquals("3,49 $", offer.price)
    }

    // Real share from Samsung Internet on a Walmart product page (diagnostic copied from the phone).
    private val walmartTitle = "Appareil de diffusion en continu 4K Pro avec commande vocale mains libres de Google TV et Dolby Atmos/Dolby Vision d’onn. - Walmart.ca"
    private val walmartUrl = "https://www.walmart.ca/fr/ip/Appareil-de-diffusion-en-continu-4K-Pro-avec-commande-vocale-mains-libres-de-Google-TV-et-Dolby-Atmos-Dolby-Vision-d-onn/3ZOTV6K4P8B5"

    @Test
    fun webPageShareGivesFullNameStoreAndLink() {
        val offer = FlippShareParser.parse(subject = walmartTitle, texts = listOf(walmartUrl), dataUrl = null)
        assertEquals(
            "Appareil de diffusion en continu 4K Pro avec commande vocale mains libres de Google TV et Dolby Atmos/Dolby Vision d’onn",
            offer.name
        )
        assertEquals("Walmart", offer.store)
        assertEquals("", offer.price)
        assertEquals("", offer.quantity)
        assertEquals(walmartUrl, offer.sourceUrl)
    }

    @Test
    fun webPageShareWithPiecesGivesQuantity() {
        val offer = FlippShareParser.parse(
            subject = "LEGO Pokémon Honor Ball 30729 Ensemble de construction (46 pièces) - Walmart.ca",
            texts = listOf("https://www.walmart.ca/fr/ip/LEGO-Pok-mon-Premier-Ball-30729/2A2O345GBSIW"),
            dataUrl = null
        )
        assertEquals("LEGO Pokémon Honor Ball 30729 Ensemble de construction (46 pièces)", offer.name)
        assertEquals("Walmart", offer.store)
        assertEquals("46 pièces", offer.quantity)
    }
}
