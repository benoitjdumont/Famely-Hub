package studio.gyrorider.familyhub

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import java.util.UUID
import org.json.JSONArray
import org.json.JSONObject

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

data class Chore(val id: Long, val person: String, val title: String, val done: Boolean, val due: String = "")

// One meal of one day. slot is "breakfast", "lunch" or "dinner".
data class Meal(val date: String, val slot: String, val title: String)

// Every synced table has a uid (stable across devices) and updated_at (milliseconds).
// Deleted rows leave a tombstone, so a deletion is not undone by another device.
class FamilyDatabase(context: Context) :
    SQLiteOpenHelper(context, "family_hub.db", null, 15) {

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
        createMealsTable(db)
        createPhotosTable(db)
        createExternalTable(db)
        createCapturesTable(db)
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

    // Local only: the screenshot of an offer stays on this phone and is not part of the sync.
    // Keyed by the grocery item's uid, so a capture is found again after a sync.
    private fun createCapturesTable(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE IF NOT EXISTS grocery_captures (
                grocery_uid TEXT PRIMARY KEY,
                path TEXT NOT NULL,
                added_at INTEGER NOT NULL DEFAULT 0
            )""".trimIndent()
        )
    }

    // The uid of a grocery row, which stays the same across devices. Null if the row does not exist.
    fun groceryUid(id: Long): String? =
        readableDatabase.query("groceries", arrayOf("uid"), "id = ?", arrayOf(id.toString()), null, null, null)
            .use { cursor -> if (cursor.moveToFirst()) cursor.getString(0).takeIf { it.isNotBlank() } else null }

    // Saves or replaces the capture of one grocery item. Returns false if the write failed.
    fun saveCapture(groceryUid: String, path: String, addedAt: Long): Boolean {
        if (groceryUid.isBlank() || path.isBlank()) return false
        val values = ContentValues().apply {
            put("grocery_uid", groceryUid)
            put("path", path)
            put("added_at", addedAt)
        }
        return writableDatabase.insertWithOnConflict(
            "grocery_captures", null, values, SQLiteDatabase.CONFLICT_REPLACE
        ) != -1L
    }

    // The capture file of a grocery row, or null when it has none on this phone.
    fun capturePathOfGrocery(id: Long): String? = groceryUid(id)?.let { captureFor(it) }

    // Forgets the capture of a grocery row and returns its file path, so the caller can delete the file.
    fun removeCaptureOfGrocery(id: Long): String? {
        val uid = groceryUid(id) ?: return null
        val path = captureFor(uid) ?: return null
        writableDatabase.delete("grocery_captures", "grocery_uid = ?", arrayOf(uid))
        return path
    }

    // Every saved capture on this phone: its file path, when it was added, and its grocery item's uid.
    fun captureRows(): List<CaptureRow> {
        val rows = mutableListOf<CaptureRow>()
        readableDatabase.query("grocery_captures", arrayOf("grocery_uid", "path", "added_at"), null, null, null, null, null)
            .use { cursor ->
                while (cursor.moveToNext()) {
                    rows += CaptureRow(cursor.getString(0), cursor.getString(1), cursor.getLong(2))
                }
            }
        return rows
    }

    // True while a grocery item with this uid is still in the list.
    fun hasGrocery(uid: String): Boolean =
        readableDatabase.query("groceries", arrayOf("id"), "uid = ?", arrayOf(uid), null, null, null)
            .use { cursor -> cursor.moveToFirst() }

    fun deleteCapture(path: String) {
        writableDatabase.delete("grocery_captures", "path = ?", arrayOf(path))
    }

    // The file path of the capture of one grocery item, or null when it has none on this phone.
    fun captureFor(groceryUid: String): String? {
        if (groceryUid.isBlank()) return null
        return readableDatabase.query(
            "grocery_captures", arrayOf("path"), "grocery_uid = ?", arrayOf(groceryUid), null, null, null
        ).use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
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

    // Meals use a readable uid built from the day and the slot, so two devices planning
    // the same meal end up on the same row instead of two rows.
    private fun createMealsTable(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE IF NOT EXISTS meals (
                uid TEXT PRIMARY KEY,
                meal_date TEXT NOT NULL,
                slot TEXT NOT NULL,
                title TEXT NOT NULL,
                updated_at INTEGER NOT NULL DEFAULT 0
            )""".trimIndent()
        )
    }

    // Photos for the slideshow. Kept on this device only: a photo address only works here.
    private fun createPhotosTable(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE IF NOT EXISTS photos (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                uri TEXT NOT NULL UNIQUE
            )""".trimIndent()
        )
    }

    // Events read from a read-only calendar link. They stay on this device and are replaced
    // every time the link is read, so they are not synced.
    private fun createExternalTable(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE IF NOT EXISTS external_events (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                source TEXT NOT NULL,
                title TEXT NOT NULL,
                event_date TEXT NOT NULL,
                start_time TEXT NOT NULL,
                end_time TEXT NOT NULL DEFAULT ''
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
                due_date TEXT NOT NULL DEFAULT '',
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
        if (oldVersion < 12) createMealsTable(db)
        if (oldVersion < 13) createPhotosTable(db)
        if (oldVersion < 14) createExternalTable(db)
        if (oldVersion < 15) createCapturesTable(db)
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
        if (oldVersion < 11) addColumnIfMissing(db, "chores", "due_date", "TEXT NOT NULL DEFAULT ''")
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
            arrayOf("id", "person", "title", "is_done", "due_date"),
            null, null, null, null,
            "person COLLATE NOCASE ASC, is_done ASC, id ASC"
        ).use { cursor ->
            while (cursor.moveToNext()) {
                chores += Chore(
                    cursor.getLong(0),
                    cursor.getString(1),
                    cursor.getString(2),
                    cursor.getInt(3) == 1,
                    cursor.getString(4) ?: ""
                )
            }
        }
        return chores
    }

    fun addChore(person: String, title: String, due: String = ""): Long {
        val values = ContentValues().apply {
            put("person", person)
            put("title", title)
            put("is_done", 0)
            put("due_date", due)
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

    // Everyone who has stars, with their total.
    fun getRewards(): List<Pair<String, Int>> {
        val rows = mutableListOf<Pair<String, Int>>()
        readableDatabase.query(
            "rewards", arrayOf("person", "stars"), null, null, null, null, "stars DESC, person ASC"
        ).use { cursor ->
            while (cursor.moveToNext()) {
                rows += Pair(cursor.getString(0) ?: "", cursor.getInt(1))
            }
        }
        return rows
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

    // Meals of the days from one date to another (dates as yyyy-MM-dd, so they sort as text).
    fun getMeals(from: String, to: String): List<Meal> {
        val meals = mutableListOf<Meal>()
        readableDatabase.query(
            "meals",
            arrayOf("meal_date", "slot", "title"),
            "meal_date >= ? AND meal_date <= ?",
            arrayOf(from, to),
            null, null,
            "meal_date ASC, slot ASC"
        ).use { cursor ->
            while (cursor.moveToNext()) {
                meals += Meal(cursor.getString(0), cursor.getString(1), cursor.getString(2))
            }
        }
        return meals
    }

    // An empty title removes the meal, and the removal is remembered for sync.
    fun setMeal(date: String, slot: String, title: String) {
        val uid = "meal-$date-$slot"
        val clean = title.trim()
        if (clean.isEmpty()) {
            val tombstone = ContentValues().apply {
                put("uid", uid)
                put("table_name", "meals")
                put("deleted_at", now())
            }
            writableDatabase.insertWithOnConflict(
                "tombstones", null, tombstone, SQLiteDatabase.CONFLICT_REPLACE
            )
            writableDatabase.delete("meals", "uid = ?", arrayOf(uid))
            return
        }
        // A meal set again after a removal must not be hidden by the old removal.
        writableDatabase.delete("tombstones", "uid = ? AND table_name = ?", arrayOf(uid, "meals"))
        val values = ContentValues().apply {
            put("uid", uid)
            put("meal_date", date)
            put("slot", slot)
            put("title", clean)
            put("updated_at", now())
        }
        writableDatabase.insertWithOnConflict("meals", null, values, SQLiteDatabase.CONFLICT_REPLACE)
    }

    // Photo addresses (content URIs) for the slideshow, in the order they were added.
    fun getPhotoUris(): List<String> {
        val uris = mutableListOf<String>()
        readableDatabase.query("photos", arrayOf("uri"), null, null, null, null, "id ASC").use { cursor ->
            while (cursor.moveToNext()) uris += cursor.getString(0)
        }
        return uris
    }

    fun addPhotos(uris: List<String>) {
        writableDatabase.beginTransaction()
        try {
            uris.forEach { uri ->
                val values = ContentValues().apply { put("uri", uri) }
                writableDatabase.insertWithOnConflict("photos", null, values, SQLiteDatabase.CONFLICT_IGNORE)
            }
            writableDatabase.setTransactionSuccessful()
        } finally {
            writableDatabase.endTransaction()
        }
    }

    fun removePhoto(uri: String) {
        writableDatabase.delete("photos", "uri = ?", arrayOf(uri))
    }

    // Replaces the events of one calendar link with the newly read ones.
    fun replaceExternalEvents(source: String, events: List<IcsEvent>) {
        writableDatabase.beginTransaction()
        try {
            writableDatabase.delete("external_events", "source = ?", arrayOf(source))
            events.forEach { event ->
                val values = ContentValues().apply {
                    put("source", source)
                    put("title", event.title)
                    put("event_date", event.date)
                    put("start_time", event.time)
                    put("end_time", event.end)
                }
                writableDatabase.insert("external_events", null, values)
            }
            writableDatabase.setTransactionSuccessful()
        } finally {
            writableDatabase.endTransaction()
        }
    }

    fun clearExternalEvents(source: String) {
        writableDatabase.delete("external_events", "source = ?", arrayOf(source))
    }

    // Read-only events, marked with id -1 so the calendar will not delete them.
    fun getExternalEvents(): List<FamilyEvent> {
        val events = mutableListOf<FamilyEvent>()
        readableDatabase.query(
            "external_events",
            arrayOf("source", "title", "event_date", "start_time", "end_time"),
            null, null, null, null,
            "event_date ASC, start_time ASC"
        ).use { cursor ->
            while (cursor.moveToNext()) {
                events += FamilyEvent(
                    -1L,
                    cursor.getString(3),
                    cursor.getString(1),
                    cursor.getString(0),
                    "",
                    cursor.getString(2),
                    cursor.getString(4) ?: ""
                )
            }
        }
        return events
    }

    // ---- Sync: export every synced row, and merge rows from another device ----
    // The newest change wins. A deletion wins over any change made before it.

    private val syncedTables = setOf("events", "groceries", "task_lists", "list_items", "chores", "meals")

    private fun exportTable(table: String, columns: List<String>, numeric: Set<String>): JSONArray {
        val rows = JSONArray()
        readableDatabase.query(table, columns.toTypedArray(), null, null, null, null, null).use { cursor ->
            while (cursor.moveToNext()) {
                val row = JSONObject()
                columns.forEachIndexed { index, column ->
                    if (column in numeric) row.put(column, cursor.getLong(index))
                    else row.put(column, cursor.getString(index) ?: "")
                }
                rows.put(row)
            }
        }
        return rows
    }

    fun exportAll(): JSONObject {
        val root = JSONObject()
        root.put(
            "events",
            exportTable(
                "events",
                listOf("uid", "event_time", "title", "detail", "member", "event_date", "end_time", "updated_at"),
                setOf("updated_at")
            )
        )
        root.put(
            "groceries",
            exportTable(
                "groceries",
                listOf("uid", "name", "quantity", "is_checked", "store", "price", "source_url", "updated_at"),
                setOf("is_checked", "updated_at")
            )
        )
        root.put("task_lists", exportTable("task_lists", listOf("uid", "name", "updated_at"), setOf("updated_at")))
        root.put(
            "list_items",
            exportTable(
                "list_items",
                listOf("uid", "list_uid", "name", "is_checked", "updated_at"),
                setOf("is_checked", "updated_at")
            )
        )
        root.put(
            "chores",
            exportTable(
                "chores",
                listOf("uid", "person", "title", "is_done", "due_date", "updated_at"),
                setOf("is_done", "updated_at")
            )
        )
        root.put(
            "rewards",
            exportTable("rewards", listOf("person", "stars", "updated_at"), setOf("stars", "updated_at"))
        )
        root.put(
            "meals",
            exportTable(
                "meals",
                listOf("uid", "meal_date", "slot", "title", "updated_at"),
                setOf("updated_at")
            )
        )
        root.put(
            "tombstones",
            exportTable("tombstones", listOf("uid", "table_name", "deleted_at"), setOf("deleted_at"))
        )
        return root
    }

    private fun tombstoneAt(table: String, uid: String): Long? =
        readableDatabase.query(
            "tombstones", arrayOf("deleted_at"), "uid = ? AND table_name = ?", arrayOf(uid, table),
            null, null, null
        ).use { cursor -> if (cursor.moveToFirst()) cursor.getLong(0) else null }

    private fun updatedAtOf(table: String, uid: String): Long? =
        readableDatabase.query(
            table, arrayOf("updated_at"), "uid = ?", arrayOf(uid), null, null, null
        ).use { cursor -> if (cursor.moveToFirst()) cursor.getLong(0) else null }

    private fun listIdOf(listUid: String): Long? =
        readableDatabase.query(
            "task_lists", arrayOf("id"), "uid = ?", arrayOf(listUid), null, null, null
        ).use { cursor -> if (cursor.moveToFirst()) cursor.getLong(0) else null }

    private fun importRows(
        table: String,
        rows: JSONArray,
        columns: List<String>,
        numeric: Set<String>,
        fixup: (ContentValues) -> Boolean = { true }
    ) {
        for (i in 0 until rows.length()) {
            val row = rows.getJSONObject(i)
            val uid = row.optString("uid")
            val incomingAt = row.optLong("updated_at")
            val values = ContentValues()
            columns.forEach { column ->
                if (column in numeric) values.put(column, row.optLong(column))
                else values.put(column, row.optString(column))
            }
            if (!fixup(values)) continue
            val deletedAt = tombstoneAt(table, uid)
            if (deletedAt != null && deletedAt >= incomingAt) continue
            val localAt = updatedAtOf(table, uid)
            if (localAt == null) {
                writableDatabase.insert(table, null, values)
            } else if (incomingAt > localAt) {
                writableDatabase.update(table, values, "uid = ?", arrayOf(uid))
            }
        }
    }

    private fun importTombstones(rows: JSONArray) {
        for (i in 0 until rows.length()) {
            val row = rows.getJSONObject(i)
            val uid = row.optString("uid")
            val table = row.optString("table_name")
            val deletedAt = row.optLong("deleted_at")
            if (table !in syncedTables) continue
            val known = tombstoneAt(table, uid)
            if (known == null || deletedAt > known) {
                val tombstone = ContentValues().apply {
                    put("uid", uid)
                    put("table_name", table)
                    put("deleted_at", deletedAt)
                }
                writableDatabase.insertWithOnConflict(
                    "tombstones", null, tombstone, SQLiteDatabase.CONFLICT_REPLACE
                )
            }
            // Remove the local row, unless it changed after the deletion happened.
            writableDatabase.delete(table, "uid = ? AND updated_at <= ?", arrayOf(uid, deletedAt.toString()))
        }
    }

    fun importAll(root: JSONObject) {
        writableDatabase.beginTransaction()
        try {
            root.optJSONArray("tombstones")?.let { importTombstones(it) }
            root.optJSONArray("task_lists")?.let {
                importRows("task_lists", it, listOf("uid", "name", "updated_at"), setOf("updated_at"))
            }
            root.optJSONArray("list_items")?.let {
                importRows(
                    "list_items",
                    it,
                    listOf("uid", "list_uid", "name", "is_checked", "updated_at"),
                    setOf("is_checked", "updated_at")
                ) { values ->
                    // A list item needs its list on this device; skip it if the list is not here yet.
                    val listId = listIdOf(values.getAsString("list_uid") ?: "")
                    if (listId == null) false else {
                        values.put("list_id", listId)
                        true
                    }
                }
            }
            root.optJSONArray("events")?.let {
                importRows(
                    "events",
                    it,
                    listOf("uid", "event_time", "title", "detail", "member", "event_date", "end_time", "updated_at"),
                    setOf("updated_at")
                )
            }
            root.optJSONArray("groceries")?.let {
                importRows(
                    "groceries",
                    it,
                    listOf("uid", "name", "quantity", "is_checked", "store", "price", "source_url", "updated_at"),
                    setOf("is_checked", "updated_at")
                )
            }
            root.optJSONArray("chores")?.let {
                importRows(
                    "chores",
                    it,
                    listOf("uid", "person", "title", "is_done", "due_date", "updated_at"),
                    setOf("is_done", "updated_at")
                )
            }
            root.optJSONArray("rewards")?.let { rows ->
                for (i in 0 until rows.length()) {
                    val row = rows.getJSONObject(i)
                    val person = row.optString("person")
                    val incomingAt = row.optLong("updated_at")
                    val localAt = readableDatabase.query(
                        "rewards", arrayOf("updated_at"), "person = ?", arrayOf(person), null, null, null
                    ).use { cursor -> if (cursor.moveToFirst()) cursor.getLong(0) else null }
                    if (localAt == null || incomingAt > localAt) {
                        val values = ContentValues().apply {
                            put("person", person)
                            put("stars", row.optLong("stars"))
                            put("updated_at", incomingAt)
                        }
                        writableDatabase.insertWithOnConflict(
                            "rewards", null, values, SQLiteDatabase.CONFLICT_REPLACE
                        )
                    }
                }
            }
            root.optJSONArray("meals")?.let {
                importRows(
                    "meals",
                    it,
                    listOf("uid", "meal_date", "slot", "title", "updated_at"),
                    setOf("updated_at")
                )
            }
            writableDatabase.setTransactionSuccessful()
        } finally {
            writableDatabase.endTransaction()
        }
    }
}
