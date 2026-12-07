package studio.gyrorider.familyhub

import android.app.AlertDialog
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.CheckBox
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

// Custom lists (Valise, À faire, Liste de voyage...) shown as pastel columns,
// like the Skylight "Lists" screen. Each column is one list.
class ListsActivity : AppCompatActivity() {
    private val ink: Int get() = FamilyAppearance.palette(this).ink
    private val muted: Int get() = FamilyAppearance.palette(this).muted
    private val blue: Int get() = FamilyAppearance.palette(this).accent
    private val canvas: Int get() = FamilyAppearance.palette(this).canvas
    private val white = 0xFFFFFFFF.toInt()
    private val tints = listOf(
        0xFFFBDFC9.toInt(), // peach
        0xFFC8E8C6.toInt(), // mint
        0xFFBBDDF4.toInt(), // sky
        0xFFF6C4BF.toInt(), // rose
        0xFFD9D0F2.toInt(), // lavender
        0xFFFBDFA6.toInt(), // sand
        0xFFA9DCD6.toInt()  // teal
    )
    private lateinit var database: FamilyDatabase
    private lateinit var columns: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        database = FamilyDatabase(this)
        window.statusBarColor = canvas
        window.navigationBarColor = canvas
        window.decorView.systemUiVisibility =
            View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        setContentView(withRail(this, buildScreen(), "lists"))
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
        heading.addView(label(getString(R.string.loc_lists_heading), 12, blue, true))
        heading.addView(label(getString(R.string.loc_lists_title), 26, ink, true))
        header.addView(heading)
        actions.addView(pill(getString(R.string.loc_back), white, ink).apply {
            setOnClickListener { finish() }
        })
        actions.addView(View(this), LinearLayout.LayoutParams(dp(8), 1))
        actions.addView(pill(getString(R.string.loc_new_list), blue, white).apply {
            setOnClickListener { showAddListDialog() }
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
        val lists = database.getLists()
        if (lists.isEmpty()) {
            columns.addView(label(getString(R.string.loc_no_lists), 14, muted))
            return
        }
        val itemsByList = database.getListItems().groupBy { it.listId }
        lists.forEach { list ->
            val tint = tints[(list.id % tints.size).toInt()]
            val column = listColumn(list, itemsByList[list.id].orEmpty(), tint)
            val params = LinearLayout.LayoutParams(dp(260), -1)
            params.rightMargin = dp(12)
            columns.addView(column, params)
        }
    }

    private fun listColumn(list: TaskList, items: List<ListItem>, tint: Int): View {
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = rounded(tint, 18)
            setPadding(dp(12), dp(12), dp(12), dp(12))
        }

        val head = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setOnLongClickListener {
                AlertDialog.Builder(this@ListsActivity)
                    .setTitle(getString(R.string.loc_delete_list_question))
                    .setMessage(list.name)
                    .setNegativeButton(getString(R.string.loc_cancel), null)
                    .setPositiveButton(getString(R.string.loc_delete)) { _, _ ->
                        database.deleteList(list.id)
                        refresh()
                    }
                    .show()
                true
            }
        }
        head.addView(label(list.name, 16, ink, true), LinearLayout.LayoutParams(0, -2, 1f))
        val open = items.count { !it.checked }
        head.addView(label("$open", 12, muted, true))
        column.addView(head)
        column.addView(space(10))

        val body = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        if (items.isEmpty()) {
            body.addView(label(getString(R.string.loc_list_empty), 12, muted))
        }
        items.forEach { item -> body.addView(itemRow(item)) }
        val scroll = ScrollView(this).apply {
            isFillViewport = false
            addView(body)
        }
        column.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        column.addView(space(8))
        column.addView(pill(getString(R.string.loc_add), white, blue).apply {
            setOnClickListener { showAddItemDialog(list.id, list.name) }
        }, LinearLayout.LayoutParams(-2, -2))
        return column
    }

    private fun itemRow(item: ListItem): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = rounded(white, 12)
            setPadding(dp(6), dp(2), dp(6), dp(2))
        }
        val check = CheckBox(this).apply {
            text = item.name
            textSize = 14f
            isChecked = item.checked
            setTextColor(if (item.checked) muted else ink)
            setOnCheckedChangeListener { _, checked ->
                database.setListItemChecked(item.id, checked)
                refresh()
            }
        }
        row.addView(check, LinearLayout.LayoutParams(0, -2, 1f))
        row.setOnLongClickListener {
            AlertDialog.Builder(this@ListsActivity)
                .setTitle(getString(R.string.loc_remove_list_item_question))
                .setMessage(item.name)
                .setNegativeButton(getString(R.string.loc_cancel), null)
                .setPositiveButton(getString(R.string.loc_remove)) { _, _ ->
                    database.deleteListItem(item.id)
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

    private fun showAddListDialog() {
        val input = EditText(this).apply {
            hint = getString(R.string.loc_list_name_hint)
            setSingleLine(true)
            setPadding(dp(20), dp(8), dp(20), dp(8))
        }
        AlertDialog.Builder(this)
            .setTitle(getString(R.string.loc_new_list_title))
            .setView(input)
            .setNegativeButton(getString(R.string.loc_cancel), null)
            .setPositiveButton(getString(R.string.loc_save)) { _, _ ->
                val name = input.text.toString().trim()
                if (name.isNotEmpty()) {
                    database.addList(name)
                    refresh()
                }
            }
            .show()
    }

    private fun showAddItemDialog(listId: Long, listName: String) {
        val input = EditText(this).apply {
            hint = getString(R.string.loc_item_to_add)
            setSingleLine(true)
            setPadding(dp(20), dp(8), dp(20), dp(8))
        }
        AlertDialog.Builder(this)
            .setTitle(listName)
            .setView(input)
            .setNegativeButton(getString(R.string.loc_cancel), null)
            .setPositiveButton(getString(R.string.loc_add)) { _, _ ->
                val name = input.text.toString().trim()
                if (name.isNotEmpty()) {
                    database.addListItem(listId, name)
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

    private fun rounded(color: Int, radius: Int) =
        android.graphics.drawable.GradientDrawable().apply {
            setColor(color)
            cornerRadius = dp(radius).toFloat()
        }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
}
