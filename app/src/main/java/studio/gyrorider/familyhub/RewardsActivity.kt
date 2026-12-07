package studio.gyrorider.familyhub

import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

// Stars for each person, with a goal bar. One star per chore ticked (see ChoresActivity).
class RewardsActivity : AppCompatActivity() {
    private val ink: Int get() = FamilyAppearance.palette(this).ink
    private val muted: Int get() = FamilyAppearance.palette(this).muted
    private val canvas: Int get() = FamilyAppearance.palette(this).canvas
    private val track = 0xFFECECEA.toInt()
    private val white = 0xFFFFFFFF.toInt()
    private val goal = 20

    // Pastel card tint and a stronger accent for the progress bar, same pairs as the calendar.
    private val tints = listOf(
        0xFFA9DCD6.toInt(), 0xFFFBDFA6.toInt(), 0xFFD9D0F2.toInt(),
        0xFFF6C4BF.toInt(), 0xFFC8E8C6.toInt(), 0xFFBBDDF4.toInt()
    )
    private val accents = listOf(
        0xFF1F6B66.toInt(), 0xFF8A5A12.toInt(), 0xFF5B4A96.toInt(),
        0xFF9B3A36.toInt(), 0xFF2F6B35.toInt(), 0xFF24597F.toInt()
    )

