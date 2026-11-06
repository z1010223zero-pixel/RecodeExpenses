package com.example.recordexpenses;

import android.content.Context;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;

import com.example.recordexpenses.dao.CategoryStat;
import com.example.recordexpenses.dao.CategoryDao;
import com.example.recordexpenses.dao.DeletedTransactionDao;
import com.example.recordexpenses.dao.ExpenseDao;
import com.example.recordexpenses.dao.ExpenseImageDao;
import com.example.recordexpenses.dao.LedgerDao;
import com.example.recordexpenses.dao.NoteCategoryPair;
import com.example.recordexpenses.dao.RecentCategoryUse;
import com.example.recordexpenses.database.AppDatabase;
import com.example.recordexpenses.database.DatabaseProvider;
import com.example.recordexpenses.model.Category;
import com.example.recordexpenses.model.DeletedTransaction;
import com.example.recordexpenses.model.ExpenseImage;
import com.example.recordexpenses.model.Expense;
import com.example.recordexpenses.model.Ledger;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

public class ExpenseRepository {

    private static final String TAG = "ExpenseRepository";

    public static final int TYPE_EXPENSE = 0;
    public static final int TYPE_INCOME = 1;
    public static final int TYPE_TRANSFER = 2;
    public static final int PERIOD_WEEK = 0;
    public static final int PERIOD_MONTH = 1;
    public static final int PERIOD_YEAR = 2;

    private final AppDatabase database;
    private final CategoryDao categoryDao;
    private final ExpenseDao expenseDao;
    private final LedgerDao ledgerDao;
    private final DeletedTransactionDao deletedTransactionDao;
    private final ExpenseImageDao expenseImageDao;
    private final ProfileStore profileStore;

    public ExpenseRepository(Context context) {
        database = DatabaseProvider.getDatabase(context);
        categoryDao = database.categoryDao();
        expenseDao = database.expenseDao();
        ledgerDao = database.ledgerDao();
        deletedTransactionDao = database.deletedTransactionDao();
        expenseImageDao = database.expenseImageDao();
        profileStore = new ProfileStore(context);
    }

    public MonthOverview getCurrentMonthOverview() {
        Calendar calendar = Calendar.getInstance();
        return getMonthOverview(calendar.get(Calendar.YEAR), calendar.get(Calendar.MONTH));
    }

    public void insertExpense(Expense expense) {
        Log.d(TAG, "insertExpense: ledgerId=" + expense.getLedgerId()
                + ", category=" + expense.getCategory()
                + ", amount=" + expense.getAmount()
                + ", type=" + expense.getType()
                + ", date=" + (expense.getDate() == null ? "null" : expense.getDate().getTime()));
        long id = expenseDao.insertExpense(expense);
        if (expense.getId() == 0L && id > 0L) {
            expense.setId(id);
        }
    }

    public void updateExpense(Expense expense) {
        Log.d(TAG, "updateExpense: id=" + expense.getId()
                + ", ledgerId=" + expense.getLedgerId()
                + ", category=" + expense.getCategory()
                + ", amount=" + expense.getAmount()
                + ", type=" + expense.getType()
                + ", date=" + (expense.getDate() == null ? "null" : expense.getDate().getTime()));
        expenseDao.updateExpense(expense);
    }

