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
    private val ink: Int get() = FamilyAppearance.palette(this).ink
    private val muted: Int get() = FamilyAppearance.palette(this).muted
    private val blue: Int get() = FamilyAppearance.palette(this).accent
    private val canvas: Int get() = FamilyAppearance.palette(this).canvas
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
            setPadding(dp(if (resources.displayMetrics.widthPixels / resources.displayMetrics.density < 600f) 12 else 24), dp(20), dp(if (resources.displayMetrics.widthPixels / resources.displayMetrics.density < 600f) 12 else 24), dp(20))
            setBackgroundColor(canvas)
        }

        // Title on its own line, buttons in a row that scrolls sideways on narrow screens.
        val header = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val actions = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val heading = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        heading.addView(label(getString(R.string.loc_chores_heading), 12, blue, true))
        heading.addView(label(getString(R.string.loc_chores_title), 26, ink, true))
        progress = label("", 13, muted)
        heading.addView(progress)
        header.addView(heading)
        actions.addView(pill(getString(R.string.loc_back), white, ink).apply {
            setOnClickListener { finish() }
        })
        actions.addView(View(this), LinearLayout.LayoutParams(dp(8), 1))
        actions.addView(pill(getString(R.string.loc_new_week), white, ink).apply {
            setOnClickListener {
                database.resetChores()
                Toast.makeText(this@ChoresActivity, getString(R.string.loc_week_reset), Toast.LENGTH_SHORT).show()
                refresh()
            }
        })
        actions.addView(View(this), LinearLayout.LayoutParams(dp(8), 1))
        actions.addView(pill(getString(R.string.loc_add_chore), blue, white).apply {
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
        progress.text = if (chores.isEmpty()) "" else getString(R.string.loc_chores_progress,done,chores.size)
        if (chores.isEmpty()) {
            columns.addView(label(getString(R.string.loc_no_chores), 14, muted))
            return
        }
        // A blank person means "Famille" (shared chores), shown as its own column.
        val byPerson = chores.groupBy { it.person.ifBlank { getString(R.string.loc_family) } }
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
                    celebrate(chore.person.ifBlank { getString(R.string.loc_whole_family) })
                }
                refresh()
            }
        }
        row.addView(check, LinearLayout.LayoutParams(0, -2, 1f))
        row.setOnLongClickListener {
            AlertDialog.Builder(this@ChoresActivity)
                .setTitle(getString(R.string.loc_remove_chore_question))
                .setMessage(chore.title)
                .setNegativeButton("Annuler", null)
                .setPositiveButton(getString(R.string.loc_remove)) { _, _ ->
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
    private fun celebrate(person: String) = celebrateChore(this, person)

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
            hint = getString(R.string.loc_person_hint)
            setSingleLine(true)
        }
        val title = EditText(this).apply {
            hint = getString(R.string.loc_chore_hint)
            setSingleLine(true)
        }
        form.addView(person)
        form.addView(title)
        // The day this task belongs to. Without a date it shows on today's column.
        var chosenDate = ""
        form.addView(pill(getString(R.string.loc_today_change_day), 0xFFF0F0EE.toInt(), ink).apply {
            setOnClickListener {
                val now = java.util.Calendar.getInstance()
                android.app.DatePickerDialog(
                    this@ChoresActivity,
                    { _, year, month, day ->
                        chosenDate = String.format(java.util.Locale.US, "%04d-%02d-%02d", year, month + 1, day)
                        text = getString(R.string.loc_chosen_day,chosenDate)
                    },
                    now.get(java.util.Calendar.YEAR),
                    now.get(java.util.Calendar.MONTH),
                    now.get(java.util.Calendar.DAY_OF_MONTH)
                ).show()
            }
        })
        AlertDialog.Builder(this)
            .setTitle(getString(R.string.loc_new_chore_title))
            .setView(form)
            .setNegativeButton("Annuler", null)
            .setPositiveButton(getString(R.string.loc_save)) { _, _ ->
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