    private lateinit var database: FamilyDatabase

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        database = FamilyDatabase(this)
        window.statusBarColor = canvas
        window.navigationBarColor = canvas
        window.decorView.systemUiVisibility =
            View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        setContentView(withRail(this, buildScreen(), "rewards"))
    }

    override fun onResume() {
        super.onResume()
        if (::database.isInitialized) setContentView(withRail(this, buildScreen(), "rewards"))
    }

    private fun buildScreen(): View {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(if (resources.displayMetrics.widthPixels / resources.displayMetrics.density < 600f) 12 else 24), dp(20), dp(if (resources.displayMetrics.widthPixels / resources.displayMetrics.density < 600f) 12 else 24), dp(20))
        }
        root.addView(label(getString(R.string.loc_rewards_heading), 12, muted, true))
        root.addView(label(getString(R.string.loc_rewards_title), 24, ink, true))
        root.addView(label(getString(R.string.loc_reward_goal_intro,goal), 13, muted))
        root.addView(space(16))

        // Everyone who has a chore or a star, best first. A blank name is shown as "Famille".
        val people = (database.getChores().map { it.person } + database.getRewards().map { it.first })
            .distinct()
            .sortedByDescending { database.getStars(it) }

        if (people.isEmpty()) {
            root.addView(label(getString(R.string.loc_no_stars), 14, muted))
        }
        people.forEachIndexed { index, person ->
            root.addView(personCard(person, index))
            root.addView(space(12))
        }

        return ScrollView(this).apply {
            isFillViewport = true
            setBackgroundColor(canvas)
            addView(root)
        }
    }

    private fun personCard(person: String, index: Int): View {
        val stars = database.getStars(person)
        val tint = tints[index % tints.size]
        val accent = accents[index % accents.size]
        val name = person.ifBlank { getString(R.string.loc_family) }

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = rounded(tint, 18)
            setPadding(dp(16), dp(16), dp(16), dp(16))
        }

        val top = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        top.addView(label(name, 18, ink, true), LinearLayout.LayoutParams(0, -2, 1f))
        top.addView(label("⭐ $stars", 18, ink, true))
        card.addView(top)
        card.addView(space(10))

        // Progress toward the goal: the filled part is the stars earned, capped at the goal.
        val filled = stars.coerceIn(0, goal)
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            background = rounded(track, 8)
        }
        if (filled > 0) {
            bar.addView(View(this).apply { background = rounded(accent, 8) },
                LinearLayout.LayoutParams(0, dp(14), filled.toFloat()))
        }
        if (goal - filled > 0) {
            bar.addView(View(this), LinearLayout.LayoutParams(0, dp(14), (goal - filled).toFloat()))
        }
        card.addView(bar, LinearLayout.LayoutParams(-1, dp(14)))
        card.addView(space(8))

        val status = if (stars >= goal) getString(R.string.loc_goal_reached) else getString(R.string.loc_stars_progress,stars,goal)
        card.addView(label(status, 13, ink))

        // Claiming spends the goal's worth of stars and starts the celebration.
        if (stars >= goal) {
            card.addView(space(12))
            card.addView(TextView(this).apply {
                text = getString(R.string.loc_claim_reward)
                textSize = 14f
                gravity = Gravity.CENTER
                setTextColor(white)
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                setPadding(dp(16), dp(12), dp(16), dp(12))
                background = rounded(ink, 22)
                isClickable = true
                isFocusable = true
                setOnClickListener {
                    database.addStar(person, -goal)
                    celebrateGoal(name)
                    setContentView(withRail(this@RewardsActivity, buildScreen(), "rewards"))
                }
            })
        }
        return card
    }

    // Big celebration: stars burst from the centre in a full circle, stars also fly out
    // from every edge, and a congratulations card opens in the middle.
    private fun celebrateGoal(name: String) {
        val decor = window.decorView as ViewGroup
        val overlay = FrameLayout(this)
        val width = resources.displayMetrics.widthPixels
        val height = resources.displayMetrics.heightPixels
        val cx = width / 2f
        val cy = height / 2f
        val reach = Math.hypot(width.toDouble(), height.toDouble()).toFloat()
        val symbols = listOf("⭐", "🌟", "✨", "💫")
        val random = java.util.Random()

        // A full circle of stars from the centre to beyond the edges.
        val count = 36
        for (i in 0 until count) {
            val angle = Math.toRadians(i * 360.0 / count)
            val star = TextView(this).apply {
                text = symbols[i % symbols.size]
                textSize = 26f + random.nextInt(12)
            }
            overlay.addView(star, FrameLayout.LayoutParams(-2, -2, Gravity.CENTER))
            star.animate()
                .translationX((Math.cos(angle) * reach).toFloat())
                .translationY((Math.sin(angle) * reach).toFloat())
                .rotation(360f)
                .alpha(0f)
                .setDuration(1900)
                .start()
        }

        // Stars from every edge, flying outward.
        repeat(30) { i ->
            val star = TextView(this).apply {
                text = symbols[random.nextInt(symbols.size)]
                textSize = 22f + random.nextInt(10)
            }
            val side = random.nextInt(4)
            val x = when (side) {
                0, 1 -> random.nextInt(width).toFloat()
                2 -> 0f
                else -> (width - dp(30)).toFloat()
            }
            val y = when (side) {
                0 -> 0f
                1 -> (height - dp(30)).toFloat()
                else -> random.nextInt(height).toFloat()
            }
            overlay.addView(star, FrameLayout.LayoutParams(-2, -2).apply {
                leftMargin = x.toInt()
                topMargin = y.toInt()
            })
            val dx = x - cx
            val dy = y - cy
            val len = Math.max(1f, Math.hypot(dx.toDouble(), dy.toDouble()).toFloat())
            star.animate()
                .translationX(dx / len * dp(260))
                .translationY(dy / len * dp(260))
                .alpha(0f)
                .setStartDelay(i * 35L)
                .setDuration(1600)
                .start()
        }

        // The congratulations card, in the middle of the screen.
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            background = rounded(white, 28)
            setPadding(dp(28), dp(24), dp(28), dp(24))
            scaleX = 0.3f
            scaleY = 0.3f
            alpha = 0f
        }
        card.addView(label(getString(R.string.loc_congratulations), 26, ink, true))
        card.addView(space(8))
        card.addView(label(getString(R.string.loc_person_reached_goal,name,goal), 16, ink))
        card.addView(space(16))
        card.addView(TextView(this).apply {
            text = getString(R.string.loc_great)
            textSize = 15f
            gravity = Gravity.CENTER
            setTextColor(white)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setPadding(dp(24), dp(12), dp(24), dp(12))
            background = rounded(ink, 22)
            isClickable = true
            isFocusable = true
            setOnClickListener { decor.removeView(overlay) }
        })
        overlay.addView(card, FrameLayout.LayoutParams(-2, -2, Gravity.CENTER).apply {
            leftMargin = dp(24)
            rightMargin = dp(24)
        })
        card.animate().scaleX(1f).scaleY(1f).alpha(1f).setStartDelay(250).setDuration(450).start()
        decor.addView(overlay, FrameLayout.LayoutParams(-1, -1))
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
