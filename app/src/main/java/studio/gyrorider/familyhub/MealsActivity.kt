package studio.gyrorider.familyhub

import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Build
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

// Weekly meal plan: breakfast, lunch and dinner for each day, one week at a time.
// Tap a meal to write it; leave it empty to remove it.
class MealsActivity : AppCompatActivity() {
    private val ink: Int get() = FamilyAppearance.palette(this).ink
    private val muted: Int get() = FamilyAppearance.palette(this).muted
    private val canvas: Int get() = FamilyAppearance.palette(this).canvas
    private val white = 0xFFFFFFFF.toInt()
    private val today = 0xFFB86F52.toInt()

    private val slots get() = listOf("breakfast" to getString(R.string.loc_breakfast), "lunch" to getString(R.string.loc_lunch), "dinner" to getString(R.string.loc_dinner))
    private val keyFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    @Suppress("DEPRECATION")
    private val appLocale get() = if (Build.VERSION.SDK_INT >= 24) resources.configuration.locales[0] else resources.configuration.locale
    private val dayFormat get() = SimpleDateFormat("EEEE d MMMM", appLocale)
    private val rangeFormat get() = SimpleDateFormat("d MMM", appLocale)

    private lateinit var database: FamilyDatabase
    private var weekOffset = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        database = FamilyDatabase(this)
        window.statusBarColor = canvas
        window.navigationBarColor = canvas
        window.decorView.systemUiVisibility =
            View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        refresh()
    }

    override fun onResume() {
        super.onResume()
        if (::database.isInitialized) refresh()
    }

    private fun refresh() = setContentView(withRail(this, buildScreen(), "meals"))

    // Monday of the shown week.
    private fun monday(): Calendar {
        val cal = Calendar.getInstance()
        val diff = (cal.get(Calendar.DAY_OF_WEEK) - Calendar.MONDAY + 7) % 7
        cal.add(Calendar.DAY_OF_MONTH, -diff + weekOffset * 7)
        return cal
    }

    private fun buildScreen(): View {
        val start = monday()
        val end = (start.clone() as Calendar).apply { add(Calendar.DAY_OF_MONTH, 6) }
        val meals = database.getMeals(keyFormat.format(start.time), keyFormat.format(end.time))
            .associate { Pair(it.date, it.slot) to it.title }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(if (resources.displayMetrics.widthPixels / resources.displayMetrics.density < 600f) 12 else 24), dp(20), dp(if (resources.displayMetrics.widthPixels / resources.displayMetrics.density < 600f) 12 else 24), dp(20))
        }
        root.addView(label(getString(R.string.loc_meals_heading), 12, muted, true))
        root.addView(label(getString(R.string.loc_meals_title), 24, ink, true))
        root.addView(space(12))

        val nav = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        nav.addView(pill("◀", white, ink) { weekOffset--; refresh() })
        nav.addView(TextView(this).apply {
            text = "${rangeFormat.format(start.time)} – ${rangeFormat.format(end.time)}"
            textSize = 14f
            gravity = Gravity.CENTER
            setTextColor(ink)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        }, LinearLayout.LayoutParams(0, -2, 1f))
        nav.addView(pill(getString(R.string.loc_today_short), white, ink) { weekOffset = 0; refresh() })
        nav.addView(View(this), LinearLayout.LayoutParams(dp(8), 1))
        nav.addView(pill("▶", white, ink) { weekOffset++; refresh() })
        root.addView(nav)
        root.addView(space(16))

        val todayKey = keyFormat.format(Calendar.getInstance().time)
        for (offset in 0 until 7) {
            val day = (start.clone() as Calendar).apply { add(Calendar.DAY_OF_MONTH, offset) }
            val key = keyFormat.format(day.time)
            val isToday = key == todayKey

            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                background = rounded(white, 18)
                setPadding(dp(16), dp(14), dp(16), dp(14))
            }
            val dayName = dayFormat.format(day.time)
            card.addView(label(
                dayName.replaceFirstChar { it.uppercaseChar() },
                16, if (isToday) today else ink, true
            ))
            slots.forEach { (slot, slotLabel) ->
                val title = meals[Pair(key, slot)] ?: ""
                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(0, dp(8), 0, dp(8))
                    isClickable = true
                    isFocusable = true
                    setOnClickListener { editMeal(dayName, key, slot, slotLabel, title) }
                }
                row.addView(label(slotLabel, 12, muted, true), LinearLayout.LayoutParams(dp(104), -2))
                row.addView(
                    label(
                        if (title.isEmpty()) getString(R.string.loc_add) else title,
                        15,
                        if (title.isEmpty()) muted else ink
                    ),
                    LinearLayout.LayoutParams(0, -2, 1f)
                )
                card.addView(row)
            }
            root.addView(card)
            root.addView(space(10))
        }

        return ScrollView(this).apply {
            isFillViewport = true
            setBackgroundColor(canvas)
            addView(root)
        }
    }

    private fun editMeal(dayName: String, date: String, slot: String, slotLabel: String, current: String) {
        val input = EditText(this).apply {
            hint = getString(R.string.loc_meal_hint)
            setText(current)
            setSingleLine(true)
            setSelection(current.length)
        }
        val holder = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(8), dp(20), 0)
            addView(input)
        }
        AlertDialog.Builder(this)
            .setTitle("$slotLabel, $dayName")
            .setMessage(getString(R.string.loc_empty_removes_meal))
            .setView(holder)
            .setPositiveButton(getString(R.string.loc_save)) { _, _ ->
                database.setMeal(date, slot, input.text.toString())
                refresh()
            }
            .setNegativeButton(getString(R.string.loc_cancel), null)
            .show()
    }

    private fun pill(value: String, bg: Int, fg: Int, onClick: () -> Unit) = TextView(this).apply {
        text = value
        textSize = 14f
        gravity = Gravity.CENTER
        setTextColor(fg)
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        setPadding(dp(14), dp(10), dp(14), dp(10))
        background = rounded(bg, 22)
        isFocusable = true
        isClickable = true
        setOnClickListener { onClick() }
    }

    private fun label(value: String, size: Int, color: Int, bold: Boolean = false) =
        TextView(this).apply {
            text = value
            textSize = size.toFloat()
            setTextColor(color)
            if (bold) typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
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
