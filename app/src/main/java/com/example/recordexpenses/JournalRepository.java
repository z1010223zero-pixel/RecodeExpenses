package com.example.recordexpenses;

import android.content.Context;

import com.example.recordexpenses.dao.JournalDao;
import com.example.recordexpenses.dao.JournalImageDao;
import com.example.recordexpenses.database.AppDatabase;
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
    private final AppDatabase database;
    private final JournalDao journalDao;
    private final JournalImageDao journalImageDao;
    private final ImageReclaimer reclaimer;

    public JournalRepository(Context context) {
        this.database = DatabaseProvider.getDatabase(context);
        this.journalDao = database.journalDao();
        this.journalImageDao = database.journalImageDao();
        this.reclaimer = new ImageReclaimer(database, context.getFilesDir());
    }

    // 日期是存储与比较用的机器格式，固定 Locale.US 并按调用创建，
    // 避免 SimpleDateFormat 实例被 IO 协程池多线程共享（非线程安全）
    private static SimpleDateFormat newDayFormatter() {
        return new SimpleDateFormat("yyyy-MM-dd", Locale.US);
    }

    private static SimpleDateFormat newDateTimeFormatter() {
        return new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US);
    }

    public void saveDiaryEntryToday(String mood, String content, List<String> imageUris) {
        String today = newDayFormatter().format(new Date());
        String now = newDateTimeFormatter().format(new Date());
        List<String> cleanedUris = cleanImageUris(imageUris);
        // 日记 upsert 与图片写入收敛进同一事务；存在性检查放在事务内，
        // 并发调用也不会产生同日两条日记或丢图
        database.runInTransaction(() -> {
            Journal existing = journalDao.getByDateAndKind(today, Journal.KIND_DIARY);
            long journalId;
            if (existing == null) {
                journalId = journalDao.insertJournal(new Journal(today, Journal.KIND_DIARY, mood, content, now, now));
            } else {
                String merged = (existing.getContent() == null || existing.getContent().isEmpty())
                        ? content : existing.getContent() + "\n" + content;
                existing.setMood(mood);
                existing.setContent(merged);
                existing.setUpdatedAt(now);
                journalDao.updateJournal(existing);
                journalId = existing.getId();
            }

            if (cleanedUris.isEmpty()) {
                return;
            }
            int sort = journalImageDao.getMaxSortOrder(journalId) + 1;
            for (String uri : cleanedUris) {
                journalImageDao.insertJournalImage(new JournalImage(journalId, uri, sort++, now));
            }
        });
    }

    public void saveInspirationMessage(String content, List<String> imageUris) {
        String today = newDayFormatter().format(new Date());
        String now = newDateTimeFormatter().format(new Date());
        List<String> cleanedUris = cleanImageUris(imageUris);
        database.runInTransaction(() -> {
            long journalId = journalDao.insertJournal(new Journal(
                    today,
                    Journal.KIND_INSPIRATION,
                    "",
                    content,
                    now,
                    now
            ));
            int sort = 0;
            for (String uri : cleanedUris) {
                journalImageDao.insertJournalImage(new JournalImage(journalId, uri, sort++, now));
            }
        });
    }

    /** 编辑手帐或灵感内容与心情标签。 */
    public void updateJournalEntry(long journalId, String mood, String content) {
        String now = newDateTimeFormatter().format(new Date());
        database.runInTransaction(() -> {
            Journal existing = journalDao.getById(journalId);
            if (existing == null) {
                return;
            }
            if (mood != null) {
                existing.setMood(mood);
            }
            existing.setContent(content == null ? "" : content.trim());
            existing.setUpdatedAt(now);
            journalDao.updateJournal(existing);
        });
    }

    /** 删除手帐或灵感条目及其关联图片记录。 */
    public void deleteJournalEntry(long journalId) {
        List<String> candidates = new ArrayList<>();
        database.runInTransaction(() -> {
            for (JournalImage image : journalImageDao.getByJournalId(journalId)) {
                candidates.add(image.getUri());
            }
            journalImageDao.deleteByJournalId(journalId);
            journalDao.deleteById(journalId);
        });
        reclaimer.afterCommit(candidates);
    }

    private static List<String> cleanImageUris(List<String> imageUris) {
        List<String> cleaned = new ArrayList<>();
        if (imageUris == null) {
            return cleaned;
        }
        for (String uri : imageUris) {
            if (uri != null && !uri.trim().isEmpty()) {
                cleaned.add(uri.trim());
            }
        }
        return cleaned;
    }

    public List<Journal> listCurrentMonth() {
        Calendar calendar = Calendar.getInstance();
        return listMonth(calendar.get(Calendar.YEAR), calendar.get(Calendar.MONTH), Journal.KIND_DIARY);
    }

    public List<Journal> listMonth(int year, int monthZeroBased, String kind) {
        Calendar calendar = Calendar.getInstance();
        calendar.set(year, monthZeroBased, 1);
        String start = newDayFormatter().format(calendar.getTime());
        calendar.set(Calendar.DAY_OF_MONTH, calendar.getActualMaximum(Calendar.DAY_OF_MONTH));
        String end = newDayFormatter().format(calendar.getTime());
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
        String start = newDayFormatter().format(calendar.getTime());
        calendar.set(Calendar.DAY_OF_MONTH, calendar.getActualMaximum(Calendar.DAY_OF_MONTH));
        String end = newDayFormatter().format(calendar.getTime());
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
        List<Long> journalIds = new ArrayList<>();
        for (Journal journal : journals) {
            journalIds.add(journal.getId());
        }
        // 批量取图片替代逐条 countByJournalId 的 N+1 查询
        Map<Long, List<JournalImage>> imagesByJournal = listImagesByJournalIds(journalIds);
        Map<Integer, String> markers = new LinkedHashMap<>();
        for (Journal journal : journals) {
            int day = extractDay(journal.getJournalDate());
            if (day <= 0) {
                continue;
            }
            List<JournalImage> images = imagesByJournal.get(journal.getId());
            markers.put(day, images != null && !images.isEmpty() ? "●📷" : "●");
        }
        return markers;
    }

    public List<JournalImage> listImages(long journalId) {
        return journalImageDao.getByJournalId(journalId);
    }

    /** 批量取多条手帐的图片，避免列表场景的逐条 N+1 查询。 */
    public Map<Long, List<JournalImage>> listImagesByJournalIds(List<Long> journalIds) {
        return loadImages(journalIds, journalImageDao::getByJournalIds);
    }

    static Map<Long, List<JournalImage>> loadImages(List<Long> journalIds,
            java.util.function.Function<List<Long>, List<JournalImage>> query) {
        Map<Long, List<JournalImage>> grouped = new LinkedHashMap<>();
        if (journalIds == null || journalIds.isEmpty()) {
            return grouped;
        }
        List<Long> ids = new ArrayList<>(new java.util.LinkedHashSet<>(journalIds));
        for (int offset = 0; offset < ids.size(); offset += 900) {
            for (JournalImage image : query.apply(ids.subList(offset, Math.min(offset + 900, ids.size())))) {
                grouped.computeIfAbsent(image.getJournalId(), key -> new ArrayList<>()).add(image);
            }
        }
        return grouped;
    }

    /** 按内容关键字搜索手帐（日记 + 灵感），最多返回 100 条。 */
    public List<Journal> searchJournals(String keyword) {
        String trimmed = keyword == null ? "" : keyword.trim();
        if (trimmed.isEmpty()) {
            return new ArrayList<>();
        }
        // 转义 LIKE 通配符：搜 "100%" 不应匹配任意前缀
        String escaped = trimmed.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
        return journalDao.searchByContent(escaped);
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
