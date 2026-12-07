package studio.gyrorider.familyhub

import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

// Family Hub's own visual identity: forest green navigation, warm ivory pages,
// and a soft golden highlight for the active destination.
private val NAV = Color.rgb(39, 54, 75)
private val NAV_ACTIVE = Color.rgb(247, 246, 242)
private val NAV_INACTIVE = Color.rgb(207, 216, 228)
private val NAV_TEXT = Color.rgb(39, 54, 75)

fun withRail(activity: AppCompatActivity, content: View, selected: String): View {
    val page = LinearLayout(activity).apply {
        orientation = LinearLayout.HORIZONTAL
        setBackgroundColor(FamilyAppearance.palette(activity).canvas)
    }
    page.addView(sideRail(activity, selected), LinearLayout.LayoutParams(railWidth(activity), -1))
    page.addView(content, LinearLayout.LayoutParams(0, -1, 1f))
    return page
}

fun railWidth(activity: AppCompatActivity): Int = dpOf(activity, 84)

private fun activeBackground(activity: AppCompatActivity): GradientDrawable =
    GradientDrawable().apply {
        setColor(FamilyAppearance.palette(activity).canvas)
        // The right edge stays square and touches the content surface:
        // no navy strip is visible between the selected tab and the page.
        cornerRadii = floatArrayOf(
            18f, 18f, 0f, 0f,
            0f, 0f, 18f, 18f
        )
    }

private fun bottomNavigation(activity: AppCompatActivity, selected: String): View {
    val bar = HorizontalScrollView(activity).apply {
        isHorizontalScrollBarEnabled = false
        isFillViewport = true
        setBackgroundColor(FamilyAppearance.palette(activity).nav)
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
        Triple("📅", activity.getString(R.string.loc_nav_calendar), "calendar"),
        Triple("🛒", activity.getString(R.string.loc_nav_groceries), "groceries"),
        Triple("✓", activity.getString(R.string.loc_nav_chores), "tasks"),
        Triple("★", activity.getString(R.string.loc_nav_rewards), "rewards"),
        Triple("🍴", activity.getString(R.string.loc_nav_meals), "meals"),
        Triple("🖼", activity.getString(R.string.loc_nav_photos), "photos"),
        Triple("☰", activity.getString(R.string.loc_nav_lists), "lists"),
        Triple("⚙", activity.getString(R.string.loc_nav_settings), "settings")
    )
    destinations.forEach { (icon, label, key) ->
        val target = when (key) {
            "calendar" -> MainActivity::class.java
            "groceries" -> GroceryActivity::class.java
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
            if (active) background = activeBackground(activity)
            isClickable = true
            isFocusable = true
            setOnClickListener { go(target, key) }
        }
        item.addView(TextView(activity).apply {
            text = icon
            textSize = 18f
            gravity = Gravity.CENTER
            setTextColor(if (active) FamilyAppearance.palette(activity).ink else FamilyAppearance.palette(activity).navInactive)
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
    // The navigation remains vertical on phones, including landscape. A scroll
    // container keeps every destination reachable on short screens.
    val scroll = android.widget.ScrollView(activity).apply {
        isFillViewport = true
        isVerticalScrollBarEnabled = false
        setBackgroundColor(NAV)
    }
    val rail = LinearLayout(activity).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
        // Keep the selected tab flush with the content edge.
        setPadding(dpOf(activity, 5), dpOf(activity, 8), 0, dpOf(activity, 12))
        setBackgroundColor(NAV)
    }

    fun go(target: Class<*>, key: String, replace: Boolean = true) {
        if (key == selected) return
        if (target == MainActivity::class.java) {
            activity.finish()
            return
        }
        activity.startActivity(Intent(activity, target))
        activity.overridePendingTransition(0, 0)
        if (replace && activity !is MainActivity) {
            activity.finish()
            activity.overridePendingTransition(0, 0)
        }
    }

    rail.addView(ImageView(activity).apply {
        setImageResource(R.drawable.ic_launcher)
        scaleType = ImageView.ScaleType.FIT_CENTER
        contentDescription = "Family Hub"
    }, LinearLayout.LayoutParams(dpOf(activity, 46), dpOf(activity, 46)).apply {
        bottomMargin = dpOf(activity, 8)
    })
    railItem(activity, rail, "📅", activity.getString(R.string.loc_nav_calendar), selected = selected == "calendar") {
        go(MainActivity::class.java, "calendar")
    }
    railItem(activity, rail, "🛒", activity.getString(R.string.loc_nav_groceries), selected = selected == "groceries") {
        go(GroceryActivity::class.java, "groceries")
    }
    railItem(activity, rail, "✓", activity.getString(R.string.loc_nav_chores), selected = selected == "tasks") {
        go(ChoresActivity::class.java, "tasks")
    }
    railItem(activity, rail, "★", activity.getString(R.string.loc_nav_rewards), selected = selected == "rewards") {
        go(RewardsActivity::class.java, "rewards")
    }
    railItem(activity, rail, "🍴", activity.getString(R.string.loc_nav_meals), selected = selected == "meals") {
        go(MealsActivity::class.java, "meals")
    }
    railItem(activity, rail, "🖼", activity.getString(R.string.loc_nav_photos), selected = selected == "photos") {
        go(PhotosActivity::class.java, "photos")
    }
    railItem(activity, rail, "☰", activity.getString(R.string.loc_nav_lists), selected = selected == "lists") {
        go(ListsActivity::class.java, "lists")
    }
    railItem(activity, rail, "☾", activity.getString(R.string.loc_nav_sleep), selected = false) {
        activity.startActivity(Intent(activity, SleepActivity::class.java))
        activity.overridePendingTransition(0, 0)
    }
    railItem(activity, rail, "⚙", activity.getString(R.string.loc_nav_settings), selected = selected == "settings") {
        go(PreferencesActivity::class.java, "settings")
    }
    scroll.addView(rail)
    return scroll
}

private fun railItem(
    activity: AppCompatActivity,
    parent: LinearLayout,
    icon: String,
    label: String,
    selected: Boolean,
    action: () -> Unit
) {
    val palette = FamilyAppearance.palette(activity)
    val color = if (selected) palette.ink else palette.navInactive
    val item = LinearLayout(activity).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER
        setPadding(dpOf(activity, 3), dpOf(activity, 9), dpOf(activity, 3), dpOf(activity, 9))
        if (selected) background = activeBackground(activity)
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
