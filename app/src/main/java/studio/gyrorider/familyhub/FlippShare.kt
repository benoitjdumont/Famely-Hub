package studio.gyrorider.familyhub

// What Flipp sent for one offer, split into fields the grocery form can prefill.
// A field is blank when it is not reliably known: nothing is invented.
data class SharedOffer(
    val name: String,
    val price: String,
    val store: String,
    val sourceUrl: String,
    val quantity: String = ""
)

// Turns the raw share (subject, text, HTML text, links) into a product name, a price,
// a store and a link. The link is kept apart from the descriptive text, and generic
// share sentences such as "Découvrez cette offre sur Flipp!" are never used as a name.
object FlippShareParser {
    private val urlRegex = Regex("https?://[^\\s<>\"]+", RegexOption.IGNORE_CASE)
    private val tagRegex = Regex("<[^>]+>")
    // "4,99 $", "4.99$", "$4,99", "89 ¢"
    private val priceRegex = Regex(
        "\\$\\s?\\d{1,4}(?:[.,]\\d{1,2})?|\\d{1,4}(?:[.,]\\d{1,2})?\\s?\\$|\\d{1,3}\\s?¢"
    )
    // "chez Maxi", "Magasin : IGA", "Store: Costco" (stops at a line end). A bare "store" is not
    // enough: "Store brand" is a product word, not a store name.
    private val storeRegex = Regex(
        "(?:\\bchez\\s+|\\bmagasin\\s*:\\s*|\\bstore\\s*:\\s*)([\\p{L}0-9&'.\\- ]{2,40})",
        RegexOption.IGNORE_CASE
    )

    // Sentences Flipp or other apps put around a shared link. They describe the share, not the product.
    // Matched on normalised text (lowercase, ’ replaced by ', accents kept).
    // "235 g", "4 L", "1,5 kg", "12 unités", "454 g". The unit must follow the number directly.
    private val quantityRegex = Regex(
        "(\\d+(?:[.,]\\d+)?)\\s?(kg|g|ml|l|lb|oz|unités?|pièces?|pcs|pqt|pk|rouleaux?)(?![\\p{L}])",
        RegexOption.IGNORE_CASE
    )

    // Returns "235 g" style text, or "" when no quantity is written.
    fun quantityOf(value: String): String {
        val match = quantityRegex.find(value) ?: return ""
        return "${match.groupValues[1].replace('.', ',')} ${match.groupValues[2]}"
    }

    // A page title ending with its site: " - Walmart.ca", " - IGA.com".
    private val siteSuffix = Regex("\\s-\\s([\\p{L}0-9&' ]{2,30})\\.(?:ca|com)\\s*$", RegexOption.IGNORE_CASE)

    private val genericPatterns = listOf(
        Regex("^d[ée]couvrez\\b.*"),
        Regex("^d[ée]couvrir\\b.*"),
        Regex("^check out\\b.*"),
        Regex("^discover\\b.*"),
        Regex("^offre\\s+partag[ée]e?\\b.*"),
        Regex("^partag[ée]e?\\s+(de\\s+texte|depuis|via|avec)\\b.*"),
        Regex("^partage\\s+de\\s+texte\\b.*"),
        Regex("^text\\s+shar(e|ing)\\b.*"),
        Regex("^shared?\\s+(text|from|via|with)\\b.*"),
        Regex("^flipp\\W*$"),
        Regex("\\b(sur|on|from|de)\\s+flipp\\b.*")
    )

    // Removes the phrases above from inside a text, so a sentence that is mostly generic is not kept as a name.
    // (?iu): case-insensitive including accented capitals such as "Découvrez".
    private val genericPhrase = Regex(
        "(?iu)d[ée]couvrez\\s+cette\\s+offre\\s+(sur|on)\\s+flipp\\W*|" +
            "offre\\s+partag[ée]e?\\s*(depuis\\s+flipp)?\\W*|" +
            "partage\\s+de\\s+texte\\W*|partag[ée]\\s+depuis\\s+flipp\\W*|" +
            "check out this (deal|offer)\\s+(on|from)\\s+flipp\\W*|" +
            "text sharing\\W*|shared? (text|from flipp)\\W*"
    )

