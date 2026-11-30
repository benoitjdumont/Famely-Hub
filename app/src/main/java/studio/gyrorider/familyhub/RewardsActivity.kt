package studio.gyrorider.familyhub

import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

// Stars for each person, with a goal bar. One star per chore ticked (see ChoresActivity).
class RewardsActivity : AppCompatActivity() {
    private val ink = 0xFF1E1E1E.toInt()
    private val muted = 0xFF7A7A7A.toInt()
    private val canvas = 0xFFF7F7F5.toInt()
    private val track = 0xFFECECEA.toInt()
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
            setPadding(dp(24), dp(20), dp(24), dp(20))
        }
        root.addView(label("RÉCOMPENSES", 12, muted, true))
        root.addView(label("Étoiles de la famille", 24, ink, true))
        root.addView(label("Chaque tâche cochée donne une étoile. Objectif : $goal étoiles.", 13, muted))
        root.addView(space(16))

        // Everyone who has a chore or a star, best first. A blank name is shown as "Famille".
        val people = (database.getChores().map { it.person } + database.getRewards().map { it.first })
            .distinct()
            .sortedByDescending { database.getStars(it) }

        if (people.isEmpty()) {
            root.addView(label("Pas encore d'étoiles. Coche une tâche dans Petites tâches pour commencer.", 14, muted))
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
        val name = person.ifBlank { "Famille" }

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

        val status = if (stars >= goal) "Objectif atteint ! 🎉" else "$stars / $goal étoiles"
        card.addView(label(status, 13, ink))
        return card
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
