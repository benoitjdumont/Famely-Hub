package studio.gyrorider.familyhub

import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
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
    private val ink = 0xFF29392F.toInt()
    private val muted = 0xFF778078.toInt()
    private val blue = 0xFFB86F52.toInt()
    private val canvas = 0xFFFAF8F2.toInt()
    private lateinit var database: FamilyDatabase
    private lateinit var eventList: LinearLayout
    private lateinit var eventCount: TextView
    private lateinit var weatherSummary: TextView
    private lateinit var weatherIcon: TextView
    private lateinit var groceryList: LinearLayout
    private lateinit var groceryCount: TextView

    // After a few minutes without a touch, the photo slideshow takes over the calendar.
    private companion object {
        const val IDLE_MILLIS = 5 * 60 * 1000L
    }
    private val idleHandler = Handler(Looper.getMainLooper())
    // The screenshot of a shared offer, handed to the grocery form that is about to open.
    private var pendingCapture: Uri? = null
    // Text read from the screenshot in the open form, and how to fill that form.
    private var pendingLines: List<OcrLine> = emptyList()
    private var pendingApply: ((DraftItem) -> Unit)? = null
    // The zone picker returns the rectangle the family drew; the offers inside it fill the form.
    private val zonePicker = registerForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val data = result.data
        val apply = pendingApply
        if (result.resultCode != RESULT_OK || data == null || apply == null) return@registerForActivityResult
        val inside = OcrOfferParser.linesInZone(
            pendingLines,
            data.getIntExtra("left", 0), data.getIntExtra("top", 0),
            data.getIntExtra("right", 0), data.getIntExtra("bottom", 0)
        )
        val found = OcrOfferParser.candidates(inside)
        when {
            found.isEmpty() -> Toast.makeText(this, getString(R.string.main_no_price_area), Toast.LENGTH_LONG).show()
            found.size == 1 -> apply(found.single().draft)
            else -> Toast.makeText(this, getString(R.string.main_multiple_prices), Toast.LENGTH_LONG).show()
        }
    }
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
            // Addresses of files (a shared screenshot) are not offer text: they must never become a name.
            if (text.startsWith("content://", true) || text.startsWith("file://", true)) return
            if (text.isNotBlank() && text !in received) received += text
        }

        // A shared image (screenshot) is kept as a source of the article, not read as text.
        val isImage = incoming.type?.startsWith("image/") == true
        val capture: Uri? = if (isImage) {
            runCatching {
                @Suppress("DEPRECATION")
                incoming.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)
            }.getOrNull()
        } else null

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

        // Split the share into a product name, price, store and link, so the form is prefilled.
        // The family can still change every field before anything is saved.
        val draft = FlippImportExtractor.extract(
            ImportInput.SharedText(subject = subject?.toString(), texts = received, dataUrl = incoming.dataString)
        ).withStoreFromSite()
        val hasText = received.isNotEmpty()
        pendingCapture = capture
        showAddGroceryDialog(
            draft = draft,
            sharedContent = if (hasText) received.joinToString("\n") else "",
            diagnostic = shareDiagnostic(incoming, received, draft)
        )
        // Prevent the same share from being reprocessed after an activity recreation.
        setIntent(Intent(this, MainActivity::class.java))
    }

    // Describes exactly what Flipp sent, for diagnosis on a real device. Logged, and shown in debug builds.
    private fun shareDiagnostic(incoming: Intent, received: List<String>, offer: DraftItem): String {
        val lines = mutableListOf<String>()
        lines += "action=${incoming.action} type=${incoming.type} data=${incoming.dataString}"
        runCatching {
            incoming.extras?.keySet()?.forEach { key ->
                @Suppress("DEPRECATION")
                val value = incoming.extras?.get(key)
                lines += getString(R.string.diag_extra, key, value?.javaClass?.simpleName.orEmpty(), value.toString().take(400))
            }
        }
        runCatching {
            val clip = incoming.clipData
            lines += getString(R.string.diag_clip_items, clip?.itemCount ?: 0)
            if (clip != null) for (i in 0 until clip.itemCount) {
                val item = clip.getItemAt(i)
                lines += getString(R.string.diag_clip_item, i, item.text?.toString()?.take(400).orEmpty(), item.uri?.toString().orEmpty())
            }
        }
        lines += getString(R.string.diag_received, received.size, received.joinToString(" | ") { it.take(300) })
        lines += getString(R.string.diag_analysis, offer.name, offer.price, offer.store, offer.quantity, offer.sourceUrl)
        val text = lines.joinToString("\n")
        android.util.Log.d("FamilyHubFlipp", text)
        return text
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
            val horizontalPadding = if (narrow) 12 else 24
            val verticalPadding = if (narrow) 12 else 20
            setPadding(dp(horizontalPadding), dp(verticalPadding), dp(horizontalPadding), dp(verticalPadding))
            setBackgroundColor(canvas)
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val heading = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val weekHeadingRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        weekTitle = label(getString(R.string.our_week), if (narrow) 25 else 30, ink, true)
        weekHeadingRow.addView(weekTitle, LinearLayout.LayoutParams(0, -2, 1f))
        weekHeadingRow.addView(pill("✎", blue, 0xFFFFFFFF.toInt()).apply {
            contentDescription = getString(R.string.edit_week_description)
            isFocusable = true
            isClickable = true
            setOnClickListener { showEditWeekDialog() }
        })
        weekDescription = label("", 14, muted)
        heading.addView(weekHeadingRow)
        heading.addView(weekDescription)
        header.addView(heading)
        root.addView(header)
        refreshWeekIdentity()

        // Compact weather summary between the Family Hub identity and the day's events.
        val weatherCard = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = rounded(0xFFFFFFFF.toInt(), 16)
            setPadding(dp(14), dp(9), dp(14), dp(9))
            isFocusable = true
            isClickable = true
            setOnClickListener {
                startActivity(Intent(this@MainActivity, SyncActivity::class.java).putExtra("section", "calendar"))
            }
        }
        weatherIcon = label("☀", 27, blue, true)
        weatherCard.addView(weatherIcon, LinearLayout.LayoutParams(dp(42), -2))
        val weatherText = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        weatherText.addView(label(getString(R.string.weather_heading), 10, muted, true))
        weatherSummary = label(getString(R.string.configure_city_weather), 13, ink, true)
        weatherText.addView(weatherSummary)
        weatherCard.addView(weatherText, LinearLayout.LayoutParams(0, -2, 1f))
        weatherCard.addView(label("›", 22, muted, true))
        root.addView(space(8))
        root.addView(weatherCard, LinearLayout.LayoutParams(-1, -2))
        refreshWeatherSummary()
        root.addView(space(if (narrow) 12 else 18))


        // Calendar uses the full content width. The three family shortcuts sit
        // above the weekday/date header so the week grid gets the available space.
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        val calendar = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val sectionHeader = LinearLayout(this).apply {
            orientation = if (narrow) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val calendarTitleRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        calendarTitleRow.addView(sectionTitle(getString(R.string.calendar_heading)), LinearLayout.LayoutParams(0, -2, 1f))
        eventCount = label("", 11, muted)
        calendarTitleRow.addView(eventCount)
        calendarTitleRow.addView(pill(getString(R.string.add_event), blue, 0xFFFFFFFF.toInt()).apply {
            isFocusable = true
            isClickable = true
            setOnClickListener { showAddEventDialog() }
        })
        val weekControls = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = if (narrow) Gravity.START else Gravity.CENTER_VERTICAL
        }
        weekControls.addView(pill("◀", 0xFFFFFFFF.toInt(), ink).apply {
            isFocusable = true
            isClickable = true
            setOnClickListener { shiftWeek(-1) }
        })
        weekControls.addView(pill(getString(R.string.loc_today_short), 0xFFFFFFFF.toInt(), ink).apply {
            isFocusable = true
            isClickable = true
            setOnClickListener { weekOffset = 0; refreshWeek() }
        })
        weekControls.addView(pill("▶", 0xFFFFFFFF.toInt(), ink).apply {
            isFocusable = true
            isClickable = true
            setOnClickListener { shiftWeek(1) }
        })
        sectionHeader.addView(calendarTitleRow)
        if (narrow) sectionHeader.addView(weekControls)
        else sectionHeader.addView(weekControls)
        calendar.addView(sectionHeader)
        calendar.addView(space(8))

        // Quick access cards are placed before the weekday numbers, not beside
        // or underneath the calendar. They scroll horizontally on narrow phones.
        val quickLinks = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }
        fun addQuickLink(title: String, detail: String, action: () -> Unit) {
            val card = infoCard(title, detail, getString(R.string.open_action_short)).apply {
                isFocusable = true
                isClickable = true
                setOnClickListener { action() }
            }
            quickLinks.addView(card, LinearLayout.LayoutParams(dp(if (narrow) 142 else 156), -2).apply {
                marginEnd = dp(8)
            })
        }
        addQuickLink(getString(R.string.nav_groceries), getString(R.string.grocery_quick_desc)) {
            startActivity(Intent(this@MainActivity, GroceryActivity::class.java))
        }
        addQuickLink(getString(R.string.chores_quick_title), getString(R.string.chores_quick_desc)) {
            startActivity(Intent(this@MainActivity, ChoresActivity::class.java))
        }
        addQuickLink(getString(R.string.nav_meals), getString(R.string.meals_quick_desc)) {
            startActivity(Intent(this@MainActivity, MealsActivity::class.java))
        }
        val quickLinksScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            isFillViewport = false
            addView(quickLinks)
        }
        calendar.addView(quickLinksScroll, LinearLayout.LayoutParams(-1, -2))
        calendar.addView(space(8))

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
        // Keep legacy grocery data references initialized for older refresh helpers.
        groceryCount = label("", 11, muted)
        groceryList = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        content.addView(calendar, LinearLayout.LayoutParams(-1, -2))
        root.addView(content, LinearLayout.LayoutParams(-1, -2))
        root.addView(space(10))
        root.addView(label(getString(R.string.local_data_notice), 12, muted))
        // The whole dashboard scrolls vertically, so short landscape screens still reach everything.
        val scroll = ScrollView(this).apply {
            isFillViewport = true
            setBackgroundColor(canvas)
            addView(root)
        }
        // The shared navigation becomes a bottom bar on phones and a left rail on wide screens.
        return withRail(this, scroll, "calendar")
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
    private val dayNames get() = listOf(getString(R.string.main_weekday_mon), getString(R.string.main_weekday_tue), getString(R.string.main_weekday_wed), getString(R.string.main_weekday_thu), getString(R.string.main_weekday_fri), getString(R.string.main_weekday_sat), getString(R.string.main_weekday_sun))

    private lateinit var weekTitle: TextView
    private lateinit var weekDescription: TextView

    // Each week has its own title and optional description, saved locally by its Monday date.
    private fun weekPreferenceKey(): String = "week_${dayKey(weekStart())}"

    private fun refreshWeekIdentity() {
        if (!::weekTitle.isInitialized || !::weekDescription.isInitialized) return
        val prefs = getSharedPreferences("family_week_details", MODE_PRIVATE)
        val key = weekPreferenceKey()
        weekTitle.text = prefs.getString("${key}_title", null)
            ?.takeIf { it.isNotBlank() } ?: getString(R.string.our_week)
        val description = prefs.getString("${key}_description", "").orEmpty()
        weekDescription.text = description
        weekDescription.visibility = if (description.isBlank()) View.GONE else View.VISIBLE
    }

    private fun showEditWeekDialog() {
        val prefs = getSharedPreferences("family_week_details", MODE_PRIVATE)
        val key = weekPreferenceKey()
        val form = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(22), dp(8), dp(22), 0)
        }
        val titleInput = EditText(this).apply {
            hint = getString(R.string.week_title_hint)
            setSingleLine(true)
            setText(prefs.getString("${key}_title", ""))
            textSize = 16f
        }
        val descriptionInput = EditText(this).apply {
            hint = getString(R.string.week_description_hint)
            inputType = InputType.TYPE_CLASS_TEXT or
                InputType.TYPE_TEXT_FLAG_CAP_SENTENCES or
                InputType.TYPE_TEXT_FLAG_MULTI_LINE
            minLines = 2
            maxLines = 4
            gravity = Gravity.TOP or Gravity.START
            setText(prefs.getString("${key}_description", ""))
            textSize = 15f
        }
        form.addView(titleInput, LinearLayout.LayoutParams(-1, -2))
        form.addView(descriptionInput, LinearLayout.LayoutParams(-1, -2).apply {
            topMargin = dp(8)
        })
        AlertDialog.Builder(this)
            .setTitle(getString(R.string.customize_week))
            .setView(form)
            .setNegativeButton(getString(R.string.loc_cancel), null)
            .setNeutralButton(getString(R.string.clear)) { _, _ ->
                prefs.edit().remove("${key}_title").remove("${key}_description").apply()
                refreshWeekIdentity()
            }
            .setPositiveButton(getString(R.string.loc_save)) { _, _ ->
                prefs.edit()
                    .putString("${key}_title", titleInput.text.toString().trim())
                    .putString("${key}_description", descriptionInput.text.toString().trim())
                    .apply()
                refreshWeekIdentity()
            }
            .show()
    }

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
        val forecast = Weather.forecast(this)
        weekDays().forEachIndexed { i, day ->
            val isToday = dayKey(day) == todayKey
            val weatherLine = forecast[dayKey(day)]?.let { "\n${Weather.icon(it.code)} ${it.max}°/${it.min}°" } ?: ""
            val cell = TextView(this).apply {
                text = dayNames[i] + "\n" + day.get(java.util.Calendar.DAY_OF_MONTH) + weatherLine
                textSize = 13f
                gravity = Gravity.CENTER
                // Like the red date badge on the Skylight calendar.
                setTextColor(if (isToday) 0xFFFFFFFF.toInt() else muted)
                typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
                setPadding(0, dp(8), 0, dp(8))
                background = rounded(if (isToday) 0xFFB86F52.toInt() else 0xFFFFFFFF.toInt(), 14)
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
                        if (nowDone) {
                            celebrateChore(this@MainActivity, chore.person.ifBlank { getString(R.string.loc_whole_family) })
                        }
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
        if (CalendarLinks.isStale(this)) refreshCalendarLinks()
        refreshWeatherSummary()
        if (Weather.isStale(this)) refreshWeather()
    }

    // Shows today's saved forecast immediately, including when the device is offline.
    private fun refreshWeatherSummary() {
        if (!::weatherSummary.isInitialized) return
        val city = Weather.city(this)
        val today = dayKey(java.util.Calendar.getInstance())
        val forecast = Weather.forecast(this)[today]
        weatherIcon.text = forecast?.let { Weather.icon(it.code) } ?: "☀"
        weatherSummary.text = when {
            city.isBlank() -> getString(R.string.main_city_choose)
            forecast != null -> getString(R.string.main_weather_today,city,forecast.max,forecast.min)
            else -> getString(R.string.main_weather_loading,city)
        }
    }

    // Reads the weather in the background, then redraws the week with the new forecast.
    private fun refreshWeather() {
        val app = this
        Thread {
            Weather.refresh(app)
            app.runOnUiThread {
                if (!app.isFinishing) {
                    app.refreshWeek()
                    app.refreshWeatherSummary()
                }
            }
        }.start()
    }

    // Events from a linked calendar are read-only here: say so instead of offering to delete.
    private fun externalHint(): Boolean {
        Toast.makeText(
            this,
            getString(R.string.main_linked_event),
            Toast.LENGTH_LONG
        ).show()
        return true
    }

    // Reads the read-only calendar links in the background, then shows the new events.
    private fun refreshCalendarLinks() {
        val app = this
        Thread {
            CalendarLinks.refreshAll(app)
            app.runOnUiThread { if (!app.isFinishing) app.refreshEvents() }
        }.start()
    }

    override fun onPause() {
        idleHandler.removeCallbacks(screensaver)
        super.onPause()
    }

    private fun refreshPeople() {
        if (!::personStrip.isInitialized) return
        personStrip.removeAllViews()
        val byPerson = database.getChores().groupBy { it.person.ifBlank { getString(R.string.loc_family) } }
        if (byPerson.isEmpty()) {
            personStrip.addView(label(getString(R.string.main_no_chores), 12, muted))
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
        refreshWeekIdentity()
        if (!::gridBlock.isInitialized) return
        gridBlock.removeViewAt(0)
        gridBlock.addView(buildWeekHeader(), 0)
        refreshEvents()
    }

    private fun refreshEvents() {
        refreshPeople()
        if (!::eventList.isInitialized) return
        eventList.removeAllViews()
        val events = database.getEvents() + database.getExternalEvents()
        val keys = weekDays().map { dayKey(it) }
        val today = dayKey(java.util.Calendar.getInstance())
        // An event with no date is treated as today.
        fun keyOf(event: FamilyEvent) = if (event.date.isBlank()) today else event.date
        val thisWeek = events.filter { keyOf(it) in keys }
        eventCount.text = getString(R.string.main_events_this_week,thisWeek.size)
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
            eventCount.text = getString(R.string.no_events_yet)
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
                if (event.id < 0) return@setOnLongClickListener externalHint()
                AlertDialog.Builder(this@MainActivity)
                    .setTitle(getString(R.string.delete_event_question))
                    .setMessage(event.title)
                    .setNegativeButton(getString(R.string.loc_cancel), null)
                    .setPositiveButton(getString(R.string.loc_delete)) { _, _ ->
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
        groceryCount.text = getString(R.string.main_grocery_remaining,remaining)
        if (items.isEmpty()) {
            groceryList.addView(label(getString(R.string.main_grocery_empty), 13, muted))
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
                    .setTitle(getString(R.string.main_remove_item_question))
                    .setMessage(item.name)
                    .setNegativeButton(getString(R.string.loc_cancel), null)
                    .setPositiveButton(getString(R.string.loc_remove)) { _, _ ->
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

    // Opens the grocery form prefilled from an import draft. Same form and rules as the other entry points.
    private fun showAddGroceryDialog(draft: DraftItem, sharedContent: String = "", diagnostic: String = "") =
        showAddGroceryDialog(
            prefillName = draft.name,
            prefillPrice = draft.price,
            prefillStore = draft.store,
            prefillQuantity = draft.quantity,
            sourceUrl = draft.sourceUrl,
            sharedContent = sharedContent,
            diagnostic = diagnostic
        )

    private fun showAddGroceryDialog(
        prefillName: String = "",
        prefillPrice: String = "",
        prefillStore: String = "",
        prefillQuantity: String = "",
        sourceUrl: String = "",
        sharedContent: String = "",
        diagnostic: String = ""
    ) {
        // Taken once, so a later form does not reuse this screenshot.
        val capture = pendingCapture
        pendingCapture = null
        val form = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(8), dp(20), 0)
        }
        val name = EditText(this).apply {
            hint = getString(R.string.loc_item_name)
            setSingleLine(true)
            setText(prefillName)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        }
        val quantity = EditText(this).apply {
            hint = getString(R.string.loc_quantity_optional)
            setSingleLine(true)
            setText(prefillQuantity)
        }
        val store = EditText(this).apply {
            hint = getString(R.string.loc_store_optional)
            setSingleLine(true)
            setText(prefillStore)
        }
        val price = EditText(this).apply {
            hint = getString(R.string.loc_price_optional)
            setSingleLine(true)
            setText(prefillPrice)
        }
        form.addView(name)
        form.addView(quantity)
        form.addView(store)
        form.addView(price)
        val status = label(
            when {
                sourceUrl.isNotBlank() && FlippOfferFetcher.isFlippLink(sourceUrl) ->
                    getString(R.string.offer_details_searching)
                sharedContent.isNotBlank() -> getString(R.string.main_check_imported_offer)
                capture != null -> getString(R.string.reading_capture)
                else -> getString(R.string.main_no_readable_text)
            },
            12, muted
        )
        form.addView(status)

        // Debug builds only: the diagnostic text can be copied and sent for analysis.
        val isDebugBuild = (applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0
        val diagnosticBox = TextView(this).apply {
            text = getString(R.string.main_diagnostic_header,diagnostic)
            textSize = 10f
            setTextColor(muted)
            typeface = Typeface.MONOSPACE
            visibility = if (isDebugBuild) View.VISIBLE else View.GONE
        }
        val copyDiagnostic = pill(getString(R.string.copy_diagnostic), 0xFFF0F0EE.toInt(), ink).apply {
            visibility = if (isDebugBuild) View.VISIBLE else View.GONE
            setOnClickListener {
                val clipboard = getSystemService(CLIPBOARD_SERVICE) as android.content.ClipboardManager
                clipboard.setPrimaryClip(android.content.ClipData.newPlainText(getString(R.string.main_diagnostic_clip), diagnosticBox.text))
                Toast.makeText(this@MainActivity, getString(R.string.diagnostic_copied), Toast.LENGTH_SHORT).show()
            }
        }
        form.addView(copyDiagnostic)
        form.addView(diagnosticBox)

        // The link in the share is opened in the background to read the name, price and store.
        // Only empty fields are filled, so anything the family already typed is kept.
        val fetchingLink = sourceUrl.takeIf { FlippOfferFetcher.isFlippLink(it) }
        var dialogRef: AlertDialog? = null
        if (fetchingLink != null) {
            Thread {
                val found = FlippOfferFetcher.fetch(fetchingLink, this@MainActivity)
                runOnUiThread {
                    val shown = dialogRef?.isShowing == true
                    if (!shown) return@runOnUiThread
                    if (found.isEmpty) {
                        status.text = found.reason.ifBlank {
                            getString(R.string.offer_read_error)
                        }
                    } else {
                        // Only blank fields are filled; anything the family typed is kept.
                        val current = DraftItem(
                            name = name.text.toString(),
                            quantity = quantity.text.toString(),
                            store = store.text.toString(),
                            price = price.text.toString()
                        )
                        val merged = current.fillBlankFrom(found)
                        if (merged.name != current.name) name.setText(merged.name)
                        if (merged.price != current.price) price.setText(merged.price)
                        if (merged.store != current.store) store.setText(merged.store)
                        if (merged.quantity != current.quantity) quantity.setText(merged.quantity)
                        status.text = getString(R.string.offer_details_found)
                    }
                    val trace = found.trace.joinToString("\n")
                    android.util.Log.d("FamilyHubFlipp", trace)
                    diagnosticBox.text = getString(R.string.main_diagnostic_link_reading,diagnostic,trace)
                }
            }.start()
        }
        // A shared screenshot is read on this phone. Found values only fill empty fields; nothing is added by itself.
        if (capture != null) {
            status.text = getString(R.string.reading_capture)
            ScreenshotReader.read(this, capture) { lines ->
                if (dialogRef?.isShowing != true) return@read
                val found = OcrOfferParser.candidates(lines)
                pendingLines = lines
                fun applyDraft(draft: DraftItem) {
                    val current = DraftItem(
                        name = name.text.toString(),
                        quantity = quantity.text.toString(),
                        store = store.text.toString(),
                        price = price.text.toString()
                    )
                    val merged = current.fillBlankWith(draft)
                    if (merged.name != current.name) name.setText(merged.name)
                    if (merged.price != current.price) price.setText(merged.price)
                    if (merged.store != current.store) store.setText(merged.store)
                    if (merged.quantity != current.quantity) quantity.setText(merged.quantity)
                    status.text = getString(R.string.main_capture_read_check)
                }
                when {
                    found.isEmpty() -> {
                        status.text = getString(R.string.no_price_found)
                    }
                    found.size == 1 -> applyDraft(found.single().draft)
                    else -> {
                        pendingApply = { draft -> applyDraft(draft) }
                        val labels = found.map { candidate ->
                            listOf(candidate.draft.name, candidate.draft.price)
                                .filter { it.isNotBlank() }
                                .joinToString(" · ")
                                .ifBlank { getString(R.string.main_offer_no_text) }
                        }.toTypedArray()
                        AlertDialog.Builder(this)
                            .setTitle(getString(R.string.multiple_offers))
                            .setItems(labels) { _, which -> applyDraft(found[which].draft) }
                            .setNeutralButton(getString(R.string.choose_area)) { _, _ ->
                                zonePicker.launch(
                                    Intent(this, ZoneSelectActivity::class.java).apply {
                                        data = capture
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                )
                            }
                            .setNegativeButton(getString(R.string.loc_cancel), null)
                            .show()
                    }
                }
            }
        }
        val dialog = AlertDialog.Builder(this)
            .setTitle(if (sharedContent.isBlank() && capture == null) getString(R.string.main_add_to_grocery) else getString(R.string.main_smart_import))
            .setView(form)
            .setNegativeButton(getString(R.string.loc_cancel), null)
            .setPositiveButton(getString(R.string.loc_add), null)
            .create()
        dialogRef = dialog
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val itemName = name.text.toString().trim()
                if (itemName.isBlank()) {
                    Toast.makeText(this, getString(R.string.loc_enter_item_name), Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                val storeName = store.text.toString().trim()
                // Sharing the same offer again must not add it twice.
                val existing = runCatching {
                    database.getGroceries().firstOrNull {
                        isSameGrocery(it.name, it.store, it.sourceUrl, itemName, storeName, sourceUrl)
                    }
                }.getOrNull()
                if (existing != null) {
                    // Already on the list: if it was ticked off, put it back to buy instead of adding a copy.
                    if (existing.checked) {
                        database.setGroceryChecked(existing.id, false)
                        refreshGroceries()
                        Toast.makeText(this, getString(R.string.main_item_readded,existing.name), Toast.LENGTH_LONG).show()
                    } else {
                        Toast.makeText(this, getString(R.string.main_item_already_in_list,existing.name), Toast.LENGTH_LONG).show()
                    }
                    dialog.dismiss()
                    return@setOnClickListener
                }

                val savedId = try {
                    database.addGrocery(
                        itemName,
                        quantity.text.toString().trim(),
                        storeName,
                        price.text.toString().trim(),
                        sourceUrl
                    )
                } catch (error: Exception) {
                    Toast.makeText(
                        this,
                        getString(R.string.main_db_save_error,error.localizedMessage ?: getString(R.string.generic_error)),
                        Toast.LENGTH_LONG
                    ).show()
                    return@setOnClickListener
                }

                if (savedId <= 0L) {
                    Toast.makeText(this, getString(R.string.main_item_save_failed), Toast.LENGTH_LONG).show()
                    return@setOnClickListener
                }

                // The screenshot is kept as the source of the article, on this phone only.
                if (capture != null) {
                    val groceryUid = database.groceryUid(savedId)
                    val path = CaptureStore.saveFromUri(this, capture)
                    if (groceryUid != null && path != null) {
                        database.saveCapture(groceryUid, path, System.currentTimeMillis())
                        CaptureStore.enforceLimit(database)
                    }
                }

                val confirmed = runCatching {
                    database.getGroceries().any { it.id == savedId }
                }.getOrDefault(false)

                if (!confirmed) {
                    Toast.makeText(this, getString(R.string.main_save_unconfirmed), Toast.LENGTH_LONG).show()
                    return@setOnClickListener
                }

                refreshGroceries()
                Toast.makeText(this, getString(R.string.main_item_added,itemName), Toast.LENGTH_SHORT).show()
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
            hint = getString(R.string.main_event_time_hint)
            setSingleLine(true)
            inputType = InputType.TYPE_CLASS_DATETIME or InputType.TYPE_DATETIME_VARIATION_TIME
        }
        val title = EditText(this).apply {
            hint = getString(R.string.main_event_name_hint)
            setSingleLine(true)
        }
        val detail = EditText(this).apply {
            hint = getString(R.string.main_event_place_hint)
            setSingleLine(true)
        }
        val member = EditText(this).apply {
            hint = getString(R.string.main_event_person_hint)
            setSingleLine(true)
        }
        val endTime = EditText(this).apply {
            hint = getString(R.string.main_event_end_hint)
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
        val dateButton = pill(getString(R.string.main_event_date_today), 0xFFF0F0EE.toInt(), ink).apply {
            setOnClickListener {
                val now = java.util.Calendar.getInstance()
                android.app.DatePickerDialog(
                    this@MainActivity,
                    { _, year, month, day ->
                        chosenDate = String.format(java.util.Locale.US, "%04d-%02d-%02d", year, month + 1, day)
                        text = getString(R.string.main_event_date,chosenDate)
                    },
                    now.get(java.util.Calendar.YEAR),
                    now.get(java.util.Calendar.MONTH),
                    now.get(java.util.Calendar.DAY_OF_MONTH)
                ).show()
            }
        }
        form.addView(dateButton)
        val dialog = AlertDialog.Builder(this)
            .setTitle(getString(R.string.new_event))
            .setView(form)
            .setNegativeButton(getString(R.string.loc_cancel), null)
            .setPositiveButton(getString(R.string.loc_save), null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val eventTime = time.text.toString().trim()
                val eventTitle = title.text.toString().trim()
                if (!eventTime.matches(Regex("\\d{1,2}:\\d{2}")) || eventTitle.isBlank()) {
                    Toast.makeText(this, getString(R.string.valid_time_and_title), Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                val eventDate = chosenDate
                val eventEnd = endTime.text.toString().trim()
                if (eventEnd.isNotEmpty() &&
                    (!eventEnd.matches(Regex("\\d{1,2}:\\d{2}")) || parseMinutes(eventEnd) <= parseMinutes(eventTime))
                ) {
                    Toast.makeText(this, getString(R.string.end_after_start), Toast.LENGTH_SHORT).show()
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
                if (event.id < 0) return@setOnLongClickListener externalHint()
                AlertDialog.Builder(this@MainActivity)
                    .setTitle(getString(R.string.delete_event_question))
                    .setMessage(event.title)
                    .setNegativeButton(getString(R.string.loc_cancel), null)
                    .setPositiveButton(getString(R.string.loc_delete)) { _, _ ->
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
