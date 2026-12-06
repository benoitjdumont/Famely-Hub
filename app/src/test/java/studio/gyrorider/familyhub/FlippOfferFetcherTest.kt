package studio.gyrorider.familyhub

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FlippOfferFetcherTest {
    @Test
    fun readsProductNamePriceAndStoreFromStructuredData() {
        val html = """
            <html><head>
            <meta property="og:title" content="Titre de secours">
            <script type="application/ld+json">
            {"@context":"https://schema.org","@type":"Product","name":"Lait 2 % 4 L",
             "offers":{"@type":"Offer","price":"4.99","priceCurrency":"CAD",
                       "seller":{"@type":"Organization","name":"Maxi"}}}
            </script></head><body></body></html>
        """.trimIndent()
        val offer = FlippOfferFetcher.extract(html)
        assertEquals("Lait 2 % 4 L", offer.name)
        assertEquals("4,99 $", offer.price)
        assertEquals("Maxi", offer.store)
    }

    @Test
    fun fallsBackToOpenGraphTitleWithoutInventingPriceOrStore() {
        val html = """<html><head><meta property="og:title" content="Beurre 454 g"></head></html>"""
        val offer = FlippOfferFetcher.extract(html)
        assertEquals("Beurre 454 g", offer.name)
        assertEquals("", offer.price)
        assertEquals("", offer.store)
    }

    @Test
    fun genericOpenGraphTitleIsIgnored() {
        val html = """<html><head><meta property="og:title" content="Découvrez cette offre sur Flipp!"></head></html>"""
        assertTrue(FlippOfferFetcher.extract(html).isEmpty)
    }

    @Test
    fun flippSiteNameIsNotTakenAsStore() {
        val html = """
            <script type="application/ld+json">
            {"@type":"Product","name":"Oeufs","offers":{"price":"3.49",
             "seller":{"name":"Flipp"}}}
            </script>
        """.trimIndent()
        assertEquals("", FlippOfferFetcher.extract(html).store)
    }

    @Test
    fun pageWithoutStructuredDataGivesNothing() {
        // A page that builds its content in JavaScript only.
        val html = """<html><head><title>Flipp</title></head><body><div id="app"></div></body></html>"""
        assertTrue(FlippOfferFetcher.extract(html).isEmpty)
    }

    @Test
    fun pricesAreFormattedAsCanadianDollars() {
        val html = """<script type="application/ld+json">{"@type":"Product","name":"Pain","offers":{"price":"4"}}</script>"""
        assertEquals("4,00 $", FlippOfferFetcher.extract(html).price)
    }

    @Test
    fun nonNumericPriceIsDropped() {
        val html = """<script type="application/ld+json">{"@type":"Product","name":"Pain","offers":{"price":"voir site"}}</script>"""
        assertEquals("", FlippOfferFetcher.extract(html).price)
    }

    @Test
    fun recognisesFlippLinksOnly() {
        assertTrue(FlippOfferFetcher.isFlippLink("https://click.flipp.com/aB3dE9xYz"))
        assertTrue(FlippOfferFetcher.isFlippLink("https://flipp.com/fr/offre"))
        assertFalse(FlippOfferFetcher.isFlippLink("https://evilflipp.com/x"))
        assertFalse(FlippOfferFetcher.isFlippLink("https://flipp.com.evil.net/x"))
        assertFalse(FlippOfferFetcher.isFlippLink("https://example.com/x"))
        assertFalse(FlippOfferFetcher.isFlippLink(""))
    }
}
