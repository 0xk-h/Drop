package com.drop.expenses

import android.app.Application
import android.content.Context
import android.util.Log
import androidx.core.content.edit
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.drop.expenses.data.*
import com.drop.expenses.sort.*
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

    fun addExpense(title: String, amountMinor: Long) = io {
        val month = dao.openMonth() ?: return@io
        dao.insert(Entry(monthId = month.id, title = title.trim(), amountMinor = amountMinor, isIncome = false, at = now()))
        sortPending()
    }

    fun addIncome(person: String, amountMinor: Long) = io {
        val month = dao.openMonth() ?: return@io
        dao.insert(Entry(monthId = month.id, title = person.trim(), amountMinor = amountMinor, isIncome = true, at = now()))
    }

    fun startMonth(salaryMinor: Long) = io {
        val started = dao.startMonth(salaryMinor, now())
        if (started.previousId != null) {
            noticeChannel.send(Notice("New month started") { io { dao.undoStart(started) } })
        }
    }

    fun setSalary(month: Month, salaryMinor: Long) = io { dao.update(month.copy(salaryMinor = salaryMinor)) }

    /** [category] is the group you picked, or null if you left it alone. */
    fun edit(entry: Entry, title: String, amountMinor: Long, category: Category?) = io {
        val renamed = normalize(title) != normalize(entry.title)
        dao.update(
            entry.copy(
                title = title.trim(),
                amountMinor = amountMinor,
                category = if (entry.isIncome || (renamed && category == null)) null else category?.name ?: entry.category,
            ),
        )
        if (category != null && !entry.isIncome) learn(title, category)
        sortPending()
    }

    fun delete(entry: Entry) = io {
        dao.delete(entry)
        noticeChannel.send(Notice("Deleted ${entry.title}") { io { dao.insert(entry); sortPending() } })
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

    private fun localCurrency() =
        runCatching { Currency.getInstance(Locale.getDefault()).currencyCode }.getOrNull() ?: "USD"
}
