package studio.gyrorider.familyhub

import java.net.HttpURLConnection
import java.net.URL

// Details of an offer read from the page behind a Flipp link.
// Each field is blank unless the page states it in structured data; nothing is guessed.
// trace lists every step of the request (redirects, status, what was found), for diagnosis.
data class FetchedOffer(
    val name: String = "",
    val price: String = "",
    val store: String = "",
    val quantity: String = "",
    val finalUrl: String = "",
    val trace: List<String> = emptyList()
) {
    val isEmpty: Boolean get() = name.isBlank() && price.isBlank() && store.isBlank() && quantity.isBlank()
}

// Follows a shared Flipp link to its page and reads the product name, price, store and
// quantity from the page's structured data (JSON-LD Product, or Open Graph title).
object FlippOfferFetcher {
    private const val MAX_REDIRECTS = 6
    private const val TIMEOUT_MS = 8000
    private const val MAX_BYTES = 400_000

    // True for a web link on flipp.com or one of its subdomains, such as click.flipp.com.
    fun isFlippLink(url: String): Boolean {
        if (!url.startsWith("https://", ignoreCase = true) && !url.startsWith("http://", ignoreCase = true)) {
            return false
        }
        val host = try { URL(url).host.lowercase() } catch (error: Exception) { return false }
        return host == "flipp.com" || host.endsWith(".flipp.com")
    }

    // Called on a background thread only: it opens network connections.
    fun fetch(link: String): FetchedOffer {
        val trace = mutableListOf<String>()
        if (!link.startsWith("https://", ignoreCase = true) && !link.startsWith("http://", ignoreCase = true)) {
            return FetchedOffer(finalUrl = link, trace = listOf("Lien non web, pas de requête : $link"))
        }
        return try {
            resolve(link, trace)
        } catch (error: Exception) {
            trace += "Erreur réseau : ${error.javaClass.simpleName} ${error.message.orEmpty()}".trim()
            FetchedOffer(finalUrl = link, trace = trace)
        }
    }

    private fun resolve(link: String, trace: MutableList<String>): FetchedOffer {
        var current = link
        trace += "Lien reçu : $current"
        for (hop in 0..MAX_REDIRECTS) {
            val connection = open(current)
            val code = connection.responseCode
            trace += "HTTP $code pour $current"
            if (code in 300..399 && hop < MAX_REDIRECTS) {
                val location = connection.getHeaderField("Location")
                connection.disconnect()
                if (location.isNullOrBlank()) {
                    trace += "Redirection sans en-tête Location : arrêt"
                    return FetchedOffer(finalUrl = current, trace = trace)
                }
                current = URL(URL(current), location).toString()
                trace += "  → Location : $current"
                continue
            }
            if (code !in 200..299) {
                connection.disconnect()
                trace += "Statut non réussi : aucune donnée lue"
                return FetchedOffer(finalUrl = current, trace = trace)
            }
            val contentType = connection.contentType.orEmpty()
            val body = readBody(connection)
            connection.disconnect()
            trace += "Page finale : $current ($contentType, ${body.length} caractères)"
            val found = extract(body)
            val jsonLdCount = Regex("application/ld\\+json", RegexOption.IGNORE_CASE).findAll(body).count()
            trace += "Données structurées JSON-LD : $jsonLdCount ; og:title : " +
                (metaContent(body, "og:title").ifBlank { "absent" })
            trace += "Texte visible (début) : " + visibleText(body).take(240)
            return found.copy(finalUrl = current, trace = trace)
        }
        trace += "Trop de redirections (plus de $MAX_REDIRECTS)"
        return FetchedOffer(finalUrl = current, trace = trace)
    }

    private fun open(url: String): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            instanceFollowRedirects = false
            connectTimeout = TIMEOUT_MS
            readTimeout = TIMEOUT_MS
            requestMethod = "GET"
            setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) FamilyHub")
            setRequestProperty("Accept", "text/html,application/xhtml+xml")
        }

    private fun readBody(connection: HttpURLConnection): String =
        connection.inputStream.use { stream ->
            val buffer = ByteArray(MAX_BYTES)
            var total = 0
            while (total < MAX_BYTES) {
                val read = stream.read(buffer, total, MAX_BYTES - total)
                if (read < 0) break
                total += read
            }
            String(buffer, 0, total, Charsets.UTF_8)
        }

    // Reads structured data from a page. Pure function: used by the app and by the unit tests.
    fun extract(html: String): FetchedOffer {
        val jsonLd = Regex(
            "<script[^>]*application/ld\\+json[^>]*>(.*?)</script>",
            setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)
        ).findAll(html).map { it.groupValues[1] }.toList()

        val product = jsonLd.firstOrNull { Regex("\"@type\"\\s*:\\s*\"Product\"").containsMatchIn(it) }
        var name = ""
        var price = ""
        var store = ""
        if (product != null) {
            name = jsonString(product, "name")
            // The first "offers" block holds the price; its "seller" holds the store.
            val offers = product.substringAfter("\"offers\"", "")
            price = priceOf(jsonString(offers, "price"))
            store = jsonString(offers.substringAfter("\"seller\"", ""), "name")
        }
        if (name.isBlank()) {
            name = metaContent(html, "og:title")
        }
        name = decodeEntities(name).trim()
        if (name.isBlank() || FlippShareParser.isGenericText(name)) name = ""
        store = decodeEntities(store).trim()
        if (store.isBlank() || FlippShareParser.isGenericText(store) || store.equals("flipp", true)) store = ""
        return FetchedOffer(
            name = name,
            price = price,
            store = store,
            quantity = FlippShareParser.quantityOf(name)
        )
    }

    // Visible text of a page: scripts, styles and tags removed, spaces collapsed.
    fun visibleText(html: String): String = html
        .replace(Regex("(?is)<(script|style)[^>]*>.*?</\\1>"), " ")
        .replace(Regex("<[^>]+>"), " ")
        .replace(Regex("\\s+"), " ")
        .trim()

    private fun jsonString(source: String, key: String): String =
        Regex("\"$key\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"").find(source)
            ?.groupValues?.get(1)
            ?.replace("\\\"", "\"")
            ?.replace("\\/", "/")
            .orEmpty()

    // "4.99" or "4,99" becomes "4,99 $". Anything that is not a plain number is dropped.
    private fun priceOf(raw: String): String {
        val number = raw.trim().replace(',', '.')
        if (!Regex("\\d{1,6}(\\.\\d{1,2})?").matches(number)) return ""
        val parts = number.split('.') + "00"
        return "${parts[0]},${parts[1].padEnd(2, '0').take(2)} $"
    }

    private fun metaContent(html: String, property: String): String {
        val tag = Regex("<meta[^>]*property=[\"']$property[\"'][^>]*>", RegexOption.IGNORE_CASE)
            .find(html)?.value ?: return ""
        return Regex("content=[\"']([^\"']*)[\"']", RegexOption.IGNORE_CASE)
            .find(tag)?.groupValues?.get(1).orEmpty()
    }

    private fun decodeEntities(value: String): String = value
        .replace("&amp;", "&")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .replace("&#x27;", "'")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
}
