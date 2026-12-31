package com.drop.expenses

import android.app.Application
import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.core.content.edit
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.drop.expenses.data.*
import com.drop.expenses.sort.*
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.Currency
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class UiState(
    val loaded: Boolean = false,
    /** Oldest first; the last one is running. */
    val months: List<MonthSummary> = emptyList(),
    /** Everyone you've received money from, most recent first. */
    val people: List<String> = emptyList(),
    val money: MoneyFormat = MoneyFormat("USD"),
) {
    val current get() = months.lastOrNull()
}

data class Notice(val text: String, val undo: (() -> Unit)? = null)

/** A file that's been read and is waiting for your go-ahead. */
data class PendingImport(val file: Backup, val plan: ImportPlan)

/** Far more than a lifetime of expenses. */
private const val MAX_FILE = 20_000_000

class DropViewModel(app: Application) : AndroidViewModel(app) {
    private val dao = (app as DropApp).dao
    private val prefs = app.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val currency = MutableStateFlow(prefs.getString("currency", null) ?: localCurrency())

    val state: StateFlow<UiState> = combine(dao.months(), dao.entries(), currency) { months, entries, code ->
        UiState(
            loaded = true,
            months = summarize(months, entries),
            people = entries.filter { it.isIncome }.map { it.title }.distinctBy { it.lowercase() },
            money = MoneyFormat(code),
        )
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.Eagerly, UiState())

    private val noticeChannel = Channel<Notice>(Channel.BUFFERED)
    val notices = noticeChannel.receiveAsFlow()

    /** Takes a moment to load, so expenses are saved first and sorted when it's ready. */
    private val meaning = viewModelScope.async(Dispatchers.Default) {
        try {
            val assets = app.assets
            val model = assets.open("minilm/model.onnx").use { it.readBytes() }
            val vocabulary = assets.open("minilm/vocab.txt").bufferedReader().use { it.readLines() }
            MeaningMatcher(MiniLm(model, vocabulary), StarterList.training)
        } catch (e: Exception) {
            Log.e("Drop", "MiniLM didn't load; sorting without it", e)
            null
        } catch (e: LinkageError) {
            Log.e("Drop", "MiniLM isn't supported on this device; sorting without it", e)
            null
        }
    }
    private val sorting = Mutex()

    init {
        sortPending() // anything left over if the app was closed mid-sort
    }

    /** A null [date] is today. */
    fun addExpense(title: String, amountMinor: Long, date: LocalDate? = null) = io {
        add(title, amountMinor, isIncome = false, date)
        sortPending()
    }

    fun addIncome(person: String, amountMinor: Long, date: LocalDate? = null) = io { add(person, amountMinor, isIncome = true, date) }

    private suspend fun add(title: String, amountMinor: Long, isIncome: Boolean, date: LocalDate?) {
        val months = dao.allMonths().ifEmpty { return }
        val (month, at) = months.place(date ?: LocalDate.now(), LocalTime.now(), zone)
        dao.insert(Entry(monthId = month.id, title = title.trim(), amountMinor = amountMinor, isIncome = isIncome, at = at))
    }

    fun startMonth(salaryMinor: Long, date: LocalDate? = null) = io {
        val at = if (date == null || date >= LocalDate.now()) now() else millisAt(date, LocalTime.MIN, zone)
        val started = dao.startMonth(salaryMinor, at)
        if (started.previousId != null) {
            noticeChannel.send(Notice("New month started") { io { dao.undoStart(started) } })
        }
    }

    fun setSalary(month: Month, salaryMinor: Long) = io { dao.update(month.copy(salaryMinor = salaryMinor)) }

    /** [category] and [date] are what you picked, or null if you left them alone. */
    fun edit(entry: Entry, title: String, amountMinor: Long, category: Category?, date: LocalDate? = null) = io {
        val moved = date?.takeIf { it != dateAt(entry.at, zone) }
            ?.let { dao.allMonths().place(it, Instant.ofEpochMilli(entry.at).atZone(zone).toLocalTime(), zone) }
        val renamed = normalize(title) != normalize(entry.title)
        dao.update(
            entry.copy(
                title = title.trim(),
                amountMinor = amountMinor,
                monthId = moved?.first?.id ?: entry.monthId,
                at = moved?.second ?: entry.at,
                category = if (entry.isIncome || (renamed && category == null)) null else category?.name ?: entry.category,
            ),
        )
        if (category != null && !entry.isIncome) learn(title, category)
        sortPending()
    }

