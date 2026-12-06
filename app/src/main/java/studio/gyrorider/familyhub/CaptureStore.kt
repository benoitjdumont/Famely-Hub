package studio.gyrorider.familyhub

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import java.io.File
import java.io.FileOutputStream

// Keeps a copy of a shared screenshot in this app's private folder, reduced in size.
// The original stays wherever the other app keeps it.
object CaptureStore {
    private const val FOLDER = "captures"

    // Reads the image, reduces it (see CapturePolicy.reducedSize) and writes a JPEG. Returns the file path, or null.
    fun saveFromUri(context: Context, uri: Uri, now: Long = System.currentTimeMillis()): String? {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            val (targetWidth, targetHeight) = CapturePolicy.reducedSize(bounds.outWidth, bounds.outHeight)
            if (targetWidth <= 0 || targetHeight <= 0) return null

            val decodeOptions = BitmapFactory.Options().apply {
                // Coarse subsampling first, so a large screenshot does not fill memory.
                inSampleSize = sampleSizeFor(bounds.outWidth, bounds.outHeight, targetWidth)
            }
            val decoded = context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, decodeOptions)
            } ?: return null
            val scaled = Bitmap.createScaledBitmap(decoded, targetWidth, targetHeight, true)
            if (scaled !== decoded) decoded.recycle()

            val folder = File(context.filesDir, FOLDER).apply { mkdirs() }
            val file = File(folder, "capture-$now.jpg")
            FileOutputStream(file).use { out ->
                scaled.compress(Bitmap.CompressFormat.JPEG, 80, out)
            }
            scaled.recycle()
            file.absolutePath
        } catch (error: Exception) {
            null
        }
    }

    // The largest power of two that keeps the image at least as large as the target.
    private fun sampleSizeFor(width: Int, height: Int, targetWidth: Int): Int {
        var sample = 1
        while (width / (sample * 2) >= targetWidth && height / (sample * 2) >= 1) sample *= 2
        return sample
    }
}
