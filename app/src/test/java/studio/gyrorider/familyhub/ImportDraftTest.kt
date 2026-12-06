package studio.gyrorider.familyhub

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ImportDraftTest {
    private val captureLink = "https://click.flipp.com/aB3dE9xYz"
    private val walmartTitle = "Appareil de diffusion en continu 4K Pro d’onn. - Walmart.ca"
    private val walmartUrl = "https://www.walmart.ca/fr/ip/Appareil-de-diffusion-en-continu-4K-Pro/3ZOTV6K4P8B5"

    @Test
    fun sharedOfferBecomesDraftWithSameFields() {
        val offer = SharedOffer(name = "Doritos Nacho", price = "3,49 $", store = "IGA", sourceUrl = captureLink, quantity = "235 g")
        val draft = DraftItem.fromSharedOffer(offer, ImportSource.FLIPP)
        assertEquals("Doritos Nacho", draft.name)
        assertEquals("3,49 $", draft.price)
        assertEquals("IGA", draft.store)
        assertEquals(captureLink, draft.sourceUrl)
        assertEquals("235 g", draft.quantity)
        assertEquals(ImportSource.FLIPP, draft.source)
    }

    // Regression: the Flipp extractor must give exactly what the existing parser gives.
    @Test
    fun flippExtractorMatchesExistingParserOnCapturedGenericShare() {
        val input = ImportInput.SharedText(subject = null, texts = listOf("Découvrez cette offre sur Flipp! $captureLink"), dataUrl = null)
        val draft = FlippImportExtractor.extract(input)
        val offer = FlippShareParser.parse(null, listOf("Découvrez cette offre sur Flipp! $captureLink"), null)
        assertEquals(offer.name, draft.name)
        assertEquals(offer.price, draft.price)
        assertEquals(offer.store, draft.store)
        assertEquals(offer.quantity, draft.quantity)
        assertEquals(offer.sourceUrl, draft.sourceUrl)
        assertEquals("", draft.name)
        assertEquals(captureLink, draft.sourceUrl)
    }

    @Test
    fun flippExtractorMatchesExistingParserOnWebShare() {
        val input = ImportInput.SharedText(subject = walmartTitle, texts = listOf(walmartUrl), dataUrl = null)
        val draft = FlippImportExtractor.extract(input)
        val offer = FlippShareParser.parse(walmartTitle, listOf(walmartUrl), null)
        assertEquals(offer.name, draft.name)
        assertEquals("Walmart", draft.store)
        assertEquals(walmartUrl, draft.sourceUrl)
        assertEquals(ImportSource.FLIPP, draft.source)
    }

    @Test
    fun fillBlankFromKeepsValuesAlreadyPresent() {
        val draft = DraftItem(name = "Lait", store = "Maxi", price = "")
        val found = FetchedOffer(name = "Lait 2 % 4 L", price = "4,99 $", store = "Metro", quantity = "4 L")
        val filled = draft.fillBlankFrom(found)
        assertEquals("Lait", filled.name)
        assertEquals("Maxi", filled.store)
        assertEquals("4,99 $", filled.price)
        assertEquals("4 L", filled.quantity)
    }

    @Test
    fun fillBlankWithKeepsTypedValuesAndFillsOnlyBlanks() {
        val typed = DraftItem(name = "Mon nom", price = "")
        val read = DraftItem(name = "Doritos", price = "3,49 $", store = "IGA", quantity = "235 g", source = ImportSource.SCREENSHOT)
        val filled = typed.fillBlankWith(read)
        assertEquals("Mon nom", filled.name)
        assertEquals("3,49 $", filled.price)
        assertEquals("IGA", filled.store)
        assertEquals("235 g", filled.quantity)
    }

    @Test
    fun fillBlankFromInventsNothing() {
        val draft = DraftItem(name = "Pain")
        val filled = draft.fillBlankFrom(FetchedOffer())
        assertEquals("Pain", filled.name)
        assertEquals("", filled.price)
        assertEquals("", filled.store)
        assertEquals("", filled.quantity)
    }

    @Test
    fun storeIsReadFromKnownGrocerySiteOnly() {
        assertEquals("Maxi", StoreSites.storeOf("https://www.maxi.ca/fr/emballage-de-cotelettes/p/20216499_KG"))
        assertEquals("Walmart", StoreSites.storeOf("https://www.walmart.ca/fr/ip/Appareil/3ZOTV6K4P8B5"))
        assertEquals("", StoreSites.storeOf("https://example.com/recette"))
        assertEquals("", StoreSites.storeOf("https://maxi.ca.evil.net/x"))
        assertEquals("", StoreSites.storeOf("market://details?id=x"))
        assertEquals("", StoreSites.storeOf("Découvrez cette offre sur Flipp!"))
        assertEquals("", StoreSites.storeOf(""))
    }

    @Test
    fun siteStoreFillsOnlyWhenStoreIsUnknown() {
        val fromSite = DraftItem(name = "Côtelettes", sourceUrl = "https://www.maxi.ca/fr/x/p/1")
        assertEquals("Maxi", fromSite.withStoreFromSite().store)

        val alreadyKnown = fromSite.copy(store = "IGA")
        assertEquals("IGA", alreadyKnown.withStoreFromSite().store)

        val flippLink = DraftItem(name = "Lait", sourceUrl = "https://click.flipp.com/aB3dE9xYz")
        assertEquals("", flippLink.withStoreFromSite().store)
    }

    @Test
    fun draftWithSameLinkIsRecognisedAsDuplicate() {
        val draft = DraftItem(name = "Lait 2 %", store = "Metro", sourceUrl = captureLink, source = ImportSource.FLIPP)
        assertTrue(
            isSameGrocery(
                existingName = "Lait", existingStore = "Maxi", existingSourceUrl = captureLink,
                name = draft.name, store = draft.store, sourceUrl = draft.sourceUrl
            )
        )
    }
}
