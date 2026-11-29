package studio.gyrorider.familyhub

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

data class FamilyEvent(
    val id: Long,
    val time: String,
    val title: String,
    val detail: String
)

class FamilyDatabase(context: Context) :
    SQLiteOpenHelper(context, "family_hub.db", null, 1) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE events (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                event_time TEXT NOT NULL,
                title TEXT NOT NULL,
                detail TEXT NOT NULL
            )""".trimIndent()
        )
        val samples = listOf(
            Triple("08:15", "École", "Départ de la maison"),
            Triple("15:30", "Soccer · Alex", "Terrain municipal"),
            Triple("18:00", "Souper en famille", "Préparation ensemble")
        )
        samples.forEach { sample ->
            val values = ContentValues().apply {
                put("event_time", sample.first)
                put("title", sample.second)
                put("detail", sample.third)
            }
            db.insert("events", null, values)
        }
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // Database migrations are added here as the data model evolves.
    }

    fun getEvents(): List<FamilyEvent> {
        val events = mutableListOf<FamilyEvent>()
        readableDatabase.query(
            "events",
            arrayOf("id", "event_time", "title", "detail"),
            null, null, null, null,
            "event_time ASC"
        ).use { cursor ->
            while (cursor.moveToNext()) {
                events += FamilyEvent(
                    cursor.getLong(0),
                    cursor.getString(1),
                    cursor.getString(2),
                    cursor.getString(3)
                )
            }
        }
        return events
    }

    fun addEvent(time: String, title: String, detail: String): Long {
        val values = ContentValues().apply {
            put("event_time", time)
            put("title", title)
            put("detail", detail)
        }
        return writableDatabase.insert("events", null, values)
    }

    fun deleteEvent(id: Long): Int =
        writableDatabase.delete("events", "id = ?", arrayOf(id.toString()))
}
