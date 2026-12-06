package studio.gyrorider.familyhub

// A saved screenshot of an offer, kept on this phone as the source of an article.
data class CaptureFile(
    val path: String,
    val sizeBytes: Long,
    val addedAt: Long,
    // True while an article in the grocery list still points to this capture: it is never removed.
    val inUse: Boolean
)

object CapturePolicy {
    // Starting limit for test. To be confirmed before release.
    const val LIMIT_BYTES: Long = 100L * 1024 * 1024

    // Longest side of a saved capture, in pixels. Larger images are reduced before they are saved.
    const val MAX_SIDE_PX = 1600

    // Which captures to delete, oldest first, so the total is at most limitBytes.
    // Captures in use are never chosen. If they alone exceed the limit, nothing more is deleted
    // and the caller is told the limit is still exceeded.
    fun removalsToFitLimit(files: List<CaptureFile>, limitBytes: Long = LIMIT_BYTES): Removal {
        var total = files.sumOf { it.sizeBytes }
        if (total <= limitBytes) return Removal(emptyList(), stillOverLimit = false)
        val chosen = mutableListOf<CaptureFile>()
        for (file in files.filterNot { it.inUse }.sortedBy { it.addedAt }) {
            if (total <= limitBytes) break
            chosen += file
            total -= file.sizeBytes
        }
        return Removal(chosen, stillOverLimit = total > limitBytes)
    }

    data class Removal(val files: List<CaptureFile>, val stillOverLimit: Boolean)

    // Size after reduction: longest side at most MAX_SIDE_PX, aspect ratio kept, never enlarged.
    fun reducedSize(width: Int, height: Int, maxSide: Int = MAX_SIDE_PX): Pair<Int, Int> {
        if (width <= 0 || height <= 0) return 0 to 0
        val longest = maxOf(width, height)
        if (longest <= maxSide) return width to height
        val scale = maxSide.toDouble() / longest
        return maxOf(1, Math.round(width * scale).toInt()) to maxOf(1, Math.round(height * scale).toInt())
    }
}
