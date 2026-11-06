package com.example.recordexpenses

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.fragment.app.Fragment
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import com.example.recordexpenses.model.Journal
import com.example.recordexpenses.model.JournalImage
import com.example.recordexpenses.ui.DiscoverViewModel
import com.example.recordexpenses.ui.discover.DayStripItem
import com.example.recordexpenses.ui.discover.DiscoverItem
import com.example.recordexpenses.ui.discover.DiscoverScreen
import com.example.recordexpenses.ui.discover.DiscoverTab
import com.example.recordexpenses.ui.discover.JournalDetailUi
import com.example.recordexpenses.ui.discover.SearchResultsUi
import com.example.recordexpenses.ui.discover.extractDay
import com.example.recordexpenses.ui.discover.safeText
import com.example.recordexpenses.ui.theme.RecordExpensesTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TreeMap

/** 发现 tab（Compose 迁移版）：支持心情标签选择、图文手帐、灵感流、可展开月/周日历网格及手帐编辑/删除闭环。 */
class DiscoverFragment : Fragment() {

    private var viewModel: DiscoverViewModel? = null
    private var imagePickerLauncher: ActivityResultLauncher<String>? = null

    private var currentTab by mutableStateOf(DiscoverTab.ALL)
    private var mondayFirst by mutableStateOf(false)
    private var selectedDayFilter by mutableStateOf<Int?>(null)
    private var selectedImageUris by mutableStateOf<List<String>>(emptyList())
    private var selectedMoodIndex by mutableIntStateOf(0)
    private var inputText by mutableStateOf("")
    private var sending by mutableStateOf(false)
    private var monthTitle by mutableStateOf("")
    private var currentYear by mutableIntStateOf(Calendar.getInstance().get(Calendar.YEAR))
    private var currentMonthZero by mutableIntStateOf(Calendar.getInstance().get(Calendar.MONTH))
    private var headerSubtitle by mutableStateOf("")
    private var renderItems by mutableStateOf<List<DiscoverItem>>(emptyList())
    private var dayStripItems by mutableStateOf<List<DayStripItem>>(emptyList())
    private var imagesById by mutableStateOf<Map<Long, List<JournalImage>>>(emptyMap())
    private var scrollTick by mutableStateOf(0)
    private var detail by mutableStateOf<JournalDetailUi?>(null)
    private var searchDialogVisible by mutableStateOf(false)
    private var showLastSearchEntry by mutableStateOf(false)
    private var searchResults by mutableStateOf<SearchResultsUi?>(null)

