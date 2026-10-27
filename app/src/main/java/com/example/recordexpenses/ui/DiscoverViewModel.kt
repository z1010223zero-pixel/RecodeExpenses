package com.example.recordexpenses.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.recordexpenses.JournalRepository
import com.example.recordexpenses.model.Journal
import com.example.recordexpenses.model.JournalImage
import java.util.function.Consumer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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
        onLoaded: Consumer<DiscoverBundle>
    ) {
        viewModelScope.launch {
            val bundle = withContext(Dispatchers.IO) {
                val diary = repository.listMonth(year, month, Journal.KIND_DIARY)
                val inspirations = if (withInspiration) {
                    repository.listInspirationMessages()
                } else {
                    emptyList()
                }
                DiscoverBundle(diary, inspirations, buildImageMap(diary, inspirations))
            }
            onLoaded.accept(bundle)
        }
    }

    fun loadInspiration(onLoaded: Consumer<DiscoverBundle>) {
        viewModelScope.launch {
            val bundle = withContext(Dispatchers.IO) {
                val inspirations = repository.listInspirationMessages()
                DiscoverBundle(emptyList(), inspirations, buildImageMap(emptyList(), inspirations))
            }
            onLoaded.accept(bundle)
        }
    }

    fun saveDiary(content: String, imageUris: List<String>, onDone: Runnable) {
        viewModelScope.launch {
            val uris = imageUris.toList()
            withContext(Dispatchers.IO) { repository.saveDiaryEntryToday("", content, uris) }
            onDone.run()
        }
    }

    fun saveInspiration(content: String, imageUris: List<String>, onDone: Runnable) {
        viewModelScope.launch {
            val uris = imageUris.toList()
            withContext(Dispatchers.IO) { repository.saveInspirationMessage(content, uris) }
            onDone.run()
        }
    }

    fun loadImages(journalId: Long, onLoaded: Consumer<List<JournalImage>>) {
        viewModelScope.launch {
            val images = withContext(Dispatchers.IO) { repository.listImages(journalId) }
            onLoaded.accept(images)
        }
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
