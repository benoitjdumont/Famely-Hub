package studio.gyrorider.familyhub

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKeys
import java.net.HttpURLConnection
import java.net.URL

// Read-only calendar links: the iCal address that Google, Outlook and iCloud give for each calendar.
// No password and no login: the link itself grants read access, so it is kept encrypted on this
// device and is only ever sent to that calendar's own address.
object CalendarLinks {
    // Key used for storage, and the name shown to the family.
    val sources = listOf("google" to "Google", "outlook" to "Outlook", "icloud" to "iCloud")

    private const val FILE = "calendar_links"
    private const val LAST_REFRESH = "last_refresh"
    private const val SIX_HOURS = 6 * 60 * 60 * 1000L

    private fun prefs(context: Context): SharedPreferences = EncryptedSharedPreferences.create(
        FILE,
        MasterKeys.getOrCreate(MasterKeys.AES256_GCM_SPEC),
        context,
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
    )

    fun link(context: Context, key: String): String = try {
        prefs(context).getString(key, "") ?: ""
    } catch (e: Exception) {
        ""
    }

    // Returns false if the encrypted storage could not be written.
    fun saveLink(context: Context, key: String, url: String): Boolean = try {
        prefs(context).edit().putString(key, normalize(url)).apply()
        true
    } catch (e: Exception) {
        false
    }

    fun clearLink(context: Context, key: String) {
        try {
            prefs(context).edit().remove(key).apply()
        } catch (e: Exception) {
            // Nothing to clear if the storage cannot be opened.
        }
    }

    // True when at least one link is saved and the events were last read more than 6 hours ago.
    fun isStale(context: Context): Boolean {
        val anyLink = sources.any { link(context, it.first).isNotEmpty() }
        return anyLink && System.currentTimeMillis() - lastRefresh(context) > SIX_HOURS
    }

    private fun lastRefresh(context: Context): Long = try {
        prefs(context).getLong(LAST_REFRESH, 0L)
    } catch (e: Exception) {
        0L
    }

    // Apple gives webcal:// links; the phone downloads them as https://.
    fun normalize(url: String): String {
        val trimmed = url.trim()
        return when {
            trimmed.startsWith("webcal://", ignoreCase = true) -> "https://" + trimmed.substring(9)
            trimmed.startsWith("webcals://", ignoreCase = true) -> "https://" + trimmed.substring(10)
            else -> trimmed
        }
    }

    // Reads every saved link and stores its events on this device. A link that fails keeps
    // the events it had before. Run this on a background thread, never on the main thread.
    // Returns one line per calendar saying what happened.
    fun refreshAll(context: Context): List<String> {
        val db = FamilyDatabase(context)
        val report = mutableListOf<String>()
        try {
            sources.forEach { (key, name) ->
                val url = link(context, key)
                if (url.isEmpty()) return@forEach
                try {
                    val events = Ics.parse(download(context,url))
                    db.replaceExternalEvents(name, events)
                    report += context.getString(R.string.calendar_events_read,name,events.size)
                } catch (e: Exception) {
                    report += context.getString(R.string.calendar_link_error,name,e.message ?: context.getString(R.string.network_error))
                }
            }
        } finally {
            db.close()
        }
        try {
            prefs(context).edit().putLong(LAST_REFRESH, System.currentTimeMillis()).apply()
        } catch (e: Exception) {
            // The next refresh will simply happen again.
        }
        return report
    }

    private fun download(context: Context, raw: String): String {
        val url = normalize(raw)
        if (!url.startsWith("https://") && !url.startsWith("http://")) {
            throw IllegalArgumentException(context.getString(R.string.invalid_web_link))
        }
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.connectTimeout = 15000
        connection.readTimeout = 20000
        try {
            if (connection.responseCode !in 200..299) {
                throw IllegalStateException(context.getString(R.string.calendar_http_error,connection.responseCode))
            }
            return connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }
}
