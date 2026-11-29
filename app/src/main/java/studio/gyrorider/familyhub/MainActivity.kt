package studio.gyrorider.familyhub

import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.google.android.material.card.MaterialCardView

class MainActivity : AppCompatActivity() {
    private val ink = 0xFF26384A.toInt()
    private val muted = 0xFF718096.toInt()
    private val blue = 0xFF456B91.toInt()
    private val canvas = 0xFFF4F7FA.toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = canvas
        window.navigationBarColor = canvas
        window.decorView.systemUiVisibility =
            View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        setContentView(buildDashboard())
    }

    private fun buildDashboard(): View {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(24), dp(20), dp(24), dp(24))
            setBackgroundColor(canvas)
            isFocusable = true
            isFocusableInTouchMode = true
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val heading = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        heading.addView(label("FAMILY HUB", 12, blue, true))
        heading.addView(label("Notre semaine", 30, ink, true))
        heading.addView(label("Toute la famille, au même endroit", 14, muted))
        header.addView(heading, LinearLayout.LayoutParams(0, -2, 1f))
        val today = pill("DIM. 29 NOV.", 0xFFE5EEF6.toInt(), blue)
        header.addView(today)
        root.addView(header)
        root.addView(space(20))

        val week = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val days = listOf("LUN\n30", "MAR\n1", "MER\n2", "JEU\n3", "VEN\n4", "SAM\n5", "DIM\n6")
        days.forEachIndexed { index, day ->
            val selected = index == 6
            val cell = TextView(this).apply {
                text = day
                textSize = 13f
                gravity = Gravity.CENTER
                setTextColor(if (selected) 0xFFFFFFFF.toInt() else muted)
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                setPadding(0, dp(12), 0, dp(12))
                background = rounded(if (selected) blue else 0xFFFFFFFF.toInt(), 14)
                isFocusable = true
                isFocusableInTouchMode = true
                setOnFocusChangeListener { v, hasFocus ->
                    v.alpha = if (hasFocus) 0.78f else 1f
                }
            }
            val params = LinearLayout.LayoutParams(0, dp(62), 1f)
            if (index > 0) params.marginStart = dp(6)
            week.addView(cell, params)
        }
        root.addView(week)
        root.addView(space(18))

        val content = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val calendar = column()
        calendar.addView(sectionTitle("À VENIR"))
        calendar.addView(space(10))
        calendar.addView(eventCard("08:15", "École", "Départ de la maison", 0xFFE8F1FA.toInt(), blue))
        calendar.addView(eventCard("15:30", "Soccer · Alex", "Terrain municipal", 0xFFE8F5F0.toInt(), 0xFF4B8B70.toInt()))
        calendar.addView(eventCard("18:00", "Souper en famille", "Préparation ensemble", 0xFFFFF2E5.toInt(), 0xFFB77B3D.toInt()))
        content.addView(calendar, LinearLayout.LayoutParams(0, -1, 1.7f))

        val side = column().apply { setPadding(dp(14), 0, 0, 0) }
        side.addView(sectionTitle("À FAIRE"))
        side.addView(space(10))
        side.addView(infoCard("Épicerie", "4 articles à acheter", "Voir la liste", 0xFFEAF1F8.toInt()))
        side.addView(space(10))
        side.addView(infoCard("Petites tâches", "2 tâches à terminer", "Voir les tâches", 0xFFF0ECF8.toInt()))
        side.addView(space(10))
        side.addView(infoCard("Repas du soir", "Pâtes et salade", "Planifier", 0xFFFFF2E5.toInt()))
        content.addView(side, LinearLayout.LayoutParams(0, -1, 1f))
        root.addView(content, LinearLayout.LayoutParams(-1, 0, 1f))
        root.addView(space(12))
        root.addView(label("Un espace simple pour organiser la vie de famille.", 12, muted))
        return root
    }

    private fun column() = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

    private fun eventCard(time: String, title: String, detail: String, tint: Int, accent: Int): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(12))
            background = rounded(0xFFFFFFFF.toInt(), 16)
            isFocusable = true
            isClickable = true
            setOnFocusChangeListener { v, focus -> v.elevation = dp(if (focus) 5 else 1).toFloat() }
        }
        val marker = View(this).apply { background = rounded(accent, 8) }
        row.addView(marker, LinearLayout.LayoutParams(dp(5), dp(42)))
        val details = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), 0, 0, 0)
        }
        details.addView(label(time, 11, accent, true))
        details.addView(label(title, 16, ink, true))
        details.addView(label(detail, 12, muted))
        row.addView(details)
        return row
    }

    private fun infoCard(title: String, detail: String, action: String, tint: Int): View {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(14), dp(14), dp(14))
            background = rounded(0xFFFFFFFF.toInt(), 16)
            isFocusable = true
            isClickable = true
        }
        card.addView(label(title, 15, ink, true))
        card.addView(label(detail, 12, muted))
        card.addView(space(8))
        card.addView(label(action, 12, blue, true))
        return card
    }

    private fun sectionTitle(value: String) = label(value, 12, muted, true)
    private fun label(value: String, size: Int, color: Int, bold: Boolean = false) =
        TextView(this).apply {
            text = value
            textSize = size.toFloat()
            setTextColor(color)
            if (bold) typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        }
    private fun pill(value: String, bg: Int, fg: Int) = TextView(this).apply {
        text = value
        textSize = 11f
        setTextColor(fg)
        typeface = Typeface.DEFAULT_BOLD
        setPadding(dp(14), dp(10), dp(14), dp(10))
        background = rounded(bg, 30)
    }
    private fun space(height: Int) = View(this).apply {
        layoutParams = LinearLayout.LayoutParams(1, dp(height))
    }
    private fun rounded(color: Int, radius: Int) =
        android.graphics.drawable.GradientDrawable().apply {
            setColor(color)
            cornerRadius = dp(radius).toFloat()
        }
    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
}
