package studio.gyrorider.familyhub

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

// Forecast for the family's city, from Open-Meteo: free, with no account and no key.
// The forecast is kept on the device, so it still shows when the network is down.
object Weather {
    data class Day(val date: String, val code: Int, val max: Int, val min: Int)

    private const val FILE = "weather"
    private const val CITY = "city"
    private const val FORECAST = "forecast"
    private const val UPDATED = "updated"
    private const val THREE_HOURS = 3 * 60 * 60 * 1000L

    private fun prefs(context: Context) = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun city(context: Context): String = prefs(context).getString(CITY, "") ?: ""

    // Changing the city drops the old forecast; an empty name removes the weather entirely.
    fun saveCity(context: Context, name: String) {
        prefs(context).edit().putString(CITY, name.trim()).remove(FORECAST).remove(UPDATED).apply()
    }

    fun isStale(context: Context): Boolean =
        city(context).isNotEmpty() &&
            System.currentTimeMillis() - prefs(context).getLong(UPDATED, 0L) > THREE_HOURS

    // The stored forecast, by date (yyyy-MM-dd).
    fun forecast(context: Context): Map<String, Day> {
        val raw = prefs(context).getString(FORECAST, null) ?: return emptyMap()
        return try {
            val array = JSONArray(raw)
            (0 until array.length()).map { i ->
                val o = array.getJSONObject(i)
                Day(o.getString("date"), o.getInt("code"), o.getInt("max"), o.getInt("min"))
            }.associateBy { it.date }
        } catch (e: Exception) {
            emptyMap()
        }
    }

    // Reads the forecast for the saved city. Run on a background thread.
    // Returns a message for the family if something went wrong, or null when it worked.
    fun refresh(context: Context): String? {
        val name = city(context)
        if (name.isEmpty()) return null
        return try {
            val place = JSONObject(
                get("https://geocoding-api.open-meteo.com/v1/search?name=" +
                    URLEncoder.encode(name, "UTF-8") + "&count=1&language=fr&format=json")
            )
            val results = place.optJSONArray("results")
            if (results == null || results.length() == 0) {
                return "Ville introuvable : $name. Essaie avec le nom complet."
            }
            val first = results.getJSONObject(0)
            val lat = first.getDouble("latitude")
            val lon = first.getDouble("longitude")

            val weather = JSONObject(
                get("https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon" +
                    "&daily=weather_code,temperature_2m_max,temperature_2m_min" +
                    "&timezone=auto&forecast_days=7")
            )
            val daily = weather.getJSONObject("daily")
            val times = daily.getJSONArray("time")
            val codes = daily.getJSONArray("weather_code")
            val maxs = daily.getJSONArray("temperature_2m_max")
            val mins = daily.getJSONArray("temperature_2m_min")
            val days = JSONArray()
            for (i in 0 until times.length()) {
                days.put(
                    JSONObject()
                        .put("date", times.getString(i))
                        .put("code", codes.getInt(i))
                        .put("max", Math.round(maxs.getDouble(i)).toInt())
                        .put("min", Math.round(mins.getDouble(i)).toInt())
                )
            }
            prefs(context).edit()
                .putString(FORECAST, days.toString())
                .putLong(UPDATED, System.currentTimeMillis())
                .apply()
            null
        } catch (e: Exception) {
            "Météo indisponible pour l'instant (${e.message ?: "réseau"})."
        }
    }

    // A simple symbol for each weather code from Open-Meteo.
    fun icon(code: Int): String = when (code) {
        0 -> "☀"
        1, 2 -> "⛅"
        3 -> "☁"
        45, 48 -> "🌫"
        51, 53, 55, 56, 57, 61, 63, 65, 66, 67 -> "🌧"
        71, 73, 75, 77, 85, 86 -> "❄"
        80, 81, 82 -> "🌦"
        95, 96, 99 -> "⛈"
        else -> "•"
    }

    private fun get(url: String): String {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.connectTimeout = 15000
        connection.readTimeout = 20000
        try {
            if (connection.responseCode !in 200..299) {
                throw IllegalStateException("erreur ${connection.responseCode}")
            }
            return connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }
}
