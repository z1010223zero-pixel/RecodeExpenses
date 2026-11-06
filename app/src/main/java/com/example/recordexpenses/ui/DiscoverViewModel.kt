package com.example.recordexpenses.ui

import androidx.lifecycle.ViewModel
import com.example.recordexpenses.ExpenseRepository
import com.example.recordexpenses.JournalRepository
import com.example.recordexpenses.model.Journal
import com.example.recordexpenses.model.JournalImage
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.function.Consumer

class DiscoverBundle(
    val diary: List<Journal>,
    val inspirations: List<Journal>,
    val images: Map<Long, List<JournalImage>>
)

/** 手帐详情弹窗的当日收支摘要（PRD §5.5.5.3）。 */
class DailySummary(val income: Double, val expense: Double)

class DiscoverViewModel(
    private val repository: JournalRepository,
    private val expenseRepository: ExpenseRepository
) : ViewModel() {

    fun loadMonth(
        year: Int,
        month: Int,
        withInspiration: Boolean,
        onLoaded: Consumer<DiscoverBundle>,
        onError: Consumer<Throwable>
    ) {
        launchIo(onError, {
            val diary = repository.listMonth(year, month, Journal.KIND_DIARY)
            val inspirations = if (withInspiration) {
                repository.listInspirationMessagesByMonth(year, month)
            } else {
                emptyList()
            }
            DiscoverBundle(diary, inspirations, buildImageMap(diary, inspirations))
        }) { onLoaded.accept(it) }
    }

    fun loadInspiration(onLoaded: Consumer<DiscoverBundle>, onError: Consumer<Throwable>) {
        launchIo(onError, {
            val inspirations = repository.listInspirationMessages()
            DiscoverBundle(emptyList(), inspirations, buildImageMap(emptyList(), inspirations))
        }) { onLoaded.accept(it) }
    }

    fun saveDiary(
        content: String,
        imageUris: List<String>,
        onDone: Runnable,
        onError: Consumer<Throwable>
    ) {
        saveDiary("", content, imageUris, onDone, onError)
    }

    fun saveDiary(
        mood: String,
        content: String,
        imageUris: List<String>,
        onDone: Runnable,
        onError: Consumer<Throwable>
    ) {
        launchIo(onError, {
            repository.saveDiaryEntryToday(mood, content, imageUris.toList())
        }) { onDone.run() }
    }

    fun saveInspiration(
        content: String,
        imageUris: List<String>,
        onDone: Runnable,
        onError: Consumer<Throwable>
    ) {
        launchIo(onError, {
            repository.saveInspirationMessage(content, imageUris.toList())
        }) { onDone.run() }
    }

    fun updateJournal(
        journalId: Long,
        mood: String,
        content: String,
        onDone: Runnable,
        onError: Consumer<Throwable>
    ) {
        launchIo(onError, {
            repository.updateJournalEntry(journalId, mood, content)
        }) { onDone.run() }
    }

    fun deleteJournal(
        journalId: Long,
        onDone: Runnable,
        onError: Consumer<Throwable>
    ) {
        launchIo(onError, {
            repository.deleteJournalEntry(journalId)
        }) { onDone.run() }
    }

    fun loadImages(
        journalId: Long,
        onLoaded: Consumer<List<JournalImage>>,
        onError: Consumer<Throwable>
    ) {
        launchIo(onError, { repository.listImages(journalId) }) { onLoaded.accept(it) }
    }

    /** 手帐内容关键字搜索（日记 + 灵感），结果附带图片映射。 */
    fun searchJournals(keyword: String, onResult: Consumer<DiscoverBundle>, onError: Consumer<Throwable>) {
        launchIo(onError, {
            val hits = repository.searchJournals(keyword)
            DiscoverBundle(emptyList(), hits, buildImageMap(emptyList(), hits))
        }) { onResult.accept(it) }
    }

    fun loadDailySummary(journalDate: String, onResult: Consumer<DailySummary>, onError: Consumer<Throwable>) {
        launchIo(onError, {
            val dayFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            val parsed = dayFormat.parse(journalDate) ?: throw IllegalArgumentException("bad journalDate")
            val dayStart = Calendar.getInstance().apply {
                time = parsed
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            val dayEnd = (dayStart.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, 1) }
            val ledgerId = expenseRepository.resolveActiveLedgerId()
            val totals = expenseRepository.getDailyIncomeExpense(ledgerId, dayStart.time, dayEnd.time)
            DailySummary(totals[0], totals[1])
        }) { onResult.accept(it) }
    }

    private fun buildImageMap(
        first: List<Journal>,
        second: List<Journal>
    ): Map<Long, List<JournalImage>> {
        val ids = LinkedHashSet<Long>()
        for (journal in first) {
            ids.add(journal.id)
        }
        for (journal in second) {
            ids.add(journal.id)
        }
        return repository.listImagesByJournalIds(ids.toList())
    }
}