    public void deleteExpense(Expense expense) {
        if (expense == null) {
            return;
        }
        // 时间戳是机器格式，固定 Locale.US：部分 locale（如阿拉伯语）会输出非 ASCII 数字，
        // 而过期清理用字符串比较，locale 一变字典序即失效
        SimpleDateFormat timestampFormat = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US);
        String deletedAt = timestampFormat.format(new Date());
        Calendar expireCalendar = Calendar.getInstance();
        expireCalendar.add(Calendar.DAY_OF_MONTH, 7);
        String expireAt = timestampFormat.format(expireCalendar.getTime());
        database.runInTransaction(() -> {
            List<ExpenseImage> existingImages = expenseImageDao.getByExpenseId(expense.getId());
            deletedTransactionDao.insertDeletedTransaction(new DeletedTransaction(
                    expense.getId(),
                    buildExpenseSnapshot(expense, existingImages),
                    deletedAt,
                    expireAt
            ));
            expenseImageDao.deleteByExpenseId(expense.getId());
            expenseDao.deleteExpense(expense.getId());
        });
    }

    public MonthOverview getMonthOverview(int year, int month) {
        DateRange range = createMonthRange(year, month);
        long ledgerId = resolveActiveLedgerId();
        List<Expense> expenses = expenseDao.getExpensesByLedgerAndDateRange(ledgerId, range.start, range.end);
        double income = valueOrZero(expenseDao.getTotalAmountByLedgerAndType(ledgerId, TYPE_INCOME, range.start, range.end));
        double expense = valueOrZero(expenseDao.getTotalAmountByLedgerAndType(ledgerId, TYPE_EXPENSE, range.start, range.end));
        Log.d(TAG, "getMonthOverview: year=" + year
                + ", month=" + month
                + ", ledgerId=" + ledgerId
                + ", start=" + range.start.getTime()
                + ", end=" + range.end.getTime()
                + ", count=" + expenses.size()
                + ", income=" + income
                + ", expense=" + expense);
        return new MonthOverview(expenses, income, expense, range);
    }

    public BillSummary getYearSummary(int year) {
        DateRange range = createYearRange(year);
        long ledgerId = resolveActiveLedgerId();
        double income = valueOrZero(expenseDao.getTotalAmountByLedgerAndType(ledgerId, TYPE_INCOME, range.start, range.end));
        double expense = valueOrZero(expenseDao.getTotalAmountByLedgerAndType(ledgerId, TYPE_EXPENSE, range.start, range.end));
        return new BillSummary(income, expense);
    }

    public List<BillRow> getMonthBillRows(int year, int endMonthInclusive) {
        List<BillRow> rows = new ArrayList<>();
        long ledgerId = resolveActiveLedgerId();
        for (int month = 0; month <= endMonthInclusive; month++) {
            DateRange range = createMonthRange(year, month);
            double income = valueOrZero(expenseDao.getTotalAmountByLedgerAndType(ledgerId, TYPE_INCOME, range.start, range.end));
            double expense = valueOrZero(expenseDao.getTotalAmountByLedgerAndType(ledgerId, TYPE_EXPENSE, range.start, range.end));
            rows.add(new BillRow((month + 1) + "月", income, expense));
        }
        Collections.reverse(rows);
        return rows;
    }

    public List<BillRow> getYearBillRows() {
        List<Expense> allExpenses = expenseDao.getAllExpensesByLedger(resolveActiveLedgerId());
        Map<Integer, BillAccumulator> yearlyData = new LinkedHashMap<>();
        for (Expense expense : allExpenses) {
            if (expense.getDate() == null) {
                // date 列允许 NULL（历史脏数据），跳过避免 NPE 崩掉整个年账单页
                continue;
            }
            if (expense.getType() != TYPE_INCOME && expense.getType() != TYPE_EXPENSE) {
                // 转账（type=2）不计入收入/支出统计（PRD §5.1.4），避免与顶部汇总卡口径不一致
                continue;
            }
            Calendar calendar = Calendar.getInstance();
            calendar.setTime(expense.getDate());
            int year = calendar.get(Calendar.YEAR);
            BillAccumulator accumulator = yearlyData.get(year);
            if (accumulator == null) {
                accumulator = new BillAccumulator();
                yearlyData.put(year, accumulator);
            }
            if (expense.getType() == TYPE_INCOME) {
                accumulator.income += expense.getAmount();
            } else {
                accumulator.expense += expense.getAmount();
            }
        }

        List<BillRow> rows = new ArrayList<>();
        for (Map.Entry<Integer, BillAccumulator> entry : yearlyData.entrySet()) {
            rows.add(new BillRow(entry.getKey() + "年", entry.getValue().income, entry.getValue().expense));
        }
        Collections.reverse(rows);
        return rows;
    }

    public ChartData getChartData(int type, int period) {
        DateRange range = createRangeForPeriod(period);
        DateRange previousRange = createPreviousRangeForPeriod(period);
        long ledgerId = resolveActiveLedgerId();
        List<Expense> expenses = expenseDao.getExpensesByLedgerTypeAndDateRange(ledgerId, type, range.start, range.end);
        List<CategoryStat> categoryStats = expenseDao.getCategoryStatsByLedgerAndType(ledgerId, type, range.start, range.end);
        List<Category> categories = getCategoriesByType(type);
        double previousTotalAmount = valueOrZero(
                expenseDao.getTotalAmountByLedgerAndType(ledgerId, type, previousRange.start, previousRange.end));

        double totalAmount = 0D;
        for (Expense expense : expenses) {
            totalAmount += expense.getAmount();
        }

        return new ChartData(
                buildTrendPoints(expenses, period, range),
                buildRankingItems(categoryStats, totalAmount, categories),
                totalAmount,
                expenses.isEmpty() ? 0D : totalAmount / expenses.size(),
                previousTotalAmount,
                buildTopSpendDays(ledgerId, range),
                range
        );
    }

    public UserStats getUserStats() {
        List<Expense> allExpenses = expenseDao.getAllExpensesByLedger(resolveActiveLedgerId());
        if (allExpenses.isEmpty()) {
            return new UserStats(0, 0, 0D);
        }

        double totalAmount = 0D;
        long minTime = Long.MAX_VALUE;
        long maxTime = Long.MIN_VALUE;
        for (Expense expense : allExpenses) {
            if (expense.getType() == TYPE_INCOME || expense.getType() == TYPE_EXPENSE) {
                // 转账（type=2）不计入收支金额统计（PRD §5.1.4）
                totalAmount += expense.getAmount();
            }
            if (expense.getDate() == null) {
                // date 允许 NULL（历史脏数据）：金额照常计入，仅不参与天数统计
                continue;
            }
            long time = expense.getDate().getTime();
            minTime = Math.min(minTime, time);
            maxTime = Math.max(maxTime, time);
        }
        if (minTime == Long.MAX_VALUE) {
            return new UserStats(allExpenses.size(), 0, totalAmount);
        }

        long diffDays = ((maxTime - minTime) / (24L * 60L * 60L * 1000L)) + 1;
        return new UserStats(allExpenses.size(), (int) diffDays, totalAmount);
    }

    public List<Category> getCategoriesByType(int type) {
        ensureCategoriesSeeded();
        return categoryDao.getCategoriesByType(type);
    }

    public Category addCategory(int type, String name, int iconResId) {
        String normalizedName = normalizeCategoryName(name);
        if (normalizedName.isEmpty()) {
            throw new IllegalArgumentException("分类名称不能为空");
        }
        ensureCategoriesSeeded();
        // 查重、排序号计算与插入收敛进同一事务，避免并发插入重名分类
        database.runInTransaction(() -> {
            if (categoryDao.countByTypeAndNameExcludeId(type, normalizedName, 0L) > 0) {
                throw new IllegalArgumentException("同类型下分类名称不能重复");
            }
            List<Category> categories = categoryDao.getCategoriesByType(type);
            int nextSortOrder = categories.isEmpty() ? 0 : categories.get(categories.size() - 1).getSortOrder() + 1;
            categoryDao.insertCategory(new Category(normalizedName, type, iconResId, nextSortOrder));
        });
        return categoryDao.getCategoryByNameAndType(normalizedName, type);
    }

    public void renameCategory(int type, String oldName, String newName, int iconResId) {
        String normalizedName = normalizeCategoryName(newName);
        if (normalizedName.isEmpty()) {
            throw new IllegalArgumentException("分类名称不能为空");
        }
        ensureCategoriesSeeded();
        database.runInTransaction(() -> {
            Category existing = categoryDao.getCategoryByNameAndType(oldName, type);
            if (existing == null) {
                throw new IllegalArgumentException("分类不存在");
            }
            if (categoryDao.countByTypeAndNameExcludeId(type, normalizedName, existing.getId()) > 0) {
                throw new IllegalArgumentException("同类型下分类名称不能重复");
            }
            String previousName = existing.getName();
            existing.setName(normalizedName);
            existing.setIconResId(iconResId);
            categoryDao.updateCategory(existing);
            if (!previousName.equals(normalizedName)) {
                expenseDao.updateCategoryName(type, previousName, normalizedName);
            }
        });
    }

    public void mergeAndDeleteCategory(int type, String sourceName, String targetName) {
        if (sourceName == null || targetName == null || sourceName.equals(targetName)) {
            throw new IllegalArgumentException("请选择有效的迁移分类");
        }
        ensureCategoriesSeeded();
        database.runInTransaction(() -> {
            List<Category> categories = categoryDao.getCategoriesByType(type);
            if (categories.size() <= 1) {
                throw new IllegalArgumentException("至少保留一个分类");
            }
            Category source = categoryDao.getCategoryByNameAndType(sourceName, type);
            Category target = categoryDao.getCategoryByNameAndType(targetName, type);
            if (source == null || target == null) {
                throw new IllegalArgumentException("分类不存在");
            }
            expenseDao.replaceCategoryName(type, sourceName, targetName);
            categoryDao.deleteCategoryById(source.getId());
            normalizeSortOrders(type);
        });
    }

    public void reorderCategories(int type, List<Long> orderedIds) {
        ensureCategoriesSeeded();
        database.runInTransaction(() -> {
            List<Category> categories = categoryDao.getCategoriesByType(type);
            Map<Long, Category> categoryById = new LinkedHashMap<>();
            for (Category category : categories) {
                categoryById.put(category.getId(), category);
            }
            if (orderedIds.size() != categoryById.size()) {
                throw new IllegalArgumentException("排序数据不完整");
            }
            for (int i = 0; i < orderedIds.size(); i++) {
                Category category = categoryById.get(orderedIds.get(i));
                if (category == null) {
                    throw new IllegalArgumentException("排序数据无效");
                }
                category.setSortOrder(i);
                categoryDao.updateCategory(category);
            }
        });
    }


    public List<Ledger> getAllLedgers() {
        return ledgerDao.getAllLedgers();
    }

    public long createLedger(String name) {
        String normalized = normalizeCategoryName(name);
        if (normalized.isEmpty()) {
            throw new IllegalArgumentException("账本名称不能为空");
        }
        String now = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(new Date());
        return ledgerDao.insertLedger(new Ledger(normalized, 0, now, now));
    }

    public void setActiveLedger(long ledgerId) {
        profileStore.setActiveLedgerId(ledgerId);
    }

    public long resolveActiveLedgerId() {
        long ledgerId = profileStore.getActiveLedgerId();
        Log.d(TAG, "resolveActiveLedgerId: storedLedgerId=" + ledgerId);
        Ledger selected = null;
        List<Ledger> ledgers = ledgerDao.getAllLedgers();
        Log.d(TAG, "resolveActiveLedgerId: ledgerCount=" + ledgers.size());
        for (Ledger ledger : ledgers) {
            Log.d(TAG, "resolveActiveLedgerId: ledger candidate id=" + ledger.getId() + ", name=" + ledger.getName());
            if (ledger.getId() == ledgerId) {
                selected = ledger;
                break;
            }
        }
        if (selected != null) {
            Log.d(TAG, "resolveActiveLedgerId: using stored ledgerId=" + ledgerId);
            return ledgerId;
        }
        // 兜底创建收敛进事务内原子「检查-插入」，与 DatabaseProvider 的种子线程互斥，
        // 首启并发时不会插出两条默认账本
        long resolved = ensureDefaultLedgerInTransaction();
        profileStore.setActiveLedgerId(resolved);
        Log.d(TAG, "resolveActiveLedgerId: fallback to default ledgerId=" + resolved);
        return resolved;
    }

    /** 事务内返回默认账本 id，没有则原子创建；供 resolveActiveLedgerId 与种子逻辑共用语义。 */
    private long ensureDefaultLedgerInTransaction() {
        final long[] result = new long[1];
        database.runInTransaction(() -> {
            Ledger defaultLedger = ledgerDao.getDefaultLedger();
            if (defaultLedger != null) {
                result[0] = defaultLedger.getId();
                return;
            }
            String now = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(new Date());
            result[0] = ledgerDao.insertLedger(new Ledger("个人账本", 1, now, now));
        });
        return result[0];
    }

    private List<RankingItemModel> buildRankingItems(List<CategoryStat> stats, double totalAmount, List<Category> categories) {
        Map<String, Integer> categoryIcons = new LinkedHashMap<>();
        for (Category category : categories) {
            categoryIcons.put(category.getName(), category.getIconResId());
        }
        List<RankingItemModel> items = new ArrayList<>();
        for (CategoryStat stat : stats) {
            double percentage = totalAmount > 0 ? (stat.total / totalAmount) * 100D : 0D;
            int iconResId = categoryIcons.containsKey(stat.category)
                    ? categoryIcons.get(stat.category)
                    : CategoryCatalog.getIconForName(stat.category);
            items.add(new RankingItemModel(stat.category, stat.total, percentage, iconResId));
        }
        return items;
    }

    private List<ChartPoint> buildTrendPoints(List<Expense> expenses, int period, DateRange range) {
        Map<String, Double> groupedValues = new LinkedHashMap<>();
        Calendar cursor = Calendar.getInstance();
        cursor.setTime(range.start);
        SimpleDateFormat keyFormat;
        SimpleDateFormat labelFormat;

        if (period == PERIOD_YEAR) {
            keyFormat = new SimpleDateFormat("yyyy-MM", Locale.getDefault());
            labelFormat = new SimpleDateFormat("MM月", Locale.getDefault());
            for (int i = 0; i < 12; i++) {
                groupedValues.put(keyFormat.format(cursor.getTime()), 0D);
                cursor.add(Calendar.MONTH, 1);
            }
        } else {
            keyFormat = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault());
            labelFormat = new SimpleDateFormat("dd", Locale.getDefault());
            int pointCount = period == PERIOD_WEEK ? 7 : cursor.getActualMaximum(Calendar.DAY_OF_MONTH);
            for (int i = 0; i < pointCount; i++) {
                groupedValues.put(keyFormat.format(cursor.getTime()), 0D);
                cursor.add(Calendar.DAY_OF_MONTH, 1);
            }
        }

        for (Expense expense : expenses) {
            if (expense.getDate() == null) {
                continue;
            }
            String key = keyFormat.format(expense.getDate());
            Double currentValue = groupedValues.get(key);
            if (currentValue != null) {
                groupedValues.put(key, currentValue + expense.getAmount());
            }
        }

        List<ChartPoint> points = new ArrayList<>();
        for (Map.Entry<String, Double> entry : groupedValues.entrySet()) {
            try {
                Date date = keyFormat.parse(entry.getKey());
                if (date != null) {
                    points.add(new ChartPoint(labelFormat.format(date), entry.getValue()));
                }
            } catch (Exception ignored) {
            }
        }
        return points;
    }

    /** 上期范围（环比用）：上周 / 上个月 / 去年。 */
    public static DateRange createPreviousRangeForPeriod(int period) {
        Calendar calendar = Calendar.getInstance();
        if (period == PERIOD_WEEK) {
            calendar.set(Calendar.HOUR_OF_DAY, 0);
            calendar.set(Calendar.MINUTE, 0);
            calendar.set(Calendar.SECOND, 0);
            calendar.set(Calendar.MILLISECOND, 0);
            calendar.add(Calendar.DAY_OF_MONTH, -13);
            Date start = calendar.getTime();
            calendar.add(Calendar.DAY_OF_MONTH, 6);
            calendar.set(Calendar.HOUR_OF_DAY, 23);
            calendar.set(Calendar.MINUTE, 59);
            calendar.set(Calendar.SECOND, 59);
            calendar.set(Calendar.MILLISECOND, 999);
            return new DateRange(start, calendar.getTime());
        }
        if (period == PERIOD_YEAR) {
            return createYearRange(Calendar.getInstance().get(Calendar.YEAR) - 1);
        }
        Calendar now = Calendar.getInstance();
        return createMonthRange(now.get(Calendar.YEAR), now.get(Calendar.MONTH) - 1);
    }

    public static DateRange createRangeForPeriod(int period) {
        Calendar calendar = Calendar.getInstance();
        if (period == PERIOD_WEEK) {
            calendar.set(Calendar.HOUR_OF_DAY, 0);
            calendar.set(Calendar.MINUTE, 0);
            calendar.set(Calendar.SECOND, 0);
            calendar.set(Calendar.MILLISECOND, 0);
            calendar.add(Calendar.DAY_OF_MONTH, -6);
            Date start = calendar.getTime();
            calendar.add(Calendar.DAY_OF_MONTH, 6);
            calendar.set(Calendar.HOUR_OF_DAY, 23);
            calendar.set(Calendar.MINUTE, 59);
            calendar.set(Calendar.SECOND, 59);
            calendar.set(Calendar.MILLISECOND, 999);
            return new DateRange(start, calendar.getTime());
        }
        if (period == PERIOD_YEAR) {
            return createYearRange(Calendar.getInstance().get(Calendar.YEAR));
        }
        Calendar now = Calendar.getInstance();
        return createMonthRange(now.get(Calendar.YEAR), now.get(Calendar.MONTH));
    }

    public static DateRange createMonthRange(int year, int month) {
        Calendar calendar = Calendar.getInstance();
        calendar.set(year, month, 1, 0, 0, 0);
        calendar.set(Calendar.MILLISECOND, 0);
        Date start = calendar.getTime();
        calendar.set(Calendar.DAY_OF_MONTH, calendar.getActualMaximum(Calendar.DAY_OF_MONTH));
        calendar.set(Calendar.HOUR_OF_DAY, 23);
        calendar.set(Calendar.MINUTE, 59);
        calendar.set(Calendar.SECOND, 59);
        // 补齐毫秒位：date 列存毫秒，此前终点只到 23:59:59.000，
        // 当天最后一秒内创建的记录会被 BETWEEN 漏掉
        calendar.set(Calendar.MILLISECOND, 999);
        return new DateRange(start, calendar.getTime());
    }

    public static DateRange createYearRange(int year) {
        Calendar calendar = Calendar.getInstance();
        calendar.set(year, Calendar.JANUARY, 1, 0, 0, 0);
        calendar.set(Calendar.MILLISECOND, 0);
        Date start = calendar.getTime();
        calendar.set(year, Calendar.DECEMBER, 31, 23, 59, 59);
        calendar.set(Calendar.MILLISECOND, 999);
        return new DateRange(start, calendar.getTime());
    }

    private double valueOrZero(Double value) {
        return value == null ? 0D : value;
    }

    private void ensureCategoriesSeeded() {
        if (categoryDao.countCategories() > 0) {
            return;
        }
        database.runInTransaction(() -> {
            if (categoryDao.countCategories() > 0) {
                return;
            }
            for (Category category : CategoryCatalog.getCategoriesForType(TYPE_EXPENSE)) {
                categoryDao.insertCategory(new Category(
                        category.getName(),
                        category.getType(),
                        category.getIconResId(),
                        category.getSortOrder()
                ));
            }
            for (Category category : CategoryCatalog.getCategoriesForType(TYPE_INCOME)) {
                categoryDao.insertCategory(new Category(
                        category.getName(),
                        category.getType(),
                        category.getIconResId(),
                        category.getSortOrder()
                ));
            }
        });
    }

    private void normalizeSortOrders(int type) {
        List<Category> categories = categoryDao.getCategoriesByType(type);
        for (int i = 0; i < categories.size(); i++) {
            Category category = categories.get(i);
            if (category.getSortOrder() != i) {
                category.setSortOrder(i);
                categoryDao.updateCategory(category);
            }
        }
    }

    private String normalizeCategoryName(String name) {
        return name == null ? "" : name.trim();
    }

    private String buildExpenseSnapshot(Expense expense, List<ExpenseImage> images) {
        // 用 JSONObject 组装：手工拼接不会转义换行等控制字符，含换行备注的快照
        // 不是合法 JSON，恢复时永远解析失败；同时补齐 toLedgerId/tags/accountName/receiptUris，
        // 否则转账记录恢复后丢失转入账本、所有记录丢标签与票据图片
        try {
            JSONObject json = new JSONObject();
            json.put("id", expense.getId());
            json.put("ledgerId", expense.getLedgerId());
            json.put("category", expense.getCategory() == null ? "" : expense.getCategory());
            json.put("amount", expense.getAmount());
            json.put("type", expense.getType());
            json.put("date", expense.getDate() == null ? JSONObject.NULL : expense.getDate().getTime());
            json.put("note", expense.getNote() == null ? "" : expense.getNote());
            if (expense.getToLedgerId() != null) {
                json.put("toLedgerId", expense.getToLedgerId().longValue());
            }
            if (expense.getTags() != null) {
                json.put("tags", expense.getTags());
            }
            if (expense.getAccountName() != null) {
                json.put("accountName", expense.getAccountName());
            }
            if (images != null && !images.isEmpty()) {
                JSONArray uriArray = new JSONArray();
                for (ExpenseImage image : images) {
                    if (image.getUri() != null && !image.getUri().isEmpty()) {
                        uriArray.put(image.getUri());
                    }
                }
                if (uriArray.length() > 0) {
                    json.put("receiptUris", uriArray);
                }
            }
            return json.toString();
        } catch (org.json.JSONException exception) {
            throw new IllegalStateException("构建删除快照失败", exception);
        }
    }

    private static class BillAccumulator {
        double income;
        double expense;
    }

    public static class DateRange {
        public final Date start;
        public final Date end;

        public DateRange(Date start, Date end) {
            this.start = start;
            this.end = end;
        }
    }

    public static class MonthOverview {
        public final List<Expense> expenses;
        public final double income;
        public final double expense;
        public final DateRange range;

        public MonthOverview(List<Expense> expenses, double income, double expense, DateRange range) {
            this.expenses = expenses;
            this.income = income;
            this.expense = expense;
            this.range = range;
        }
    }

    public static class BillSummary {
        public final double income;
        public final double expense;

        public BillSummary(double income, double expense) {
            this.income = income;
            this.expense = expense;
        }

        public double getBalance() {
            return income - expense;
        }
    }

    public static class BillRow {
        public final String label;
        public final double income;
        public final double expense;

        public BillRow(String label, double income, double expense) {
            this.label = label;
            this.income = income;
            this.expense = expense;
        }
    }

    public static class ChartPoint {
        public final String label;
        public final double amount;

        public ChartPoint(String label, double amount) {
            this.label = label;
            this.amount = amount;
        }
    }

    public static class RankingItemModel {
        public final String category;
        public final double amount;
        public final double percentage;
        public final int iconResId;

        public RankingItemModel(String category, double amount, double percentage, int iconResId) {
            this.category = category;
            this.amount = amount;
            this.percentage = percentage;
            this.iconResId = iconResId;
        }
    }

    public static class ChartData {
        public final List<ChartPoint> points;
        public final List<RankingItemModel> rankings;
        public final double totalAmount;
        public final double averageAmount;
        public final double previousTotalAmount;
        public final List<DaySpend> topSpendDays;
        public final DateRange range;

        public ChartData(List<ChartPoint> points, List<RankingItemModel> rankings, double totalAmount,
                         double averageAmount, double previousTotalAmount, List<DaySpend> topSpendDays,
                         DateRange range) {
            this.points = points;
            this.rankings = rankings;
            this.totalAmount = totalAmount;
            this.averageAmount = averageAmount;
            this.previousTotalAmount = previousTotalAmount;
            this.topSpendDays = topSpendDays;
            this.range = range;
        }
    }

    public static class UserStats {
        public final int recordsCount;
        public final int recordDays;
        public final double totalAmount;

        public UserStats(int recordsCount, int recordDays, double totalAmount) {
            this.recordsCount = recordsCount;
            this.recordDays = recordDays;
            this.totalAmount = totalAmount;
        }
    }

    /** 指定账本、类型与类目在日期区间内的支出/收入合计（异常消费检测用）。 */
    public double sumCategoryAmountInRange(long ledgerId, int type, String category, Date start, Date end) {
        return expenseDao.sumAmountByLedgerTypeAndCategory(ledgerId, type, category, start, end);
    }

    /** 单日收支合计（手帐详情的当日收支摘要用），[0]=收入，[1]=支出。 */
    public double[] getDailyIncomeExpense(long ledgerId, Date dayStart, Date dayEnd) {
        return new double[]{
                valueOrZero(expenseDao.getTotalAmountByLedgerAndType(ledgerId, TYPE_INCOME, dayStart, dayEnd)),
                valueOrZero(expenseDao.getTotalAmountByLedgerAndType(ledgerId, TYPE_EXPENSE, dayStart, dayEnd))
        };
    }

    /** 最近使用的类目名，按最近使用时间倒序（记账页「最近使用分类前置」）。 */
    public List<String> recentUsedCategories(long ledgerId, int type, int limit) {
        List<String> names = new ArrayList<>();
        for (RecentCategoryUse use : expenseDao.recentCategoryNames(ledgerId, type, limit)) {
            names.add(use.category);
        }
        return names;
    }

    /** 最近的历史「备注-分类」对（时间倒序，自动分类推荐用）。 */
    public List<NoteCategoryPair> recentNoteCategoryPairs(long ledgerId, int type, int limit) {
        return expenseDao.recentNoteCategoryPairs(ledgerId, type, limit);
    }

    public List<DeletedTransaction> listRecycleBin() {
        return deletedTransactionDao.listAll();
    }

    /** 从回收站恢复账单：按快照重建（保留原 id 与关联票据图片），成功后移除回收站记录。 */
    public void restoreExpense(long recycleBinId) throws Exception {
        DeletedTransaction record = findRecord(recycleBinId);
        if (record == null) {
            throw new IllegalStateException("记录不存在或已被清理");
        }
        String snapshotJson = record.getSnapshotJson();
        Expense restored = parseSnapshot(snapshotJson);
        List<String> receiptUris = extractSnapshotReceiptUris(snapshotJson);
        database.runInTransaction(() -> {
            long insertedId = expenseDao.insertExpense(restored);
            long targetExpenseId = restored.getId() > 0 ? restored.getId() : insertedId;
            if (!receiptUris.isEmpty() && targetExpenseId > 0) {
                saveExpenseImages(targetExpenseId, receiptUris);
            }
            deletedTransactionDao.deleteById(recycleBinId);
        });
    }

    /** 彻底删除回收站记录（不恢复）。 */
    public void purgeExpense(long recycleBinId) {
        deletedTransactionDao.deleteById(recycleBinId);
    }

    /** 清理超过 7 天保留期的过期快照（数据库初始化时的例行清理）。 */
    public void purgeExpired() {
        String now = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(new Date());
        deletedTransactionDao.deleteExpired(now);
    }

    private DeletedTransaction findRecord(long recycleBinId) {
        return deletedTransactionDao.getById(recycleBinId);
    }

    /** 解析删除快照；未快照的字段（source/status 等）按建账单默认值还原。 */
    private Expense parseSnapshot(String snapshotJson) throws Exception {
        JSONObject json = new JSONObject(snapshotJson);
        Expense expense = new Expense(
                json.optLong("ledgerId", 1L),
                json.optString("category", ""),
                json.optDouble("amount", 0),
                json.optInt("type", TYPE_EXPENSE),
                json.isNull("date") ? new Date() : new Date(json.getLong("date")),
                json.optString("note", ""),
                json.optString("accountName", ""),
                "manual",
                "confirmed",
                null,
                null
        );
        expense.setId(json.optLong("id", 0L));
        if (json.has("toLedgerId") && !json.isNull("toLedgerId")) {
            expense.setToLedgerId(json.getLong("toLedgerId"));
        }
        if (json.has("tags") && !json.isNull("tags")) {
            expense.setTags(json.getString("tags"));
        }
        return expense;
    }

    /** 提取删除快照中关联的票据图片 URI 列表（兼容无该字段的旧快照）。 */
    private List<String> extractSnapshotReceiptUris(String snapshotJson) {
        List<String> uris = new ArrayList<>();
        if (snapshotJson == null || snapshotJson.isEmpty()) {
            return uris;
        }
        try {
            JSONObject json = new JSONObject(snapshotJson);
            JSONArray array = json.optJSONArray("receiptUris");
            if (array == null) {
                return uris;
            }
            for (int i = 0; i < array.length(); i++) {
                String uri = array.optString(i, "");
                if (!uri.isEmpty()) {
                    uris.add(uri);
                }
            }
        } catch (Exception ignored) {
        }
        return uris;
    }

    /** 高消费日（PRD §5.4.4）：区间内支出口径按日聚合，取金额最高的前 5 天。 */
    public List<DaySpend> buildTopSpendDays(long ledgerId, DateRange range) {
        List<Expense> expenses = expenseDao.getExpensesByLedgerTypeAndDateRange(
                ledgerId, TYPE_EXPENSE, range.start, range.end);
        SimpleDateFormat dayKeyFormat = new SimpleDateFormat("MM-dd", Locale.US);
        Map<String, Double> dailyTotals = new TreeMap<>();
        for (Expense expense : expenses) {
            if (expense.getDate() == null) {
                continue;
            }
            String key = dayKeyFormat.format(expense.getDate());
            dailyTotals.merge(key, expense.getAmount(), Double::sum);
        }
        List<DaySpend> days = new ArrayList<>();
        for (Map.Entry<String, Double> entry : dailyTotals.entrySet()) {
            days.add(new DaySpend(entry.getKey(), entry.getValue()));
        }
        days.sort((left, right) -> Double.compare(right.amount, left.amount));
        return days.size() > TOP_SPEND_DAYS_LIMIT ? new ArrayList<>(days.subList(0, TOP_SPEND_DAYS_LIMIT)) : days;
    }

    private static final int TOP_SPEND_DAYS_LIMIT = 5;

    public static class DaySpend {
        public final String label;
        public final double amount;

        public DaySpend(String label, double amount) {
            this.label = label;
            this.amount = amount;
        }
    }

    /** 账单票据图片（P5-4）。 */
    public void saveExpenseImages(long expenseId, List<String> uris) {
        if (uris == null || uris.isEmpty()) {
            return;
        }
        List<ExpenseImage> images = new ArrayList<>();
        int order = 0;
        String now = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(new Date());
        for (String uri : uris) {
            images.add(new ExpenseImage(expenseId, uri, order++, now));
        }
        database.runInTransaction(() -> expenseImageDao.insertExpenseImages(images));
    }

    public List<ExpenseImage> listExpenseImages(long expenseId) {
        return expenseImageDao.getByExpenseId(expenseId);
    }
}