    private val diaryJournals = ArrayList<Journal>()
    private val inspirationMessages = ArrayList<Journal>()
    private var lastSearchResults: List<Journal>? = null
    private var lastSearchKeyword: String? = null
    private var monthOffset = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        imagePickerLauncher = registerForActivityResult(
                ActivityResultContracts.GetMultipleContents(), this::onImagesPicked)
    }

    override fun onCreateView(
            inflater: LayoutInflater,
            container: ViewGroup?,
            savedInstanceState: Bundle?
    ): View {
        val appContainer = (requireActivity().application as RecordExpensesApp).container
        viewModel = ViewModelProvider(this, appContainer.viewModelFactory)
                .get(DiscoverViewModel::class.java)

        return ComposeView(requireContext()).apply {
            setContent {
                RecordExpensesTheme {
                    DiscoverScreen(
                            currentTab = currentTab,
                            year = currentYear,
                            monthZero = currentMonthZero,
                            monthTitle = monthTitle,
                            headerSubtitle = headerSubtitle,
                            mondayFirst = mondayFirst,
                            items = renderItems,
                            imagesById = imagesById,
                            dayStripItems = dayStripItems,
                            selectedDayFilter = selectedDayFilter,
                            selectedImageUris = selectedImageUris,
                            selectedMood = MOOD_OPTIONS[selectedMoodIndex],
                            inputText = inputText,
                            sending = sending,
                            scrollTick = scrollTick,
                            detail = detail,
                            searchDialogVisible = searchDialogVisible,
                            showLastSearchEntry = showLastSearchEntry,
                            searchResults = searchResults,
                            onTabSelected = ::switchTab,
                            onPrevMonth = {
                                monthOffset--
                                selectedDayFilter = null
                                loadCurrentTabData()
                            },
                            onNextMonth = {
                                monthOffset++
                                selectedDayFilter = null
                                loadCurrentTabData()
                            },
                            onToggleWeekStart = {
                                mondayFirst = !mondayFirst
                                if (currentTab != DiscoverTab.INSPIRE) {
                                    loadDiaryJournals()
                                }
                            },
                            onDaySelected = ::selectDay,
                            onCycleMood = {
                                selectedMoodIndex = (selectedMoodIndex + 1) % MOOD_OPTIONS.size
                            },
                            onPickImages = {
                                RecordExpensesApp.suppressNextForegroundLock(requireContext())
                                imagePickerLauncher?.launch("image/*")
                            },
                            onInputChange = { inputText = it },
                            onSend = ::sendInlineJournal,
                            onRemoveSelectedImage = { index ->
                                selectedImageUris = selectedImageUris
                                        .toMutableList()
                                        .apply { removeAt(index) }
                            },
                            onOpenDetail = ::showDetail,
                            onDismissDetail = { detail = null },
                            onUpdateJournal = ::updateJournalEntry,
                            onDeleteJournal = ::deleteJournalEntry,
                            onOpenFullscreen = ::openFullscreen,
                            onOpenSearch = {
                                showLastSearchEntry = !lastSearchResults.isNullOrEmpty()
                                searchDialogVisible = true
                            },
                            onDismissSearch = { searchDialogVisible = false },
                            onSearchConfirm = ::performSearch,
                            onShowLastSearch = {
                                searchDialogVisible = false
                                presentSearchResults(lastSearchKeyword, lastSearchResults)
                            },
                            onDismissSearchResults = { searchResults = null },
                            onOpenSearchResult = { journal ->
                                searchResults = null
                                showDetail(journal)
                            },
                            onOpenSettings = {
                                startActivity(Intent(requireContext(), SettingsActivity::class.java))
                            }
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        loadCurrentTabData()
    }

    private fun resolvedMonth(): Calendar = Calendar.getInstance().apply {
        set(Calendar.DAY_OF_MONTH, 1)
        add(Calendar.MONTH, monthOffset)
    }

    private fun loadCurrentTabData() {
        when (currentTab) {
            DiscoverTab.INSPIRE -> loadInspirationMessages()
            DiscoverTab.ALL -> loadDiaryAndInspiration()
            DiscoverTab.DIARY -> loadDiaryJournals()
        }
    }

    private fun loadDiaryAndInspiration() {
        val month = resolvedMonth()
        val year = month.get(Calendar.YEAR)
        val monthZero = month.get(Calendar.MONTH)
        val title = SimpleDateFormat("yyyy/MM", Locale.getDefault()).format(month.time)

        viewModel?.loadMonth(year, monthZero, true, { bundle ->
            if (!isAdded) {
                return@loadMonth
            }
            currentYear = year
            currentMonthZero = monthZero
            monthTitle = title
            diaryJournals.clear()
            diaryJournals.addAll(bundle.diary)
            inspirationMessages.clear()
            inspirationMessages.addAll(bundle.inspirations)
            imagesById = bundle.images
            rebuildDayStrip(bundle.diary, bundle.images)
            refreshJournalList()
        }, ::onLoadFailed)
    }

    private fun loadDiaryJournals() {
        val month = resolvedMonth()
        val year = month.get(Calendar.YEAR)
        val monthZero = month.get(Calendar.MONTH)
        val title = SimpleDateFormat("yyyy/MM", Locale.getDefault()).format(month.time)

        viewModel?.loadMonth(year, monthZero, false, { bundle ->
            if (!isAdded) {
                return@loadMonth
            }
            currentYear = year
            currentMonthZero = monthZero
            monthTitle = title
            diaryJournals.clear()
            diaryJournals.addAll(bundle.diary)
            imagesById = bundle.images
            rebuildDayStrip(bundle.diary, bundle.images)
            refreshJournalList()
        }, ::onLoadFailed)
    }

    private fun loadInspirationMessages() {
        viewModel?.loadInspiration({ bundle ->
            if (!isAdded) {
                return@loadInspiration
            }
            inspirationMessages.clear()
            inspirationMessages.addAll(bundle.inspirations)
            imagesById = bundle.images
            refreshJournalList()
            scrollTick++
        }, ::onLoadFailed)
    }

    private fun onLoadFailed(error: Throwable) {
        Log.e(TAG, "loadDiscover failed", error)
        if (isAdded) {
            Toast.makeText(requireContext(), "加载失败，请重试", Toast.LENGTH_SHORT).show()
        }
    }

    private fun rebuildDayStrip(loaded: List<Journal>, imageMap: Map<Long, List<JournalImage>>) {
        val ordered = TreeMap<Int, DayStripItem>()
        for (journal in loaded) {
            val day = extractDay(journal.journalDate)
            if (day <= 0 || ordered.containsKey(day)) {
                continue
            }
            val images = imageMap[journal.id]
            val moodRaw = safeText(journal.mood).trim()
            val moodEmoji = if (moodRaw.isNotEmpty()) {
                moodRaw.split(" ").firstOrNull()?.takeIf { it.isNotEmpty() } ?: "●"
            } else {
                "●"
            }
            ordered[day] = DayStripItem(
                day = day,
                label = day.toString(),
                thumbUri = images?.firstOrNull()?.uri,
                moodEmoji = moodEmoji,
                hasImages = !images.isNullOrEmpty()
            )
        }
        dayStripItems = ordered.values.toList()
        if (selectedDayFilter != null && dayStripItems.none { it.day == selectedDayFilter }) {
            selectedDayFilter = null
        }
    }

    private fun refreshJournalList() {
        val displayed = ArrayList<Journal>()
        val filter = selectedDayFilter
        when (currentTab) {
            DiscoverTab.INSPIRE -> displayed.addAll(inspirationMessages)
            DiscoverTab.DIARY -> for (journal in diaryJournals) {
                if (filter != null && extractDay(journal.journalDate) != filter) {
                    continue
                }
                displayed.add(journal)
            }
            else -> {
                for (journal in diaryJournals) {
                    if (filter != null && extractDay(journal.journalDate) != filter) {
                        continue
                    }
                    displayed.add(journal)
                }
                for (journal in inspirationMessages) {
                    if (filter != null && extractDay(journal.journalDate) != filter) {
                        continue
                    }
                    displayed.add(journal)
                }
                displayed.sortWith(compareByDescending { safeText(it.updatedAt) })
            }
        }
        renderItems = buildRenderItems(displayed)
        refreshHeaderSubtitle(displayed)
    }

    private fun buildRenderItems(displayed: List<Journal>): List<DiscoverItem> {
        val items = ArrayList<DiscoverItem>(displayed.size + 4)
        var lastInspirationDate: String? = null
        for (journal in displayed) {
            if (Journal.KIND_INSPIRATION == journal.kind) {
                val date = safeText(journal.journalDate)
                if (date != lastInspirationDate) {
                    items.add(DiscoverItem.Separator(date))
                    lastInspirationDate = date
                }
            }
            items.add(DiscoverItem.Entry(journal))
        }
        return items
    }

    private fun refreshHeaderSubtitle(displayed: List<Journal>) {
        if (!isAdded) {
            return
        }
        val fallback = getString(R.string.discover_header_subtitle)
        if (displayed.isEmpty()) {
            headerSubtitle = fallback
            return
        }
        val candidate = if (currentTab == DiscoverTab.INSPIRE) {
            displayed[displayed.size - 1]
        } else {
            displayed[0]
        }
        var latest = safeText(candidate.content).replace('\n', ' ').trim()
        if (latest.isEmpty()) {
            headerSubtitle = fallback
            return
        }
        if (latest.length > 28) {
            latest = latest.take(28) + "..."
        }
        headerSubtitle = latest
    }

    private fun switchTab(tab: DiscoverTab) {
        if (currentTab == tab) {
            return
        }
        currentTab = tab
        loadCurrentTabData()
    }

    private fun selectDay(day: Int) {
        selectedDayFilter = if (selectedDayFilter == day) null else day
        refreshJournalList()
    }

    private fun onImagesPicked(uris: List<Uri>) {
        val appContext = requireContext().applicationContext
        viewLifecycleOwner.lifecycleScope.launch(Dispatchers.IO) {
            val persisted = uris.take(9).mapNotNull { LocalImageStore.persist(appContext, it) }
            withContext(Dispatchers.Main) {
                if (persisted.isNotEmpty()) {
                    selectedImageUris = persisted
                }
            }
        }
    }

    private fun sendInlineJournal() {
        val content = inputText.trim()
        if (currentTab == DiscoverTab.INSPIRE) {
            saveInspiration(content)
        } else {
            saveDiary(content)
        }
    }

    private fun saveDiary(content: String) {
        if (content.isEmpty()) {
            toast(R.string.journal_content_empty)
            return
        }
        sending = true
        val mood = MOOD_OPTIONS[selectedMoodIndex]
        viewModel?.saveDiary(mood, content, selectedImageUris, {
            if (isAdded) {
                finishSendAndReload(false)
            }
        }, { error -> onJournalSaveFailed(error, "saveDiary") })
    }

    private fun saveInspiration(content: String) {
        if (content.isEmpty() && selectedImageUris.isEmpty()) {
            toast(R.string.journal_content_empty)
            return
        }
        sending = true
        viewModel?.saveInspiration(content, selectedImageUris, {
            if (isAdded) {
                finishSendAndReload(true)
            }
        }, { error -> onJournalSaveFailed(error, "saveInspiration") })
    }

    private fun onJournalSaveFailed(error: Throwable, action: String) {
        Log.e(TAG, "$action failed", error)
        if (isAdded) {
            sending = false
            Toast.makeText(requireContext(), "保存失败，请重试", Toast.LENGTH_SHORT).show()
        }
    }

    private fun finishSendAndReload(scrollBottom: Boolean) {
        sending = false
        toast(R.string.journal_add_success)
        selectedDayFilter = null
        selectedImageUris = emptyList()
        inputText = ""
        loadCurrentTabData()
        if (scrollBottom) {
            scrollTick++
        }
    }

    private fun updateJournalEntry(journalId: Long, mood: String, content: String) {
        detail = null
        viewModel?.updateJournal(journalId, mood, content, {
            if (isAdded) {
                Toast.makeText(requireContext(), "手帐已更新", Toast.LENGTH_SHORT).show()
                loadCurrentTabData()
            }
        }, { error ->
            Log.e(TAG, "updateJournal failed", error)
            if (isAdded) {
                Toast.makeText(requireContext(), "更新失败，请重试", Toast.LENGTH_SHORT).show()
            }
        })
    }

    private fun deleteJournalEntry(journalId: Long) {
        detail = null
        viewModel?.deleteJournal(journalId, {
            if (isAdded) {
                Toast.makeText(requireContext(), "手帐已删除", Toast.LENGTH_SHORT).show()
                loadCurrentTabData()
            }
        }, { error ->
            Log.e(TAG, "deleteJournal failed", error)
            if (isAdded) {
                Toast.makeText(requireContext(), "删除失败，请重试", Toast.LENGTH_SHORT).show()
            }
        })
    }

    private fun showDetail(journal: Journal) {
        detail = JournalDetailUi(journal, emptyList(), null)
        val journalDate = safeText(journal.journalDate)
        if (journalDate.isNotEmpty()) {
            viewModel?.loadDailySummary(journalDate, { summary ->
                if (isAdded) {
                    detail = detail
                            ?.takeIf { it.journal.id == journal.id }
                            ?.copy(summary = summary)
                }
            }, { error -> Log.e(TAG, "loadDailySummary failed", error) })
        }
        viewModel?.loadImages(journal.id, { images ->
            if (isAdded) {
                detail = detail
                        ?.takeIf { it.journal.id == journal.id }
                        ?.copy(images = images)
            }
        }, { error ->
            Log.e(TAG, "loadImages failed", error)
            if (isAdded) {
                Toast.makeText(requireContext(), "图片加载失败", Toast.LENGTH_SHORT).show()
            }
        })
    }

    private fun openFullscreen(uris: List<String>, index: Int) {
        val intent = Intent(requireContext(), FullscreenImageActivity::class.java)
        intent.putStringArrayListExtra(FullscreenImageActivity.EXTRA_URIS, ArrayList(uris))
        intent.putExtra(FullscreenImageActivity.EXTRA_INDEX, index)
        startActivity(intent)
    }

    private fun performSearch(keyword: String) {
        searchDialogVisible = false
        if (keyword.isEmpty()) {
            return
        }
        viewModel?.searchJournals(keyword, { bundle ->
            if (!isAdded) {
                return@searchJournals
            }
            lastSearchKeyword = keyword
            lastSearchResults = bundle.inspirations
            presentSearchResults(keyword, bundle.inspirations)
        }, ::onLoadFailed)
    }

    private fun presentSearchResults(keyword: String?, hits: List<Journal>?) {
        if (!isAdded) {
            return
        }
        if (hits.isNullOrEmpty()) {
            Toast.makeText(requireContext(),
                    getString(R.string.discover_search_no_result, keyword ?: ""),
                    Toast.LENGTH_SHORT).show()
            return
        }
        searchResults = SearchResultsUi(keyword ?: "", hits)
    }

    private fun toast(resId: Int) {
        if (isAdded) {
            Toast.makeText(requireContext(), resId, Toast.LENGTH_SHORT).show()
        }
    }

    companion object {
        private const val TAG = "DiscoverFragment"
        /** PRD §5.5.2 心情标签（开心/平静/兴奋/疲惫/焦虑）。 */
        val MOOD_OPTIONS = listOf(
            "😊 开心",
            "😌 平静",
            "🤩 兴奋",
            "😴 疲惫",
            "😟 焦虑"
        )
    }
}
