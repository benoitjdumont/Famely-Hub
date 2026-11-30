package studio.gyrorider.familyhub

import android.app.AlertDialog
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.CheckBox
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity

// Chore chart: one pastel column per person, tasks tick off during the week,
// and "Nouvelle semaine" clears every tick for the next week.
class ChoresActivity : AppCompatActivity() {
    private val ink = 0xFF1E1E1E.toInt()
    private val muted = 0xFF7A7A7A.toInt()
    private val blue = 0xFF2B2B2B.toInt()
    private val canvas = 0xFFF7F7F5.toInt()
    private val white = 0xFFFFFFFF.toInt()
    private val palette = listOf(
        0xFFBBDDF4.toInt(), // sky
        0xFFC8E8C6.toInt(), // mint
        0xFFFBDFA6.toInt(), // sand
        0xFFF6C4BF.toInt(), // rose
        0xFFD9D0F2.toInt(), // lavender
        0xFFA9DCD6.toInt()  // teal
    )
    private lateinit var database: FamilyDatabase
    private lateinit var columns: LinearLayout
    private lateinit var progress: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        database = FamilyDatabase(this)
        window.statusBarColor = canvas
        window.navigationBarColor = canvas
        window.decorView.systemUiVisibility =
            View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        setContentView(withRail(this, buildScreen(), "tasks"))
        refresh()
    }

    private fun buildScreen(): View {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(24), dp(20), dp(24), dp(20))
            setBackgroundColor(canvas)
        }

        // Title on its own line, buttons in a row that scrolls sideways on narrow screens.
        val header = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val actions = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val heading = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        heading.addView(label("PETITES TÂCHES", 12, blue, true))
        heading.addView(label("Tableau des tâches", 26, ink, true))
        progress = label("", 13, muted)
        heading.addView(progress)
        header.addView(heading)
        actions.addView(pill("Retour", white, ink).apply {
            setOnClickListener { finish() }
        })
        actions.addView(View(this), LinearLayout.LayoutParams(dp(8), 1))
        actions.addView(pill("Nouvelle semaine", white, ink).apply {
            setOnClickListener {
                database.resetChores()
                Toast.makeText(this@ChoresActivity, "Tout est à refaire.", Toast.LENGTH_SHORT).show()
                refresh()
            }
        })
        actions.addView(View(this), LinearLayout.LayoutParams(dp(8), 1))
        actions.addView(pill("+ Tâche", blue, white).apply {
            setOnClickListener { showAddChoreDialog() }
        })
        header.addView(HorizontalScrollView(this).apply { addView(actions) })
        root.addView(header)
        root.addView(space(16))

        columns = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val scroll = HorizontalScrollView(this).apply {
            isFillViewport = false
            addView(columns)
        }
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        return root
    }

    private fun refresh() {
        if (!::columns.isInitialized) return
        columns.removeAllViews()
        val chores = database.getChores()
        val done = chores.count { it.done }
        progress.text = if (chores.isEmpty()) "" else "$done / ${chores.size} faites cette semaine"
        if (chores.isEmpty()) {
            columns.addView(label("Aucune tâche pour le moment.\nTouchez + Tâche pour commencer.", 14, muted))
            return
        }
        // A blank person means "Famille" (shared chores), shown as its own column.
        val byPerson = chores.groupBy { it.person.ifBlank { "Famille" } }
        byPerson.forEach { (person, items) ->
            val params = LinearLayout.LayoutParams(dp(250), -1)
            params.rightMargin = dp(12)
            columns.addView(personColumn(person, items), params)
        }
    }

    private fun personColumn(person: String, items: List<Chore>): View {
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = rounded(colorFor(person), 18)
            setPadding(dp(12), dp(12), dp(12), dp(12))
        }
        val head = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        head.addView(label(person, 16, ink, true), LinearLayout.LayoutParams(0, -2, 1f))
        head.addView(label("⭐ ${database.getStars(items.first().person)}", 12, ink, true))
        head.addView(View(this), LinearLayout.LayoutParams(dp(8), 1))
        head.addView(label("${items.count { it.done }}/${items.size}", 12, muted, true))
        column.addView(head)
        column.addView(space(10))

        val body = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        items.forEach { body.addView(choreRow(it)) }
        val scroll = ScrollView(this).apply {
            isFillViewport = false
            addView(body)
        }
        column.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        return column
    }

    private fun choreRow(chore: Chore): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = rounded(white, 12)
            setPadding(dp(6), dp(2), dp(6), dp(2))
        }
        val check = CheckBox(this).apply {
            text = chore.title
            textSize = 14f
            isChecked = chore.done
            setTextColor(if (chore.done) muted else ink)
            setOnCheckedChangeListener { _, checked ->
                database.setChoreDone(chore.id, checked)
                database.addStar(chore.person, if (checked) 1 else -1)
                if (checked) {
                    celebrate(chore.person.ifBlank { "toute la famille" })
                }
                refresh()
            }
        }
        row.addView(check, LinearLayout.LayoutParams(0, -2, 1f))
        row.setOnLongClickListener {
            AlertDialog.Builder(this@ChoresActivity)
                .setTitle("Retirer cette tâche ?")
                .setMessage(chore.title)
                .setNegativeButton("Annuler", null)
                .setPositiveButton("Retirer") { _, _ ->
                    database.deleteChore(chore.id)
                    refresh()
                }
                .show()
            true
        }
        val params = LinearLayout.LayoutParams(-1, -2)
        params.bottomMargin = dp(6)
        row.layoutParams = params
        return row
    }

    // Big celebration: emojis float up over the whole screen and a "Bravo" card pops in.
    // The overlay sits on the window, so it survives the refresh that follows a tick.
    private fun celebrate(person: String) {
        val decor = window.decorView as ViewGroup
        val overlay = FrameLayout(this)
        val width = resources.displayMetrics.widthPixels.coerceAtLeast(1)
        val height = resources.displayMetrics.heightPixels
        val emojis = listOf("⭐", "🎉", "🌟", "🥳", "🎈", "💫", "🎊", "✨")
        val random = java.util.Random()
        repeat(20) { i ->
            val piece = TextView(this).apply {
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
        val message = TextView(this).apply {
            text = "🎉 Bravo $person !\n⭐ +1"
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

    // Stable colour per person name, the same idea as the event colours.
    private fun colorFor(name: String): Int {
        val key = name.trim().lowercase()
        val size = palette.size
        val index = ((key.hashCode() % size) + size) % size
        return palette[index]
    }

    private fun showAddChoreDialog() {
        val form = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(8), dp(20), 0)
        }
        val person = EditText(this).apply {
            hint = "Personne (vide = toute la famille)"
            setSingleLine(true)
        }
        val title = EditText(this).apply {
            hint = "Tâche (ex. Sortir les poubelles)"
            setSingleLine(true)
        }
        form.addView(person)
        form.addView(title)
        // The day this task belongs to. Without a date it shows on today's column.
        var chosenDate = ""
        form.addView(pill("Jour : aujourd'hui (touchez pour changer)", 0xFFF0F0EE.toInt(), ink).apply {
            setOnClickListener {
                val now = java.util.Calendar.getInstance()
                android.app.DatePickerDialog(
                    this@ChoresActivity,
                    { _, year, month, day ->
                        chosenDate = String.format(java.util.Locale.US, "%04d-%02d-%02d", year, month + 1, day)
                        text = "Jour : $chosenDate"
                    },
                    now.get(java.util.Calendar.YEAR),
                    now.get(java.util.Calendar.MONTH),
                    now.get(java.util.Calendar.DAY_OF_MONTH)
                ).show()
            }
        })
        AlertDialog.Builder(this)
            .setTitle("Nouvelle tâche")
            .setView(form)
            .setNegativeButton("Annuler", null)
            .setPositiveButton("Enregistrer") { _, _ ->
                val taskName = title.text.toString().trim()
                if (taskName.isNotEmpty()) {
                    database.addChore(person.text.toString().trim(), taskName, chosenDate)
                    refresh()
                }
            }
            .show()
    }

    private fun label(value: String, size: Int, color: Int, bold: Boolean = false) =
        TextView(this).apply {
            text = value
            textSize = size.toFloat()
            setTextColor(color)
            if (bold) typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        }

    private fun pill(value: String, bg: Int, fg: Int) = TextView(this).apply {
        text = value
        textSize = 14f
        gravity = Gravity.CENTER
        setTextColor(fg)
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        setPadding(dp(18), dp(10), dp(18), dp(10))
        background = rounded(bg, 22)
        isFocusable = true
        isClickable = true
    }

    private fun space(height: Int) = View(this).apply {
        layoutParams = LinearLayout.LayoutParams(1, dp(height))
    }

    private fun rounded(color: Int, radius: Int) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(radius).toFloat()
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
}
