package studio.gyrorider.familyhub

import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

// Full-screen photo slideshow: one photo at a time, fading, shuffled.
// Touch the screen to leave it.
class SlideshowActivity : AppCompatActivity() {
    private val handler = Handler(Looper.getMainLooper())
    private val changeEvery = 6000L
    private val fade = 600L
    private var photos: List<Uri> = emptyList()
    private var index = 0
    private lateinit var image: ImageView

    // The type is written out because the lambda refers to itself.
    private val next: Runnable = Runnable {
        showNext()
        handler.postDelayed(next, changeEvery)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        window.decorView.systemUiVisibility =
            View.SYSTEM_UI_FLAG_FULLSCREEN or
                View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY

        val database = FamilyDatabase(this)
        photos = database.getPhotoUris().map { Uri.parse(it) }.shuffled()
        database.close()

        image = ImageView(this).apply {
            scaleType = ImageView.ScaleType.FIT_CENTER
        }
        val empty = TextView(this).apply {
            text = getString(R.string.loc_slideshow_empty)
            textSize = 16f
            gravity = Gravity.CENTER
            setTextColor(0xFF8A8A8A.toInt())
            visibility = if (photos.isEmpty()) View.VISIBLE else View.GONE
        }
        val root = FrameLayout(this).apply {
            setBackgroundColor(Color.BLACK)
            isClickable = true
            setOnClickListener { finish() }
            addView(image, FrameLayout.LayoutParams(-1, -1))
            addView(empty, FrameLayout.LayoutParams(-1, -2, Gravity.CENTER))
        }
        setContentView(root)
        showNext()
    }

    override fun onResume() {
        super.onResume()
        handler.removeCallbacks(next)
        if (photos.isNotEmpty()) handler.postDelayed(next, changeEvery)
    }

    override fun onPause() {
        handler.removeCallbacks(next)
        super.onPause()
    }

    private fun showNext() {
        if (photos.isEmpty()) return
        val uri = photos[index]
        index = (index + 1) % photos.size
        val largest = maxOf(resources.displayMetrics.widthPixels, resources.displayMetrics.heightPixels)
        val bitmap = loadScaled(this, uri, largest) ?: return
        // Fade out, swap the photo, then fade back in.
        image.animate().alpha(0f).setDuration(fade).withEndAction {
            image.setImageBitmap(bitmap)
            image.animate().alpha(1f).setDuration(fade).start()
        }.start()
    }
}
