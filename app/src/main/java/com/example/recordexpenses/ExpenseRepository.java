package com.example.recordexpenses;

import android.content.Context;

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


    public static final int TYPE_EXPENSE = 0;
    public static final int TYPE_INCOME = 1;
    public static final int TYPE_TRANSFER = 2;
    public static final int PERIOD_WEEK = 0;
    public static final int PERIOD_MONTH = 1;
    public static final int PERIOD_YEAR = 2;
    /** 全账本汇总视图标识（PRD §5.3.3：统计支持单账本与全账本切换）。 */
    public static final long ALL_LEDGERS_ID = -1L;

    interface TransactionRunner {
        void runInTransaction(Runnable action);
    }

    interface ActiveLedgerPrefs {
        long getActiveLedgerId();
        void setActiveLedgerId(long ledgerId);
        void clearMonthlyBudget(long ledgerId);
    }

    private final AppDatabase database;
    private final TransactionRunner transactionRunner;
    private final CategoryDao categoryDao;
    private final ExpenseDao expenseDao;
    private final LedgerDao ledgerDao;
    private final DeletedTransactionDao deletedTransactionDao;
    private final ExpenseImageDao expenseImageDao;
    private final ProfileStore profileStore;
    private final ActiveLedgerPrefs activeLedgerPrefs;
    private final ImageReclaimer reclaimer;

    public ExpenseRepository(Context context) {
        database = DatabaseProvider.getDatabase(context);
        reclaimer = new ImageReclaimer(database, context.getFilesDir());
        transactionRunner = database::runInTransaction;
        categoryDao = database.categoryDao();
        expenseDao = database.expenseDao();
        ledgerDao = database.ledgerDao();
        deletedTransactionDao = database.deletedTransactionDao();
        expenseImageDao = database.expenseImageDao();
        profileStore = new ProfileStore(context);
        activeLedgerPrefs = new ActiveLedgerPrefs() {
            @Override
            public long getActiveLedgerId() {
                return profileStore.getActiveLedgerId();
            }

            @Override
            public void setActiveLedgerId(long ledgerId) {
                profileStore.setActiveLedgerId(ledgerId);
            }

            @Override
            public void clearMonthlyBudget(long ledgerId) {
                profileStore.setMonthlyBudget(ledgerId, 0D);
            }
        };
    }

    ExpenseRepository(
            TransactionRunner transactionRunner,
            CategoryDao categoryDao,
            ExpenseDao expenseDao,
            LedgerDao ledgerDao,
            DeletedTransactionDao deletedTransactionDao,
            ExpenseImageDao expenseImageDao,
            ActiveLedgerPrefs activeLedgerPrefs
    ) {
        this.database = null;
        this.reclaimer = null;
        this.transactionRunner = transactionRunner;
        this.categoryDao = categoryDao;
        this.expenseDao = expenseDao;
        this.ledgerDao = ledgerDao;
        this.deletedTransactionDao = deletedTransactionDao;
        this.expenseImageDao = expenseImageDao;
        this.profileStore = null;
        this.activeLedgerPrefs = activeLedgerPrefs;
    }

    public MonthOverview getCurrentMonthOverview() {
        Calendar calendar = Calendar.getInstance();
        return getMonthOverview(calendar.get(Calendar.YEAR), calendar.get(Calendar.MONTH));
    }

    public void insertExpense(Expense expense) {
        long id = expenseDao.insertExpense(expense);
        if (expense.getId() == 0L && id > 0L) {
            expense.setId(id);
        }
    }

    public void updateExpense(Expense expense) {
        expenseDao.updateExpense(expense);
    }

    public void deleteExpense(Expense expense) {
        if (expense == null) {
            return;
        }
        SimpleDateFormat timestampFormat = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US);
        String deletedAt = timestampFormat.format(new Date());
        Calendar expireCalendar = Calendar.getInstance();
        expireCalendar.add(Calendar.DAY_OF_MONTH, 7);
        String expireAt = timestampFormat.format(expireCalendar.getTime());
        transactionRunner.runInTransaction(() -> {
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
        List<Ledger> allLedgers = getAllLedgers();
        List<Expense> expenses;
        double income;
        double expense;
        String activeLedgerName;

        if (ledgerId == ALL_LEDGERS_ID) {
            expenses = expenseDao.getExpensesByDateRange(range.start, range.end);
            income = valueOrZero(expenseDao.getTotalAmountByType(TYPE_INCOME, range.start, range.end));
            expense = valueOrZero(expenseDao.getTotalAmountByType(TYPE_EXPENSE, range.start, range.end));
            activeLedgerName = "全部账本";
        } else {
            expenses = expenseDao.getExpensesByLedgerAndDateRange(ledgerId, range.start, range.end);
            income = valueOrZero(expenseDao.getTotalAmountByLedgerAndType(ledgerId, TYPE_INCOME, range.start, range.end));
            expense = valueOrZero(expenseDao.getTotalAmountByLedgerAndType(ledgerId, TYPE_EXPENSE, range.start, range.end));
            activeLedgerName = "个人账本";
            for (Ledger ledger : allLedgers) {
                if (ledger.getId() == ledgerId) {
                    activeLedgerName = ledger.getName();
                    break;
                }
            }
        }
        double monthlyBudget = resolveMonthlyBudget(ledgerId, allLedgers);
        return new MonthOverview(expenses, income, expense, range, ledgerId, activeLedgerName, allLedgers, monthlyBudget);
    }

    /** 获取当前账本（或全账本汇总）的月度预算。 */
    public double resolveMonthlyBudget(long ledgerId, List<Ledger> allLedgers) {
        double explicit = profileStore.getMonthlyBudget(ledgerId);
        if (explicit > 0D || ledgerId != ALL_LEDGERS_ID) {
            return explicit;
        }
        // 全账本视图若未单独设总预算，自动汇总各分账本已设预算
        double sum = 0D;
        for (Ledger ledger : allLedgers) {
            sum += profileStore.getMonthlyBudget(ledger.getId());
        }
        return sum;
    }

    public void setMonthlyBudget(long ledgerId, double amount) {
        profileStore.setMonthlyBudget(ledgerId, amount);
    }

    public BillSummary getYearSummary(int year) {
        DateRange range = createYearRange(year);
        long ledgerId = resolveActiveLedgerId();
        double income = ledgerId == ALL_LEDGERS_ID
                ? valueOrZero(expenseDao.getTotalAmountByType(TYPE_INCOME, range.start, range.end))
                : valueOrZero(expenseDao.getTotalAmountByLedgerAndType(ledgerId, TYPE_INCOME, range.start, range.end));
        double expense = ledgerId == ALL_LEDGERS_ID
                ? valueOrZero(expenseDao.getTotalAmountByType(TYPE_EXPENSE, range.start, range.end))
                : valueOrZero(expenseDao.getTotalAmountByLedgerAndType(ledgerId, TYPE_EXPENSE, range.start, range.end));
        return new BillSummary(income, expense);
    }

    public List<BillRow> getMonthBillRows(int year, int endMonthInclusive) {
        List<BillRow> rows = new ArrayList<>();
        long ledgerId = resolveActiveLedgerId();
        for (int month = 0; month <= endMonthInclusive; month++) {
            DateRange range = createMonthRange(year, month);
            double income = ledgerId == ALL_LEDGERS_ID
                    ? valueOrZero(expenseDao.getTotalAmountByType(TYPE_INCOME, range.start, range.end))
                    : valueOrZero(expenseDao.getTotalAmountByLedgerAndType(ledgerId, TYPE_INCOME, range.start, range.end));
            double expense = ledgerId == ALL_LEDGERS_ID
                    ? valueOrZero(expenseDao.getTotalAmountByType(TYPE_EXPENSE, range.start, range.end))
                    : valueOrZero(expenseDao.getTotalAmountByLedgerAndType(ledgerId, TYPE_EXPENSE, range.start, range.end));
            rows.add(new BillRow((month + 1) + "月", income, expense));
        }
        Collections.reverse(rows);
        return rows;
    }

    public List<BillRow> getYearBillRows() {
        long ledgerId = resolveActiveLedgerId();
        List<Expense> allExpenses = ledgerId == ALL_LEDGERS_ID
                ? expenseDao.getAllExpenses()
                : expenseDao.getAllExpensesByLedger(ledgerId);
        Map<Integer, BillAccumulator> yearlyData = new LinkedHashMap<>();
        for (Expense expense : allExpenses) {
            if (expense.getDate() == null) {
                continue;
            }
            if (expense.getType() != TYPE_INCOME && expense.getType() != TYPE_EXPENSE) {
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
        return getChartData(type, period, 0);
    }

    public ChartData getChartData(int type, int period, int offset) {
        DateRange range = createRangeForPeriod(period, offset);
        DateRange previousRange = createPreviousRangeForPeriod(period, offset);
        String periodLabel = formatPeriodLabel(period, offset, range);
        long ledgerId = resolveActiveLedgerId();
        List<Expense> expenses = ledgerId == ALL_LEDGERS_ID
                ? expenseDao.getExpensesByTypeAndDateRange(type, range.start, range.end)
                : expenseDao.getExpensesByLedgerTypeAndDateRange(ledgerId, type, range.start, range.end);
        List<CategoryStat> categoryStats = ledgerId == ALL_LEDGERS_ID
                ? expenseDao.getCategoryStatsByType(type, range.start, range.end)
                : expenseDao.getCategoryStatsByLedgerAndType(ledgerId, type, range.start, range.end);
        List<Category> categories = getCategoriesByType(type);
        double previousTotalAmount = ledgerId == ALL_LEDGERS_ID
                ? valueOrZero(expenseDao.getTotalAmountByType(type, previousRange.start, previousRange.end))
                : valueOrZero(expenseDao.getTotalAmountByLedgerAndType(ledgerId, type, previousRange.start, previousRange.end));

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
                range,
                periodLabel
        );
    }

    private static String formatPeriodLabel(int period, int offset, DateRange range) {
        if (period == PERIOD_YEAR) {
            Calendar cal = Calendar.getInstance();
            cal.setTime(range.start);
            return cal.get(Calendar.YEAR) + "年" + (offset == 0 ? "（本年）" : "");
        }
        if (period == PERIOD_MONTH) {
            Calendar cal = Calendar.getInstance();
            cal.setTime(range.start);
            return cal.get(Calendar.YEAR) + "年" + (cal.get(Calendar.MONTH) + 1) + "月"
                    + (offset == 0 ? "（本月）" : "");
        }
        SimpleDateFormat fmt = new SimpleDateFormat("MM.dd", Locale.US);
        return fmt.format(range.start) + " - " + fmt.format(range.end)
                + (offset == 0 ? "（近7天）" : "");
    }

    public UserStats getUserStats() {
        long ledgerId = resolveActiveLedgerId();
        List<Expense> allExpenses = ledgerId == ALL_LEDGERS_ID
                ? expenseDao.getAllExpenses()
                : expenseDao.getAllExpensesByLedger(ledgerId);
        if (allExpenses.isEmpty()) {
            return new UserStats(0, 0, 0D);
        }

        double totalAmount = 0D;
        long minTime = Long.MAX_VALUE;
        long maxTime = Long.MIN_VALUE;
        for (Expense expense : allExpenses) {
            if (expense.getType() == TYPE_INCOME || expense.getType() == TYPE_EXPENSE) {
                totalAmount += expense.getAmount();
            }
            if (expense.getDate() == null) {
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
        transactionRunner.runInTransaction(() -> {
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
        transactionRunner.runInTransaction(() -> {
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
        transactionRunner.runInTransaction(() -> {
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
        transactionRunner.runInTransaction(() -> {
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
        ensureDefaultLedgerInTransaction();
        return ledgerDao.getAllLedgers();
    }

    public static String normalizeLedgerName(String name) {
        return name == null ? "" : name.trim();
    }

    public static String validateLedgerName(String name) {
        String normalized = normalizeLedgerName(name);
        if (normalized.isEmpty()) {
            throw new IllegalArgumentException("账本名称不能为空");
        }
        if ("全部账本".equals(normalized) || "全部账本（汇总视图）".equals(normalized)) {
            throw new IllegalArgumentException("账本名称不能使用系统保留名称");
        }
        return normalized;
    }

    private void ensureUniqueLedgerNameLocked(String normalized, long excludeId) {
        if (ledgerDao.countByNormalizedNameExcludeId(normalized, excludeId) > 0) {
            throw new IllegalArgumentException("账本名称不能重复");
        }
        for (Ledger existing : ledgerDao.getAllLedgers()) {
            if (existing.getId() != excludeId
                    && normalizeLedgerName(existing.getName()).equalsIgnoreCase(normalized)) {
                throw new IllegalArgumentException("账本名称不能重复");
            }
        }
    }

    public long createLedger(String name) {
        String normalized = validateLedgerName(name);
        ensureDefaultLedgerInTransaction();
        final long[] result = new long[1];
        transactionRunner.runInTransaction(() -> {
            ensureUniqueLedgerNameLocked(normalized, 0L);
            String now = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(new Date());
            result[0] = ledgerDao.insertLedger(new Ledger(normalized, 0, now, now));
        });
        return result[0];
    }

    public void renameLedger(long id, String newName) {
        if (id <= 0L) {
            throw new IllegalArgumentException("账本不存在");
        }
        String normalized = validateLedgerName(newName);
        transactionRunner.runInTransaction(() -> {
            Ledger existing = ledgerDao.getLedgerById(id);
            if (existing == null) {
                throw new IllegalArgumentException("账本不存在");
            }
            ensureUniqueLedgerNameLocked(normalized, id);
            if (normalized.equals(existing.getName())) {
                return;
            }
            String now = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(new Date());
            ledgerDao.renameLedger(id, normalized, now);
        });
    }

    public void deleteLedger(long id, long targetLedgerId) {
        if (id <= 0L || targetLedgerId <= 0L) {
            throw new IllegalArgumentException("请选择有效的账本");
        }
        if (id == targetLedgerId) {
            throw new IllegalArgumentException("请选择有效的迁移账本");
        }
        List<String> candidates = new ArrayList<>();
        transactionRunner.runInTransaction(() -> {
            Ledger source = ledgerDao.getLedgerById(id);
            Ledger target = ledgerDao.getLedgerById(targetLedgerId);
            if (source == null || target == null) {
                throw new IllegalArgumentException("账本不存在");
            }
            if (source.getIsDefault() != 0) {
                throw new IllegalArgumentException("默认账本不能删除");
            }
            if (ledgerDao.countLedgers() <= 1) {
                throw new IllegalArgumentException("至少保留一个账本");
            }
            // 先清理 source <-> target 之间的互转记录（含票据关联），避免合并后产生自转账或孤儿引用。
            ledgerDao.deleteSelfTransferImagesOnMerge(id, targetLedgerId);
            ledgerDao.deleteSelfTransfersOnMerge(id, targetLedgerId);
            ledgerDao.migrateExpenseLedger(id, targetLedgerId);
            ledgerDao.migrateTransferTargetLedger(id, targetLedgerId);
            migrateRecycledExpenses(id, targetLedgerId, candidates);
            ledgerDao.deleteLedgerById(id);
        });
        if (reclaimer != null) reclaimer.afterCommit(candidates);
        if (activeLedgerPrefs.getActiveLedgerId() == id) {
            activeLedgerPrefs.setActiveLedgerId(targetLedgerId);
        }
        activeLedgerPrefs.clearMonthlyBudget(id);
    }

    private void migrateRecycledExpenses(long source, long target, List<String> candidates) {
        purgeExpiredInTransaction(candidates);
        for (DeletedTransaction record : deletedTransactionDao.listAll()) {
            try {
                JSONObject snapshot = new JSONObject(record.getSnapshotJson());
                long from = snapshot.optLong("ledgerId", -1);
                long to = snapshot.optLong("toLedgerId", -1);
                if (from != source && to != source) continue;
                if (from == source) snapshot.put("ledgerId", target);
                if (to == source) snapshot.put("toLedgerId", target);
                if (snapshot.optInt("type") == TYPE_TRANSFER
                        && !snapshot.isNull("ledgerId") && !snapshot.isNull("toLedgerId")
                        && snapshot.optLong("ledgerId") > 0
                        && snapshot.optLong("ledgerId") == snapshot.optLong("toLedgerId")) {
                    candidates.addAll(extractSnapshotReceiptUris(record.getSnapshotJson()));
                    deletedTransactionDao.deleteById(record.getId());
                } else {
                    deletedTransactionDao.updateSnapshot(record.getId(), snapshot.toString());
                }
            } catch (org.json.JSONException e) {
                throw new IllegalStateException("回收站数据异常，账本合并已取消", e);
            }
        }
    }

    public void setActiveLedger(long ledgerId) {
        activeLedgerPrefs.setActiveLedgerId(ledgerId);
    }

    public long resolveActiveLedgerId() {
        long ledgerId = activeLedgerPrefs.getActiveLedgerId();
        if (ledgerId == ALL_LEDGERS_ID) {
            ensureDefaultLedgerInTransaction();
            return ALL_LEDGERS_ID;
        }
        List<Ledger> ledgers = ledgerDao.getAllLedgers();
        for (Ledger ledger : ledgers) {
            if (ledger.getId() == ledgerId) {
                return ledgerId;
            }
        }
        long resolved = ensureDefaultLedgerInTransaction();
        activeLedgerPrefs.setActiveLedgerId(resolved);
        return resolved;
    }

    public long resolveWriteLedgerId() {
        long active = resolveActiveLedgerId();
        if (active != ALL_LEDGERS_ID) {
            return active;
        }
        return ensureDefaultLedgerInTransaction();
    }

    private long ensureDefaultLedgerInTransaction() {
        final long[] result = new long[1];
        transactionRunner.runInTransaction(() -> {
            Ledger defaultLedger = ledgerDao.getDefaultLedger();
            if (defaultLedger != null) {
                result[0] = defaultLedger.getId();
                return;
            }
            List<Ledger> all = ledgerDao.getAllLedgers();
            if (!all.isEmpty()) {
                result[0] = all.get(0).getId();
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

    public static DateRange createPreviousRangeForPeriod(int period) {
        return createPreviousRangeForPeriod(period, 0);
    }

    public static DateRange createPreviousRangeForPeriod(int period, int offset) {
        return createRangeForPeriod(period, offset - 1);
    }

    public static DateRange createRangeForPeriod(int period) {
        return createRangeForPeriod(period, 0);
    }

    public static DateRange createRangeForPeriod(int period, int offset) {
        Calendar calendar = Calendar.getInstance();
        if (period == PERIOD_WEEK) {
            calendar.set(Calendar.HOUR_OF_DAY, 0);
            calendar.set(Calendar.MINUTE, 0);
            calendar.set(Calendar.SECOND, 0);
            calendar.set(Calendar.MILLISECOND, 0);
            calendar.add(Calendar.DAY_OF_MONTH, (offset * 7) - 6);
            Date start = calendar.getTime();
            calendar.add(Calendar.DAY_OF_MONTH, 6);
            calendar.set(Calendar.HOUR_OF_DAY, 23);
            calendar.set(Calendar.MINUTE, 59);
            calendar.set(Calendar.SECOND, 59);
            calendar.set(Calendar.MILLISECOND, 999);
            return new DateRange(start, calendar.getTime());
        }
        if (period == PERIOD_YEAR) {
            return createYearRange(Calendar.getInstance().get(Calendar.YEAR) + offset);
        }
        Calendar target = Calendar.getInstance();
        target.set(Calendar.DAY_OF_MONTH, 1);
        target.add(Calendar.MONTH, offset);
        return createMonthRange(target.get(Calendar.YEAR), target.get(Calendar.MONTH));
    }

    public static DateRange createDayRange(Date date) {
        if (date == null) {
            throw new IllegalArgumentException("日期不能为空");
        }
        Calendar calendar = Calendar.getInstance();
        calendar.setTime(date);
        calendar.set(Calendar.HOUR_OF_DAY, 0);
        calendar.set(Calendar.MINUTE, 0);
        calendar.set(Calendar.SECOND, 0);
        calendar.set(Calendar.MILLISECOND, 0);
        Date start = calendar.getTime();
        calendar.set(Calendar.HOUR_OF_DAY, 23);
        calendar.set(Calendar.MINUTE, 59);
        calendar.set(Calendar.SECOND, 59);
        calendar.set(Calendar.MILLISECOND, 999);
        return new DateRange(start, calendar.getTime());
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
        transactionRunner.runInTransaction(() -> {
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
        public final long activeLedgerId;
        public final String activeLedgerName;
        public final List<Ledger> ledgers;
        public final double monthlyBudget;

        public MonthOverview(List<Expense> expenses, double income, double expense, DateRange range) {
            this(expenses, income, expense, range, 1L, "个人账本", Collections.emptyList(), 0D);
        }

        public MonthOverview(List<Expense> expenses, double income, double expense, DateRange range,
                             long activeLedgerId, String activeLedgerName, List<Ledger> ledgers) {
            this(expenses, income, expense, range, activeLedgerId, activeLedgerName, ledgers, 0D);
        }

        public MonthOverview(List<Expense> expenses, double income, double expense, DateRange range,
                             long activeLedgerId, String activeLedgerName, List<Ledger> ledgers,
                             double monthlyBudget) {
            this.expenses = expenses;
            this.income = income;
            this.expense = expense;
            this.range = range;
            this.activeLedgerId = activeLedgerId;
            this.activeLedgerName = activeLedgerName == null ? "个人账本" : activeLedgerName;
            this.ledgers = ledgers == null ? Collections.emptyList() : ledgers;
            this.monthlyBudget = monthlyBudget;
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
        public final String periodLabel;

        public ChartData(List<ChartPoint> points, List<RankingItemModel> rankings, double totalAmount,
                         double averageAmount, double previousTotalAmount, List<DaySpend> topSpendDays,
                         DateRange range) {
            this(points, rankings, totalAmount, averageAmount, previousTotalAmount, topSpendDays, range, "");
        }

        public ChartData(List<ChartPoint> points, List<RankingItemModel> rankings, double totalAmount,
                         double averageAmount, double previousTotalAmount, List<DaySpend> topSpendDays,
                         DateRange range, String periodLabel) {
            this.points = points;
            this.rankings = rankings;
            this.totalAmount = totalAmount;
            this.averageAmount = averageAmount;
            this.previousTotalAmount = previousTotalAmount;
            this.topSpendDays = topSpendDays;
            this.range = range;
            this.periodLabel = periodLabel == null ? "" : periodLabel;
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

    public double sumCategoryAmountInRange(long ledgerId, int type, String category, Date start, Date end) {
        return expenseDao.sumAmountByLedgerTypeAndCategory(ledgerId, type, category, start, end);
    }

    public double[] getDailyIncomeExpense(long ledgerId, Date dayStart, Date dayEnd) {
        if (ledgerId == ALL_LEDGERS_ID) {
            return new double[]{
                    valueOrZero(expenseDao.getTotalAmountByType(TYPE_INCOME, dayStart, dayEnd)),
                    valueOrZero(expenseDao.getTotalAmountByType(TYPE_EXPENSE, dayStart, dayEnd))
            };
        }
        return new double[]{
                valueOrZero(expenseDao.getTotalAmountByLedgerAndType(ledgerId, TYPE_INCOME, dayStart, dayEnd)),
                valueOrZero(expenseDao.getTotalAmountByLedgerAndType(ledgerId, TYPE_EXPENSE, dayStart, dayEnd))
        };
    }

    public List<String> recentUsedCategories(long ledgerId, int type, int limit) {
        long targetId = ledgerId == ALL_LEDGERS_ID ? resolveWriteLedgerId() : ledgerId;
        List<String> names = new ArrayList<>();
        for (RecentCategoryUse use : expenseDao.recentCategoryNames(targetId, type, limit)) {
            names.add(use.category);
        }
        return names;
    }

    public List<NoteCategoryPair> recentNoteCategoryPairs(long ledgerId, int type, int limit) {
        long targetId = ledgerId == ALL_LEDGERS_ID ? resolveWriteLedgerId() : ledgerId;
        return expenseDao.recentNoteCategoryPairs(targetId, type, limit);
    }

    public List<DeletedTransaction> listRecycleBin() {
        return deletedTransactionDao.listAll();
    }

    public void restoreExpense(long recycleBinId) throws Exception {
        DeletedTransaction record = findRecord(recycleBinId);
        if (record == null) {
            throw new IllegalStateException("记录不存在或已被清理");
        }
        String snapshotJson = record.getSnapshotJson();
        Expense restored = parseSnapshot(snapshotJson);
        List<String> receiptUris = extractSnapshotReceiptUris(snapshotJson);
        transactionRunner.runInTransaction(() -> {
            DeletedTransaction current = findRecord(recycleBinId);
            if (current == null || !snapshotJson.equals(current.getSnapshotJson())) {
                throw new IllegalStateException("回收站记录已变更，请刷新后重试");
            }
            if (ledgerDao.getLedgerById(restored.getLedgerId()) == null) {
                restored.setLedgerId(ensureDefaultLedgerInTransaction());
            }
            if (restored.getType() == TYPE_TRANSFER) {
                Long toId = restored.getToLedgerId();
                if (toId == null || toId == restored.getLedgerId() || ledgerDao.getLedgerById(toId) == null) {
                    throw new IllegalStateException("转账关联账本不存在，无法恢复");
                }
            }
            long insertedId = expenseDao.insertExpense(restored);
            long targetExpenseId = restored.getId() > 0 ? restored.getId() : insertedId;
            if (!receiptUris.isEmpty() && targetExpenseId > 0) {
                saveExpenseImages(targetExpenseId, receiptUris);
            }
            deletedTransactionDao.deleteById(recycleBinId);
        });
    }

    public void purgeExpense(long recycleBinId) {
        List<String> candidates = new ArrayList<>();
        transactionRunner.runInTransaction(() -> {
            DeletedTransaction row = findRecord(recycleBinId);
            if (row == null) return;
            candidates.addAll(extractSnapshotReceiptUris(row.getSnapshotJson()));
            deletedTransactionDao.deleteById(recycleBinId);
        });
        if (reclaimer != null) reclaimer.afterCommit(candidates);
    }

    public void purgeExpired() {
        List<String> candidates = new ArrayList<>();
        transactionRunner.runInTransaction(() -> purgeExpiredInTransaction(candidates));
        if (reclaimer != null) reclaimer.afterCommit(candidates);
    }

    private void purgeExpiredInTransaction(List<String> candidates) {
        String now = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(new Date());
        for (DeletedTransaction row : deletedTransactionDao.listAll()) {
            if (row.getExpireAt() != null && row.getExpireAt().compareTo(now) < 0) {
                candidates.addAll(extractSnapshotReceiptUris(row.getSnapshotJson()));
            }
        }
        deletedTransactionDao.deleteExpired(now);
    }

    private DeletedTransaction findRecord(long recycleBinId) {
        return deletedTransactionDao.getById(recycleBinId);
    }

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

    public List<DaySpend> buildTopSpendDays(long ledgerId, DateRange range) {
        List<Expense> expenses = ledgerId == ALL_LEDGERS_ID
                ? expenseDao.getExpensesByTypeAndDateRange(TYPE_EXPENSE, range.start, range.end)
                : expenseDao.getExpensesByLedgerTypeAndDateRange(ledgerId, TYPE_EXPENSE, range.start, range.end);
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
        transactionRunner.runInTransaction(() -> expenseImageDao.insertExpenseImages(images));
    }

    public List<ExpenseImage> listExpenseImages(long expenseId) {
        return expenseImageDao.getByExpenseId(expenseId);
    }
}
