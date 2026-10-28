package com.example.recordexpenses;

import android.content.Context;

import com.example.recordexpenses.dao.JournalDao;
import com.example.recordexpenses.dao.JournalImageDao;
import com.example.recordexpenses.database.DatabaseProvider;
import com.example.recordexpenses.model.Journal;
import com.example.recordexpenses.model.JournalImage;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class JournalRepository {
    private final JournalDao journalDao;
    private final JournalImageDao journalImageDao;
    private final SimpleDateFormat dayFormatter = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault());
    private final SimpleDateFormat dateTimeFormatter = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault());

    public JournalRepository(Context context) {
        this.journalDao = DatabaseProvider.getDatabase(context).journalDao();
        this.journalImageDao = DatabaseProvider.getDatabase(context).journalImageDao();
    }

    public void saveDiaryEntryToday(String mood, String content, List<String> imageUris) {
        String today = dayFormatter.format(new Date());
        Journal existing = journalDao.getByDateAndKind(today, Journal.KIND_DIARY);
        String now = dateTimeFormatter.format(new Date());
        long journalId;
        if (existing == null) {
            journalId = journalDao.insertJournal(new Journal(today, Journal.KIND_DIARY, mood, content, now, now));
        } else {
            String merged = (existing.getContent() == null || existing.getContent().isEmpty()) ? content : existing.getContent() + "\n" + content;
            existing.setMood(mood);
            existing.setContent(merged);
            existing.setUpdatedAt(now);
            journalDao.updateJournal(existing);
            journalId = existing.getId();
        }

        if (imageUris == null || imageUris.isEmpty()) {
            return;
        }

        int sort = journalImageDao.getMaxSortOrder(journalId) + 1;
        for (String uri : imageUris) {
            if (uri == null || uri.trim().isEmpty()) {
                continue;
            }
            journalImageDao.insertJournalImage(new JournalImage(journalId, uri.trim(), sort++, now));
        }
    }

    public void saveInspirationMessage(String content, List<String> imageUris) {
        String today = dayFormatter.format(new Date());
        String now = dateTimeFormatter.format(new Date());
        long journalId = journalDao.insertJournal(new Journal(
                today,
                Journal.KIND_INSPIRATION,
                "",
                content,
                now,
                now
        ));

        if (imageUris == null || imageUris.isEmpty()) {
            return;
        }

        int sort = 0;
        for (String uri : imageUris) {
            if (uri == null || uri.trim().isEmpty()) {
                continue;
            }
            journalImageDao.insertJournalImage(new JournalImage(journalId, uri.trim(), sort++, now));
        }
    }

    public List<Journal> listCurrentMonth() {
        Calendar calendar = Calendar.getInstance();
        return listMonth(calendar.get(Calendar.YEAR), calendar.get(Calendar.MONTH), Journal.KIND_DIARY);
    }

    public List<Journal> listMonth(int year, int monthZeroBased, String kind) {
        Calendar calendar = Calendar.getInstance();
        calendar.set(year, monthZeroBased, 1);
        String start = dayFormatter.format(calendar.getTime());
        calendar.set(Calendar.DAY_OF_MONTH, calendar.getActualMaximum(Calendar.DAY_OF_MONTH));
        String end = dayFormatter.format(calendar.getTime());
        List<Journal> journals = journalDao.listByDateRangeAndKind(start, end, kind);
        List<Journal> reversed = new ArrayList<>(journals);
        java.util.Collections.reverse(reversed);
        return reversed;
    }

    public List<Journal> listInspirationMessages() {
        return journalDao.listByKind(Journal.KIND_INSPIRATION);
    }

    /** 按月取灵感消息：「全部」视图与日记保持同一月份口径，避免跨月内容混入。 */
    public List<Journal> listInspirationMessagesByMonth(int year, int monthZeroBased) {
        Calendar calendar = Calendar.getInstance();
        calendar.set(year, monthZeroBased, 1);
        String start = dayFormatter.format(calendar.getTime());
        calendar.set(Calendar.DAY_OF_MONTH, calendar.getActualMaximum(Calendar.DAY_OF_MONTH));
        String end = dayFormatter.format(calendar.getTime());
        List<Journal> journals = journalDao.listByDateRangeAndKind(start, end, Journal.KIND_INSPIRATION);
        List<Journal> reversed = new ArrayList<>(journals);
        java.util.Collections.reverse(reversed);
        return reversed;
    }

    public Map<Integer, String> getCurrentMonthDayMarkers() {
        Calendar calendar = Calendar.getInstance();
        return getMonthDayMarkers(calendar.get(Calendar.YEAR), calendar.get(Calendar.MONTH), Journal.KIND_DIARY);
    }

    public Map<Integer, String> getMonthDayMarkers(int year, int monthZeroBased, String kind) {
        List<Journal> journals = listMonth(year, monthZeroBased, kind);
        Map<Integer, String> markers = new LinkedHashMap<>();
        for (Journal journal : journals) {
            int day = extractDay(journal.getJournalDate());
            if (day <= 0) {
                continue;
            }
            int imageCount = journalImageDao.countByJournalId(journal.getId());
            markers.put(day, imageCount > 0 ? "●📷" : "●");
        }
        return markers;
    }

    public List<JournalImage> listImages(long journalId) {
        return journalImageDao.getByJournalId(journalId);
    }

    /** 批量取多条手帐的图片，避免列表场景的逐条 N+1 查询。 */
    public Map<Long, List<JournalImage>> listImagesByJournalIds(List<Long> journalIds) {
        Map<Long, List<JournalImage>> grouped = new LinkedHashMap<>();
        if (journalIds == null || journalIds.isEmpty()) {
            return grouped;
        }
        for (JournalImage image : journalImageDao.getByJournalIds(journalIds)) {
            grouped.computeIfAbsent(image.getJournalId(), key -> new ArrayList<>()).add(image);
        }
        return grouped;
    }

    /** 按内容关键字搜索手帐（日记 + 灵感），最多返回 100 条。 */
    public List<Journal> searchJournals(String keyword) {
        String trimmed = keyword == null ? "" : keyword.trim();
        if (trimmed.isEmpty()) {
            return new ArrayList<>();
        }
        return journalDao.searchByContent(trimmed);
    }

    public Journal getByDate(String date) {
        return journalDao.getByDateAndKind(date, Journal.KIND_DIARY);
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
}
