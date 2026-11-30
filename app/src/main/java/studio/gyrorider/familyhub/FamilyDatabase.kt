package studio.gyrorider.familyhub

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

data class FamilyEvent(
    val id: Long,
    val time: String,
    val title: String,
    val detail: String,
    val member: String = "",
    val date: String = "",
    val end: String = ""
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

data class TaskList(val id: Long, val name: String)

data class ListItem(val id: Long, val listId: Long, val name: String, val checked: Boolean)

data class Chore(val id: Long, val person: String, val title: String, val done: Boolean)

class FamilyDatabase(context: Context) :
    SQLiteOpenHelper(context, "family_hub.db", null, 9) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE events (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                event_time TEXT NOT NULL,
                title TEXT NOT NULL,
                detail TEXT NOT NULL,
                member TEXT NOT NULL DEFAULT '',
                event_date TEXT NOT NULL DEFAULT '',
                end_time TEXT NOT NULL DEFAULT ''
            )""".trimIndent()
        )
        createGroceriesTable(db)
        createListTables(db)
        createChoresTable(db)
        createRewardsTable(db)
        val samples = listOf(
            listOf("08:15", "École", "Départ de la maison", "Léa"),
            listOf("15:30", "Soccer", "Terrain municipal", "Alex"),
            listOf("18:00", "Souper en famille", "Préparation ensemble", "")
        )
        samples.forEach { sample ->
            val values = ContentValues().apply {
                put("event_time", sample[0])
                put("title", sample[1])
                put("detail", sample[2])
                put("member", sample[3])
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

    // Stars are kept per person and survive the weekly reset of the chore chart.
    private fun createRewardsTable(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE IF NOT EXISTS rewards (
                person TEXT PRIMARY KEY,
                stars INTEGER NOT NULL DEFAULT 0
            )""".trimIndent()
        )
    }

    private fun createChoresTable(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE IF NOT EXISTS chores (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                person TEXT NOT NULL DEFAULT '',
                title TEXT NOT NULL,
                is_done INTEGER NOT NULL DEFAULT 0
            )""".trimIndent()
        )
    }

    private fun createListTables(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE IF NOT EXISTS task_lists (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                name TEXT NOT NULL
            )""".trimIndent()
        )
        db.execSQL(
            """CREATE TABLE IF NOT EXISTS list_items (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                list_id INTEGER NOT NULL,
                name TEXT NOT NULL,
                is_checked INTEGER NOT NULL DEFAULT 0
            )""".trimIndent()
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) createGroceriesTable(db)
        if (oldVersion < 5) createListTables(db)
        if (oldVersion < 6) createChoresTable(db)
        if (oldVersion < 9) createRewardsTable(db)
        if (oldVersion in 1..6) {
            db.execSQL("ALTER TABLE events ADD COLUMN event_date TEXT NOT NULL DEFAULT ''")
        }
        if (oldVersion in 1..7) {
            db.execSQL("ALTER TABLE events ADD COLUMN end_time TEXT NOT NULL DEFAULT ''")
        }
        if (oldVersion in 1..3) {
            db.execSQL("ALTER TABLE events ADD COLUMN member TEXT NOT NULL DEFAULT ''")
        }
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
            arrayOf("id", "event_time", "title", "detail", "member", "event_date", "end_time"),
            null, null, null, null,
            "event_time ASC"
        ).use { cursor ->
            while (cursor.moveToNext()) {
                events += FamilyEvent(
                    cursor.getLong(0),
                    cursor.getString(1),
                    cursor.getString(2),
                    cursor.getString(3),
                    cursor.getString(4) ?: "",
                    cursor.getString(5) ?: "",
                    cursor.getString(6) ?: ""
                )
            }
        }
        return events
    }

    fun addEvent(
        time: String,
        title: String,
        detail: String,
        member: String = "",
        date: String = "",
        end: String = ""
    ): Long {
        val values = ContentValues().apply {
            put("event_time", time)
            put("title", title)
            put("detail", detail)
            put("member", member)
            put("event_date", date)
            put("end_time", end)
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

    fun getLists(): List<TaskList> {
        val lists = mutableListOf<TaskList>()
        readableDatabase.query(
            "task_lists", arrayOf("id", "name"), null, null, null, null, "id ASC"
        ).use { cursor ->
            while (cursor.moveToNext()) {
                lists += TaskList(cursor.getLong(0), cursor.getString(1))
            }
        }
        return lists
    }

    fun getListItems(): List<ListItem> {
        val items = mutableListOf<ListItem>()
        readableDatabase.query(
            "list_items",
            arrayOf("id", "list_id", "name", "is_checked"),
            null, null, null, null,
            "list_id ASC, is_checked ASC, id ASC"
        ).use { cursor ->
            while (cursor.moveToNext()) {
                items += ListItem(
                    cursor.getLong(0),
                    cursor.getLong(1),
                    cursor.getString(2),
                    cursor.getInt(3) == 1
                )
            }
        }
        return items
    }

    fun addList(name: String): Long {
        val values = ContentValues().apply { put("name", name) }
        return writableDatabase.insert("task_lists", null, values)
    }

    fun deleteList(id: Long) {
        writableDatabase.beginTransaction()
        try {
            writableDatabase.delete("list_items", "list_id = ?", arrayOf(id.toString()))
            writableDatabase.delete("task_lists", "id = ?", arrayOf(id.toString()))
            writableDatabase.setTransactionSuccessful()
        } finally {
            writableDatabase.endTransaction()
        }
    }

    fun addListItem(listId: Long, name: String): Long {
        val values = ContentValues().apply {
            put("list_id", listId)
            put("name", name)
            put("is_checked", 0)
        }
        return writableDatabase.insert("list_items", null, values)
    }

    fun setListItemChecked(id: Long, checked: Boolean): Int {
        val values = ContentValues().apply { put("is_checked", if (checked) 1 else 0) }
        return writableDatabase.update("list_items", values, "id = ?", arrayOf(id.toString()))
    }

    fun deleteListItem(id: Long): Int =
        writableDatabase.delete("list_items", "id = ?", arrayOf(id.toString()))

    fun getChores(): List<Chore> {
        val chores = mutableListOf<Chore>()
        readableDatabase.query(
            "chores",
            arrayOf("id", "person", "title", "is_done"),
            null, null, null, null,
            "person COLLATE NOCASE ASC, is_done ASC, id ASC"
        ).use { cursor ->
            while (cursor.moveToNext()) {
                chores += Chore(
                    cursor.getLong(0),
                    cursor.getString(1),
                    cursor.getString(2),
                    cursor.getInt(3) == 1
                )
            }
        }
        return chores
    }

    fun addChore(person: String, title: String): Long {
        val values = ContentValues().apply {
            put("person", person)
            put("title", title)
            put("is_done", 0)
        }
        return writableDatabase.insert("chores", null, values)
    }

    fun setChoreDone(id: Long, done: Boolean): Int {
        val values = ContentValues().apply { put("is_done", if (done) 1 else 0) }
        return writableDatabase.update("chores", values, "id = ?", arrayOf(id.toString()))
    }

    fun deleteChore(id: Long): Int =
        writableDatabase.delete("chores", "id = ?", arrayOf(id.toString()))

    // "Nouvelle semaine": every chore goes back to not done.
    fun resetChores(): Int {
        val values = ContentValues().apply { put("is_done", 0) }
        return writableDatabase.update("chores", values, null, null)
    }

    fun getStars(person: String): Int {
        readableDatabase.query(
            "rewards", arrayOf("stars"), "person = ?", arrayOf(person), null, null, null
        ).use { cursor ->
            return if (cursor.moveToFirst()) cursor.getInt(0) else 0
        }
    }

    // Never goes below zero, so unticking a chore you were not credited for is harmless.
    fun addStar(person: String, delta: Int) {
        val updated = maxOf(0, getStars(person) + delta)
        val values = ContentValues().apply {
            put("person", person)
            put("stars", updated)
        }
        writableDatabase.insertWithOnConflict("rewards", null, values, SQLiteDatabase.CONFLICT_REPLACE)
    }
}
