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

    // ---- Redirections and links, with a fake HTTP client (no network in tests) ----

    private val clickLink = "https://click.flipp.com/h8pE/6qdo6wzn"
    private val itemLink = "https://share.flipp.com/flipp/items/1057167789/share?channel_type=flipp&locale=fr_CA"
    private val itemHtml = """
        <html><head><title>Shared from Flipp: Ens. de construction Premier Ball Pokémon de LEGO - Walmart Canada</title></head>
        <body><h1>Ens. de construction Premier Ball Pokémon de LEGO LEGO®</h1>
        <p>une offre de Walmart sur Flipp!</p><span>$5.86</span>
        <p>Télécharger l'application Flipp</p></body></html>
    """.trimIndent()

    private fun fake(vararg answers: Pair<String, HttpResult>): HttpGetter {
        val map = answers.toMap()
        return HttpGetter { url -> map[url] ?: error("unexpected request to $url") }
    }

    @Test
    fun marketRedirectIsReportedAndNeverRequested() {
        val http = HttpGetter { url ->
            if (url == clickLink) HttpResult(301, "market://details?id=com.wishabi.flipp", "", "")
            else error("market:// must never be requested: $url")
        }
        val offer = FlippOfferFetcher.fetchWith(clickLink, http)
        assertTrue(offer.isEmpty)
        assertTrue(offer.reason.contains("Play Store"))
        assertTrue(offer.trace.any { it.contains("non web (market)") && it.contains("market://details?id=com.wishabi.flipp") })
    }

    @Test
    fun intentRedirectIsReportedWithoutCrash() {
        val http = fake(clickLink to HttpResult(302, "intent://share?id=1#Intent;scheme=flipp;end", "", ""))
        val offer = FlippOfferFetcher.fetchWith(clickLink, http)
        assertTrue(offer.isEmpty)
        assertTrue(offer.reason.contains("Play Store"))
    }

    @Test
    fun accessibleWebItemPageGivesNameStoreAndPrice() {
        val http = fake(
            clickLink to HttpResult(302, itemLink, "", ""),
            itemLink to HttpResult(200, null, "text/html; charset=utf-8", itemHtml)
        )
        val offer = FlippOfferFetcher.fetchWith(clickLink, http)
        assertEquals("Ens. de construction Premier Ball Pokémon de LEGO", offer.name)
        assertEquals("5,86 $", offer.price)
        assertEquals("Walmart", offer.store)
        assertEquals("", offer.reason)
        assertEquals(itemLink, offer.finalUrl)
    }

    @Test
    fun linkWithoutOfferDataSaysSo() {
        val http = fake(
            clickLink to HttpResult(200, null, "text/html", "<html><head><title>Flipp</title></head><body>Télécharger</body></html>")
        )
        val offer = FlippOfferFetcher.fetchWith(clickLink, http)
        assertTrue(offer.isEmpty)
        assertTrue(offer.reason.contains("ne contient pas"))
    }

    @Test
    fun inaccessibleLinkGivesStatusCode() {
        val offer = FlippOfferFetcher.fetchWith(clickLink, fake(clickLink to HttpResult(404, null, "", "")))
        assertTrue(offer.isEmpty)
        assertTrue(offer.reason.contains("erreur 404"))
    }

    @Test
    fun networkErrorDoesNotCrash() {
        val http = HttpGetter { throw java.io.IOException("timeout") }
        val offer = FlippOfferFetcher.fetchWith(clickLink, http)
        assertTrue(offer.isEmpty)
        assertTrue(offer.reason.contains("erreur réseau"))
    }

    @Test
    fun notAWebAddressIsRejectedWithoutRequest() {
        val http = HttpGetter { error("no request expected") }
        val offer = FlippOfferFetcher.fetchWith("market://details?id=x", http)
        assertTrue(offer.isEmpty)
        assertTrue(offer.reason.contains("pas une adresse web"))
    }

    @Test
    fun redirectWithoutLocationDoesNotCrash() {
        val offer = FlippOfferFetcher.fetchWith(clickLink, fake(clickLink to HttpResult(302, null, "", "")))
        assertTrue(offer.isEmpty)
        assertTrue(offer.reason.isNotBlank())
    }

    @Test
    fun endlessRedirectsStop() {
        val http = HttpGetter { HttpResult(302, clickLink, "", "") }
        val offer = FlippOfferFetcher.fetchWith(clickLink, http)
        assertTrue(offer.reason.contains("Trop de redirections"))
    }

    @Test
    fun relativeAndNonWebLocations() {
        assertEquals("https://flipp.com/fr/offre", FlippOfferFetcher.resolveLocation(clickLink, "https://flipp.com/fr/offre"))
        assertEquals("https://click.flipp.com/abc", FlippOfferFetcher.resolveLocation(clickLink, "/abc"))
        assertEquals(null, FlippOfferFetcher.resolveLocation(clickLink, "market://details?id=x"))
        assertEquals("market", FlippOfferFetcher.schemeOf("market://details?id=x"))
        assertEquals(null, FlippOfferFetcher.schemeOf("/relative/path"))
    }
}
