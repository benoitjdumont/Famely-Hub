package studio.gyrorider.familyhub

import android.content.Intent
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity

// Photos for the slideshow: add some from the phone, remove them, or start the slideshow.
class PhotosActivity : AppCompatActivity() {
    private val ink: Int get() = FamilyAppearance.palette(this).ink
    private val muted: Int get() = FamilyAppearance.palette(this).muted
    private val blue: Int get() = FamilyAppearance.palette(this).accent
    private val canvas: Int get() = FamilyAppearance.palette(this).canvas
    private val white = 0xFFFFFFFF.toInt()

    private lateinit var database: FamilyDatabase

    // Opens the phone's photo picker; the chosen photos are kept for later launches.
    private val picker = registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isEmpty()) return@registerForActivityResult
        uris.forEach { uri ->
            try {
                contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } catch (e: Exception) {
                // Some photo sources do not allow a lasting permission; the photo still shows now.
            }
        }
        database.addPhotos(uris.map { it.toString() })
        refresh()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        database = FamilyDatabase(this)
        window.statusBarColor = canvas
        window.navigationBarColor = canvas
        window.decorView.systemUiVisibility =
            View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        refresh()
    }

    override fun onResume() {
        super.onResume()
        if (::database.isInitialized) refresh()
    }

    private fun refresh() = setContentView(withRail(this, buildScreen(), "photos"))

    private fun buildScreen(): View {
        val photos = database.getPhotoUris()
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(if (resources.displayMetrics.widthPixels / resources.displayMetrics.density < 600f) 12 else 24), dp(20), dp(if (resources.displayMetrics.widthPixels / resources.displayMetrics.density < 600f) 12 else 24), dp(20))
        }
        root.addView(label(getString(R.string.loc_photos_heading), 12, muted, true))
        root.addView(label(getString(R.string.loc_photos_title), 24, ink, true))
        root.addView(label(
            getString(R.string.loc_slideshow_description),
            13, muted
        ))
        root.addView(space(14))

        val actions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        actions.addView(pill(getString(R.string.loc_add_photos), blue, white) {
            picker.launch(arrayOf("image/*"))
        }, LinearLayout.LayoutParams(0, -2, 1f))
        actions.addView(View(this), LinearLayout.LayoutParams(dp(8), 1))
        actions.addView(pill(getString(R.string.loc_start_slideshow), white, ink) {
            if (photos.isEmpty()) {
                Toast.makeText(this, getString(R.string.loc_add_photos_first), Toast.LENGTH_SHORT).show()
            } else {
                startActivity(Intent(this, SlideshowActivity::class.java))
            }
        }, LinearLayout.LayoutParams(0, -2, 1f))
        root.addView(actions)
        root.addView(space(16))

        if (photos.isEmpty()) {
            root.addView(label(getString(R.string.loc_no_photos), 14, muted))
        } else {
            photos.chunked(3).forEach { row ->
                val line = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                row.forEach { uri ->
                    line.addView(thumbnail(uri), LinearLayout.LayoutParams(0, dp(100), 1f).apply {
                        setMargins(dp(3), dp(3), dp(3), dp(3))
                    })
                }
                // Keep a short last row at the same cell width.
                repeat(3 - row.size) {
                    line.addView(View(this), LinearLayout.LayoutParams(0, dp(100), 1f))
                }
                root.addView(line)
            }
            root.addView(space(8))
            root.addView(label(getString(R.string.loc_tap_remove_photo), 12, muted))
        }

        return ScrollView(this).apply {
            isFillViewport = true
            setBackgroundColor(canvas)
            addView(root)
        }
    }

    private fun thumbnail(uri: String): View = ImageView(this).apply {
        scaleType = ImageView.ScaleType.CENTER_CROP
        setBackgroundColor(white)
        setImageBitmap(loadScaled(this@PhotosActivity, Uri.parse(uri), dp(100)))
        isClickable = true
        isFocusable = true
        setOnClickListener { confirmRemove(uri) }
    }

    private fun confirmRemove(uri: String) {
        AlertDialog.Builder(this)
            .setTitle(getString(R.string.loc_remove_photo_question))
            .setMessage(getString(R.string.loc_photo_remove_message))
            .setPositiveButton(getString(R.string.loc_remove)) { _, _ ->
                database.removePhoto(uri)
                refresh()
            }
            .setNegativeButton(getString(R.string.loc_cancel), null)
            .show()
    }

    private fun pill(value: String, bg: Int, fg: Int, onClick: () -> Unit) = TextView(this).apply {
        text = value
        textSize = 14f
        gravity = Gravity.CENTER
        setTextColor(fg)
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        setPadding(dp(14), dp(12), dp(14), dp(12))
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
