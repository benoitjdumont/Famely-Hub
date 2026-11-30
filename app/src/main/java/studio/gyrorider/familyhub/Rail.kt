package studio.gyrorider.familyhub

import android.content.Intent
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity

// The left tab bar, shared by every screen so it stays in the same place.
// Tapping a tab replaces the current screen; the calendar is always the root.
private val INK = 0xFF1E1E1E.toInt()
private val MUTED = 0xFF7A7A7A.toInt()
private val WHITE = 0xFFFFFFFF.toInt()

// Puts the tab bar beside a screen's content.
fun withRail(activity: AppCompatActivity, content: View, selected: String): View {
    val page = LinearLayout(activity).apply {
        orientation = LinearLayout.HORIZONTAL
    }
    page.addView(sideRail(activity, selected), LinearLayout.LayoutParams(railWidth(activity), -1))
    page.addView(content, LinearLayout.LayoutParams(0, -1, 1f))
    return page
}

fun railWidth(activity: AppCompatActivity): Int = dpOf(activity, 76)

fun sideRail(activity: AppCompatActivity, selected: String): View {
    val rail = LinearLayout(activity).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        setPadding(0, dpOf(activity, 16), 0, dpOf(activity, 16))
        setBackgroundColor(WHITE)
    }

    fun go(target: Class<*>, key: String, replace: Boolean = true) {
        if (key == selected) return
        if (target == MainActivity::class.java) {
            // The calendar is the root screen, so leaving to it just closes this one.
            activity.finish()
            return
        }
        activity.startActivity(Intent(activity, target))
        // Keep the stack short: a tab from another tab replaces it.
        // A full-screen view (such as Veille) is opened on top, so tapping it goes back.
        if (replace && activity !is MainActivity) activity.finish()
    }

    fun soon() {
        Toast.makeText(activity, "Bientôt disponible", Toast.LENGTH_SHORT).show()
    }

    railItem(activity, rail, "S", "", selected = false) { }
    railItem(activity, rail, "📅", "Calendrier", selected = selected == "calendar") {
        go(MainActivity::class.java, "calendar")
    }
    railItem(activity, rail, "✓", "Tâches", selected = selected == "tasks") {
        go(ChoresActivity::class.java, "tasks")
    }
    railItem(activity, rail, "★", "Récompenses", selected = selected == "rewards") {
        go(RewardsActivity::class.java, "rewards")
    }
    railItem(activity, rail, "🍴", "Repas", selected = selected == "meals") {
        go(MealsActivity::class.java, "meals")
    }
    railItem(activity, rail, "🖼", "Photos", selected = false) { soon() }
    railItem(activity, rail, "☰", "Listes", selected = selected == "lists") {
        go(ListsActivity::class.java, "lists")
    }
    railItem(activity, rail, "☾", "Veille", selected = false) {
        activity.startActivity(Intent(activity, SleepActivity::class.java))
    }
    railItem(activity, rail, "⚙", "Réglages", selected = selected == "settings") {
        go(SyncActivity::class.java, "settings")
    }
    return rail
}

private fun railItem(
    activity: AppCompatActivity,
    parent: LinearLayout,
    icon: String,
    label: String,
    selected: Boolean,
    action: () -> Unit
) {
    val color = if (selected) INK else MUTED
    val item = LinearLayout(activity).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER
        setPadding(dpOf(activity, 4), dpOf(activity, 10), dpOf(activity, 4), dpOf(activity, 10))
        isClickable = true
        isFocusable = true
        setOnClickListener { action() }
    }
    item.addView(TextView(activity).apply {
        text = icon
        textSize = 20f
        gravity = Gravity.CENTER
        setTextColor(color)
    })
    item.addView(TextView(activity).apply {
        text = label
        textSize = 10f
        gravity = Gravity.CENTER
        setTextColor(color)
    })
    parent.addView(item, LinearLayout.LayoutParams(-1, -2))
}

private fun dpOf(activity: AppCompatActivity, value: Int): Int =
    (value * activity.resources.displayMetrics.density).toInt()
