package studio.gyrorider.familyhub

import android.content.Context
import java.net.HttpURLConnection
import java.net.URL

// Details of an offer read from the page behind a Flipp link.
// A field is blank unless the page states it; nothing is guessed.
// reason explains why nothing could be read, in the app language (empty when the link simply had no offer data).
// trace lists every step of the request, for diagnosis.
data class FetchedOffer(
    val name: String = "",
    val price: String = "",
    val store: String = "",
    val quantity: String = "",
    val finalUrl: String = "",
    val reason: String = "",
    val trace: List<String> = emptyList()
) {
    val isEmpty: Boolean get() = name.isBlank() && price.isBlank() && store.isBlank() && quantity.isBlank()
}

// One HTTP response, without following redirects. Only web (http/https) pages have a body.
data class HttpResult(val code: Int, val location: String?, val contentType: String, val body: String)

// Opens one URL without following redirects. The app uses HttpURLConnection; tests use a fake.
fun interface HttpGetter {
    fun get(url: String): HttpResult
}

// Follows a shared Flipp link and reads the product name, price and store from the page.
// Supported: web pages with structured data (JSON-LD Product, og:title), and Flipp's shared-item
// pages, whose title and text hold the name, price and store. A redirect to an app or store
// link (market://, intent://, any non-web scheme) is reported, never requested.
object FlippOfferFetcher {
    private const val MAX_REDIRECTS = 6
    private const val TIMEOUT_MS = 8000
    private const val MAX_BYTES = 400_000

    // True for a web link on flipp.com or one of its subdomains, such as click.flipp.com.
    fun isFlippLink(url: String): Boolean {
        if (!isWeb(url)) return false
        val host = try { URL(url).host.lowercase() } catch (error: Exception) { return false }
        return host == "flipp.com" || host.endsWith(".flipp.com")
    }

    // Called on a background thread only: it opens network connections.
    fun fetch(link: String, context: Context? = null): FetchedOffer = fetchWith(link, androidHttp, context)

    fun fetchWith(link: String, http: HttpGetter, context: Context? = null): FetchedOffer {
        val trace = mutableListOf<String>()
        trace += context?.getString(R.string.flipp_trace_received, link) ?: "Lien reçu : $link"
        if (!isWeb(link)) {
            return FetchedOffer(
                finalUrl = link,
                reason = context?.getString(R.string.flipp_reason_invalid_url) ?: "Le lien n'est pas une adresse web : impossible de lire l'offre.",
                trace = trace
            )
        }
        return try {
            resolve(link, http, trace, context)
        } catch (error: Exception) {
            trace += context?.getString(R.string.flipp_trace_network, error.javaClass.simpleName, error.message.orEmpty())?.trim() ?: "Erreur réseau : ${error.javaClass.simpleName} ${error.message.orEmpty()}".trim()
            FetchedOffer(
                finalUrl = link,
                reason = context?.getString(R.string.flipp_reason_network) ?: "Le lien Flipp n'a pas pu être ouvert (erreur réseau). Saisis les informations.",
                trace = trace
            )
        }
    }

    private fun resolve(link: String, http: HttpGetter, trace: MutableList<String>, context: Context?): FetchedOffer {
        var current = link
        for (hop in 0..MAX_REDIRECTS) {
            val result = http.get(current)
            trace += "HTTP ${result.code} pour $current"
            if (result.code in 300..399) {
                val location = result.location?.trim().orEmpty()
                if (location.isEmpty()) {
                    trace += context?.getString(R.string.flipp_trace_no_location) ?: "Redirection sans adresse Location."
                    return FetchedOffer(
                        finalUrl = current,
                        reason = context?.getString(R.string.flipp_reason_no_redirect) ?: "Flipp a redirigé sans adresse. Saisis les informations.",
                        trace = trace
                    )
                }
                val next = resolveLocation(current, location)
                if (next == null) {
                    // Android app or store link: the offer is not on a web page this app can read.
                    trace += context?.getString(R.string.flipp_trace_non_web, schemeOf(location).orEmpty(), location) ?: "Redirection vers une adresse non web (${schemeOf(location)}) : $location, non suivie."
                    return FetchedOffer(
                        finalUrl = current,
                        reason = context?.getString(R.string.flipp_reason_app_redirect) ?: "Flipp renvoie vers son application ou le Play Store, pas vers une page web de l'offre. Impossible de lire le nom, le prix ni le magasin. Saisis les informations.",
                        trace = trace
                    )
                }
                trace += context?.getString(R.string.flipp_trace_location, next) ?: "  → Location : $next"
                current = next
                if (hop == MAX_REDIRECTS) break
                continue
            }
            if (result.code !in 200..299) {
                trace += context?.getString(R.string.flipp_trace_status, result.code) ?: "Statut ${result.code} : aucune donnée lue."
                return FetchedOffer(
                    finalUrl = current,
                    reason = context?.getString(R.string.flipp_reason_http_error, result.code) ?: "Le lien Flipp n'est pas accessible (erreur ${result.code}). Saisis les informations.",
                    trace = trace
                )
            }
            trace += context?.getString(R.string.flipp_trace_final, current, result.contentType, result.body.length) ?: "Page finale : $current (${result.contentType}, ${result.body.length} caractères)"
            val jsonLdCount = Regex("application/ld\\+json", RegexOption.IGNORE_CASE).findAll(result.body).count()
            trace += context?.getString(R.string.flipp_trace_jsonld, jsonLdCount, metaContent(result.body, "og:title").ifBlank { "absent" }) ?: "JSON-LD : $jsonLdCount ; og:title : " + metaContent(result.body, "og:title").ifBlank { "absent" }
            trace += context?.getString(R.string.flipp_trace_title, titleOf(result.body).ifBlank { "absent" }) ?: "Titre : " + titleOf(result.body).ifBlank { "absent" }
            trace += context?.getString(R.string.flipp_trace_visible, visibleText(result.body).take(240)) ?: "Texte visible (début) : " + visibleText(result.body).take(240)
            val found = extract(result.body)
            val withSource = found.copy(finalUrl = current, trace = trace)
            return if (found.isEmpty) {
                withSource.copy(reason = context?.getString(R.string.flipp_reason_no_details) ?: "La page du lien ne contient pas les détails de l'offre. Saisis les informations.")
            } else {
                withSource
            }
        }
        trace += context?.getString(R.string.flipp_trace_redirects, MAX_REDIRECTS) ?: "Trop de redirections (plus de $MAX_REDIRECTS)."
        return FetchedOffer(
            finalUrl = current,
            reason = context?.getString(R.string.flipp_reason_too_many_redirects) ?: "Trop de redirections Flipp. Saisis les informations.",
            trace = trace
        )
    }