    fun delete(entry: Entry) = io {
        dao.delete(entry)
        noticeChannel.send(Notice("Deleted ${entry.title}") {
            io {
                // Its month may be gone if you undid a salary in between.
                val month = dao.allMonths().monthAt(entry.at) ?: return@io
                dao.insert(entry.copy(monthId = month.id))
                sortPending()
            }
        })
    }

    private val pendingImport = MutableStateFlow<PendingImport?>(null)
    val importing: StateFlow<PendingImport?> = pendingImport

    fun export(to: Uri) = io {
        val saved = runCatching {
            val backup = dao.backup(currency.value)
            // "wt" also clears a longer file that's being replaced.
            getApplication<Application>().contentResolver.openOutputStream(to, "wt")!!.use { it.write(writeCsv(backup, zone).toByteArray()) }
            backup.entries.size
        }.onFailure { Log.e("Drop", "Export failed", it) }
        noticeChannel.send(Notice(saved.fold({ if (it == 1) "Exported 1 entry" else "Exported $it entries" }, { "Couldn't save the file" })))
    }

    fun readImport(from: Uri) = io {
        try {
            val bytes = getApplication<Application>().contentResolver.openInputStream(from)!!.use { input ->
                val out = java.io.ByteArrayOutputStream()
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    out.write(buffer, 0, n)
                    if (out.size() > MAX_FILE) throw BadFile("That file is too big to be a Drop export.")
                }
                out.toByteArray()
            }
            val file = readCsv(bytes.toString(Charsets.UTF_8), now(), zone)
            val plan = planImport(file, dao.allMonths(), dao.allEntries(), dao.corrections(), zone)
            if (plan.isEmpty) noticeChannel.send(Notice(if (plan.alreadyHere > 0) "Everything in that file is already here" else "That file has nothing in it"))
            else pendingImport.value = PendingImport(file, plan)
        } catch (e: BadFile) {
            noticeChannel.send(Notice(e.message!!))
        } catch (e: Exception) {
            Log.e("Drop", "Import failed", e)
            noticeChannel.send(Notice("Couldn't open that file"))
        }
    }

    fun cancelImport() { pendingImport.value = null }

    fun confirmImport() {
        val pending = pendingImport.value ?: return
        pendingImport.value = null
        io {
            val fresh = dao.allMonths().isEmpty()
            val plan = dao.merge(pending.file, zone)
            if (fresh) pending.file.currency?.let(::setCurrency)
            noticeChannel.send(Notice(if (plan.entries.size == 1) "Imported 1 entry" else "Imported ${plan.entries.size} entries"))
            sortPending()
        }
    }

    fun setCurrency(code: String) {
        prefs.edit { putString("currency", code) }
        currency.value = code
    }

    /** Remembers the choice and moves every other expense with the same name. */
    private suspend fun learn(title: String, category: Category) {
        val key = normalize(title)
        if (key.isEmpty()) return
        dao.save(Correction(key, category.name, now()))
        val same = dao.expenses().filter { normalize(it.title) == key }.map { it.id }
        same.chunked(500).forEach { dao.setCategory(it, category.name) }
    }

    private fun sortPending() {
        viewModelScope.launch(Dispatchers.Default) {
            sorting.withLock {
                val pending = dao.unsorted()
                if (pending.isEmpty()) return@withLock
                val matcher = meaning.await()
                val sorter = Sorter(dao.corrections().map { it.text to Category.of(it.category) }, matcher)
                pending.forEach { dao.fillCategory(it.id, it.title, sorter.sort(it.title).category.name) }
            }
        }
    }

    private fun io(block: suspend CoroutineScope.() -> Unit) {
        viewModelScope.launch(Dispatchers.IO, block = block)
    }

    private fun now() = System.currentTimeMillis()
    private val zone get() = ZoneId.systemDefault()

    private fun localCurrency() =
        runCatching { Currency.getInstance(Locale.getDefault()).currencyCode }.getOrNull() ?: "USD"
}
