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

data class GroceryItem(
    val id: Long,
    val name: String,
    val quantity: String,
    val checked: Boolean,
    val store: String,
    val price: String,
    val sourceUrl: String
)

class FamilyDatabase(context: Context) :
    SQLiteOpenHelper(context, "family_hub.db", null, 3) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE events (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                event_time TEXT NOT NULL,
                title TEXT NOT NULL,
                detail TEXT NOT NULL
            )""".trimIndent()
        )
        createGroceriesTable(db)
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

    private fun createGroceriesTable(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE IF NOT EXISTS groceries (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                name TEXT NOT NULL,
                quantity TEXT NOT NULL DEFAULT '',
                is_checked INTEGER NOT NULL DEFAULT 0,
                store TEXT NOT NULL DEFAULT '',
                price TEXT NOT NULL DEFAULT '',
                source_url TEXT NOT NULL DEFAULT ''
            )""".trimIndent()
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) createGroceriesTable(db)
        if (oldVersion == 2) {
            db.execSQL("ALTER TABLE groceries ADD COLUMN store TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE groceries ADD COLUMN price TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE groceries ADD COLUMN source_url TEXT NOT NULL DEFAULT ''")
        }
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

    fun getGroceries(): List<GroceryItem> {
        val items = mutableListOf<GroceryItem>()
        readableDatabase.query(
            "groceries",
            arrayOf("id", "name", "quantity", "is_checked", "store", "price", "source_url"),
            null, null, null, null,
            "is_checked ASC, name COLLATE NOCASE ASC"
        ).use { cursor ->
            while (cursor.moveToNext()) {
                items += GroceryItem(
                    cursor.getLong(0),
                    cursor.getString(1),
                    cursor.getString(2),
                    cursor.getInt(3) == 1,
                    cursor.getString(4),
                    cursor.getString(5),
                    cursor.getString(6)
                )
            }
        }
        return items
    }

    fun addGrocery(name: String, quantity: String, store: String = "", price: String = "", sourceUrl: String = ""): Long {
        val values = ContentValues().apply {
            put("name", name)
            put("quantity", quantity)
            put("is_checked", 0)
            put("store", store)
            put("price", price)
            put("source_url", sourceUrl)
        }
        return writableDatabase.insert("groceries", null, values)
    }

    fun setGroceryChecked(id: Long, checked: Boolean): Int {
        val values = ContentValues().apply { put("is_checked", if (checked) 1 else 0) }
        return writableDatabase.update("groceries", values, "id = ?", arrayOf(id.toString()))
    }

    fun deleteGrocery(id: Long): Int =
        writableDatabase.delete("groceries", "id = ?", arrayOf(id.toString()))
}
