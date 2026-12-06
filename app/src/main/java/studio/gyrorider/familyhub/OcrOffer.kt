package studio.gyrorider.familyhub

// One line of text read from a screenshot, with its position in pixels.
data class OcrLine(val text: String, val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val height: Int get() = (bottom - top).coerceAtLeast(1)
    val centerY: Int get() = (top + bottom) / 2
}

// A proposed article read from one part of a screenshot. Every field is still to be confirmed in the form.
data class OfferCandidate(val draft: DraftItem, val lines: List<OcrLine>)

object OcrOfferParser {
    private val priceLine = Regex(
        "\\$\\s?\\d{1,4}(?:[.,]\\d{1,2})?|\\d{1,4}(?:[.,]\\d{1,2})?\\s?\\$|\\d{1,3}\\s?¢"
    )

    // Lines inside a rectangle chosen by the family. A line is kept when its centre is inside.
    fun linesInZone(lines: List<OcrLine>, left: Int, top: Int, right: Int, bottom: Int): List<OcrLine> =
        lines.filter { it.centerY in top..bottom && (it.left + it.right) / 2 in left..right }

    // One candidate per price found. Each candidate takes the lines close to its price, so an
    // offer is not mixed with the one next to it. Without any price, there are no candidates:
    // the family then types the article.
    fun candidates(lines: List<OcrLine>): List<OfferCandidate> {
        val sorted = lines.sortedBy { it.centerY }
        val prices = sorted.filter { priceLine.containsMatchIn(it.text) }
        return prices.map { price ->
            val reach = price.height * 3
            val near = sorted.filter { kotlin.math.abs(it.centerY - price.centerY) <= reach }
            OfferCandidate(draftOf(near), near)
        }
    }

    // The same reading as a Flipp share: name, price, store and quantity from the text, nothing invented.
    fun draftOf(lines: List<OcrLine>): DraftItem {
        val texts = lines.sortedWith(compareBy({ it.top }, { it.left })).map { it.text }
        val offer = FlippShareParser.parse(subject = null, texts = texts, dataUrl = null)
        return DraftItem.fromSharedOffer(offer, ImportSource.SCREENSHOT)
    }
}
