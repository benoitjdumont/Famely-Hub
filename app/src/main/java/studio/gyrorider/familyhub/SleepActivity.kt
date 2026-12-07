package studio.gyrorider.familyhub

import android.graphics.Typeface
import android.os.Bundle
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// Veille: a dark, dimmed screen with the time and date, kept on until someone touches it.
// The brightness is lowered only for this screen; leaving it restores the usual brightness.
class SleepActivity : AppCompatActivity() {
    private val handler = Handler(Looper.getMainLooper())
    private val hourFormat = SimpleDateFormat("HH:mm", Locale.getDefault())
    @Suppress("DEPRECATION")
    private val appLocale get() = if (Build.VERSION.SDK_INT >= 24) resources.configuration.locales[0] else resources.configuration.locale
    private val dateFormat get() = SimpleDateFormat("EEEE d MMMM", appLocale)
    private lateinit var clock: TextView
    private lateinit var dateLabel: TextView

    private val ticker = object : Runnable {
        override fun run() {
            updateClock()
            handler.postDelayed(this, 1000L)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        window.attributes = window.attributes.apply { screenBrightness = 0.05f }
        window.decorView.systemUiVisibility =
            View.SYSTEM_UI_FLAG_FULLSCREEN or
                View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY

        clock = TextView(this).apply {
            textSize = 96f
            gravity = Gravity.CENTER
            setTextColor(0xFF8A8A8A.toInt())
            typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
        }
        dateLabel = TextView(this).apply {
            textSize = 18f
            gravity = Gravity.CENTER
            setTextColor(0xFF5E5E5E.toInt())
        }
        val hint = TextView(this).apply {
            text = getString(R.string.loc_touch_to_return)
            textSize = 12f
            gravity = Gravity.CENTER
            setTextColor(0xFF3E3E3E.toInt())
        }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            addView(clock)
            addView(dateLabel)
        }
        val root = FrameLayout(this).apply {
            setBackgroundColor(0xFF000000.toInt())
            isClickable = true
            setOnClickListener { finish() }
            addView(content, FrameLayout.LayoutParams(-1, -1, Gravity.CENTER))
            addView(hint, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM).apply {
                bottomMargin = dp(32)
            })
        }
        setContentView(root)
    }

    override fun onResume() {
        super.onResume()
        handler.post(ticker)
    }

    override fun onPause() {
        handler.removeCallbacks(ticker)
        super.onPause()
    }

    private fun updateClock() {
        val now = Date()
        clock.text = hourFormat.format(now)
        dateLabel.text = dateFormat.format(now).replaceFirstChar { it.uppercaseChar() }
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
}
