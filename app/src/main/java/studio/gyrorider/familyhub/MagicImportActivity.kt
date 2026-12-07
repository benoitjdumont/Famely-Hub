package studio.gyrorider.familyhub

import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions

// Magic Import: events read from a photo or from pasted text. Reading happens on this phone;
// nothing is added until the family ticks each event.
class MagicImportActivity : AppCompatActivity() {
    private val ink = 0xFF1E1E1E.toInt()
    private val muted = 0xFF7A7A7A.toInt()
    private val blue = 0xFF2B2B2B.toInt()
    private val canvas = 0xFFF7F7F5.toInt()
    private val white = 0xFFFFFFFF.toInt()

    private lateinit var database: FamilyDatabase
    private lateinit var pasted: EditText
    private lateinit var status: TextView
    private lateinit var results: LinearLayout
    private var found: List<Candidate> = emptyList()
    private val ticked = mutableMapOf<Int, Boolean>()

    private val picker = registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) readPhoto(uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        database = FamilyDatabase(this)
        window.statusBarColor = canvas
        window.navigationBarColor = canvas
        window.decorView.systemUiVisibility =
            View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        setContentView(buildScreen())
    }

    override fun onDestroy() {
        database.close()
        super.onDestroy()
    }

    private fun buildScreen(): View {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(24), dp(20), dp(24), dp(20))
        }
        root.addView(label(getString(R.string.magic_heading), 12, blue, true))
        root.addView(label(getString(R.string.magic_title), 24, ink, true))
        root.addView(label(
            "Repère les dates et les heures dans une photo ou un texte. Tu coches ce qui s'ajoute. Tout se fait sur ce téléphone : rien ne part vers un service extérieur.",
            13, muted
        ))
        root.addView(space(14))

        val photoCard = card()
        photoCard.addView(label(getString(R.string.magic_from_photo), 16, ink, true))
        photoCard.addView(label(
            "Une circulaire, une affiche ou une liste. Une photo nette et bien droite donne les meilleurs résultats.",
            13, muted
        ))
        photoCard.addView(space(10))
        photoCard.addView(pill(getString(R.string.choose_photo), blue, white) { picker.launch("image/*") })
        root.addView(photoCard)
        root.addView(space(12))

        val textCard = card()
        textCard.addView(label(getString(R.string.magic_from_text), 16, ink, true))
        textCard.addView(label(
            "Copie le texte d'un courriel ou d'un PDF et colle-le ici. Chaque ligne qui contient une date devient un événement, par exemple « Spectacle 3 décembre 18h30 ».",
            13, muted
        ))
        textCard.addView(space(10))
        pasted = EditText(this).apply {
            hint = getString(R.string.paste_text)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            minLines = 4
        }
        textCard.addView(pasted)
        textCard.addView(space(10))
        textCard.addView(pill(getString(R.string.find_events), blue, white) { analyze(pasted.text.toString()) })
        root.addView(textCard)
        root.addView(space(14))

        status = label("", 14, muted)
        root.addView(status)
        root.addView(space(8))
        results = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(results)
        root.addView(space(12))
        root.addView(pill(getString(R.string.add_checked), blue, white) { addTicked() })
        root.addView(space(8))
        root.addView(pill(getString(R.string.back), white, ink) { finish() })

        return ScrollView(this).apply {
            isFillViewport = true
            setBackgroundColor(canvas)
            addView(root)
        }
    }

    private fun readPhoto(uri: Uri) {
        status.text = getString(R.string.reading_photo)
        val bitmap = loadScaled(this, uri, 1600)
        if (bitmap == null) {
            status.text = getString(R.string.photo_open_error)
            return
        }
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
            .process(InputImage.fromBitmap(bitmap, 0))
            .addOnSuccessListener { recognized -> analyze(recognized.text) }
            .addOnFailureListener { status.text = getString(R.string.photo_read_error) }
    }

    private fun analyze(source: String) {
        results.removeAllViews()
        ticked.clear()
        found = MagicParser.candidates(source)
        if (found.isEmpty()) {
            status.text = "Aucun événement repéré. Vérifie que la date est écrite, par exemple « 3 décembre » ou « 3/12»."
            return
        }
        status.text = "${found.size} événement(s) repéré(s). Coche ceux à ajouter ; ils sont tous cochés au départ."
        found.forEachIndexed { index, candidate ->
            ticked[index] = true
            val span = if (candidate.end.isEmpty()) candidate.time else "${candidate.time} - ${candidate.end}"
            results.addView(CheckBox(this).apply {
                text = "${candidate.date}  $span\n${candidate.title}"
                textSize = 14f
                setTextColor(ink)
                isChecked = true
                setOnCheckedChangeListener { _, on -> ticked[index] = on }
            }, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(6) })
        }
    }

    private fun addTicked() {
        var added = 0
        found.forEachIndexed { index, candidate ->
            if (ticked[index] == true) {
                database.addEvent(
                    candidate.time,
                    candidate.title,
                    getString(R.string.magic_source),
                    "",
                    candidate.date,
                    candidate.end
                )
                added++
            }
        }
        status.text = if (added == 0) {
            getString(R.string.nothing_checked)
        } else {
            "$added événement(s) ajouté(s) au calendrier."
        }
    }

    private fun card() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = rounded(white, 18)
        setPadding(dp(16), dp(16), dp(16), dp(16))
    }

    private fun pill(value: String, bg: Int, fg: Int, onClick: () -> Unit) = TextView(this).apply {
        text = value
        textSize = 14f
        gravity = Gravity.CENTER
        setTextColor(fg)
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        setPadding(dp(18), dp(10), dp(18), dp(10))
        background = rounded(bg, 22)
        isFocusable = true
        isClickable = true
        setOnClickListener { onClick() }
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
