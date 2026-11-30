package studio.gyrorider.familyhub

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKeys

// Calendar accounts the family may connect later (iCloud now; Google and Outlook later).
// Passwords are kept encrypted on this device and are never sent anywhere by this file.
object CalendarAccounts {
    private const val FILE = "calendar_accounts"
    private const val ICLOUD_ID = "icloud_id"
    private const val ICLOUD_PASSWORD = "icloud_password"

    private fun prefs(context: Context): SharedPreferences = EncryptedSharedPreferences.create(
        FILE,
        MasterKeys.getOrCreate(MasterKeys.AES256_GCM_SPEC),
        context,
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
    )

    // Returns false if the encrypted storage could not be opened or written.
    fun saveIcloud(context: Context, appleId: String, appPassword: String): Boolean = try {
        prefs(context).edit()
            .putString(ICLOUD_ID, appleId)
            .putString(ICLOUD_PASSWORD, appPassword)
            .apply()
        true
    } catch (e: Exception) {
        false
    }

    fun icloudId(context: Context): String = try {
        prefs(context).getString(ICLOUD_ID, "") ?: ""
    } catch (e: Exception) {
        ""
    }

    fun isIcloudSaved(context: Context): Boolean = try {
        prefs(context).getString(ICLOUD_PASSWORD, "")?.isNotEmpty() == true
    } catch (e: Exception) {
        false
    }

    fun clearIcloud(context: Context) {
        try {
            prefs(context).edit().remove(ICLOUD_ID).remove(ICLOUD_PASSWORD).apply()
        } catch (e: Exception) {
            // Nothing to clear if the storage cannot be opened.
        }
    }
}
