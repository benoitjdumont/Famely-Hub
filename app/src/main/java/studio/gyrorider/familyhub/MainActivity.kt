package studio.gyrorider.familyhub

import android.app.AlertDialog
import android.content.Intent
import android.graphics.Typeface
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.CheckBox
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {
    private val ink = 0xFF1E1E1E.toInt()
    private val muted = 0xFF7A7A7A.toInt()
    private val blue = 0xFF2B2B2B.toInt()
    private val canvas = 0xFFF7F7F5.toInt()
    private lateinit var database: FamilyDatabase
    private lateinit var eventList: LinearLayout
    private lateinit var eventCount: TextView
    private lateinit var groceryList: LinearLayout
    private lateinit var groceryCount: TextView

    // After a few minutes without a touch, the photo slideshow takes over the calendar.
    private companion object {
        const val IDLE_MILLIS = 5 * 60 * 1000L
    }
    private val idleHandler = Handler(Looper.getMainLooper())
    private val screensaver = Runnable {
        if (::database.isInitialized && database.getPhotoUris().isNotEmpty()) {
            startActivity(Intent(this, SlideshowActivity::class.java))
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        database = FamilyDatabase(this)
        window.statusBarColor = canvas
        window.navigationBarColor = canvas
        window.decorView.systemUiVisibility =
            View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        setContentView(buildDashboard())
        refreshEvents()
        refreshGroceries()
        handleIncomingShare(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingShare(intent)
    }

    private fun handleIncomingShare(incoming: Intent?) {
        if (incoming == null) return
        val action = incoming.action
        if (action != Intent.ACTION_SEND &&
            action != Intent.ACTION_SEND_MULTIPLE &&
            action != Intent.ACTION_VIEW
        ) return

        // Flipp and other apps may send plain text, HTML, a link, a stream URI,
        // or text through ClipData. Read each supported channel defensively.
        val received = mutableListOf<String>()
        fun addReceived(value: CharSequence?) {
            val text = value?.toString()?.trim().orEmpty()
            if (text.isNotBlank() && text !in received) received += text
        }

        val subject = runCatching {
            incoming.getCharSequenceExtra(Intent.EXTRA_SUBJECT)
        }.getOrNull()
        val sharedText = runCatching {
            incoming.getCharSequenceExtra(Intent.EXTRA_TEXT)
        }.getOrNull()
        val htmlText = runCatching {
            incoming.getCharSequenceExtra(Intent.EXTRA_HTML_TEXT)
        }.getOrNull()

        addReceived(subject)
        addReceived(sharedText)
        addReceived(htmlText)

        // Some share targets provide the shared URL as the Intent data or stream.
        addReceived(incoming.dataString)
        runCatching {
            incoming.extras?.get(Intent.EXTRA_STREAM)?.toString()
        }.getOrNull()?.let { addReceived(it) }

        // ClipData is used by several Android share implementations.
        runCatching {
            val clip = incoming.clipData
            if (clip != null) {
                for (index in 0 until clip.itemCount) {
                    val item = clip.getItemAt(index)
                    addReceived(item.text)
                    addReceived(item.uri?.toString())
                    runCatching { addReceived(item.coerceToText(this)) }
                }
            }
        }

        val raw = received.joinToString("\n")
        val urlMatch = Regex("https?://[^\\s<>\\\"]+", RegexOption.IGNORE_CASE)
            .find(raw)?.value
        val sourceUrl = urlMatch?.trimEnd('.', ',', ';', ')', ']', '>')
            ?: incoming.dataString.orEmpty().takeIf {
                it.startsWith("http://", true) || it.startsWith("https://", true)
            }.orEmpty()

        val cleanedText = raw
            .replace(Regex("<[^>]+>"), " ")
            .replace(Regex("https?://[^\\s<>\\\"]+", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        val suggestedName = subject?.toString()?.trim().orEmpty()
            .ifBlank { cleanedText.take(100) }
            .ifBlank { "Offre partagée depuis Flipp" }

        val preview = raw.ifBlank {
            "Flipp a ouvert Family Hub, mais n'a transmis aucun texte lisible. Tu peux quand même saisir le nom de l'article."
        }
        showAddGroceryDialog(
            prefillName = suggestedName,
            sourceUrl = sourceUrl,
            sharedContent = preview
        )
        // Prevent the same share from being reprocessed after an activity recreation.
        setIntent(Intent(this, MainActivity::class.java))
    }

    override fun onDestroy() {
        idleHandler.removeCallbacks(screensaver)
        database.close()
        super.onDestroy()
    }

    // Any touch on the calendar restarts the idle countdown.
    override fun onUserInteraction() {
        super.onUserInteraction()
        restartIdleCountdown()
    }

    private fun restartIdleCountdown() {
        idleHandler.removeCallbacks(screensaver)
        idleHandler.postDelayed(screensaver, IDLE_MILLIS)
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
        val listsButton = pill("Listes", 0xFFFFFFFF.toInt(), ink).apply {
            isFocusable = true
            isClickable = true
            setOnClickListener { startActivity(Intent(this@MainActivity, ListsActivity::class.java)) }
        }
        header.addView(listsButton)
        header.addView(View(this), LinearLayout.LayoutParams(dp(8), 1))
        header.addView(pill("Synchro", 0xFFFFFFFF.toInt(), ink).apply {
            isFocusable = true
            isClickable = true
            setOnClickListener { startActivity(Intent(this@MainActivity, SyncActivity::class.java)) }
        })
        header.addView(View(this), LinearLayout.LayoutParams(dp(8), 1))
        val add = pill("+ Ajouter", blue, 0xFFFFFFFF.toInt()).apply {
            isFocusable = true
            isClickable = true
            setOnClickListener { showAddEventDialog() }
        }
        header.addView(add)
        root.addView(header)
        root.addView(space(18))


        // Wide screens: calendar and side panels side by side. Phones: stacked, scrolling.
        val content = LinearLayout(this).apply {
            orientation = if (narrow) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
        }
        val calendar = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val sectionHeader = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        sectionHeader.addView(sectionTitle("ÉVÉNEMENTS"), LinearLayout.LayoutParams(0, -2, 1f))
        eventCount = label("", 12, muted)
        sectionHeader.addView(eventCount)
        sectionHeader.addView(pill("◀", 0xFFFFFFFF.toInt(), ink).apply {
            isFocusable = true
            isClickable = true
            setOnClickListener { shiftWeek(-1) }
        })
        sectionHeader.addView(pill("Auj.", 0xFFFFFFFF.toInt(), ink).apply {
            isFocusable = true
            isClickable = true
            setOnClickListener { weekOffset = 0; refreshWeek() }
        })
        sectionHeader.addView(pill("▶", 0xFFFFFFFF.toInt(), ink).apply {
            isFocusable = true
            isClickable = true
            setOnClickListener { shiftWeek(1) }
        })
        calendar.addView(sectionHeader)
        calendar.addView(space(10))
        // Week grid: hour labels on the left, one column per day, events placed by time.
        eventList = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        gridBlock = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        gridBlock.addView(buildWeekHeader())
        // Chores of each day sit above that day's events, in the same columns.
        dayTasks = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        gridBlock.addView(dayTasks)
        gridBlock.addView(eventList)
        // Horizontal scroll keeps the seven day columns readable on a phone.
        val gridScroll = HorizontalScrollView(this).apply {
            isFillViewport = true
            addView(gridBlock)
        }
        // One chip per person, above the grid: chores done out of total, and stars.
        personStrip = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val personScroll = HorizontalScrollView(this).apply {
            isFillViewport = false
            addView(personStrip)
        }
        calendar.addView(personScroll, LinearLayout.LayoutParams(-1, -2))
        calendar.addView(space(10))
        calendar.addView(gridScroll, LinearLayout.LayoutParams(-1, -2))
        if (narrow) {
            content.addView(calendar, LinearLayout.LayoutParams(-1, -2))
        } else {
            content.addView(calendar, LinearLayout.LayoutParams(0, -2, 1.7f))
        }

        val side = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(if (narrow) 0 else dp(14), if (narrow) dp(16) else 0, 0, 0)
        }
        val groceryHeader = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        groceryHeader.addView(sectionTitle("ÉPICERIE"), LinearLayout.LayoutParams(0, -2, 1f))
        groceryCount = label("", 11, muted)
        groceryHeader.addView(groceryCount)
        side.addView(groceryHeader)
        side.addView(space(8))
        val groceryActions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val addGrocery = pill("+ Article", blue, 0xFFFFFFFF.toInt()).apply {
            isFocusable = true
            isClickable = true
            setOnClickListener { showAddGroceryDialog() }
        }
        groceryActions.addView(addGrocery)
        side.addView(groceryActions)
        side.addView(space(8))
        groceryList = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            // Warm pastel column, like the Grocery List column in the references.
            background = rounded(0xFFFBDFC9.toInt(), 18)
            setPadding(dp(8), dp(8), dp(8), dp(8))
        }
        val groceryScroll = ScrollView(this).apply {
            isFillViewport = false
            addView(groceryList)
        }
        side.addView(groceryScroll, LinearLayout.LayoutParams(-1, dp(300)))
        side.addView(space(10))
        side.addView(infoCard("Petites tâches", "Les missions de chacun", "Ouvrir").apply {
            isFocusable = true
            isClickable = true
            setOnClickListener { startActivity(Intent(this@MainActivity, ChoresActivity::class.java)) }
        })
        side.addView(space(8))
        side.addView(infoCard("Repas", "Planifier la semaine", "Prochainement"))
        if (narrow) {
            content.addView(side, LinearLayout.LayoutParams(-1, -2))
        } else {
            content.addView(side, LinearLayout.LayoutParams(0, -2, 1f))
        }
        root.addView(content, LinearLayout.LayoutParams(-1, -2))
        root.addView(space(10))
        root.addView(label("Vos données restent sur cet appareil.", 12, muted))
        // The whole dashboard scrolls vertically, so short landscape screens still reach everything.
        val scroll = ScrollView(this).apply {
            isFillViewport = true
            setBackgroundColor(canvas)
            addView(root)
        }
        // Left rail with one tab per part of the app, like the Skylight menu.
        val page = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(canvas)
        }
        page.addView(sideRail(this, "calendar"), LinearLayout.LayoutParams(dp(76), -1))
        page.addView(scroll, LinearLayout.LayoutParams(0, -1, 1f))
        return page
    }

    private fun buildRail(): View {
        val rail = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(0, dp(16), 0, dp(16))
            setBackgroundColor(0xFFFFFFFF.toInt())
        }
        railItem(rail, "S", "", selected = true) { }
        railItem(rail, "📅", "Calendrier", selected = true) { }
        railItem(rail, "✓", "Tâches") { startActivity(Intent(this, ChoresActivity::class.java)) }
        railItem(rail, "★", "Récompenses") { soon() }
        railItem(rail, "🍴", "Repas") { soon() }
        railItem(rail, "🖼", "Photos") { soon() }
        railItem(rail, "☰", "Listes") { startActivity(Intent(this, ListsActivity::class.java)) }
        railItem(rail, "☾", "Veille") { soon() }
        railItem(rail, "⚙", "Réglages") { startActivity(Intent(this, SyncActivity::class.java)) }
        return rail
    }

    private fun railItem(
        parent: LinearLayout,
        icon: String,
        label: String,
        selected: Boolean = false,
        action: () -> Unit
    ) {
        val color = if (selected) ink else muted
        val item = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(4), dp(10), dp(4), dp(10))
            isClickable = true
            isFocusable = true
            setOnClickListener { action() }
        }
        item.addView(TextView(this).apply {
            text = icon
            textSize = 20f
            gravity = Gravity.CENTER
            setTextColor(color)
        })
        item.addView(TextView(this).apply {
            text = label
            textSize = 10f
            gravity = Gravity.CENTER
            setTextColor(color)
        })
        parent.addView(item, LinearLayout.LayoutParams(-1, -2))
    }

    private fun soon() {
        Toast.makeText(this, "Bientôt disponible", Toast.LENGTH_SHORT).show()
    }

    // Phones and other narrow screens are under 600 dp wide.
    private val narrow: Boolean
        get() = resources.displayMetrics.widthPixels / resources.displayMetrics.density < 600f

    // Week grid settings: visible hours and the size of one hour.
    private val dayStartHour = 7
    private val dayEndHour = 21
    private val hourDp = 56
    private val axisDp = 44
    private val cardDp = 52
    private val dayNames = listOf("LUN", "MAR", "MER", "JEU", "VEN", "SAM", "DIM")

    // Monday of the current week, at midnight.
    private fun weekStart(): java.util.Calendar {
        val cal = java.util.Calendar.getInstance()
        cal.set(java.util.Calendar.HOUR_OF_DAY, 0)
        cal.set(java.util.Calendar.MINUTE, 0)
        cal.set(java.util.Calendar.SECOND, 0)
        cal.set(java.util.Calendar.MILLISECOND, 0)
        val dow = cal.get(java.util.Calendar.DAY_OF_WEEK) // SUNDAY = 1 ... SATURDAY = 7
        cal.add(java.util.Calendar.DAY_OF_MONTH, -((dow + 5) % 7) + weekOffset * 7)
        return cal
    }

    private fun dayKey(cal: java.util.Calendar): String =
        java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(cal.time)

    private fun weekDays(): List<java.util.Calendar> {
        val start = weekStart()
        return (0 until 7).map { i ->
            val day = start.clone() as java.util.Calendar
            day.add(java.util.Calendar.DAY_OF_MONTH, i)
            day
        }
    }

    private fun buildWeekHeader(): View {
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        row.addView(View(this), LinearLayout.LayoutParams(dp(axisDp), 1))
        val todayKey = dayKey(java.util.Calendar.getInstance())
        weekDays().forEachIndexed { i, day ->
            val isToday = dayKey(day) == todayKey
            val cell = TextView(this).apply {
                text = dayNames[i] + "\n" + day.get(java.util.Calendar.DAY_OF_MONTH)
                textSize = 13f
                gravity = Gravity.CENTER
                // Like the red date badge on the Skylight calendar.
                setTextColor(if (isToday) 0xFFFFFFFF.toInt() else muted)
                typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
                setPadding(0, dp(8), 0, dp(8))
                background = rounded(if (isToday) 0xFFE4574B.toInt() else 0xFFFFFFFF.toInt(), 14)
            }
            val params = if (narrow) {
                LinearLayout.LayoutParams(dp(92), -2)
            } else {
                LinearLayout.LayoutParams(0, -2, 1f)
            }
            if (i > 0) params.marginStart = dp(4)
            row.addView(cell, params)
        }
        return row
    }

    private fun parseMinutes(time: String): Int {
        val parts = time.split(":")
        val hours = parts.getOrNull(0)?.trim()?.toIntOrNull() ?: 0
        val minutes = parts.getOrNull(1)?.trim()?.toIntOrNull() ?: 0
        return hours * 60 + minutes
    }

    private lateinit var gridBlock: LinearLayout
    private lateinit var personStrip: LinearLayout
    private lateinit var dayTasks: LinearLayout

    // Chores with a date fill the columns of their day. Without a date, they show on today.
    private fun fillDayTasks(keys: List<String>, today: String) {
        if (!::dayTasks.isInitialized) return
        dayTasks.removeAllViews()
        dayTasks.addView(View(this), LinearLayout.LayoutParams(dp(axisDp), 1))
        val chores = database.getChores()
        keys.forEachIndexed { index, key ->
            val column = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            chores.filter { (if (it.due.isBlank()) today else it.due) == key }.forEach { chore ->
                val chip = TextView(this).apply {
                    text = if (chore.person.isBlank()) chore.title else "${chore.person} · ${chore.title}"
                    textSize = 11f
                    setTextColor(if (chore.done) muted else ink)
                    setSingleLine(true)
                    ellipsize = android.text.TextUtils.TruncateAt.END
                    setPadding(dp(6), dp(4), dp(6), dp(4))
                    background = rounded(memberColors(chore.person).second, 8)
                    isClickable = true
                    isFocusable = true
                    // Same rule as the Tâches screen: ticking gives a star, unticking takes it back.
                    setOnClickListener {
                        val nowDone = !chore.done
                        database.setChoreDone(chore.id, nowDone)
                        database.addStar(chore.person, if (nowDone) 1 else -1)
                        refreshEvents()
                    }
                }
                val chipParams = LinearLayout.LayoutParams(-1, -2)
                chipParams.bottomMargin = dp(4)
                column.addView(chip, chipParams)
            }
            val params = if (narrow) {
                LinearLayout.LayoutParams(dp(92), -2)
            } else {
                LinearLayout.LayoutParams(0, -2, 1f)
            }
            if (index > 0) params.marginStart = dp(4)
            dayTasks.addView(column, params)
        }
        dayTasks.addView(space(4))
    }

    override fun onResume() {
        super.onResume()
        // Coming back from the chores or lists screens: show their latest state.
        refreshEvents()
        restartIdleCountdown()
    }

    override fun onPause() {
        idleHandler.removeCallbacks(screensaver)
        super.onPause()
    }

    private fun refreshPeople() {
        if (!::personStrip.isInitialized) return
        personStrip.removeAllViews()
        val byPerson = database.getChores().groupBy { it.person.ifBlank { "Famille" } }
        if (byPerson.isEmpty()) {
            personStrip.addView(label("Aucune tâche pour le moment.", 12, muted))
            return
        }
        byPerson.forEach { (name, items) ->
            val key = items.first().person
            val done = items.count { it.done }
            val (accent, fill) = memberColors(key)
            val chip = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                background = rounded(fill, 22)
                setPadding(dp(10), dp(8), dp(14), dp(10))
                isFocusable = true
                isClickable = true
                setOnClickListener {
                    startActivity(Intent(this@MainActivity, ChoresActivity::class.java))
                }
            }
            // Avatar: the first letter of the name, in the person's accent colour.
            val top = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            top.addView(TextView(this).apply {
                text = name.first().uppercaseChar().toString()
                textSize = 13f
                gravity = Gravity.CENTER
                setTextColor(0xFFFFFFFF.toInt())
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                background = android.graphics.drawable.GradientDrawable().apply {
                    shape = android.graphics.drawable.GradientDrawable.OVAL
                    setColor(accent)
                }
            }, LinearLayout.LayoutParams(dp(28), dp(28)).apply { marginEnd = dp(8) })
            top.addView(TextView(this).apply {
                text = "$name   $done/${items.size}   ⭐ ${database.getStars(key)}"
                textSize = 14f
                setTextColor(ink)
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            })
            chip.addView(top)

            // Progress bar: the filled part is the tasks done this week.
            if (items.isNotEmpty()) {
                val bar = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    background = rounded(0x99FFFFFF.toInt(), 4)
                }
                if (done > 0) {
                    bar.addView(
                        View(this).apply { background = rounded(accent, 4) },
                        LinearLayout.LayoutParams(0, dp(6), done.toFloat())
                    )
                }
                if (items.size - done > 0) {
                    bar.addView(View(this), LinearLayout.LayoutParams(0, dp(6), (items.size - done).toFloat()))
                }
                chip.addView(bar, LinearLayout.LayoutParams(dp(170), dp(6)).apply { topMargin = dp(6) })
            }
            val params = LinearLayout.LayoutParams(-2, -2)
            params.marginEnd = dp(8)
            personStrip.addView(chip, params)
        }
    }
    // 0 = this week, -1 = last week, +1 = next week...
    private var weekOffset = 0

    private fun shiftWeek(delta: Int) {
        weekOffset += delta
        refreshWeek()
    }

    // Rebuild the day headers for the chosen week, then fill the grid.
    private fun refreshWeek() {
        if (!::gridBlock.isInitialized) return
        gridBlock.removeViewAt(0)
        gridBlock.addView(buildWeekHeader(), 0)
        refreshEvents()
    }

    private fun refreshEvents() {
        refreshPeople()
        if (!::eventList.isInitialized) return
        eventList.removeAllViews()
        val events = database.getEvents()
        val keys = weekDays().map { dayKey(it) }
        val today = dayKey(java.util.Calendar.getInstance())
        // An event with no date is treated as today.
        fun keyOf(event: FamilyEvent) = if (event.date.isBlank()) today else event.date
        val thisWeek = events.filter { keyOf(it) in keys }
        eventCount.text = "${thisWeek.size} cette semaine"
        fillDayTasks(keys, today)

        val gridHeight = dp((dayEndHour - dayStartHour) * hourDp)

        val axis = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        for (hour in dayStartHour until dayEndHour) {
            axis.addView(
                label(String.format(java.util.Locale.US, "%02d h", hour), 11, muted),
                LinearLayout.LayoutParams(dp(axisDp), dp(hourDp))
            )
        }
        eventList.addView(axis, LinearLayout.LayoutParams(dp(axisDp), gridHeight))

        keys.forEachIndexed { index, key ->
            val column = FrameLayout(this).apply {
                background = rounded(0xFFFFFFFF.toInt(), 12)
            }
            // Faint hour lines, drawn first so the event blocks sit on top.
            for (hour in 1 until (dayEndHour - dayStartHour)) {
                column.addView(
                    View(this),
                    FrameLayout.LayoutParams(-1, dp(1)).apply {
                        topMargin = hour * dp(hourDp)
                    }
                )
                column.getChildAt(column.childCount - 1).setBackgroundColor(0xFFE6E6E6.toInt())
            }
            thisWeek.filter { keyOf(it) == key }.forEach { event ->
                column.addView(gridCard(event, memberColors(event.member)), gridParams(event, gridHeight))
            }
            val params = if (narrow) {
                LinearLayout.LayoutParams(dp(92), gridHeight)
            } else {
                LinearLayout.LayoutParams(0, gridHeight, 1f)
            }
            if (index > 0) params.marginStart = dp(4)
            eventList.addView(column, params)
        }
        if (events.isEmpty()) {
            eventCount.text = "Aucun événement. Touchez + Ajouter."
        }
    }

    // Place a block at its start time, with a height matching its duration.
    // Without an end time, an event lasts one hour.
    private fun gridParams(event: FamilyEvent, gridHeight: Int): FrameLayout.LayoutParams {
        val startMin = parseMinutes(event.time)
        val endMin = if (event.end.isBlank()) startMin + 60 else parseMinutes(event.end)
        val durationMin = if (endMin <= startMin) 60 else endMin - startMin
        val minBlock = dp(28)
        val top = ((startMin - dayStartHour * 60) * dp(hourDp) / 60).coerceIn(0, gridHeight - minBlock)
        val height = (durationMin * dp(hourDp) / 60).coerceIn(minBlock, gridHeight - top)
        return FrameLayout.LayoutParams(-1, height).apply {
            topMargin = top
            leftMargin = dp(3)
            rightMargin = dp(3)
        }
    }

    private fun gridCard(event: FamilyEvent, colors: Pair<Int, Int>): View {
        val accent = colors.first
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = rounded(colors.second, 10)
            setPadding(dp(6), dp(3), dp(6), dp(3))
            isFocusable = true
            isClickable = true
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
        val span = if (event.end.isBlank()) event.time else "${event.time} - ${event.end}"
        card.addView(label(span, 10, accent, true))
        card.addView(label(event.title, 12, ink, true))
        return card
    }

    private fun refreshGroceries() {
        if (!::groceryList.isInitialized) return
        groceryList.removeAllViews()
        val items = database.getGroceries()
        val remaining = items.count { !it.checked }
        groceryCount.text = "$remaining restant(s)"
        if (items.isEmpty()) {
            groceryList.addView(label("La liste est vide.\nAjoutez votre premier article.", 13, muted))
            return
        }
        items.forEach { item ->
            // Each item is a white card inside the pastel column.
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                background = rounded(0xFFFFFFFF.toInt(), 12)
                setPadding(dp(6), dp(2), dp(6), dp(2))
            }
            val check = CheckBox(this).apply {
                text = buildString { append(item.name); if (item.quantity.isNotBlank()) append("  ·  ${item.quantity}"); if (item.store.isNotBlank()) append("  ·  ${item.store}"); if (item.price.isNotBlank()) append("  ·  ${item.price}") }
                isChecked = item.checked
                textSize = 13f
                setTextColor(if (item.checked) muted else ink)
                isFocusable = true
                setOnCheckedChangeListener { _, checked ->
                    database.setGroceryChecked(item.id, checked)
                    refreshGroceries()
                }
            }
            row.addView(check, LinearLayout.LayoutParams(-1, -2))
            row.setOnLongClickListener {
                AlertDialog.Builder(this@MainActivity)
                    .setTitle("Retirer cet article ?")
                    .setMessage(item.name)
                    .setNegativeButton("Annuler", null)
                    .setPositiveButton("Retirer") { _, _ ->
                        database.deleteGrocery(item.id)
                        refreshGroceries()
                    }
                    .show()
                true
            }
            val params = LinearLayout.LayoutParams(-1, -2)
            params.bottomMargin = dp(6)
            groceryList.addView(row, params)
        }
    }

    private fun showAddGroceryDialog(prefillName: String = "", sourceUrl: String = "", sharedContent: String = "") {
        val form = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(8), dp(20), 0)
        }
        val name = EditText(this).apply {
            hint = "Nom de l'article"
            setSingleLine(true)
            setText(prefillName)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        }
        val quantity = EditText(this).apply {
            hint = "Quantité (facultatif)"
            setSingleLine(true)
        }
        val store = EditText(this).apply {
            hint = "Magasin (facultatif)"
            setSingleLine(true)
        }
        val price = EditText(this).apply {
            hint = "Prix (facultatif)"
            setSingleLine(true)
        }
        form.addView(name)
        form.addView(quantity)
        form.addView(store)
        form.addView(price)
        if (sharedContent.isNotBlank()) {
            form.addView(label("Vérifiez les informations reçues avant de les ajouter.", 12, muted))
        }
        val dialog = AlertDialog.Builder(this)
            .setTitle(if (sharedContent.isBlank()) "Ajouter à l'épicerie" else "Importer dans l'épicerie")
            .setView(form)
            .setNegativeButton("Annuler", null)
            .setPositiveButton("Ajouter", null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val itemName = name.text.toString().trim()
                if (itemName.isBlank()) {
                    Toast.makeText(this, "Entre le nom de l'article.", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                val savedId = try {
                    database.addGrocery(
                        itemName,
                        quantity.text.toString().trim(),
                        store.text.toString().trim(),
                        price.text.toString().trim(),
                        sourceUrl
                    )
                } catch (error: Exception) {
                    Toast.makeText(
                        this,
                        "Impossible d'enregistrer : ${error.localizedMessage ?: "erreur de base de données"}",
                        Toast.LENGTH_LONG
                    ).show()
                    return@setOnClickListener
                }

                if (savedId <= 0L) {
                    Toast.makeText(this, "L'article n'a pas été enregistré. Réessaie.", Toast.LENGTH_LONG).show()
                    return@setOnClickListener
                }

                val confirmed = runCatching {
                    database.getGroceries().any { it.id == savedId }
                }.getOrDefault(false)

                if (!confirmed) {
                    Toast.makeText(this, "L'enregistrement n'a pas pu être confirmé. Réessaie.", Toast.LENGTH_LONG).show()
                    return@setOnClickListener
                }

                refreshGroceries()
                Toast.makeText(this, "${itemName} ajouté à la liste d'épicerie.", Toast.LENGTH_SHORT).show()
                dialog.dismiss()
            }
        }
        dialog.show()
    }

    private fun showAddEventDialog() {
        val form = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(8), dp(20), 0)
        }
        val time = EditText(this).apply {
            hint = "Heure (ex. 17:30)"
            setSingleLine(true)
            inputType = InputType.TYPE_CLASS_DATETIME or InputType.TYPE_DATETIME_VARIATION_TIME
        }
        val title = EditText(this).apply {
            hint = "Nom de l'événement"
            setSingleLine(true)
        }
        val detail = EditText(this).apply {
            hint = "Lieu ou détails (facultatif)"
            setSingleLine(true)
        }
        val member = EditText(this).apply {
            hint = "Personne (ex. Léa), couleur automatique"
            setSingleLine(true)
        }
        val endTime = EditText(this).apply {
            hint = "Heure de fin (ex. 18:00), vide = 1 h"
            setSingleLine(true)
            inputType = InputType.TYPE_CLASS_DATETIME or InputType.TYPE_DATETIME_VARIATION_TIME
        }
        form.addView(time)
        form.addView(endTime)
        form.addView(title)
        form.addView(detail)
        form.addView(member)
        // A date picker instead of typing, so the format can't be wrong.
        var chosenDate = ""
        val dateButton = pill("Date : aujourd'hui (touchez pour changer)", 0xFFF0F0EE.toInt(), ink).apply {
            setOnClickListener {
                val now = java.util.Calendar.getInstance()
                android.app.DatePickerDialog(
                    this@MainActivity,
                    { _, year, month, day ->
                        chosenDate = String.format(java.util.Locale.US, "%04d-%02d-%02d", year, month + 1, day)
                        text = "Date : $chosenDate"
                    },
                    now.get(java.util.Calendar.YEAR),
                    now.get(java.util.Calendar.MONTH),
                    now.get(java.util.Calendar.DAY_OF_MONTH)
                ).show()
            }
        }
        form.addView(dateButton)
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
                val eventDate = chosenDate
                val eventEnd = endTime.text.toString().trim()
                if (eventEnd.isNotEmpty() &&
                    (!eventEnd.matches(Regex("\\d{1,2}:\\d{2}")) || parseMinutes(eventEnd) <= parseMinutes(eventTime))
                ) {
                    Toast.makeText(this, "L'heure de fin doit être après le début.", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                database.addEvent(
                    eventTime,
                    eventTitle,
                    detail.text.toString().trim(),
                    member.text.toString().trim(),
                    eventDate,
                    eventEnd
                )
                refreshEvents()
                dialog.dismiss()
            }
        }
        dialog.show()
    }

    // Each family member gets a stable colour: the same name always maps to the same pair.
    // Pairs are (strong accent, soft card tint), picked to echo the pastel calendar references.
    // Fills are full pastels, like the colour blocks on the Skylight calendar.
    private val memberPalette = listOf(
        0xFF1F6B66.toInt() to 0xFFA9DCD6.toInt(), // teal
        0xFF8A5A12.toInt() to 0xFFFBDFA6.toInt(), // yellow
        0xFF5B4A96.toInt() to 0xFFD9D0F2.toInt(), // lavender
        0xFF9B3A36.toInt() to 0xFFF6C4BF.toInt(), // coral
        0xFF2F6B35.toInt() to 0xFFC8E8C6.toInt(), // green
        0xFF24597F.toInt() to 0xFFBBDDF4.toInt()  // blue
    )

    private fun memberColors(name: String): Pair<Int, Int> {
        val key = name.trim().lowercase()
        if (key.isEmpty()) return ink to 0xFFE6E6E6.toInt()
        val size = memberPalette.size
        val index = ((key.hashCode() % size) + size) % size
        return memberPalette[index]
    }

    private fun eventCard(event: FamilyEvent, colors: Pair<Int, Int>): View {
        val accent = colors.first
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(12))
            background = rounded(colors.second, 16)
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
        val who = if (event.member.isBlank()) "" else "  ·  ${event.member}"
        details.addView(label(event.time + who, 11, accent, true))
        details.addView(label(event.title, 16, ink, true))
        if (event.detail.isNotBlank()) details.addView(label(event.detail, 12, muted))
        row.addView(details)
        return row
    }

    private fun infoCard(title: String, detail: String, action: String) =
        LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(10), dp(12), dp(10))
            background = rounded(0xFFFFFFFF.toInt(), 16)
            addView(label(title, 14, ink, true))
            addView(space(3))
            addView(label(detail, 11, muted))
            addView(space(5))
            addView(label(action, 11, blue, true))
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
