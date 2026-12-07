package studio.gyrorider.familyhub

import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

// Small celebration when a chore is ticked: emojis float up over the whole screen
// and a "Bravo" card pops in. Shared by the Tâches screen and the calendar.
// The overlay sits on the window, so it survives the refresh that follows a tick.
fun celebrateChore(activity: AppCompatActivity, person: String) {
    val ink = 0xFF1E1E1E.toInt()
    val density = activity.resources.displayMetrics.density
    fun dp(value: Int) = (value * density).toInt()
    fun rounded(color: Int, radius: Int) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(radius).toFloat()
    }

    val decor = activity.window.decorView as ViewGroup
    val overlay = FrameLayout(activity)
    val width = activity.resources.displayMetrics.widthPixels.coerceAtLeast(1)
    val height = activity.resources.displayMetrics.heightPixels
    val emojis = listOf("⭐", "🎉", "🌟", "🥳", "🎈", "💫", "🎊", "✨")
    val random = java.util.Random()
    repeat(20) { i ->
        val piece = TextView(activity).apply {
            text = emojis[random.nextInt(emojis.size)]
            textSize = 30f + random.nextInt(18)
        }
        overlay.addView(piece, FrameLayout.LayoutParams(-2, -2).apply {
            leftMargin = random.nextInt(width)
            topMargin = height - dp(140)
        })
        piece.animate()
            .translationY(-height * 0.8f)
            .alpha(0f)
            .setStartDelay((i * 45).toLong())
            .setDuration(1400)
            .start()
    }
    val message = TextView(activity).apply {
        text = activity.getString(R.string.celebrate_chore,person)
        textSize = 34f
        gravity = Gravity.CENTER
        setTextColor(ink)
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        background = rounded(0xF2FFFFFF.toInt(), 28)
        setPadding(dp(28), dp(18), dp(28), dp(18))
        scaleX = 0.3f
        scaleY = 0.3f
        alpha = 0f
    }
    overlay.addView(message, FrameLayout.LayoutParams(-2, -2, Gravity.CENTER))
    message.animate()
        .scaleX(1f).scaleY(1f).alpha(1f)
        .setDuration(350)
        .withEndAction {
            message.animate().alpha(0f).setStartDelay(900).setDuration(300).start()
        }
        .start()
    decor.addView(overlay, FrameLayout.LayoutParams(-1, -1))
    overlay.postDelayed({ decor.removeView(overlay) }, 1800)
}
