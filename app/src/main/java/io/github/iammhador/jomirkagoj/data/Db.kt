package io.github.iammhador.jomirkagoj.data

import android.content.Context
import androidx.room.*
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.SupportSQLiteDatabase
import io.github.iammhador.jomirkagoj.domain.*
import kotlinx.coroutines.flow.Flow
import org.json.JSONObject
import java.time.LocalDate
import java.util.UUID

fun newId(): String = UUID.randomUUID().toString()

@Entity(tableName = "properties")
data class Property(
    @PrimaryKey val id: String = newId(),
    val kind: String, val how: String, val area: String, val name: String,
    /** Exactly as written on the paper. */
    val amount: String = "", val unit: String = "shotok", val notes: String = "",
    val created: Long = System.currentTimeMillis(), val updatedAt: Long = System.currentTimeMillis(),
)

/** [slot] is the item in the property's list, or "x-…" for a paper the family added itself. */
@Entity(tableName = "papers", indices = [Index("propertyId")])
data class Paper(
    @PrimaryKey val id: String = newId(),
    val propertyId: String, val slot: String, val term: String? = null, val name: String = "", val state: String = State.NONE,
    val original: String = "", val date: LocalDate? = null, val details: String = "{}", val notes: String = "",
    val created: Long = System.currentTimeMillis(), val updatedAt: Long = System.currentTimeMillis(),
) {
    fun detail(k: String): String = try { JSONObject(details).optString(k) } catch (e: org.json.JSONException) { "" }
    fun withDetail(k: String, v: String): Paper = copy(details = (try { JSONObject(details) } catch (e: org.json.JSONException) { JSONObject() }).put(k, v).toString())
}

/** The file itself is stored encrypted under this row's id. */
@Entity(tableName = "attachments", indices = [Index("paperId")])
data class Attachment(@PrimaryKey val id: String = newId(), val paperId: String, val mime: String, val updatedAt: Long = System.currentTimeMillis())

/** One step in the property's story: who had it, how it came, and when. */
@Entity(tableName = "steps", indices = [Index("propertyId")])
data class Step(@PrimaryKey val id: String = newId(), val propertyId: String, val position: Int, val person: String, val how: String, val year: String = "", val notes: String = "", val updatedAt: Long = System.currentTimeMillis())

@Entity(tableName = "reminders", indices = [Index("propertyId")])
data class Reminder(
    @PrimaryKey val id: String = newId(),
    val propertyId: String? = null, val rule: String? = null, val title: String, val due: LocalDate, val yearly: Boolean = false,
    val remind: Boolean = true, val done: Boolean = false, val updatedAt: Long = System.currentTimeMillis(),
)

/** Not part of a backup: it only says what this phone has already announced. */
@Entity(tableName = "reminder_log")
data class ReminderLog(@PrimaryKey val key: String, val slot: LocalDate, val shownAt: Long)

class Converters {
    @TypeConverter fun toDay(d: LocalDate?): Long? = d?.toEpochDay()
    @TypeConverter fun fromDay(d: Long?): LocalDate? = d?.let(LocalDate::ofEpochDay)
}

@Dao
interface AppDao {
    @Query("SELECT * FROM properties ORDER BY created") fun properties(): Flow<List<Property>>
    @Query("SELECT * FROM papers ORDER BY created") fun papers(): Flow<List<Paper>>
    @Query("SELECT * FROM attachments ORDER BY updatedAt") fun attachments(): Flow<List<Attachment>>
    @Query("SELECT * FROM steps ORDER BY position, updatedAt") fun steps(): Flow<List<Step>>
    @Query("SELECT * FROM reminders ORDER BY done, due") fun reminders(): Flow<List<Reminder>>

    @Query("SELECT * FROM properties") suspend fun propertiesNow(): List<Property>
    @Query("SELECT * FROM papers WHERE propertyId = :id ORDER BY updatedAt DESC") suspend fun papersOf(id: String): List<Paper>
    @Query("SELECT * FROM steps WHERE propertyId = :id ORDER BY position, updatedAt") suspend fun stepsOf(id: String): List<Step>
    @Query("SELECT * FROM attachments") suspend fun attachmentsNow(): List<Attachment>
    @Query("SELECT * FROM reminders") suspend fun remindersNow(): List<Reminder>
    @Query("SELECT * FROM reminder_log") suspend fun logNow(): List<ReminderLog>
    @Query("SELECT id FROM attachments") fun attachmentIds(): List<String>

    @Upsert suspend fun save(p: Property)
    @Upsert suspend fun save(p: Paper)
    @Upsert suspend fun save(a: Attachment)
    @Upsert suspend fun save(s: Step)
    @Upsert suspend fun saveSteps(s: List<Step>)
    @Upsert suspend fun save(r: Reminder)
    @Upsert suspend fun saveLog(l: List<ReminderLog>)
    @Query("DELETE FROM reminder_log WHERE slot > :today") suspend fun forgetFuture(today: LocalDate)

