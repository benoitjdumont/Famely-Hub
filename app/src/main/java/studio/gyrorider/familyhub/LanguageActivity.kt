package studio.gyrorider.familyhub

import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Build
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat

class LanguageActivity : AppCompatActivity() {
    private val palette get() = FamilyAppearance.palette(this)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = palette.canvas
        window.navigationBarColor = palette.canvas
        setContentView(screen())
    }

    private fun screen(): View {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(24), dp(20), dp(24))
            setBackgroundColor(palette.canvas)
        }
        root.addView(label(getString(R.string.language_title), 27, palette.ink, true))
        root.addView(label(getString(R.string.language_description), 14, palette.muted))
        root.addView(space(20))

        languageOption(root, getString(R.string.language_french), "fr")
        languageOption(root, getString(R.string.language_english), "en")
        languageOption(root, getString(R.string.language_spanish), "es")

        root.addView(space(12))
        root.addView(label(getString(R.string.language_restart_note), 12, palette.muted))
        return root
    }

    @Suppress("DEPRECATION")
    private fun systemLanguageTag(): String =
        if (Build.VERSION.SDK_INT >= 24) resources.configuration.locales[0].language
        else resources.configuration.locale.language

    private fun languageOption(root: LinearLayout, title: String, languageTag: String) {
        val explicitTag = AppCompatDelegate.getApplicationLocales().toLanguageTags()
        val currentTag = if (explicitTag.isNotBlank()) explicitTag.substringBefore('-') else systemLanguageTag()
        val selected = currentTag.equals(languageTag, ignoreCase = true)
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(16))
            background = GradientDrawable().apply {
                setColor(0xFFFFFFFF.toInt())
                cornerRadius = dp(15).toFloat()
                if (selected) setStroke(dp(2), palette.accent)
            }
            isClickable = true
            isFocusable = true
            contentDescription = title
            setOnClickListener {
                AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(languageTag))
                finish()
            }
        }
        val name = label(title, 17, palette.ink, true)
        card.addView(name, LinearLayout.LayoutParams(0, -2, 1f))
        card.addView(label(if (selected) "✓" else "›", 20, palette.accent, true))
        root.addView(card, LinearLayout.LayoutParams(-1, -2).apply {
            bottomMargin = dp(10)
        })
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

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
}
