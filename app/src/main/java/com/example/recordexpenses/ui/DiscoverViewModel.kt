package com.example.recordexpenses.ui

import androidx.lifecycle.ViewModel
import com.example.recordexpenses.JournalRepository
import com.example.recordexpenses.model.Journal
import com.example.recordexpenses.model.JournalImage
import java.util.function.Consumer

class DiscoverBundle(
    val diary: List<Journal>,
    val inspirations: List<Journal>,
    val images: Map<Long, List<JournalImage>>
)

class DiscoverViewModel(private val repository: JournalRepository) : ViewModel() {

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
                repository.listInspirationMessages()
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
        launchIo(onError, {
            repository.saveDiaryEntryToday("", content, imageUris.toList())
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

    fun loadImages(
        journalId: Long,
        onLoaded: Consumer<List<JournalImage>>,
        onError: Consumer<Throwable>
    ) {
        launchIo(onError, { repository.listImages(journalId) }) { onLoaded.accept(it) }
    }

    private fun buildImageMap(
        first: List<Journal>,
        second: List<Journal>
    ): Map<Long, List<JournalImage>> {
        val imageMap = HashMap<Long, List<JournalImage>>()
        for (journal in first) {
            imageMap[journal.id] = repository.listImages(journal.id)
        }
        for (journal in second) {
            imageMap[journal.id] = repository.listImages(journal.id)
        }
        return imageMap
    }
}