    @Query("DELETE FROM attachments WHERE id = :id") suspend fun deleteAttachment(id: String)
    @Query("DELETE FROM attachments WHERE paperId = :id") suspend fun deleteAttachmentsOf(id: String)
    @Query("DELETE FROM papers WHERE id = :id") suspend fun deletePaperRow(id: String)
    @Query("DELETE FROM steps WHERE id = :id") suspend fun deleteStep(id: String)
    @Query("DELETE FROM steps WHERE propertyId = :id") suspend fun deleteStepsOf(id: String)
    @Query("DELETE FROM reminders WHERE id = :id") suspend fun deleteReminder(id: String)
    @Query("DELETE FROM reminders WHERE propertyId = :id") suspend fun deleteRemindersOf(id: String)
    @Query("DELETE FROM properties WHERE id = :id") suspend fun deletePropertyRow(id: String)
    @Transaction suspend fun deletePaper(id: String) { deleteAttachmentsOf(id); deletePaperRow(id) }
    @Transaction suspend fun deleteProperty(id: String) { papersOf(id).forEach { deletePaper(it.id) }; deleteStepsOf(id); deleteRemindersOf(id); deletePropertyRow(id) }
}

/*
 * Before version 2: add a migration (never a destructive one), give every new column a defaultValue so that
 * old backups still fit, and test both with app/schemas/.../1.json.
 */
@Database(entities = [Property::class, Paper::class, Attachment::class, Step::class, Reminder::class, ReminderLog::class], version = 1, exportSchema = true)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun dao(): AppDao

    companion object {
        const val NAME = "papers.db"
        /** Tables in a backup, parents first. */
        val BACKUP_TABLES = listOf("properties", "papers", "attachments", "steps", "reminders")
        fun open(c: Context, name: String = NAME, onDamaged: () -> Unit): AppDatabase =
            Room.databaseBuilder(c, AppDatabase::class.java, name).openHelperFactory(KeepDamagedFile(c, onDamaged)).build()
    }
}

/** Everything the screens show. */
data class Snapshot(
    val properties: List<Property> = emptyList(), val papers: List<Paper> = emptyList(), val attachments: List<Attachment> = emptyList(),
    val steps: List<Step> = emptyList(), val reminders: List<Reminder> = emptyList(), val loaded: Boolean = false,
) {
    /** Newest first. Two phones may each have made a row for the same slot, so all of them are looked at. */
    fun rows(property: String, slot: String) = papers.filter { it.propertyId == property && it.slot == slot }.sortedByDescending { it.updatedAt }
    fun files(rows: List<Paper>): List<Attachment> { val ids = rows.map { it.id }.toSet(); return attachments.filter { it.paperId in ids } }
    fun state(property: String, slot: String): String = rows(property, slot).firstOrNull()?.state ?: State.NONE
    fun own(property: String) = papers.filter { it.propertyId == property && it.slot.startsWith("x-") }
    fun count(p: Property, w: Wanted): Pair<Int, Int> {
        val s = w.needed.map { state(p.id, it.key) }.filter { it != State.NA }
        return s.count { it == State.HAVE } to s.size
    }
}


/**
 * By default Android deletes a damaged database without a word. Here a copy is kept and the app is told,
 * so it can offer a restore and leave the photos and older backups alone.
 */
private class KeepDamagedFile(private val context: Context, private val onDamaged: () -> Unit) : SupportSQLiteOpenHelper.Factory {
    override fun create(configuration: SupportSQLiteOpenHelper.Configuration): SupportSQLiteOpenHelper {
        val room = configuration.callback
        val callback = object : SupportSQLiteOpenHelper.Callback(room.version) {
            override fun onConfigure(db: SupportSQLiteDatabase) = room.onConfigure(db)
            override fun onCreate(db: SupportSQLiteDatabase) = room.onCreate(db)
            override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = room.onUpgrade(db, oldVersion, newVersion)
            override fun onDowngrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = room.onDowngrade(db, oldVersion, newVersion)
            override fun onOpen(db: SupportSQLiteDatabase) = room.onOpen(db)
            override fun onCorruption(db: SupportSQLiteDatabase) {
                onDamaged()
                try { context.getDatabasePath(configuration.name!!).let { f -> f.copyTo(java.io.File(f.path + ".damaged"), overwrite = true)
                    // The newest changes may still be in this second file.
                    java.io.File(f.path + "-wal").takeIf { it.exists() }?.copyTo(java.io.File(f.path + ".damaged-wal"), overwrite = true) } } catch (e: Exception) { /* no space: the warning still counts */ }
                super.onCorruption(db)
            }
        }
        return FrameworkSQLiteOpenHelperFactory().create(SupportSQLiteOpenHelper.Configuration.builder(context).name(configuration.name).callback(callback).build())
    }
}
