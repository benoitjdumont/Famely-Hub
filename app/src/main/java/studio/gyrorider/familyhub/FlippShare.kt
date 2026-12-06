package studio.gyrorider.familyhub

// What Flipp sent for one offer, split into fields the grocery form can prefill.
// Every field may be blank: the family still edits them before anything is saved.
data class SharedOffer(
    val name: String,
    val price: String,
    val store: String,
    val sourceUrl: String
)

// Turns the raw share (subject, text, HTML text, links) into a product name, a price,
// a store and a link. The link is kept apart from the descriptive text.
object FlippShareParser {
    private val urlRegex = Regex("https?://[^\\s<>\"]+", RegexOption.IGNORE_CASE)
    private val tagRegex = Regex("<[^>]+>")
    // "4,99 $", "4.99$", "$4,99", "2 pour 5 $" is not a unit price, so it is left alone.
    private val priceRegex = Regex(
        "\\$\\s?\\d{1,4}(?:[.,]\\d{1,2})?|\\d{1,4}(?:[.,]\\d{1,2})?\\s?\\$|\\d{1,3}\\s?¢"
    )
    // "chez Maxi", "at Walmart", "Magasin : IGA", "Store: Costco" (stops at a line end or a separator).
    private val storeRegex = Regex(
        "(?:\\bchez|\\bat|\\bmagasin|\\bstore)\\s*:?\\s*([\\p{L}0-9&'’.\\- ]{2,40})",
        RegexOption.IGNORE_CASE
    )
    private val genericWords = setOf("flipp", "partagé", "partagée", "offre", "offre partagée")

    fun parse(subject: String?, texts: List<String>, dataUrl: String?): SharedOffer {
        val joined = texts.joinToString("\n")
        val plain = joined
            .replace(tagRegex, "\n")
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")

        val link = urlRegex.find(plain)?.value?.trimEnd('.', ',', ';', ')', ']', '>')
            ?: dataUrl?.takeIf { it.startsWith("http", ignoreCase = true) }.orEmpty()

        val price = priceRegex.find(plain)?.value?.trim().orEmpty()
        val store = storeRegex.find(plain)?.groupValues?.get(1)?.trim()
            ?.trimEnd('.', ',', ':', '-', ' ')
            .orEmpty()

        // The product name is the subject when Flipp gives a real one, otherwise the first
        // meaningful line of the text, with the link, price and store phrase removed.
        val fromSubject = cleanName(subject.orEmpty(), price, store)
        val fromText = plain.lineSequence()
            .map { cleanName(it, price, store) }
            .firstOrNull { it.isNotBlank() && it.lowercase() !in genericWords }
            .orEmpty()
        val name = fromSubject.takeIf { it.isNotBlank() && it.lowercase() !in genericWords }
            ?: fromText

        return SharedOffer(
            name = name.take(80),
            price = price,
            store = store,
            sourceUrl = link
        )
    }

    private fun cleanName(raw: String, price: String, store: String): String {
        var value = urlRegex.replace(raw, " ")
        if (price.isNotEmpty()) value = value.replace(price, " ")
        value = storeRegex.replace(value, " ")
        // "Lait 2 % - 4,99 $" style separators: keep what comes before them.
        value = value.split(" - ", " — ", " | ").first()
        return value
            .replace(priceRegex, " ")
            .replace(Regex("\\s+"), " ")
            .trim(' ', '-', '–', '—', '|', ':', '•', '.', ',')
            .trim()
            .let { if (store.isNotEmpty() && it.equals(store, ignoreCase = true)) "" else it }
    }
}

// Two grocery rows are the same offer when they share a link, or else a name and a store.
// Used before adding, so sharing the same Flipp offer twice does not add it twice.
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
