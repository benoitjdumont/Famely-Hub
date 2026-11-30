package studio.gyrorider.familyhub

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import java.util.UUID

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

// Every synced table has a uid (stable across devices) and updated_at (milliseconds).
// Deleted rows leave a tombstone, so a deletion is not undone by another device.
class FamilyDatabase(context: Context) :
    SQLiteOpenHelper(context, "family_hub.db", null, 10) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE events (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                event_time TEXT NOT NULL,
                title TEXT NOT NULL,
                detail TEXT NOT NULL,
                member TEXT NOT NULL DEFAULT '',
                event_date TEXT NOT NULL DEFAULT '',
                end_time TEXT NOT NULL DEFAULT '',
                uid TEXT NOT NULL DEFAULT '',
                updated_at INTEGER NOT NULL DEFAULT 0
            )""".trimIndent()
        )
        createGroceriesTable(db)
        createListTables(db)
        createChoresTable(db)
        createRewardsTable(db)
        createTombstonesTable(db)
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
                put("uid", newUid())
                put("updated_at", now())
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
                source_url TEXT NOT NULL DEFAULT '',
                uid TEXT NOT NULL DEFAULT '',
                updated_at INTEGER NOT NULL DEFAULT 0
            )""".trimIndent()
        )
    }

    // Stars are kept per person and survive the weekly reset of the chore chart.
    // The person name is the key, so it is also the identifier across devices.
    private fun createRewardsTable(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE IF NOT EXISTS rewards (
                person TEXT PRIMARY KEY,
                stars INTEGER NOT NULL DEFAULT 0,
                updated_at INTEGER NOT NULL DEFAULT 0
            )""".trimIndent()
        )
    }

    private fun createChoresTable(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE IF NOT EXISTS chores (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                person TEXT NOT NULL DEFAULT '',
                title TEXT NOT NULL,
                is_done INTEGER NOT NULL DEFAULT 0,
                uid TEXT NOT NULL DEFAULT '',
                updated_at INTEGER NOT NULL DEFAULT 0
            )""".trimIndent()
        )
    }

    private fun createListTables(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE IF NOT EXISTS task_lists (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                name TEXT NOT NULL,
                uid TEXT NOT NULL DEFAULT '',
                updated_at INTEGER NOT NULL DEFAULT 0
            )""".trimIndent()
        )
        db.execSQL(
            """CREATE TABLE IF NOT EXISTS list_items (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                list_id INTEGER NOT NULL,
                name TEXT NOT NULL,
                is_checked INTEGER NOT NULL DEFAULT 0,
                uid TEXT NOT NULL DEFAULT '',
                list_uid TEXT NOT NULL DEFAULT '',
                updated_at INTEGER NOT NULL DEFAULT 0
            )""".trimIndent()
        )
    }

    private fun createTombstonesTable(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE IF NOT EXISTS tombstones (
                uid TEXT NOT NULL,
                table_name TEXT NOT NULL,
                deleted_at INTEGER NOT NULL,
                PRIMARY KEY (uid, table_name)
            )""".trimIndent()
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) createGroceriesTable(db)
        if (oldVersion < 5) createListTables(db)
        if (oldVersion < 6) createChoresTable(db)
        if (oldVersion < 9) createRewardsTable(db)
        if (oldVersion in 1..6) {
            addColumnIfMissing(db, "events", "event_date", "TEXT NOT NULL DEFAULT ''")
        }
        if (oldVersion in 1..7) {
            addColumnIfMissing(db, "events", "end_time", "TEXT NOT NULL DEFAULT ''")
        }
        if (oldVersion in 1..3) {
            addColumnIfMissing(db, "events", "member", "TEXT NOT NULL DEFAULT ''")
        }
        if (oldVersion == 2) {
            addColumnIfMissing(db, "groceries", "store", "TEXT NOT NULL DEFAULT ''")
            addColumnIfMissing(db, "groceries", "price", "TEXT NOT NULL DEFAULT ''")
            addColumnIfMissing(db, "groceries", "source_url", "TEXT NOT NULL DEFAULT ''")
        }
        if (oldVersion < 10) addSyncColumns(db)
    }

    // Adds uid and updated_at to existing tables, then gives every existing row its own uid.
    private fun addSyncColumns(db: SQLiteDatabase) {
        val tables = listOf("events", "groceries", "task_lists", "list_items", "chores")
        tables.forEach { table ->
            addColumnIfMissing(db, table, "uid", "TEXT NOT NULL DEFAULT ''")
            addColumnIfMissing(db, table, "updated_at", "INTEGER NOT NULL DEFAULT 0")
        }
        addColumnIfMissing(db, "list_items", "list_uid", "TEXT NOT NULL DEFAULT ''")
        addColumnIfMissing(db, "rewards", "updated_at", "INTEGER NOT NULL DEFAULT 0")
        createTombstonesTable(db)

        tables.forEach { table ->
            db.rawQuery("SELECT id FROM $table WHERE uid = ''", null).use { cursor ->
                val ids = mutableListOf<Long>()
                while (cursor.moveToNext()) ids += cursor.getLong(0)
                ids.forEach { id ->
                    db.execSQL(
                        "UPDATE $table SET uid = ?, updated_at = ? WHERE id = ?",
                        arrayOf<Any>(newUid(), now(), id)
                    )
                }
            }
        }
        db.execSQL(
            """UPDATE list_items SET list_uid = (
                SELECT uid FROM task_lists WHERE task_lists.id = list_items.list_id
            ) WHERE list_uid = ''"""
        )
        db.execSQL("UPDATE rewards SET updated_at = ? WHERE updated_at = 0", arrayOf<Any>(now()))
    }

    private fun addColumnIfMissing(db: SQLiteDatabase, table: String, column: String, definition: String) {
        val exists = db.rawQuery("PRAGMA table_info($table)", null).use { cursor ->
            val nameIndex = cursor.getColumnIndex("name")
            var found = false
            while (cursor.moveToNext()) {
                if (cursor.getString(nameIndex) == column) found = true
            }
            found
        }
        if (!exists) db.execSQL("ALTER TABLE $table ADD COLUMN $column $definition")
    }

    private fun now(): Long = System.currentTimeMillis()

    private fun newUid(): String = UUID.randomUUID().toString()

    private fun uidOf(table: String, id: Long): String? =
        readableDatabase.query(
            table, arrayOf("uid"), "id = ?", arrayOf(id.toString()), null, null, null
        ).use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }

    // Deletes a row and remembers its uid, so the deletion can be shared later.
    private fun deleteRow(table: String, id: Long): Int {
        val uid = uidOf(table, id)
        if (!uid.isNullOrEmpty()) {
            val tombstone = ContentValues().apply {
                put("uid", uid)
                put("table_name", table)
                put("deleted_at", now())
            }
            writableDatabase.insertWithOnConflict(
                "tombstones", null, tombstone, SQLiteDatabase.CONFLICT_REPLACE
            )
        }
        return writableDatabase.delete(table, "id = ?", arrayOf(id.toString()))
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
            put("uid", newUid())
            put("updated_at", now())
        }
        return writableDatabase.insert("events", null, values)
    }

    fun deleteEvent(id: Long): Int = deleteRow("events", id)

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
            put("uid", newUid())
            put("updated_at", now())
        }
        return writableDatabase.insert("groceries", null, values)
    }

    fun setGroceryChecked(id: Long, checked: Boolean): Int {
        val values = ContentValues().apply {
            put("is_checked", if (checked) 1 else 0)
            put("updated_at", now())
        }
        return writableDatabase.update("groceries", values, "id = ?", arrayOf(id.toString()))
    }

    fun deleteGrocery(id: Long): Int = deleteRow("groceries", id)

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
        val values = ContentValues().apply {
            put("name", name)
            put("uid", newUid())
            put("updated_at", now())
        }
        return writableDatabase.insert("task_lists", null, values)
    }

    fun deleteList(id: Long) {
        writableDatabase.beginTransaction()
        try {
            val itemIds = readableDatabase.query(
                "list_items", arrayOf("id"), "list_id = ?", arrayOf(id.toString()), null, null, null
            ).use { cursor ->
                val ids = mutableListOf<Long>()
                while (cursor.moveToNext()) ids += cursor.getLong(0)
                ids
            }
            itemIds.forEach { deleteRow("list_items", it) }
            deleteRow("task_lists", id)
            writableDatabase.setTransactionSuccessful()
        } finally {
            writableDatabase.endTransaction()
        }
    }

    fun addListItem(listId: Long, name: String): Long {
        val listUid = readableDatabase.query(
            "task_lists", arrayOf("uid"), "id = ?", arrayOf(listId.toString()), null, null, null
        ).use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else "" }
        val values = ContentValues().apply {
            put("list_id", listId)
            put("name", name)
            put("is_checked", 0)
            put("uid", newUid())
            put("list_uid", listUid)
            put("updated_at", now())
        }
        return writableDatabase.insert("list_items", null, values)
    }

    fun setListItemChecked(id: Long, checked: Boolean): Int {
        val values = ContentValues().apply {
            put("is_checked", if (checked) 1 else 0)
            put("updated_at", now())
        }
        return writableDatabase.update("list_items", values, "id = ?", arrayOf(id.toString()))
    }

    fun deleteListItem(id: Long): Int = deleteRow("list_items", id)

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
            put("uid", newUid())
            put("updated_at", now())
        }
        return writableDatabase.insert("chores", null, values)
    }

    fun setChoreDone(id: Long, done: Boolean): Int {
        val values = ContentValues().apply {
            put("is_done", if (done) 1 else 0)
            put("updated_at", now())
        }
        return writableDatabase.update("chores", values, "id = ?", arrayOf(id.toString()))
    }

    fun deleteChore(id: Long): Int = deleteRow("chores", id)

    // "Nouvelle semaine": every chore goes back to not done.
    fun resetChores(): Int {
        val values = ContentValues().apply {
            put("is_done", 0)
            put("updated_at", now())
        }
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
            put("updated_at", now())
        }
        writableDatabase.insertWithOnConflict("rewards", null, values, SQLiteDatabase.CONFLICT_REPLACE)
    }
}
