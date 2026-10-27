package com.example.recordexpenses;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.text.TextUtils;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.BaseAdapter;
import android.widget.GridView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;

import com.example.recordexpenses.model.Journal;
import com.example.recordexpenses.model.JournalImage;
import com.example.recordexpenses.ui.DiscoverViewModel;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

public class DiscoverFragment extends Fragment {

    private static final String TAG = "DiscoverFragment";

    private enum DiscoverTab {
        ALL,
        INSPIRE,
        DIARY
    }

    private DiscoverViewModel viewModel;
    private final List<Journal> diaryJournals = new ArrayList<>();
    private final List<Journal> inspirationMessages = new ArrayList<>();
    private final List<Journal> displayedJournals = new ArrayList<>();
    private final List<Object> renderItems = new ArrayList<>();
    private final Map<Long, List<JournalImage>> journalImagesById = new HashMap<>();
    private final List<DayStripItem> dayStripItems = new ArrayList<>();
    private JournalMessageAdapter journalAdapter;
    private ActivityResultLauncher<String> imagePickerLauncher;
    private final List<String> selectedImageUris = new ArrayList<>();
    private Integer selectedDayFilter;
    private int monthOffset = 0;
    private boolean mondayFirst = false;
    private TextView tvMonthTitle;
    private TextView btnWeekStart;
    private TextView tvHeaderSubtitle;
    private LinearLayout dayStripContainer;
    private TextView tabAll;
    private TextView tabInspire;
    private TextView tabDiary;
    private ImageView btnSendJournal;
    private android.widget.EditText etJournalInput;
    private LinearLayout selectedImagesContainer;
    private View selectedImagesScroller;
    private ListView listView;
    private DiscoverTab currentTab = DiscoverTab.ALL;
    private List<Journal> lastSearchResults;
    private String lastSearchKeyword;

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        imagePickerLauncher = registerForActivityResult(new ActivityResultContracts.GetMultipleContents(), this::onImagesPicked);
    }

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_discover, container, false);
        AppContainer appContainer = ((RecordExpensesApp) requireActivity().getApplication()).getContainer();
        viewModel = new ViewModelProvider(this, appContainer.getViewModelFactory())
                .get(DiscoverViewModel.class);

        listView = view.findViewById(R.id.lv_journals);
        tvMonthTitle = view.findViewById(R.id.tv_month_title);
        btnWeekStart = view.findViewById(R.id.btn_week_start);
        tvHeaderSubtitle = view.findViewById(R.id.tv_header_subtitle);
        dayStripContainer = view.findViewById(R.id.layout_day_strip);
        tabAll = view.findViewById(R.id.tab_all);
        tabInspire = view.findViewById(R.id.tab_inspire);
        tabDiary = view.findViewById(R.id.tab_diary);
        btnSendJournal = view.findViewById(R.id.btn_send_journal);
        etJournalInput = view.findViewById(R.id.et_journal_input);
        selectedImagesContainer = view.findViewById(R.id.layout_selected_images);
        selectedImagesScroller = view.findViewById(R.id.layout_selected_images_scroller);

        journalAdapter = new JournalMessageAdapter();
        listView.setAdapter(journalAdapter);
        listView.setEmptyView(view.findViewById(R.id.tv_journal_empty));

        view.findViewById(R.id.btn_pick_images).setOnClickListener(v -> imagePickerLauncher.launch("image/*"));
        btnSendJournal.setOnClickListener(v -> sendInlineJournal());
        etJournalInput.setOnEditorActionListener((textView, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEND) {
                sendInlineJournal();
                return true;
            }
            return false;
        });
        view.findViewById(R.id.btn_search).setOnClickListener(v -> showSearchDialog());
        view.findViewById(R.id.btn_settings).setOnClickListener(v ->
                startActivity(new Intent(requireContext(), SettingsActivity.class)));
        tabAll.setOnClickListener(v -> switchTab(DiscoverTab.ALL));
        tabInspire.setOnClickListener(v -> switchTab(DiscoverTab.INSPIRE));
        tabDiary.setOnClickListener(v -> switchTab(DiscoverTab.DIARY));
        view.findViewById(R.id.btn_prev_month).setOnClickListener(v -> {
            monthOffset--;
            selectedDayFilter = null;
            loadCurrentTabData();
        });
        view.findViewById(R.id.btn_next_month).setOnClickListener(v -> {
            monthOffset++;
            selectedDayFilter = null;
            loadCurrentTabData();
        });
        btnWeekStart.setOnClickListener(v -> {
            mondayFirst = !mondayFirst;
            btnWeekStart.setText(mondayFirst ? R.string.week_start_mon : R.string.week_start_sun);
            if (currentTab != DiscoverTab.INSPIRE) {
                loadDiaryJournals();
            }
        });
        updateTabUi();
        updateComposerUi();
        listView.setOnItemClickListener((parent, v, position, id) -> {
            if (position < 0 || position >= renderItems.size()) {
                return;
            }
            Object item = renderItems.get(position);
            if (item instanceof Journal) {
                showDetail((Journal) item);
            }
        });
        return view;
    }

    @Override
    public void onResume() {
        super.onResume();
        loadCurrentTabData();
    }

    private Calendar resolvedMonth() {
        Calendar calendar = Calendar.getInstance();
        calendar.set(Calendar.DAY_OF_MONTH, 1);
        calendar.add(Calendar.MONTH, monthOffset);
        return calendar;
    }

    private void loadCurrentTabData() {
        if (currentTab == DiscoverTab.INSPIRE) {
            loadInspirationMessages();
            return;
        }
        if (currentTab == DiscoverTab.ALL) {
            loadDiaryAndInspiration();
            return;
        }
        loadDiaryJournals();
    }

    private void loadDiaryAndInspiration() {
        Calendar month = resolvedMonth();
        int year = month.get(Calendar.YEAR);
        int monthZero = month.get(Calendar.MONTH);
        String title = new SimpleDateFormat("yyyy/MM", Locale.getDefault()).format(month.getTime());

        viewModel.loadMonth(year, monthZero, true, bundle -> {
            if (!isAdded()) {
                return;
            }
            tvMonthTitle.setText(title);
            diaryJournals.clear();
            diaryJournals.addAll(bundle.getDiary());
            inspirationMessages.clear();
            inspirationMessages.addAll(bundle.getInspirations());
            journalImagesById.clear();
            journalImagesById.putAll(bundle.getImages());
            dayStripItems.clear();
            dayStripItems.addAll(buildDayStripItems(bundle.getDiary(), bundle.getImages()));
            if (!containsSelectedDay(dayStripItems, selectedDayFilter)) {
                selectedDayFilter = null;
            }
            refreshJournalList();
            renderDayStrip();
            updateHeaderSubtitle();
            updateComposerUi();
        }, error -> onLoadFailed(error));
    }

    private void loadDiaryJournals() {
        Calendar month = resolvedMonth();
        int year = month.get(Calendar.YEAR);
        int monthZero = month.get(Calendar.MONTH);
        String title = new SimpleDateFormat("yyyy/MM", Locale.getDefault()).format(month.getTime());

        viewModel.loadMonth(year, monthZero, false, bundle -> {
            if (!isAdded()) {
                return;
            }
            tvMonthTitle.setText(title);
            diaryJournals.clear();
            diaryJournals.addAll(bundle.getDiary());
            journalImagesById.clear();
            journalImagesById.putAll(bundle.getImages());
            dayStripItems.clear();
            dayStripItems.addAll(buildDayStripItems(bundle.getDiary(), bundle.getImages()));
            if (!containsSelectedDay(dayStripItems, selectedDayFilter)) {
                selectedDayFilter = null;
            }
            refreshJournalList();
            renderDayStrip();
            updateHeaderSubtitle();
            updateComposerUi();
        }, error -> onLoadFailed(error));
    }

    private void loadInspirationMessages() {
        viewModel.loadInspiration(bundle -> {
            if (!isAdded()) {
                return;
            }
            inspirationMessages.clear();
            inspirationMessages.addAll(bundle.getInspirations());
            journalImagesById.clear();
            journalImagesById.putAll(bundle.getImages());
            refreshJournalList();
            renderDayStrip();
            updateHeaderSubtitle();
            updateComposerUi();
            scrollListToBottom();
        }, error -> onLoadFailed(error));
    }

    private void onLoadFailed(Throwable error) {
        Log.e(TAG, "loadDiscover failed", error);
        if (isAdded()) {
            Toast.makeText(requireContext(), "加载失败，请重试", Toast.LENGTH_SHORT).show();
        }
    }

    private void refreshJournalList() {
        displayedJournals.clear();
        if (currentTab == DiscoverTab.INSPIRE) {
            displayedJournals.addAll(inspirationMessages);
        } else if (currentTab == DiscoverTab.DIARY) {
            for (Journal journal : diaryJournals) {
                if (selectedDayFilter != null) {
                    int day = extractDay(journal.getJournalDate());
                    if (day != selectedDayFilter) {
                        continue;
                    }
                }
                displayedJournals.add(journal);
            }
        } else {
            displayedJournals.addAll(diaryJournals);
            displayedJournals.addAll(inspirationMessages);
            displayedJournals.sort((left, right) -> safeText(right.getUpdatedAt()).compareTo(safeText(left.getUpdatedAt())));
        }
        updateEmptyText();
        rebuildRenderItems();
        journalAdapter.notifyDataSetChanged();
    }

    /** 聊天流的时间分组（PRD §5.5.3.4）：为连续灵感消息按日期插入分隔条；日记卡片自带日期标不加。 */
    private void rebuildRenderItems() {
        renderItems.clear();
        String lastInspirationDate = null;
        for (Journal journal : displayedJournals) {
            if (Journal.KIND_INSPIRATION.equals(journal.getKind())) {
                String date = safeText(journal.getJournalDate());
                if (!date.equals(lastInspirationDate)) {
                    renderItems.add(new DateSeparator(date));
                    lastInspirationDate = date;
                }
            }
            renderItems.add(journal);
        }
    }

    private List<DayStripItem> buildDayStripItems(List<Journal> loaded, Map<Long, List<JournalImage>> imageMap) {
        TreeMap<Integer, DayStripItem> ordered = new TreeMap<>();
        for (Journal journal : loaded) {
            int day = extractDay(journal.getJournalDate());
            if (day <= 0 || ordered.containsKey(day)) {
                continue;
            }
            List<JournalImage> images = imageMap.get(journal.getId());
            String thumbUri = images == null || images.isEmpty() ? null : images.get(0).getUri();
            ordered.put(day, new DayStripItem(day, String.valueOf(day), thumbUri));
        }
        return new ArrayList<>(ordered.values());
    }

    private void renderDayStrip() {
        if (dayStripContainer == null) {
            return;
        }
        View calendarContainer = getView() == null ? null : getView().findViewById(R.id.layout_calendar_container);
        if (calendarContainer != null) {
            calendarContainer.setVisibility(currentTab == DiscoverTab.INSPIRE ? View.GONE : View.VISIBLE);
        }
        dayStripContainer.removeAllViews();
        if (currentTab == DiscoverTab.INSPIRE) {
            return;
        }
        for (DayStripItem item : dayStripItems) {
            View chipView = LayoutInflater.from(requireContext()).inflate(R.layout.item_discover_day_thumb, dayStripContainer, false);
            ImageView imageView = chipView.findViewById(R.id.iv_day_thumb);
            TextView labelView = chipView.findViewById(R.id.tv_day_thumb_label);
            labelView.setText(item.label);
            if (TextUtils.isEmpty(item.thumbUri)) {
                imageView.setImageResource(android.R.drawable.ic_menu_gallery);
                imageView.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
                imageView.setPadding(16, 16, 16, 16);
            } else {
                imageView.setPadding(0, 0, 0, 0);
                imageView.setScaleType(ImageView.ScaleType.CENTER_CROP);
                bindImageUri(imageView, item.thumbUri, android.R.drawable.ic_menu_gallery);
            }
            boolean selected = item.day == (selectedDayFilter == null ? -1 : selectedDayFilter);
            chipView.setAlpha(selected ? 1f : 0.72f);
            chipView.setScaleX(selected ? 1.04f : 1f);
            chipView.setScaleY(selected ? 1.04f : 1f);
            chipView.setOnClickListener(v -> {
                selectedDayFilter = item.day;
                refreshJournalList();
                renderDayStrip();
            });
            dayStripContainer.addView(chipView);
        }
    }

    private void onImagesPicked(List<Uri> uris) {
        if (uris == null || uris.isEmpty()) {
            return;
        }
        selectedImageUris.clear();
        for (Uri uri : uris) {
            if (uri != null) {
                selectedImageUris.add(uri.toString());
            }
        }
        updateSelectedImageCount();
    }

    private void sendInlineJournal() {
        String content = etJournalInput == null ? "" : etJournalInput.getText().toString().trim();
        if (currentTab == DiscoverTab.INSPIRE) {
            saveInspiration(content);
            return;
        }
        saveDiary(content);
    }

    private void saveDiary(String content) {
        if (content.isEmpty()) {
            Toast.makeText(requireContext(), R.string.journal_content_empty, Toast.LENGTH_SHORT).show();
            return;
        }

        setSendingState(true);

        viewModel.saveDiary(content, selectedImageUris, () -> {
            if (!isAdded()) {
                return;
            }
            finishSendAndReload(false);
        }, error -> onJournalSaveFailed(error, "saveDiary"));
    }

    private void saveInspiration(String content) {
        if (content.isEmpty() && selectedImageUris.isEmpty()) {
            Toast.makeText(requireContext(), R.string.journal_content_empty, Toast.LENGTH_SHORT).show();
            return;
        }

        setSendingState(true);

        viewModel.saveInspiration(content, selectedImageUris, () -> {
            if (!isAdded()) {
                return;
            }
            finishSendAndReload(true);
        }, error -> onJournalSaveFailed(error, "saveInspiration"));
    }

    private void onJournalSaveFailed(Throwable error, String action) {
        Log.e(TAG, action + " failed", error);
        if (isAdded()) {
            setSendingState(false);
            Toast.makeText(requireContext(), "保存失败，请重试", Toast.LENGTH_SHORT).show();
        }
    }

    private void finishSendAndReload(boolean scrollBottom) {
        setSendingState(false);
        Toast.makeText(requireContext(), R.string.journal_add_success, Toast.LENGTH_SHORT).show();
        selectedDayFilter = null;
        selectedImageUris.clear();
        updateSelectedImageCount();
        if (etJournalInput != null) {
            etJournalInput.setText("");
            etJournalInput.clearFocus();
        }
        hideKeyboard();
        loadCurrentTabData();
        if (scrollBottom) {
            scrollListToBottom();
        }
    }

    private void showDetailByDay(Integer day) {
        if (day == null) {
            return;
        }
        for (Journal journal : diaryJournals) {
            if (extractDay(journal.getJournalDate()) == day) {
                showDetail(journal);
                return;
            }
        }
    }

    private void showDetail(Journal journal) {
        String dateText = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(new Date());
        String title = journal.getJournalDate() == null ? dateText : journal.getJournalDate();
        View detailView = LayoutInflater.from(requireContext()).inflate(R.layout.dialog_journal_detail, null, false);
        TextView tvSummary = detailView.findViewById(R.id.tv_detail_expense_summary);
        TextView tvContent = detailView.findViewById(R.id.tv_detail_content);
        GridView gvImages = detailView.findViewById(R.id.gv_detail_images);
        gvImages.setVisibility(View.GONE);

        String baseDetails = safeText(journal.getContent());
        tvContent.setText(baseDetails);

        // 当日收支摘要（PRD §5.5.5.3）：日期缺失或查询失败时保持隐藏
        String journalDate = safeText(journal.getJournalDate());
        if (journalDate.isEmpty()) {
            tvSummary.setVisibility(View.GONE);
        } else {
            viewModel.loadDailySummary(journalDate, summary -> {
                if (!isAdded()) {
                    return;
                }
                tvSummary.setText(getString(R.string.journal_detail_summary_today,
                        String.format(Locale.getDefault(), "%.2f", summary.getExpense()),
                        String.format(Locale.getDefault(), "%.2f", summary.getIncome())));
                tvSummary.setVisibility(View.VISIBLE);
            }, error -> Log.e(TAG, "loadDailySummary failed", error));
        }

        new AlertDialog.Builder(requireContext())
                .setTitle(title + " " + safeText(journal.getMood()))
                .setView(detailView)
                .setPositiveButton(R.string.confirm, null)
                .show();

        viewModel.loadImages(journal.getId(), images -> {
            if (!isAdded()) {
                return;
            }
            StringBuilder details = new StringBuilder(baseDetails);
            if (!images.isEmpty()) {
                details.append("\n\n").append(getString(R.string.journal_image_count, images.size()));
                gvImages.setAdapter(new ThumbAdapter(images));
                gvImages.setVisibility(View.VISIBLE);
            } else {
                gvImages.setAdapter(null);
                gvImages.setVisibility(View.GONE);
            }
            tvContent.setText(details);
        }, error -> {
            Log.e(TAG, "loadImages failed", error);
            if (isAdded()) {
                Toast.makeText(requireContext(), "图片加载失败", Toast.LENGTH_SHORT).show();
            }
        });
    }

    /** 手帐搜索（PRD §5.5）：按内容关键字查日记与灵感，弹窗列表展示，点按进详情。 */
    private void showSearchDialog() {
        android.widget.EditText input = new android.widget.EditText(requireContext());
        input.setHint(R.string.discover_search_hint);
        input.setInputType(android.text.InputType.TYPE_CLASS_TEXT);
        input.setMaxLines(1);

        AlertDialog.Builder builder = new AlertDialog.Builder(requireContext())
                .setTitle(R.string.discover_search_title)
                .setView(input)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.confirm, (dialog, which) -> {
                    String keyword = input.getText().toString().trim();
                    if (keyword.isEmpty()) {
                        return;
                    }
                    performSearch(keyword);
                });

        if (lastSearchResults != null && !lastSearchResults.isEmpty()) {
            builder.setNeutralButton(R.string.discover_search_show_last, (dialog, which) ->
                    presentSearchResults(lastSearchKeyword, lastSearchResults));
        }
        builder.show();
    }

    private void performSearch(String keyword) {
        viewModel.searchJournals(keyword, bundle -> {
            if (!isAdded()) {
                return;
            }
            List<Journal> hits = bundle.getInspirations();
            lastSearchKeyword = keyword;
            lastSearchResults = hits;
            presentSearchResults(keyword, hits);
        }, error -> onLoadFailed(error));
    }

    private void presentSearchResults(String keyword, List<Journal> hits) {
        List<String> labels = new ArrayList<>();
        for (Journal journal : hits) {
            String content = safeText(journal.getContent());
            String excerpt = content.length() > 40 ? content.substring(0, 40) + "..." : content;
            labels.add(safeText(journal.getJournalDate()) + " · " + excerpt);
        }
        if (labels.isEmpty()) {
            Toast.makeText(requireContext(),
                    getString(R.string.discover_search_no_result, keyword), Toast.LENGTH_SHORT).show();
            return;
        }
        new AlertDialog.Builder(requireContext())
                .setTitle(getString(R.string.discover_search_result_title, keyword, hits.size()))
                .setItems(labels.toArray(new String[0]), (dialog, which) ->
                        showDetail(hits.get(which)))
                .setPositiveButton(R.string.confirm, null)
                .show();
    }

    private void switchTab(DiscoverTab tab) {        currentTab = tab;
        updateTabUi();
        updateComposerUi();
        loadCurrentTabData();
    }

    private void updateSelectedImageCount() {
        if (selectedImagesContainer == null || selectedImagesScroller == null) {
            return;
        }
        selectedImagesContainer.removeAllViews();
        if (selectedImageUris.isEmpty()) {
            selectedImagesScroller.setVisibility(View.GONE);
            return;
        }
        selectedImagesScroller.setVisibility(View.VISIBLE);
        for (int i = 0; i < selectedImageUris.size(); i++) {
            int index = i;
            View thumbView = LayoutInflater.from(requireContext()).inflate(R.layout.item_selected_image_thumb, selectedImagesContainer, false);
            ImageView imageView = thumbView.findViewById(R.id.iv_selected_thumb);
            TextView removeButton = thumbView.findViewById(R.id.btn_remove_thumb);
            bindImageUri(imageView, selectedImageUris.get(i), android.R.drawable.ic_menu_report_image);
            removeButton.setOnClickListener(v -> {
                selectedImageUris.remove(index);
                updateSelectedImageCount();
            });
            selectedImagesContainer.addView(thumbView);
        }
    }

    private void setSendingState(boolean sending) {
        if (btnSendJournal != null) {
            btnSendJournal.setEnabled(!sending);
            btnSendJournal.setAlpha(sending ? 0.45f : 1f);
        }
        if (etJournalInput != null) {
            etJournalInput.setEnabled(!sending);
        }
    }

    private void updateTabUi() {
        if (tabAll == null || tabInspire == null || tabDiary == null) {
            return;
        }
        bindTabState(tabAll, currentTab == DiscoverTab.ALL);
        bindTabState(tabInspire, currentTab == DiscoverTab.INSPIRE);
        bindTabState(tabDiary, currentTab == DiscoverTab.DIARY);
    }

    private void bindTabState(TextView textView, boolean selected) {
        textView.setTextColor(ContextCompat.getColor(requireContext(), selected ? R.color.textPrimary : R.color.textSecondary));
        textView.setTextSize(selected ? 20 : 15);
        textView.setTypeface(textView.getTypeface(), selected ? android.graphics.Typeface.BOLD : android.graphics.Typeface.NORMAL);
    }

    private void updateHeaderSubtitle() {
        if (tvHeaderSubtitle == null) {
            return;
        }
        List<Journal> source = currentTab == DiscoverTab.INSPIRE ? inspirationMessages : diaryJournals;
        if (currentTab == DiscoverTab.ALL) {
            source = displayedJournals;
        }
        if (source.isEmpty()) {
            tvHeaderSubtitle.setText(R.string.discover_header_subtitle);
            return;
        }
        Journal candidate = currentTab == DiscoverTab.INSPIRE ? source.get(source.size() - 1) : source.get(0);
        String latest = safeText(candidate.getContent()).replace('\n', ' ').trim();
        if (latest.isEmpty()) {
            tvHeaderSubtitle.setText(R.string.discover_header_subtitle);
            return;
        }
        if (latest.length() > 28) {
            latest = latest.substring(0, 28) + "...";
        }
        tvHeaderSubtitle.setText(latest);
    }

    private boolean containsSelectedDay(List<DayStripItem> items, Integer selectedDay) {
        if (selectedDay == null) {
            return true;
        }
        for (DayStripItem item : items) {
            if (item.day == selectedDay) {
                return true;
            }
        }
        return false;
    }

    private int extractDay(String dateText) {
        try {
            if (dateText == null || dateText.length() < 10) {
                return -1;
            }
            return Integer.parseInt(dateText.substring(8, 10));
        } catch (Exception exception) {
            return -1;
        }
    }

    private String safeText(String text) {
        return text == null ? "" : text;
    }

    private String formatWeekday(String dateText) {
        try {
            Date date = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).parse(dateText);
            if (date == null) {
                return "";
            }
            Calendar calendar = Calendar.getInstance();
            calendar.setTime(date);
            if (mondayFirst) {
                int dayOfWeek = calendar.get(Calendar.DAY_OF_WEEK);
                int shifted = ((dayOfWeek + 5) % 7) + 1;
                calendar.set(Calendar.DAY_OF_WEEK, shifted);
            }
            return new SimpleDateFormat("EEE", Locale.ENGLISH).format(calendar.getTime()).toUpperCase(Locale.ENGLISH);
        } catch (Exception exception) {
            return "";
        }
    }

    private String extractTime(String dateTime) {
        if (TextUtils.isEmpty(dateTime) || dateTime.length() < 16) {
            return "";
        }
        return dateTime.substring(11, 16);
    }

    private void updateEmptyText() {
        View root = getView();
        if (root == null) {
            return;
        }
        TextView emptyView = root.findViewById(R.id.tv_journal_empty);
        if (emptyView == null) {
            return;
        }
        if (currentTab == DiscoverTab.INSPIRE) {
            emptyView.setText(R.string.discover_empty_inspiration);
        } else {
            emptyView.setText(R.string.discover_empty_diary);
        }
    }

    private void updateComposerUi() {
        if (etJournalInput != null) {
            int hintRes = currentTab == DiscoverTab.INSPIRE
                    ? R.string.discover_input_hint_inspiration
                    : currentTab == DiscoverTab.DIARY
                    ? R.string.discover_input_hint_diary
                    : R.string.discover_input_hint_all;
            etJournalInput.setHint(hintRes);
        }
        if (listView != null) {
            listView.setTranscriptMode(currentTab == DiscoverTab.INSPIRE
                    ? ListView.TRANSCRIPT_MODE_ALWAYS_SCROLL
                    : ListView.TRANSCRIPT_MODE_DISABLED);
            listView.setStackFromBottom(currentTab == DiscoverTab.INSPIRE);
        }
    }

    private void bindImageUri(ImageView imageView, String uri, int fallbackRes) {
        boolean loaded = false;
        if (!TextUtils.isEmpty(uri)) {
            try {
                imageView.setImageURI(Uri.parse(uri));
                loaded = imageView.getDrawable() != null;
            } catch (Exception ignored) {
                loaded = false;
            }
        }
        if (!loaded) {
            imageView.setImageResource(fallbackRes);
        }
    }

    private void hideKeyboard() {
        if (etJournalInput == null) {
            return;
        }
        InputMethodManager imm = ContextCompat.getSystemService(requireContext(), InputMethodManager.class);
        if (imm != null) {
            imm.hideSoftInputFromWindow(etJournalInput.getWindowToken(), 0);
        }
    }

    private static class DayStripItem {
        final int day;
        final String label;
        final String thumbUri;

        DayStripItem(int day, String label, String thumbUri) {
            this.day = day;
            this.label = label;
            this.thumbUri = thumbUri;
        }
    }

    private static class DateSeparator {
        final String label;

        DateSeparator(String label) {
            this.label = label;
        }
    }

    private class JournalMessageAdapter extends BaseAdapter {
        private static final int VIEW_TYPE_DIARY = 0;
        private static final int VIEW_TYPE_INSPIRATION = 1;
        private static final int VIEW_TYPE_DATE_SEPARATOR = 2;

        @Override
        public int getCount() {
            return renderItems.size();
        }

        @Override
        public Object getItem(int position) {
            return renderItems.get(position);
        }

        @Override
        public long getItemId(int position) {
            return position;
        }

        @Override
        public int getViewTypeCount() {
            return 3;
        }

        @Override
        public int getItemViewType(int position) {
            Object item = renderItems.get(position);
            if (item instanceof DateSeparator) {
                return VIEW_TYPE_DATE_SEPARATOR;
            }
            Journal journal = (Journal) item;
            return Journal.KIND_INSPIRATION.equals(journal.getKind()) ? VIEW_TYPE_INSPIRATION : VIEW_TYPE_DIARY;
        }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            Object item = renderItems.get(position);
            if (item instanceof DateSeparator) {
                TextView separator = convertView == null
                        ? (TextView) LayoutInflater.from(requireContext())
                                .inflate(R.layout.item_date_separator, parent, false)
                        : (TextView) convertView;
                separator.setText(((DateSeparator) item).label);
                return separator;
            }

            View view = convertView;
            Journal journal = (Journal) item;
            int viewType = getItemViewType(position);
            if (view == null) {
                int layoutRes = viewType == VIEW_TYPE_INSPIRATION
                        ? R.layout.item_inspiration_message
                        : R.layout.item_journal_message;
                view = LayoutInflater.from(requireContext()).inflate(layoutRes, parent, false);
            }

            if (viewType == VIEW_TYPE_INSPIRATION) {
                bindInspirationView(view, journal);
                return view;
            }

            bindDiaryView(view, journal);
            return view;
        }

        private void bindDiaryView(View view, Journal journal) {
            TextView tvWeekday = view.findViewById(R.id.tv_message_weekday);
            TextView tvDay = view.findViewById(R.id.tv_message_day);
            TextView tvMood = view.findViewById(R.id.tv_message_mood);
            TextView tvContent = view.findViewById(R.id.tv_message_content);
            TextView tvMeta = view.findViewById(R.id.tv_message_meta);
            ImageView ivCover = view.findViewById(R.id.iv_message_cover);
            LinearLayout thumbRow = view.findViewById(R.id.layout_message_thumb_row);
            List<JournalImage> images = journalImagesById.get(journal.getId());

            tvWeekday.setText(formatWeekday(journal.getJournalDate()));
            tvDay.setText(String.valueOf(Math.max(extractDay(journal.getJournalDate()), 0)));
            String moodText = safeText(journal.getMood());
            tvMood.setText(moodText.isEmpty() ? "日记" : moodText);

            String content = safeText(journal.getContent());
            if (content.isEmpty()) {
                tvContent.setText(R.string.journal_empty_hint);
                tvContent.setTextColor(ContextCompat.getColor(requireContext(), R.color.textSecondary));
            } else {
                tvContent.setText(content);
                tvContent.setTextColor(ContextCompat.getColor(requireContext(), R.color.textPrimary));
            }

            if (images != null && !images.isEmpty()) {
                ivCover.setVisibility(View.VISIBLE);
                bindImageUri(ivCover, images.get(0).getUri(), android.R.drawable.ic_menu_report_image);
                renderThumbRow(thumbRow, images);
                String imageMeta = getString(R.string.discover_meta_images, images.size());
                String timeMeta = extractTime(journal.getUpdatedAt());
                tvMeta.setText(timeMeta.isEmpty() ? imageMeta : timeMeta + getString(R.string.discover_meta_separator) + imageMeta);
            } else {
                ivCover.setVisibility(View.GONE);
                thumbRow.removeAllViews();
                thumbRow.setVisibility(View.GONE);
                String timeMeta = extractTime(journal.getUpdatedAt());
                tvMeta.setText(timeMeta.isEmpty() ? getString(R.string.discover_meta_text_only) :
                        timeMeta + getString(R.string.discover_meta_separator) + getString(R.string.discover_meta_text_only));
            }
        }

        private void renderThumbRow(LinearLayout container, List<JournalImage> images) {
            container.removeAllViews();
            if (images.size() <= 1) {
                container.setVisibility(View.GONE);
                return;
            }
            container.setVisibility(View.VISIBLE);
            int count = Math.min(images.size() - 1, 2);
            for (int i = 0; i < count; i++) {
                ImageView imageView = new ImageView(requireContext());
                LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, dp(84), 1f);
                if (i > 0) {
                    params.setMarginStart(dp(8));
                }
                imageView.setLayoutParams(params);
                imageView.setScaleType(ImageView.ScaleType.CENTER_CROP);
                imageView.setBackgroundResource(R.drawable.discover_media_placeholder_bg);
                bindImageUri(imageView, images.get(i + 1).getUri(), android.R.drawable.ic_menu_report_image);
                container.addView(imageView);
            }
        }

        private void bindInspirationView(View view, Journal journal) {
            TextView tvTime = view.findViewById(R.id.tv_message_time);
            TextView tvContent = view.findViewById(R.id.tv_message_content);
            LinearLayout imageContainer = view.findViewById(R.id.layout_inspiration_images);
            List<JournalImage> images = journalImagesById.get(journal.getId());

            String timeText = safeText(journal.getJournalDate());
            String clock = extractTime(journal.getUpdatedAt());
            if (!clock.isEmpty()) {
                timeText = timeText + " " + clock;
            }
            tvTime.setText(timeText);
            tvContent.setText(safeText(journal.getContent()));
            imageContainer.removeAllViews();
            if (images == null || images.isEmpty()) {
                imageContainer.setVisibility(View.GONE);
                return;
            }
            imageContainer.setVisibility(View.VISIBLE);
            for (JournalImage image : images) {
                ImageView imageView = new ImageView(requireContext());
                LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(dp(180), dp(112));
                if (imageContainer.getChildCount() > 0) {
                    params.topMargin = dp(8);
                }
                imageView.setLayoutParams(params);
                imageView.setBackgroundResource(R.drawable.discover_media_placeholder_bg);
                imageView.setScaleType(ImageView.ScaleType.CENTER_CROP);
                bindImageUri(imageView, image.getUri(), android.R.drawable.ic_menu_report_image);
                imageContainer.addView(imageView);
            }
        }
    }

    private class ThumbAdapter extends BaseAdapter {
        private final List<JournalImage> images;

        ThumbAdapter(List<JournalImage> images) {
            this.images = images;
        }

        @Override
        public int getCount() {
            return images.size();
        }

        @Override
        public Object getItem(int position) {
            return images.get(position);
        }

        @Override
        public long getItemId(int position) {
            return position;
        }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            View view = convertView;
            if (view == null) {
                view = LayoutInflater.from(requireContext()).inflate(R.layout.item_journal_thumb, parent, false);
            }
            ImageView iv = view.findViewById(R.id.iv_thumb);
            JournalImage image = images.get(position);
            bindThumbImage(iv, image, position);
            return view;
        }

        private void bindThumbImage(ImageView imageView, JournalImage image, int position) {
            boolean loaded = false;
            String uri = image.getUri();
            if (!TextUtils.isEmpty(uri)) {
                try {
                    imageView.setImageURI(Uri.parse(uri));
                    loaded = imageView.getDrawable() != null;
                } catch (Exception ignored) {
                    loaded = false;
                }
            }

            if (!loaded) {
                imageView.setImageResource(android.R.drawable.ic_menu_report_image);
                imageView.setOnClickListener(v -> retryImageLoad(imageView, uri));
                return;
            }

            imageView.setOnClickListener(v -> {
                Intent intent = new Intent(requireContext(), FullscreenImageActivity.class);
                ArrayList<String> uris = new ArrayList<>();
                for (JournalImage item : images) {
                    uris.add(item.getUri());
                }
                intent.putStringArrayListExtra(FullscreenImageActivity.EXTRA_URIS, uris);
                intent.putExtra(FullscreenImageActivity.EXTRA_INDEX, position);
                startActivity(intent);
            });
        }

        private void retryImageLoad(ImageView imageView, String uri) {
            if (TextUtils.isEmpty(uri)) {
                Toast.makeText(requireContext(), R.string.journal_image_load_failed, Toast.LENGTH_SHORT).show();
                return;
            }
            try {
                imageView.setImageURI(Uri.parse(uri));
                if (imageView.getDrawable() == null) {
                    imageView.setImageResource(android.R.drawable.ic_menu_report_image);
                    Toast.makeText(requireContext(), R.string.journal_image_load_failed, Toast.LENGTH_SHORT).show();
                }
            } catch (Exception exception) {
                imageView.setImageResource(android.R.drawable.ic_menu_report_image);
                Toast.makeText(requireContext(), R.string.journal_image_load_failed, Toast.LENGTH_SHORT).show();
            }
        }
    }

    private int dp(int value) {
        float density = requireContext().getResources().getDisplayMetrics().density;
        return Math.round(value * density);
    }

    private void scrollListToBottom() {
        if (listView == null || displayedJournals.isEmpty()) {
            return;
        }
        listView.post(() -> listView.setSelection(displayedJournals.size() - 1));
    }
}
