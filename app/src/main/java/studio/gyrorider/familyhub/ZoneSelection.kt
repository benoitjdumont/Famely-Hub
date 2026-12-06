package studio.gyrorider.familyhub

// A rectangle in the pixels of the reduced screenshot (the same pixels ML Kit reads).
data class ImageRect(val left: Int, val top: Int, val right: Int, val bottom: Int)

object ZoneMath {
    // Smallest selection kept, in image pixels. Smaller drags are taps, not zones.
    private const val MIN_SIDE_PX = 10

    // A rectangle dragged on screen (view pixels) converted to image pixels.
    // The image is shown centred, fitted to the view without distortion. Returns null for a tap or a tiny drag.
    fun toImageRect(
        startX: Float, startY: Float, endX: Float, endY: Float,
        imageWidth: Int, imageHeight: Int,
        viewWidth: Int, viewHeight: Int
    ): ImageRect? {
        if (imageWidth <= 0 || imageHeight <= 0 || viewWidth <= 0 || viewHeight <= 0) return null
        val scale = minOf(viewWidth.toFloat() / imageWidth, viewHeight.toFloat() / imageHeight)
        val offsetX = (viewWidth - imageWidth * scale) / 2f
        val offsetY = (viewHeight - imageHeight * scale) / 2f

        fun clampX(value: Float) = ((value - offsetX) / scale).coerceIn(0f, imageWidth.toFloat()).toInt()
        fun clampY(value: Float) = ((value - offsetY) / scale).coerceIn(0f, imageHeight.toFloat()).toInt()

        val left = minOf(clampX(startX), clampX(endX))
        val right = maxOf(clampX(startX), clampX(endX))
        val top = minOf(clampY(startY), clampY(endY))
        val bottom = maxOf(clampY(startY), clampY(endY))
        if (right - left < MIN_SIDE_PX || bottom - top < MIN_SIDE_PX) return null
        return ImageRect(left, top, right, bottom)
    }
}
