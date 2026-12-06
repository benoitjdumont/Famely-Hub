package studio.gyrorider.familyhub

import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

// Family Hub's own visual identity: forest green navigation, warm ivory pages,
// and a soft golden highlight for the active destination.
private val NAV = Color.rgb(39,  60, 53)
private val NAV_ACTIVE = Color.rgb(250, 248, 242)
private val NAV_INACTIVE = Color.rgb(220, 229, 218)
private val NAV_TEXT = Color.rgb(42, 57, 47)

fun withRail(activity: AppCompatActivity, content: View, selected: String): View {
    val compact = activity.resources.displayMetrics.widthPixels /
        activity.resources.displayMetrics.density < 600f
    val page = LinearLayout(activity).apply {
        orientation = if (compact) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
        setBackgroundColor(Color.rgb(250, 248, 242))
    }
    if (compact) {
        page.addView(content, LinearLayout.LayoutParams(-1, 0, 1f))
        page.addView(bottomNavigation(activity, selected), LinearLayout.LayoutParams(-1, dpOf(activity, 68)))
    } else {
        page.addView(sideRail(activity, selected), LinearLayout.LayoutParams(railWidth(activity), -1))
        page.addView(content, LinearLayout.LayoutParams(0, -1, 1f))
    }
    return page
}

fun railWidth(activity: AppCompatActivity): Int = dpOf(activity, 84)

private fun activeBackground(): GradientDrawable =
    GradientDrawable().apply {
        setColor(NAV_ACTIVE)
        cornerRadius = 18f
    }

private fun bottomNavigation(activity: AppCompatActivity, selected: String): View {
    val bar = HorizontalScrollView(activity).apply {
        isHorizontalScrollBarEnabled = false
        isFillViewport = true
        setBackgroundColor(NAV)
    }
    val items = LinearLayout(activity).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dpOf(activity, 5), dpOf(activity, 5), dpOf(activity, 5), dpOf(activity, 5))
    }
    fun go(target: Class<*>, key: String) {
        if (key == selected) return
        activity.startActivity(Intent(activity, target))
        if (activity !is MainActivity) activity.finish()
    }
    val destinations = listOf(
        Triple("📅", "Calendrier", "calendar"),
        Triple("✓", "Tâches", "tasks"),
        Triple("★", "Prix", "rewards"),
        Triple("🍴", "Repas", "meals"),
        Triple("🖼", "Photos", "photos"),
        Triple("☰", "Listes", "lists"),
        Triple("⚙", "Réglages", "settings")
    )
    destinations.forEach { (icon, label, key) ->
        val target = when (key) {
            "calendar" -> MainActivity::class.java
            "tasks" -> ChoresActivity::class.java
            "rewards" -> RewardsActivity::class.java
            "meals" -> MealsActivity::class.java
            "photos" -> PhotosActivity::class.java
            "lists" -> ListsActivity::class.java
            else -> SyncActivity::class.java
        }
        val active = selected == key
        val item = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dpOf(activity, 2), dpOf(activity, 5), dpOf(activity, 2), dpOf(activity, 5))
            if (active) background = activeBackground()
            isClickable = true
            isFocusable = true
            setOnClickListener { go(target, key) }
        }
        item.addView(TextView(activity).apply {
            text = icon
            textSize = 18f
            gravity = Gravity.CENTER
            setTextColor(if (active) NAV_TEXT else NAV_INACTIVE)
        })
        item.addView(TextView(activity).apply {
            text = label
            textSize = 8f
            gravity = Gravity.CENTER
            setTextColor(if (active) NAV_TEXT else NAV_INACTIVE)
        })
        items.addView(item, LinearLayout.LayoutParams(0, -1, 1f))
    }
    bar.addView(items)
    return bar
}

fun sideRail(activity: AppCompatActivity, selected: String): View {
    val rail = LinearLayout(activity).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        setPadding(dpOf(activity, 5), dpOf(activity, 12), dpOf(activity, 5), dpOf(activity, 12))
        setBackgroundColor(NAV)
    }

    fun go(target: Class<*>, key: String, replace: Boolean = true) {
        if (key == selected) return
        if (target == MainActivity::class.java) {
            activity.finish()
            return
        }
        activity.startActivity(Intent(activity, target))
        if (replace && activity !is MainActivity) activity.finish()
    }

    railItem(activity, rail, "FH", "FAMILY HUB", selected = false) { }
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
    railItem(activity, rail, "🖼", "Photos", selected = selected == "photos") {
        go(PhotosActivity::class.java, "photos")
    }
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
    val color = if (selected) NAV_TEXT else NAV_INACTIVE
    val item = LinearLayout(activity).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER
        setPadding(dpOf(activity, 3), dpOf(activity, 9), dpOf(activity, 3), dpOf(activity, 9))
        if (selected) background = activeBackground()
        isClickable = true
        isFocusable = true
        setOnClickListener { action() }
    }
    item.addView(TextView(activity).apply {
        text = icon
        textSize = if (icon == "FH") 16f else 20f
        gravity = Gravity.CENTER
        setTextColor(color)
    })
    item.addView(TextView(activity).apply {
        text = label
        textSize = if (icon == "FH") 8f else 10f
        gravity = Gravity.CENTER
        setTextColor(color)
    })
    parent.addView(item, LinearLayout.LayoutParams(-1, -2).apply {
        bottomMargin = dpOf(activity, 3)
    })
}

private fun dpOf(activity: AppCompatActivity, value: Int): Int =
    (value * activity.resources.displayMetrics.density).toInt()
