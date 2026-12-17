package app.ardxwe.table

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import androidx.room.*
import kotlinx.serialization.encodeToString

@Entity(primaryKeys = ["slot", "part"])
data class Piece(val slot: String, val part: Int, val content: String)

@Dao
abstract class Cache {
    @Query("SELECT content FROM Piece WHERE slot = :slot ORDER BY part")
    protected abstract fun parts(slot: String): List<String>

    @Query("DELETE FROM Piece WHERE slot = :slot")
    protected abstract fun clear(slot: String)

    @Insert
    protected abstract fun insert(records: List<Piece>)

    fun read(slot: String) = parts(slot).joinToString("").ifEmpty { null }

    // Splitting snapshots keeps large clubs with many photos below CursorWindow's row limit.
    @Transaction
    open fun write(slot: String, text: String?) {
        clear(slot)
        if (text != null) {
            val records = mutableListOf<Piece>()
            var start = 0
            while (start < text.length) {
                var end = minOf(start + 250000, text.length)
                if (end < text.length && text[end - 1].isHighSurrogate()) end--
                records.add(Piece(slot, records.size, text.substring(start, end)))
                start = end
            }
            insert(records)
        }
    }
}

@Database(entities = [Piece::class], version = 1)
abstract class ClubDatabase : RoomDatabase() {
    abstract fun cache(): Cache
}

class Storage(private val context: Context) {
    private val db = Room.databaseBuilder(context, ClubDatabase::class.java, "poker.db").build()
    private val cache = db.cache()

    fun server() = cache.read("origin") ?: LIVE
    fun login() = cache.read("login")?.let { codec.decodeFromString<Login>(it) }
    fun draft(origin: String, id: String) =
        cache.read("draft:$origin:$id")?.let { codec.decodeFromString<Table>(it) } ?: Table()

    fun save(origin: String, login: Login?, table: Table? = null) {
        db.runInTransaction {
            cache.write("origin", origin)
            cache.write("login", login?.let { codec.encodeToString(it) })
            if (table != null && login != null) saveTable(origin, login.club.id, table)
        }
    }

    fun saveTable(origin: String, id: String, table: Table) =
        cache.write("draft:$origin:$id", codec.encodeToString(table))

    // Same-signature upgrades can still have AsyncStorage's SQLite database.
    fun migrate() {
        if (cache.read("origin") != null) return
        val file = context.getDatabasePath("RKStorage")
        if (!file.exists()) return
        SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READONLY).use { old ->
            fun value(key: String) = old.rawQuery(
                "SELECT value FROM catalystLocalStorage WHERE key = ?", arrayOf(key)
            ).use { if (it.moveToFirst()) it.getString(0) else null }
            val token = value("felt.server.token.v1") ?: return
            val club = codec.decodeFromString<Club>(value("felt.server.club.v1") ?: return)
            val origin = app.ardxwe.table.server(value("felt.api.base.v1") ?: LIVE)
            val account = Login(token, club, value("felt.server.issued.v1"))
            db.runInTransaction {
                val prefix = "felt.session.v1.${Uri.encode(origin)}."
                old.rawQuery("SELECT key, value FROM catalystLocalStorage WHERE key LIKE ?",
                    arrayOf("$prefix%")).use { cursor ->
                    while (cursor.moveToNext()) {
                        val id = cursor.getString(0).removePrefix(prefix)
                        val table = codec.decodeFromString<Table>(cursor.getString(1))
                        saveTable(origin, id, table)
                    }
                }
                if (value(prefix + club.id) == null) value("felt.session.v1")?.let {
                    saveTable(origin, club.id, codec.decodeFromString<Table>(it))
                }
                save(origin, account)
            }
        }
    }
}
