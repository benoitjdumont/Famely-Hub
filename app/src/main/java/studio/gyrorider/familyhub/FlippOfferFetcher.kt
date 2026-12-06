package studio.gyrorider.familyhub

import java.net.HttpURLConnection
import java.net.URL

// Details of an offer read from the page behind a Flipp link.
// Each field is blank unless the page states it in structured data; nothing is guessed.
data class FetchedOffer(
    val name: String = "",
    val price: String = "",
    val store: String = "",
    val finalUrl: String = ""
) {
    val isEmpty: Boolean get() = name.isBlank() && price.isBlank() && store.isBlank()
}

// Follows a shared Flipp link to its page and reads the product name, price and store
// from the page's structured data (JSON-LD Product, or Open Graph title).
// Pages that only build their content in JavaScript give nothing here: the caller then
// keeps the form empty for the family to fill in.
object FlippOfferFetcher {
    private const val MAX_REDIRECTS = 5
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
    fun fetch(link: String): FetchedOffer? {
        if (!link.startsWith("https://", ignoreCase = true) && !link.startsWith("http://", ignoreCase = true)) {
            return null
        }
        return try {
            resolve(link)
        } catch (error: Exception) {
            null
        }
    }

    private fun resolve(link: String): FetchedOffer {
        var current = link
        for (hop in 0..MAX_REDIRECTS) {
            val connection = open(current)
            val code = connection.responseCode
            if (code in 300..399 && hop < MAX_REDIRECTS) {
                val location = connection.getHeaderField("Location")
                connection.disconnect()
                if (location.isNullOrBlank()) return FetchedOffer(finalUrl = current)
                current = URL(URL(current), location).toString()
                continue
            }
            if (code !in 200..299) {
                connection.disconnect()
                return FetchedOffer(finalUrl = current)
            }
            val body = readBody(connection)
            connection.disconnect()
            return extract(body).copy(finalUrl = current)
        }
        return FetchedOffer(finalUrl = current)
    }

    private fun open(url: String): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            instanceFollowRedirects = false
            connectTimeout = TIMEOUT_MS
            readTimeout = TIMEOUT_MS
            requestMethod = "GET"
            setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android) FamilyHub")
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
        return FetchedOffer(name = name, price = price, store = store)
    }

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
        val (whole, cents) = (number.split('.') + "00").let { it[0] to it[1].padEnd(2, '0').take(2) }
        return "$whole,$cents $"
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
