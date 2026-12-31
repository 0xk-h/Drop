package com.drop.expenses.data

import android.content.Context
import androidx.room.*
import kotlinx.coroutines.flow.Flow

/** One salary to the next. The month still running has no [endedAt]. */
@Entity(tableName = "months")
data class Month(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val startedAt: Long,
    val salaryMinor: Long,
    val endedAt: Long? = null,
)

/** Money spent, or money received from [title] when [isIncome]. Amounts are in paise/cents. */
@Entity(
    tableName = "entries",
    foreignKeys = [ForeignKey(entity = Month::class, parentColumns = ["id"], childColumns = ["monthId"])],
    indices = [Index("monthId")],
)
data class Entry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val monthId: Long,
    val title: String,
    val amountMinor: Long,
    val isIncome: Boolean,
    val at: Long,
    /** A [Category] name. Null while an expense is waiting to be sorted, and always for income. */
    val category: String? = null,
)

/** An item you sorted yourself. Kept even if the expense is deleted. */
@Entity(tableName = "corrections")
data class Correction(@PrimaryKey val text: String, val category: String, val at: Long)

@Dao
abstract class DropDao {
    @Query("SELECT * FROM months ORDER BY id") abstract fun months(): Flow<List<Month>>
    @Query("SELECT * FROM entries ORDER BY at DESC, id DESC") abstract fun entries(): Flow<List<Entry>>
    @Query("SELECT * FROM corrections ORDER BY at") abstract suspend fun corrections(): List<Correction>
    @Query("SELECT * FROM entries WHERE isIncome = 0 AND category IS NULL") abstract suspend fun unsorted(): List<Entry>
    @Query("SELECT * FROM entries WHERE isIncome = 0") abstract suspend fun expenses(): List<Entry>
    @Query("SELECT * FROM months WHERE endedAt IS NULL ORDER BY id DESC LIMIT 1") abstract suspend fun openMonth(): Month?
    @Query("SELECT * FROM months") abstract suspend fun allMonths(): List<Month>

    @Insert abstract suspend fun insert(entry: Entry): Long
    @Insert abstract suspend fun insert(month: Month): Long
    @Update abstract suspend fun update(entry: Entry)
    @Update abstract suspend fun update(month: Month)
    @Delete abstract suspend fun delete(entry: Entry)
    @Upsert abstract suspend fun save(correction: Correction)

    /** Does nothing if the item was renamed or sorted by hand in the meantime. */
    @Query("UPDATE entries SET category = :category WHERE id = :id AND title = :title AND category IS NULL")
    abstract suspend fun fillCategory(id: Long, title: String, category: String)

    @Query("UPDATE entries SET category = :category WHERE id IN (:ids)")
    abstract suspend fun setCategory(ids: List<Long>, category: String)

    @Query("UPDATE entries SET monthId = :to WHERE monthId = :from")
    protected abstract suspend fun moveEntries(from: Long, to: Long)

    @Query("UPDATE entries SET monthId = :to WHERE monthId = :from AND at >= :since")
    protected abstract suspend fun moveEntriesSince(from: Long, to: Long, since: Long)

    @Query("DELETE FROM months WHERE id = :id")
    protected abstract suspend fun deleteMonth(id: Long)

    @Query("UPDATE months SET endedAt = :at WHERE id = :id")
    protected abstract suspend fun setEnd(id: Long, at: Long?)

    /** Ends the running month, if any, and starts the next at [at], which takes anything already added since then. */
    @Transaction
    open suspend fun startMonth(salaryMinor: Long, at: Long): StartedMonth {
        val previous = openMonth()
        val id = insert(Month(startedAt = at, salaryMinor = salaryMinor))
        previous?.let { setEnd(it.id, at); moveEntriesSince(it.id, id, at) }
        return StartedMonth(id, previous?.id)
    }

    @Transaction
    open suspend fun undoStart(started: StartedMonth) {
        val previous = started.previousId ?: return
        moveEntries(from = started.id, to = previous)
        deleteMonth(started.id)
        setEnd(previous, null)
    }
}

data class StartedMonth(val id: Long, val previousId: Long?)

@Database(entities = [Month::class, Entry::class, Correction::class], version = 1)
abstract class DropDatabase : RoomDatabase() {
    abstract fun dao(): DropDao

    companion object {
        fun open(context: Context) =
            Room.databaseBuilder(context, DropDatabase::class.java, "drop.db").build()
    }
}
