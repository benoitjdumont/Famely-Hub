package studio.gyrorider.familyhub

// Where an imported article came from. Only Flipp is wired up for now.
enum class ImportSource { FLIPP, SCREENSHOT, TEXT, WEB_PAGE }

// An article read from an import, before the family confirms it.
// A blank field means "not known": nothing is invented, and the form lets the family fill it.
data class DraftItem(
    val name: String = "",
    val quantity: String = "",
    val store: String = "",
    val price: String = "",
    val sourceUrl: String = "",
    val source: ImportSource = ImportSource.TEXT
) {
    // Fills only the blank fields from another reading. Values already present are kept.
    fun fillBlankFrom(found: FetchedOffer): DraftItem = copy(
        name = name.ifBlank { found.name },
        quantity = quantity.ifBlank { found.quantity },
        store = store.ifBlank { found.store },
        price = price.ifBlank { found.price }
    )

    // Same as fillBlankFrom, from another draft (for example a screenshot reading).
    fun fillBlankWith(other: DraftItem): DraftItem = copy(
        name = name.ifBlank { other.name },
        quantity = quantity.ifBlank { other.quantity },
        store = store.ifBlank { other.store },
        price = price.ifBlank { other.price }
    )

    // When the store is unknown and the link is a known grocery site, the store is read from the site's name.
    // A store already known (from the page or the share) is kept.
    fun withStoreFromSite(): DraftItem {
        if (store.isNotBlank()) return this
        return copy(store = StoreSites.storeOf(sourceUrl))
    }

    companion object {
        fun fromSharedOffer(offer: SharedOffer, source: ImportSource): DraftItem = DraftItem(
            name = offer.name,
            quantity = offer.quantity,
            store = offer.store,
            price = offer.price,
            sourceUrl = offer.sourceUrl,
            source = source
        )
    }
}

// What an import receives. Each kind of input has its own shape.
sealed interface ImportInput {
    data class SharedText(val subject: String?, val texts: List<String>, val dataUrl: String?) : ImportInput
}

// Turns one kind of input into a draft. An extractor never saves anything:
// the family confirms the draft in the form first.
interface ImportExtractor {
    fun extract(input: ImportInput): DraftItem
}

// A short list of grocery sites whose domain name is the store's name. Any other site gives no store.
object StoreSites {
    private val stores = mapOf(
        "maxi.ca" to "Maxi",
        "walmart.ca" to "Walmart",
        "iga.net" to "IGA",
        "metro.ca" to "Metro",
        "superc.ca" to "Super C",
        "provigo.ca" to "Provigo",
        "costco.ca" to "Costco"
    )

    // "https://www.maxi.ca/fr/..." gives "Maxi". Blank for other sites, or when the address is not web.
    fun storeOf(url: String): String {
        val host = try {
            java.net.URI(url.trim()).host?.lowercase() ?: return ""
        } catch (error: Exception) {
            return ""
        }
        if (!url.trim().startsWith("https://", ignoreCase = true) &&
            !url.trim().startsWith("http://", ignoreCase = true)
        ) return ""
        val domain = host.removePrefix("www.")
        return stores[domain].orEmpty()
    }
}

// Flipp shares: the existing parser, unchanged, behind the common interface.
object FlippImportExtractor : ImportExtractor {
    override fun extract(input: ImportInput): DraftItem {
        val share = input as? ImportInput.SharedText ?: return DraftItem(source = ImportSource.FLIPP)
        val offer = FlippShareParser.parse(share.subject, share.texts, share.dataUrl)
        return DraftItem.fromSharedOffer(offer, ImportSource.FLIPP)
    }
}
