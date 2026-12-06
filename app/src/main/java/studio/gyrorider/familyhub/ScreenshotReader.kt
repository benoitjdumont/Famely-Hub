package studio.gyrorider.familyhub

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Handler
import android.os.Looper
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions

// Reads the text of a shared screenshot on this phone. Nothing is sent anywhere.
object ScreenshotReader {
    private const val MAX_SIDE_PX = 1600

    // Calls onDone on the main thread with the lines read (positions in the reduced image),
    // or an empty list when the image cannot be read.
    fun read(context: Context, uri: Uri, onDone: (List<OcrLine>) -> Unit) {
        val appContext = context.applicationContext
        val main = Handler(Looper.getMainLooper())
        Thread {
            val bitmap = try {
                decodeReduced(appContext, uri)
            } catch (error: Exception) {
                null
            }
            if (bitmap == null) {
                main.post { onDone(emptyList()) }
                return@Thread
            }
            TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
                .process(InputImage.fromBitmap(bitmap, 0))
                .addOnSuccessListener { text ->
                    val lines = text.textBlocks.flatMap { it.lines }.mapNotNull { line ->
                        val box = line.boundingBox ?: return@mapNotNull null
                        OcrLine(line.text, box.left, box.top, box.right, box.bottom)
                    }
                    main.post { onDone(lines) }
                }
                .addOnFailureListener { main.post { onDone(emptyList()) } }
        }.start()
    }

    // The screenshot at the size used for reading. Zones are chosen in these same pixels.
    fun decodeReduced(context: Context, uri: Uri): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= MAX_SIDE_PX) sample *= 2
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        return context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
    }
}
