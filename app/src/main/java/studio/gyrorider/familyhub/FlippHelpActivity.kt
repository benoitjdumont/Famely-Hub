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

// A blank page that explains how to import a Flipp offer. Opened from Préférences, closed with "Fermer".
class FlippHelpActivity : AppCompatActivity() {
    private val p get() = FamilyAppearance.palette(this)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = p.canvas
        window.navigationBarColor = p.canvas
        setContentView(screen())
    }

    private fun screen(): View {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(20), dp(18), dp(20))
            setBackgroundColor(p.canvas)
        }
        val header = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val heading = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        heading.addView(label(getString(R.string.flipp_heading), 12, p.accent, true))
        heading.addView(label(getString(R.string.flipp_title), 24, p.ink, true))
        header.addView(heading, LinearLayout.LayoutParams(0, -2, 1f))
        header.addView(TextView(this).apply {
            text = getString(R.string.close)
            textSize = 14f
            setTextColor(p.ink)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            gravity = Gravity.CENTER
            setPadding(dp(18), dp(10), dp(18), dp(10))
            background = GradientDrawable().apply { setColor(0xFFFFFFFF.toInt()); cornerRadius = dp(22).toFloat() }
            isClickable = true
            isFocusable = true
            setOnClickListener { finish() }
        })
        root.addView(header)
        root.addView(space(18))

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(16))
            background = GradientDrawable().apply { setColor(0xFFFFFFFF.toInt()); cornerRadius = dp(18).toFloat() }
        }
        card.addView(label(
            "Le partage direct depuis Flipp ne transmet que le texte « Découvrez cette offre… » et un lien. Le nom, le prix et le magasin n'y figurent pas.",
            14, p.muted
        ))
        card.addView(space(12))
        card.addView(label(getString(R.string.flipp_steps_title), 15, p.ink, true))
        card.addView(space(6))
        card.addView(label(
            "1. Ouvre l'offre dans Flipp et touche « Voir l'article ».\n" +
                "2. Dans le navigateur, ouvre la page du produit (par exemple walmart.ca).\n" +
                "3. Partage cette page vers Family Hub.\n" +
                "4. Vérifie le nom, le magasin et la quantité, puis saisis le prix, qui n'est pas transmis.\n" +
                "5. Touche « Ajouter ».",
            14, p.ink
        ))
        card.addView(space(12))
        card.addView(label(
            "Le magasin est rempli automatiquement pour les sites Maxi, Walmart, IGA, Metro, Super C, Provigo et Costco. Rien n'est ajouté sans ta confirmation ; les champs vides restent à remplir.",
            13, p.muted
        ))
        root.addView(card)

        return ScrollView(this).apply {
            isFillViewport = true
            setBackgroundColor(p.canvas)
            addView(root)
        }
    }

    private fun label(value: String, size: Int, color: Int, bold: Boolean = false) = TextView(this).apply {
        text = value
        textSize = size.toFloat()
        setTextColor(color)
        if (bold) typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    }

    private fun space(height: Int) = View(this).apply {
        layoutParams = LinearLayout.LayoutParams(1, dp(height))
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
}
