package studio.gyrorider.familyhub

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.MotionEvent
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

// Shows a screenshot and lets the family draw a rectangle around one offer.
// The rectangle is returned in the pixels of the reduced screenshot, the ones the text reader uses.
class ZoneSelectActivity : AppCompatActivity() {
    private val p get() = FamilyAppearance.palette(this)
    private var bitmap: Bitmap? = null
    private var zone: ImageRect? = null
    private lateinit var picture: PictureView
    private lateinit var hint: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = p.canvas
        window.navigationBarColor = p.canvas

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(12), dp(12), dp(12))
            setBackgroundColor(p.canvas)
        }
        hint = TextView(this).apply {
            text = "Trace un rectangle autour de l'offre à importer."
            textSize = 14f
            setTextColor(p.ink)
        }
        picture = PictureView(this)
        val buttons = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        buttons.addView(pill("Annuler", 0xFFFFFFFF.toInt(), p.ink).apply {
            setOnClickListener { setResult(RESULT_CANCELED); finish() }
        })
        buttons.addView(space(10, horizontal = true))
        buttons.addView(pill("Lire cette zone", p.accent, 0xFFFFFFFF.toInt()).apply {
            setOnClickListener { confirmZone() }
        })
        root.addView(hint)
        root.addView(space(8))
        root.addView(picture, LinearLayout.LayoutParams(-1, 0, 1f))
        root.addView(space(10))
        root.addView(buttons)
        setContentView(root)

        val uri = intent.data
        Thread {
            val loaded = uri?.let { ScreenshotReader.decodeReduced(applicationContext, it) }
            runOnUiThread {
                bitmap = loaded
                if (loaded == null) hint.text = "Image introuvable."
                picture.invalidate()
            }
        }.start()
    }

    private fun confirmZone() {
        val chosen = zone
        if (chosen == null) {
            hint.text = "Trace d'abord un rectangle plus grand autour de l'offre."
            return
        }
        setResult(RESULT_OK, intent.putExtra("left", chosen.left).putExtra("top", chosen.top)
            .putExtra("right", chosen.right).putExtra("bottom", chosen.bottom))
        finish()
    }

    // Draws the screenshot fitted to the view, and the rectangle the family drags.
    inner class PictureView(context: Context) : View(context) {
        private var startX = 0f
        private var startY = 0f
        private var endX = 0f
        private var endY = 0f
        private var dragging = false
        private val pen = Paint().apply {
            color = Color.parseColor("#E53935")
            style = Paint.Style.STROKE
            strokeWidth = dp(2).toFloat()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val image = bitmap ?: return
            val scale = minOf(width.toFloat() / image.width, height.toFloat() / image.height)
            val left = (width - image.width * scale) / 2f
            val top = (height - image.height * scale) / 2f
            val target = RectF(left, top, left + image.width * scale, top + image.height * scale)
            canvas.drawBitmap(image, null, target, null)
            if (dragging || zone != null) {
                canvas.drawRect(
                    minOf(startX, endX), minOf(startY, endY), maxOf(startX, endX), maxOf(startY, endY), pen
                )
            }
        }

        override fun onTouchEvent(event: MotionEvent): Boolean {
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    startX = event.x
                    startY = event.y
                    endX = event.x
                    endY = event.y
                    dragging = true
                }
                MotionEvent.ACTION_MOVE -> {
                    endX = event.x
                    endY = event.y
                }
                MotionEvent.ACTION_UP -> {
                    endX = event.x
                    endY = event.y
                    dragging = false
                    val image = bitmap
                    zone = if (image == null) null else ZoneMath.toImageRect(
                        startX, startY, endX, endY, image.width, image.height, width, height
                    )
                    hint.text = if (zone == null) {
                        "Trace un rectangle plus grand autour de l'offre."
                    } else {
                        "Zone choisie. Touche « Lire cette zone »."
                    }
                }
            }
            invalidate()
            return true
        }
    }

    private fun pill(value: String, bg: Int, fg: Int) = TextView(this).apply {
        text = value
        textSize = 14f
        gravity = android.view.Gravity.CENTER
        setTextColor(fg)
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        setPadding(dp(18), dp(10), dp(18), dp(10))
        background = GradientDrawable().apply { setColor(bg); cornerRadius = dp(22).toFloat() }
        isClickable = true
        isFocusable = true
    }

    private fun space(size: Int, horizontal: Boolean = false) = View(this).apply {
        layoutParams = if (horizontal) LinearLayout.LayoutParams(dp(size), 1) else LinearLayout.LayoutParams(1, dp(size))
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
}