    // The absolute web address a redirect points to, or null for any non-web scheme (market://, intent://...).
    fun resolveLocation(base: String, location: String): String? {
        if (schemeOf(location) != null) return if (isWeb(location)) location else null
        return try {
            URL(URL(base), location).toString().takeIf { isWeb(it) }
        } catch (error: Exception) {
            null
        }
    }

    // "market", "intent", "https"... or null when the text has no scheme.
    fun schemeOf(location: String): String? =
        Regex("^([a-zA-Z][a-zA-Z0-9+.-]*):").find(location.trim())?.groupValues?.get(1)?.lowercase()

    private fun isWeb(url: String): Boolean =
        url.startsWith("https://", ignoreCase = true) || url.startsWith("http://", ignoreCase = true)

    private val androidHttp = HttpGetter { url ->
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            instanceFollowRedirects = false
            connectTimeout = TIMEOUT_MS
            readTimeout = TIMEOUT_MS
            requestMethod = "GET"
            setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) FamilyHub")
            setRequestProperty("Accept", "text/html,application/xhtml+xml")
        }
        try {
            val code = connection.responseCode
            val location = connection.getHeaderField("Location")
            val contentType = connection.contentType.orEmpty()
            val body = if (code in 200..299) readBody(connection) else ""
            HttpResult(code, location, contentType, body)
        } finally {
            connection.disconnect()
        }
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

    // Reads offer data from a page. Pure function: used by the app and by the unit tests.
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
        if (name.isBlank()) name = metaContent(html, "og:title")

        // Flipp's shared-item page: "Shared from Flipp: <produit> - <marchand>" in the title.
        var merchant = ""
        if (name.isBlank() || FlippShareParser.isGenericText(name)) {
            val fromTitle = Regex("^\\s*Shared from Flipp:\\s*(.+?)\\s+-\\s+(.+?)\\s*$")
                .find(decodeEntities(titleOf(html)))
            if (fromTitle != null) {
                name = fromTitle.groupValues[1]
                merchant = fromTitle.groupValues[2].replace(Regex("\\s+(Canada|CA|US|USA)$"), "").trim()
            }
        }
        val text = visibleText(html)
        if (price.isBlank() && name.isNotBlank()) {
            // The price that follows the product name in the page text.
            val at = text.indexOf(decodeEntities(name), ignoreCase = true)
            if (at >= 0) {
                val after = text.substring(at, minOf(text.length, at + 300))
                Regex("\\$\\s?(\\d{1,4}[.,]\\d{2})").find(after)?.let { price = priceOf(it.groupValues[1]) }
            }
        }
        if (store.isBlank()) {
            store = Regex("une offre de\\s+([^!.,]+?)\\s+sur Flipp", RegexOption.IGNORE_CASE)
                .find(text)?.groupValues?.get(1).orEmpty()
        }
        if (store.isBlank()) store = merchant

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

    private fun titleOf(html: String): String =
        Regex("<title[^>]*>(.*?)</title>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
            .find(html)?.groupValues?.get(1)?.trim().orEmpty()

    // Visible text of a page: scripts, styles and tags removed, spaces collapsed.
    fun visibleText(html: String): String = decodeEntities(
        html
            .replace(Regex("(?is)<(script|style)[^>]*>.*?</\\1>"), " ")
            .replace(Regex("<[^>]+>"), " ")
    ).replace(Regex("\\s+"), " ").trim()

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
        .replace("&nbsp;", " ")
}