    fun isGenericText(value: String): Boolean {
        val normalized = normalize(value)
        if (normalized.isEmpty()) return true
        return genericPatterns.any { it.containsMatchIn(normalized) }
    }

    fun parse(subject: String?, texts: List<String>, dataUrl: String?): SharedOffer {
        val joined = texts.joinToString("\n")
        val plain = joined
            .replace(tagRegex, "\n")
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace("&#39;", "'")

        val link = urlRegex.find(plain)?.value?.trimEnd('.', ',', ';', ')', ']', '>')
            ?: dataUrl?.takeIf { it.startsWith("http", ignoreCase = true) }.orEmpty()

        val price = priceRegex.find(plain)?.value?.trim().orEmpty()
        val storeInText = storeRegex.find(plain)?.groupValues?.get(1)?.trim()
            ?.trimEnd('.', ',', ':', '-', ' ')
            ?.takeUnless { isGenericText(it) || it.equals("flipp", ignoreCase = true) }
            .orEmpty()
        // Web page titles end with the site: "<produit> - Walmart.ca" gives the store "Walmart".
        val storeInSubject = siteSuffix.find(subject.orEmpty())?.groupValues?.get(1)?.trim().orEmpty()
        val store = storeInText.ifBlank { storeInSubject }

        // Subject first when it names a product; otherwise the first line that names one.
        val fromSubject = cleanName(subject.orEmpty(), price, store)
        val fromText = plain.lineSequence()
            .map { cleanName(it, price, store) }
            .firstOrNull { it.isNotBlank() }
            .orEmpty()
        val name = fromSubject.takeIf { it.isNotBlank() } ?: fromText

        return SharedOffer(
            name = name.take(200),
            price = price,
            store = store,
            sourceUrl = link,
            quantity = quantityOf(name.ifBlank { plain })
        )
    }

    // Returns a product name, or "" when the text holds only the link, prices or generic sentences.
    private fun cleanName(raw: String, price: String, store: String): String {
        var value = urlRegex.replace(raw, " ")
        // Remove the whole "chez <store>" phrase first, so no dangling word is left behind.
        value = storeRegex.replace(value, " ")
        value = genericPhrase.replace(value, " ")
        if (price.isNotEmpty()) value = value.replace(price, " ")
        // "Lait 2 % - 4,99 $" style separators: keep what comes before them.
        value = value.split(" - ", " — ", " | ").first()
        val cleaned = value
            .replace(priceRegex, " ")
            .replace(Regex("\\s+"), " ")
            .trim(' ', '-', '–', '—', '|', ':', '•', '.', ',', '!', '?')
            .trim()
        if (cleaned.isEmpty()) return ""
        if (!cleaned.any { it.isLetter() }) return ""
        if (isGenericText(cleaned)) return ""
        if (cleaned.equals(store, ignoreCase = true)) return ""
        return cleaned
    }

    private fun normalize(value: String): String =
        value.trim().lowercase().replace('’', '\'').replace(urlRegex, " ")
            .replace(Regex("\\s+"), " ").trim()
}

// Two grocery rows are the same offer when they share a link, or else a name and a store.
fun isSameGrocery(
    existingName: String,
    existingStore: String,
    existingSourceUrl: String,
    name: String,
    store: String,
    sourceUrl: String
): Boolean {
    if (sourceUrl.isNotBlank() && existingSourceUrl == sourceUrl) return true
    return normalizeGroceryKey(existingName) == normalizeGroceryKey(name) &&
        normalizeGroceryKey(existingStore) == normalizeGroceryKey(store)
}

private fun normalizeGroceryKey(value: String): String =
    value.lowercase().replace(Regex("\\s+"), " ").trim()
