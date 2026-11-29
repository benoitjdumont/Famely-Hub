package studio.gyrorider.familyhub

import android.app.AlertDialog
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {
    private val ink = 0xFF26384A.toInt()
    private val muted = 0xFF718096.toInt()
    private val blue = 0xFF456B91.toInt()
    private val canvas = 0xFFF4F7FA.toInt()
    private lateinit var database: FamilyDatabase
    private lateinit var eventList: LinearLayout
    private lateinit var eventCount: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        database = FamilyDatabase(this)
        window.statusBarColor = canvas
        window.navigationBarColor = canvas
        window.decorView.systemUiVisibility =
            View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        setContentView(buildDashboard())
        refreshEvents()
    }

    override fun onDestroy() {
        database.close()
        super.onDestroy()
    }

    private fun buildDashboard(): View {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(24), dp(20), dp(24), dp(20))
            setBackgroundColor(canvas)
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
        val add = pill("+ Ajouter", blue, 0xFFFFFFFF.toInt()).apply {
            isFocusable = true
            isClickable = true
            setOnClickListener { showAddEventDialog() }
        }
        header.addView(add)
        root.addView(header)
        root.addView(space(18))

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
                setPadding(0, dp(10), 0, dp(10))
                background = rounded(if (selected) blue else 0xFFFFFFFF.toInt(), 14)
                isFocusable = true
                isFocusableInTouchMode = true
                setOnFocusChangeListener { v, hasFocus -> v.alpha = if (hasFocus) 0.78f else 1f }
            }
            val params = LinearLayout.LayoutParams(0, dp(60), 1f)
            if (index > 0) params.marginStart = dp(6)
            week.addView(cell, params)
        }
        root.addView(week)
        root.addView(space(18))

        val content = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val calendar = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val sectionHeader = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        sectionHeader.addView(sectionTitle("ÉVÉNEMENTS"), LinearLayout.LayoutParams(0, -2, 1f))
        eventCount = label("", 12, muted)
        sectionHeader.addView(eventCount)
        calendar.addView(sectionHeader)
        calendar.addView(space(10))
        eventList = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val eventScroll = ScrollView(this).apply {
            isFillViewport = false
            addView(eventList)
        }
        calendar.addView(eventScroll, LinearLayout.LayoutParams(-1, 0, 1f))
        content.addView(calendar, LinearLayout.LayoutParams(0, -1, 1.7f))

        val side = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), 0, 0, 0)
        }
        side.addView(sectionTitle("VOTRE MAISON"))
        side.addView(space(10))
        side.addView(infoCard("Épicerie", "Votre liste familiale", "Bientôt disponible"))
        side.addView(space(10))
        side.addView(infoCard("Petites tâches", "Les missions de chacun", "Bientôt disponible"))
        side.addView(space(10))
        side.addView(infoCard("Repas", "Planifier la semaine", "Bientôt disponible"))
        content.addView(side, LinearLayout.LayoutParams(0, -1, 1f))
        root.addView(content, LinearLayout.LayoutParams(-1, 0, 1f))
        root.addView(space(10))
        root.addView(label("Vos données restent sur cet appareil.", 12, muted))
        return root
    }

    private fun refreshEvents() {
        if (!::eventList.isInitialized) return
        eventList.removeAllViews()
        val events = database.getEvents()
        eventCount.text = "${events.size} au total"
        if (events.isEmpty()) {
            eventList.addView(label("Aucun événement pour le moment.\nTouchez + Ajouter pour commencer.", 14, muted))
        } else {
            events.forEachIndexed { index, event ->
                val accent = when (index % 3) {
                    0 -> blue
                    1 -> 0xFF4B8B70.toInt()
                    else -> 0xFFB77B3D.toInt()
                }
                val card = eventCard(event, accent)
                val params = LinearLayout.LayoutParams(-1, -2)
                params.bottomMargin = dp(9)
                eventList.addView(card, params)
            }
        }
    }

    private fun showAddEventDialog() {
        val form = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(8), dp(20), 0)
        }
        val time = EditText(this).apply {
            hint = "Heure (ex. 17:30)"
            setSingleLine(true)
            inputType = android.text.InputType.TYPE_CLASS_DATETIME or android.text.InputType.TYPE_DATETIME_VARIATION_TIME
        }
        val title = EditText(this).apply {
            hint = "Nom de l'événement"
            setSingleLine(true)
        }
        val detail = EditText(this).apply {
            hint = "Lieu ou détails (facultatif)"
            setSingleLine(true)
        }
        form.addView(time)
        form.addView(title)
        form.addView(detail)
        val dialog = AlertDialog.Builder(this)
            .setTitle("Nouvel événement")
            .setView(form)
            .setNegativeButton("Annuler", null)
            .setPositiveButton("Enregistrer", null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val eventTime = time.text.toString().trim()
                val eventTitle = title.text.toString().trim()
                if (!eventTime.matches(Regex("\\d{1,2}:\\d{2}")) || eventTitle.isBlank()) {
                    Toast.makeText(this, "Entre une heure valide et un titre.", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                database.addEvent(eventTime, eventTitle, detail.text.toString().trim())
                refreshEvents()
                dialog.dismiss()
            }
        }
        dialog.show()
    }

    private fun eventCard(event: FamilyEvent, accent: Int): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(12))
            background = rounded(0xFFFFFFFF.toInt(), 16)
            isFocusable = true
            isClickable = true
            setOnFocusChangeListener { v, focus -> v.elevation = dp(if (focus) 5 else 1).toFloat() }
            setOnLongClickListener {
                AlertDialog.Builder(this@MainActivity)
                    .setTitle("Supprimer l'événement ?")
                    .setMessage(event.title)
                    .setNegativeButton("Annuler", null)
                    .setPositiveButton("Supprimer") { _, _ ->
                        database.deleteEvent(event.id)
                        refreshEvents()
                    }
                    .show()
                true
            }
        }
        val marker = View(this).apply { background = rounded(accent, 8) }
        row.addView(marker, LinearLayout.LayoutParams(dp(5), dp(42)))
        val details = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), 0, 0, 0)
        }
        details.addView(label(event.time, 11, accent, true))
        details.addView(label(event.title, 16, ink, true))
        if (event.detail.isNotBlank()) details.addView(label(event.detail, 12, muted))
        row.addView(details)
        return row
    }

    private fun infoCard(title: String, detail: String, action: String) =
        LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(14), dp(14), dp(14))
            background = rounded(0xFFFFFFFF.toInt(), 16)
            addView(label(title, 15, ink, true))
            addView(space(4))
            addView(label(detail, 12, muted))
            addView(space(8))
            addView(label(action, 12, blue, true))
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
        textSize = 13f
        setTextColor(fg)
        typeface = Typeface.DEFAULT_BOLD
        setPadding(dp(16), dp(12), dp(16), dp(12))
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
