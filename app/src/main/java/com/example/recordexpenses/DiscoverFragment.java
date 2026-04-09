package com.example.recordexpenses;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.GridView;
import android.widget.ImageView;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;

import com.example.recordexpenses.model.Journal;
import com.example.recordexpenses.model.JournalImage;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class DiscoverFragment extends Fragment {

    private JournalRepository journalRepository;
    private final List<Journal> journals = new ArrayList<>();
    private final List<String> journalLabels = new ArrayList<>();
    private final List<DayCell> calendarCells = new ArrayList<>();
    private ArrayAdapter<String> journalAdapter;
    private CalendarAdapter calendarAdapter;
    private ActivityResultLauncher<String> imagePickerLauncher;
    private final List<String> selectedImageUris = new ArrayList<>();
    private TextView activeImageCount;
    private Integer selectedDayFilter;
    private int monthOffset = 0;
    private boolean mondayFirst = false;
    private TextView tvMonthTitle;
    private TextView btnWeekStart;

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        imagePickerLauncher = registerForActivityResult(new ActivityResultContracts.GetContent(), this::onImagePicked);
    }

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_discover, container, false);
        journalRepository = new JournalRepository(requireContext());

        GridView calendarView = view.findViewById(R.id.gv_calendar);
        ListView listView = view.findViewById(R.id.lv_journals);
        tvMonthTitle = view.findViewById(R.id.tv_month_title);
        btnWeekStart = view.findViewById(R.id.btn_week_start);

        calendarAdapter = new CalendarAdapter();
        journalAdapter = new ArrayAdapter<>(requireContext(), android.R.layout.simple_list_item_1, journalLabels);
        calendarView.setAdapter(calendarAdapter);
        listView.setAdapter(journalAdapter);

        view.findViewById(R.id.btn_add_journal).setOnClickListener(v -> showCreateDialog());
        view.findViewById(R.id.btn_prev_month).setOnClickListener(v -> {
            monthOffset--;
            selectedDayFilter = null;
            loadJournals();
        });
        view.findViewById(R.id.btn_next_month).setOnClickListener(v -> {
            monthOffset++;
            selectedDayFilter = null;
            loadJournals();
        });
        btnWeekStart.setOnClickListener(v -> {
            mondayFirst = !mondayFirst;
            btnWeekStart.setText(mondayFirst ? R.string.week_start_mon : R.string.week_start_sun);
            loadJournals();
        });
        listView.setOnItemClickListener((parent, v, position, id) -> showDetail(position));
        calendarView.setOnItemClickListener((parent, v, position, id) -> onCalendarCellClicked(position));
        return view;
    }

    @Override
    public void onResume() {
        super.onResume();
        loadJournals();
    }

    private Calendar resolvedMonth() {
        Calendar calendar = Calendar.getInstance();
        calendar.set(Calendar.DAY_OF_MONTH, 1);
        calendar.add(Calendar.MONTH, monthOffset);
        return calendar;
    }

    private void onCalendarCellClicked(int position) {
        if (position < 0 || position >= calendarCells.size()) {
            return;
        }
        DayCell cell = calendarCells.get(position);
        if (cell.day == null) {
            selectedDayFilter = null;
            refreshJournalLabels();
            calendarAdapter.notifyDataSetChanged();
            return;
        }

        selectedDayFilter = cell.day;
        refreshJournalLabels();
        calendarAdapter.notifyDataSetChanged();

        if (journalLabels.size() == 1) {
            showDetailByDay(selectedDayFilter);
        }
    }

    private void loadJournals() {
        Calendar month = resolvedMonth();
        int year = month.get(Calendar.YEAR);
        int monthZero = month.get(Calendar.MONTH);
        String title = new SimpleDateFormat("yyyy年MM月", Locale.getDefault()).format(month.getTime());

        new Thread(() -> {
            List<Journal> loaded = journalRepository.listMonth(year, monthZero);
            Map<Integer, String> markers = journalRepository.getMonthDayMarkers(year, monthZero);
            List<DayCell> monthCells = buildMonthCells(markers, year, monthZero);
            requireActivity().runOnUiThread(() -> {
                tvMonthTitle.setText(title);
                journals.clear();
                journals.addAll(loaded);
                calendarCells.clear();
                calendarCells.addAll(monthCells);
                refreshJournalLabels();
                calendarAdapter.notifyDataSetChanged();
            });
        }).start();
    }

    private void refreshJournalLabels() {
        journalLabels.clear();
        for (Journal journal : journals) {
            if (selectedDayFilter != null) {
                int day = extractDay(journal.getJournalDate());
                if (day != selectedDayFilter) {
                    continue;
                }
            }
            String preview = journal.getContent() == null ? "" : journal.getContent();
            if (preview.length() > 24) {
                preview = preview.substring(0, 24) + "...";
            }
            journalLabels.add(journal.getJournalDate() + "  " + safeText(journal.getMood()) + "\n" + preview);
        }
        journalAdapter.notifyDataSetChanged();
    }

    private List<DayCell> buildMonthCells(Map<Integer, String> markers, int year, int monthZeroBased) {
        List<DayCell> cells = new ArrayList<>();
        Calendar calendar = Calendar.getInstance();
        calendar.set(year, monthZeroBased, 1);

        int firstDayOfWeek = calendar.get(Calendar.DAY_OF_WEEK); // Sunday=1
        int leadingEmpty = mondayFirst ? (firstDayOfWeek + 5) % 7 : firstDayOfWeek - 1;
        for (int i = 0; i < leadingEmpty; i++) {
            cells.add(new DayCell(null, ""));
        }

        int maxDay = calendar.getActualMaximum(Calendar.DAY_OF_MONTH);
        for (int day = 1; day <= maxDay; day++) {
            String marker = markers.get(day);
            cells.add(new DayCell(day, marker == null ? String.valueOf(day) : day + marker));
        }
        return cells;
    }

    private void showCreateDialog() {
        View dialogView = LayoutInflater.from(requireContext()).inflate(R.layout.dialog_create_journal, null, false);
        EditText etMood = dialogView.findViewById(R.id.et_journal_mood);
        EditText etContent = dialogView.findViewById(R.id.et_journal_content);
        TextView tvImageCount = dialogView.findViewById(R.id.tv_selected_images);

        selectedImageUris.clear();
        activeImageCount = tvImageCount;
        activeImageCount.setText(getString(R.string.journal_selected_image_count_zero));

        etMood.setText("🙂");
        etMood.setInputType(InputType.TYPE_CLASS_TEXT);
        etContent.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        dialogView.findViewById(R.id.btn_pick_images).setOnClickListener(v -> imagePickerLauncher.launch("image/*"));

        new AlertDialog.Builder(requireContext())
                .setTitle(R.string.journal_add)
                .setView(dialogView)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.confirm, (dialog, which) -> {
                    String mood = etMood.getText().toString().trim();
                    String content = etContent.getText().toString().trim();
                    saveJournal(mood, content);
                })
                .show();
    }

    private void onImagePicked(Uri uri) {
        if (uri == null) {
            return;
        }
        selectedImageUris.add(uri.toString());
        if (activeImageCount != null) {
            activeImageCount.setText(getString(R.string.journal_selected_image_count, selectedImageUris.size()));
        }
    }

    private void saveJournal(String mood, String content) {
        if (content.isEmpty()) {
            Toast.makeText(requireContext(), R.string.journal_content_empty, Toast.LENGTH_SHORT).show();
            return;
        }

        new Thread(() -> {
            journalRepository.saveOrUpdateToday(mood, content, selectedImageUris);
            requireActivity().runOnUiThread(() -> {
                Toast.makeText(requireContext(), R.string.journal_add_success, Toast.LENGTH_SHORT).show();
                selectedDayFilter = null;
                loadJournals();
            });
        }).start();
    }

    private void showDetailByDay(Integer day) {
        if (day == null) {
            return;
        }
        for (int i = 0; i < journals.size(); i++) {
            if (extractDay(journals.get(i).getJournalDate()) == day) {
                showDetail(i);
                return;
            }
        }
    }

    private void showDetail(int position) {
        if (position < 0 || position >= journals.size()) {
            return;
        }
        Journal journal = journals.get(position);
        String dateText = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(new Date());
        String title = journal.getJournalDate() == null ? dateText : journal.getJournalDate();
        View detailView = LayoutInflater.from(requireContext()).inflate(R.layout.dialog_journal_detail, null, false);
        TextView tvContent = detailView.findViewById(R.id.tv_detail_content);
        GridView gvImages = detailView.findViewById(R.id.gv_detail_images);
        gvImages.setVisibility(View.GONE);

        String baseDetails = safeText(journal.getContent());
        tvContent.setText(baseDetails);

        new AlertDialog.Builder(requireContext())
                .setTitle(title + " " + safeText(journal.getMood()))
                .setView(detailView)
                .setPositiveButton(R.string.confirm, null)
                .show();

        new Thread(() -> {
            List<JournalImage> images = journalRepository.listImages(journal.getId());
            if (!isAdded()) {
                return;
            }
            requireActivity().runOnUiThread(() -> {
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
            });
        }).start();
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

    private static class DayCell {
        final Integer day;
        final String text;

        DayCell(Integer day, String text) {
            this.day = day;
            this.text = text;
        }
    }

    private class CalendarAdapter extends BaseAdapter {
        @Override
        public int getCount() {
            return calendarCells.size();
        }

        @Override
        public Object getItem(int position) {
            return calendarCells.get(position);
        }

        @Override
        public long getItemId(int position) {
            return position;
        }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            View view = convertView;
            if (view == null) {
                view = LayoutInflater.from(requireContext()).inflate(R.layout.item_calendar_day, parent, false);
            }
            TextView tv = view.findViewById(R.id.tv_day);
            DayCell cell = calendarCells.get(position);
            tv.setText(cell.text);
            if (cell.day != null && selectedDayFilter != null && cell.day.equals(selectedDayFilter)) {
                tv.setBackgroundColor(ContextCompat.getColor(requireContext(), R.color.primaryDark));
                tv.setTextColor(ContextCompat.getColor(requireContext(), R.color.textPrimary));
            } else {
                tv.setBackgroundResource(R.drawable.profile_card_bg);
                tv.setTextColor(ContextCompat.getColor(requireContext(), R.color.textPrimary));
            }
            return view;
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
            iv.setImageURI(Uri.parse(image.getUri()));
            iv.setOnClickListener(v -> {
                Intent intent = new Intent(requireContext(), FullscreenImageActivity.class);
                ArrayList<String> uris = new ArrayList<>();
                for (JournalImage item : images) {
                    uris.add(item.getUri());
                }
                intent.putStringArrayListExtra(FullscreenImageActivity.EXTRA_URIS, uris);
                intent.putExtra(FullscreenImageActivity.EXTRA_INDEX, position);
                startActivity(intent);
            });
            return view;
        }
    }
}
