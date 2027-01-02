package com.example.recordexpenses;

import android.content.Context;


import com.example.recordexpenses.dao.CategoryDao;
import com.example.recordexpenses.dao.DeletedTransactionDao;
import com.example.recordexpenses.dao.ExpenseDao;
import com.example.recordexpenses.dao.ExpenseImageDao;
import com.example.recordexpenses.dao.LedgerDao;
import com.example.recordexpenses.dao.NoteCategoryPair;
import com.example.recordexpenses.dao.NoteFrequency;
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

import java.util.List;
import java.util.Locale;

import com.example.recordexpenses.domain.MoneyMath;

public class ExpenseRepository {


    public static final int TYPE_EXPENSE = 0;
    public static final int TYPE_INCOME = 1;
    public static final int TYPE_TRANSFER = 2;
    public static final int PERIOD_WEEK = 0;
    public static final int PERIOD_MONTH = 1;
    public static final int PERIOD_YEAR = 2;
    /** 全账本汇总视图标识（PRD §5.3.3：统计支持单账本与全账本切换）。 */
    public static final long ALL_LEDGERS_ID = -1L;

    private final CategoryRepository categories;
    private final ExpenseDao expenseDao;
    private final TransactionRepository records;
    private final LedgerRepository ledgers;
    private final RecycleBinRepository bin;

    public ExpenseRepository(Context context) {
        this(DatabaseProvider.getDatabase(context), context);
    }

    private ExpenseRepository(AppDatabase db, Context context) {
        this(db::runInTransaction, db.categoryDao(), db.expenseDao(), db.ledgerDao(),
                db.deletedTransactionDao(), db.expenseImageDao(), new ProfileStore(context),
                new ImageReclaimer(db, context.getFilesDir()),
                () -> AssetBooks.INSTANCE.load(db, context.getNoBackupFilesDir()));
    }

    ExpenseRepository(TransactionRunner runner, CategoryDao categoryDao, ExpenseDao expenseDao,
                      LedgerDao ledgerDao, DeletedTransactionDao deletedDao, ExpenseImageDao images,
                      LedgerPreferences prefs, ImageReclaimer reclaimer) {
        this(runner, categoryDao, expenseDao, ledgerDao, deletedDao, images, prefs, reclaimer, null);
    }

    ExpenseRepository(TransactionRunner runner, CategoryDao categoryDao, ExpenseDao expenseDao,
                      LedgerDao ledgerDao, DeletedTransactionDao deletedDao, ExpenseImageDao images,
                      LedgerPreferences prefs, ImageReclaimer reclaimer, Runnable prepareOpenings) {
        this.expenseDao = expenseDao;
        categories = new CategoryRepository(runner, categoryDao, expenseDao);
        records = new TransactionRepository(runner, expenseDao, images);
        bin = new RecycleBinRepository(runner, deletedDao, ledgerDao, records, reclaimer);
        ledgers = new LedgerRepository(runner, ledgerDao, prefs, bin, reclaimer, prepareOpenings);
    }

    public LedgerRepository getLedgerRepository() { return ledgers; }
    public RecycleBinRepository getRecycleBinRepository() { return bin; }

    public MonthOverview getCurrentMonthOverview() {
        Calendar calendar = Calendar.getInstance();
        return getMonthOverview(calendar.get(Calendar.YEAR), calendar.get(Calendar.MONTH));
    }

    public void insertExpense(Expense expense) { records.insertExpense(expense); }
    public void updateExpense(Expense expense) { records.updateExpense(expense); }
    public void deleteExpense(Expense expense) { bin.deleteExpense(expense); }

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
            income = MoneyMath.fromCents(expenseDao.getTotalCentsByType(TYPE_INCOME, range.start, range.end));
            expense = MoneyMath.fromCents(expenseDao.getTotalCentsByType(TYPE_EXPENSE, range.start, range.end));
            activeLedgerName = "全部账本";
        } else {
            expenses = expenseDao.getExpensesByLedgerAndDateRange(ledgerId, range.start, range.end);
            income = MoneyMath.fromCents(expenseDao.getTotalCentsByLedgerAndType(ledgerId, TYPE_INCOME, range.start, range.end));
            expense = MoneyMath.fromCents(expenseDao.getTotalCentsByLedgerAndType(ledgerId, TYPE_EXPENSE, range.start, range.end));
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
        return ledgers.resolveMonthlyBudget(ledgerId, allLedgers);
    }

    public void setMonthlyBudget(long ledgerId, double amount) {
        ledgers.setMonthlyBudget(ledgerId, amount);
    }

    public BillSummary getYearSummary(int year) {
        DateRange range = createYearRange(year);
        long ledgerId = resolveActiveLedgerId();
        double income = ledgerId == ALL_LEDGERS_ID
                ? MoneyMath.fromCents(expenseDao.getTotalCentsByType(TYPE_INCOME, range.start, range.end))
                : MoneyMath.fromCents(expenseDao.getTotalCentsByLedgerAndType(ledgerId, TYPE_INCOME, range.start, range.end));
        double expense = ledgerId == ALL_LEDGERS_ID
                ? MoneyMath.fromCents(expenseDao.getTotalCentsByType(TYPE_EXPENSE, range.start, range.end))
                : MoneyMath.fromCents(expenseDao.getTotalCentsByLedgerAndType(ledgerId, TYPE_EXPENSE, range.start, range.end));
        return new BillSummary(income, expense);
    }

    public List<BillRow> getMonthBillRows(int year, int endMonthInclusive) {
        List<BillRow> rows = new ArrayList<>();
        long ledgerId = resolveActiveLedgerId();
        for (int month = 0; month <= endMonthInclusive; month++) {
            DateRange range = createMonthRange(year, month);
            double income = ledgerId == ALL_LEDGERS_ID
                    ? MoneyMath.fromCents(expenseDao.getTotalCentsByType(TYPE_INCOME, range.start, range.end))
                    : MoneyMath.fromCents(expenseDao.getTotalCentsByLedgerAndType(ledgerId, TYPE_INCOME, range.start, range.end));
            double expense = ledgerId == ALL_LEDGERS_ID
                    ? MoneyMath.fromCents(expenseDao.getTotalCentsByType(TYPE_EXPENSE, range.start, range.end))
                    : MoneyMath.fromCents(expenseDao.getTotalCentsByLedgerAndType(ledgerId, TYPE_EXPENSE, range.start, range.end));
            rows.add(new BillRow(year, month, income, expense));
        }
        Collections.reverse(rows);
        return rows;
    }

    public List<BillRow> getYearBillRows() {
        long ledgerId = resolveActiveLedgerId();
        List<Expense> allExpenses = ledgerId == ALL_LEDGERS_ID
                ? expenseDao.getAllExpenses()
                : expenseDao.getAllExpensesByLedger(ledgerId);
        return StatsRepository.yearRows(allExpenses);
    }

    public ChartData getChartData(int type, int period) {
        return getChartData(type, period, 0);
    }

    public ChartData getChartData(int type, int period, int offset) {
        DateRange range = createRangeForPeriod(period, offset);
        String periodLabel = formatPeriodLabel(period, offset, range);
        long ledgerId = resolveActiveLedgerId();
        List<Expense> expenses = ledgerId == ALL_LEDGERS_ID
                ? expenseDao.getExpensesByTypeAndDateRange(type, range.start, range.end)
                : expenseDao.getExpensesByLedgerTypeAndDateRange(ledgerId, type, range.start, range.end);
        List<Category> categories = getCategoriesByType(type);

        long totalCents = StatsRepository.totalCents(expenses);
        double totalAmount = MoneyMath.fromCents(totalCents);
        double previousTotalAmount = 0D;

        int bucketCount = period == PERIOD_YEAR ? 5 : 6;
        List<ChartPoint> periodComparisons = new ArrayList<>(bucketCount);
        for (int shift = -(bucketCount - 1); shift <= 0; shift++) {
            DateRange bucketRange = shift == 0 ? range : createRangeForPeriod(period, offset + shift);
            long bucketCents;
            int bucketCountEntries = 0;
            if (shift == 0) {
                bucketCents = totalCents;
                bucketCountEntries = expenses.size();
            } else {
                bucketCents = ledgerId == ALL_LEDGERS_ID
                        ? expenseDao.getTotalCentsByType(type, bucketRange.start, bucketRange.end)
                        : expenseDao.getTotalCentsByLedgerAndType(ledgerId, type, bucketRange.start, bucketRange.end);
                if (shift == -1) {
                    previousTotalAmount = MoneyMath.fromCents(bucketCents);
                }
            }
            periodComparisons.add(new ChartPoint(
                    StatsRepository.comparisonPeriodLabel(period, bucketRange),
                    MoneyMath.fromCents(bucketCents),
                    bucketCountEntries
            ));
        }

        return new ChartData(
                StatsRepository.trendPoints(expenses, period, range),
                StatsRepository.rankings(expenses, totalCents, categories),
                totalAmount,
                expenses.isEmpty() ? 0D : totalAmount / expenses.size(),
                previousTotalAmount,
                type == TYPE_EXPENSE ? StatsRepository.topDays(expenses) : Collections.emptyList(),
                range,
                periodLabel,
                periodComparisons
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

        long totalCents = 0L;
        long minTime = Long.MAX_VALUE;
        long maxTime = Long.MIN_VALUE;
        for (Expense expense : allExpenses) {
            if (expense.getType() == TYPE_INCOME || expense.getType() == TYPE_EXPENSE) {
                totalCents = Math.addExact(totalCents, expense.getAmountCents());
            }
            if (expense.getDate() == null) {
                continue;
            }
            long time = expense.getDate().getTime();
            minTime = Math.min(minTime, time);
            maxTime = Math.max(maxTime, time);
        }
        if (minTime == Long.MAX_VALUE) {
            return new UserStats(allExpenses.size(), 0, MoneyMath.fromCents(totalCents));
        }

        long diffDays = ((maxTime - minTime) / (24L * 60L * 60L * 1000L)) + 1;
        return new UserStats(allExpenses.size(), (int) diffDays, MoneyMath.fromCents(totalCents));
    }

    public CategoryRepository getCategoryRepository() {
        return categories;
    }

    public List<Category> getCategoriesByType(int type) {
        return categories.getCategoriesByType(type);
    }

    public List<Ledger> getAllLedgers() { return ledgers.getAllLedgers(); }
    public static String normalizeLedgerName(String name) { return LedgerRepository.normalizeLedgerName(name); }
    public static String validateLedgerName(String name) { return LedgerRepository.validateLedgerName(name); }
    public long createLedger(String name) { return ledgers.createLedger(name); }
    public void renameLedger(long id, String name) { ledgers.renameLedger(id, name); }
    public void deleteLedger(long id, long target) { ledgers.deleteLedger(id, target); }
    public void setActiveLedger(long id) { ledgers.setActiveLedger(id); }
    public long resolveActiveLedgerId() { return ledgers.resolveActiveLedgerId(); }
    public long resolveWriteLedgerId() { return ledgers.resolveWriteLedgerId(); }
    public List<String> getAccountNames(long ledgerId) { return expenseDao.getAccountNames(ledgerId); }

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
            return MoneyMath.subtractExact(income, expense);
        }
    }

    public static class BillRow {
        public final String label;
        public final double income;
        public final double expense;

        public final int year;
        // Calendar month; -1 denotes an annual row.
        public final int month;

        public BillRow(int year, int month, double income, double expense) {
            this.year = year;
            this.month = month;
            this.label = month < 0 ? year + "年" : (month + 1) + "月";
            this.income = income;
            this.expense = expense;
        }
    }

    public static class ChartPoint {
        public final String label;
        public final double amount;
        public final int count;

        public ChartPoint(String label, double amount) {
            this(label, amount, 0);
        }

        public ChartPoint(String label, double amount, int count) {
            this.label = label;
            this.amount = amount;
            this.count = count;
        }
    }

    public static class RankingItemModel {
        public final String category;
        public final double amount;
        public final double percentage;
        public final int iconResId;

        public final List<Expense> records;

        public RankingItemModel(String category, double amount, double percentage, int iconResId, List<Expense> records) {
            this.records = records;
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
        public final List<ChartPoint> periodComparisons;

        public ChartData(List<ChartPoint> points, List<RankingItemModel> rankings, double totalAmount,
                         double averageAmount, double previousTotalAmount, List<DaySpend> topSpendDays,
                         DateRange range) {
            this(points, rankings, totalAmount, averageAmount, previousTotalAmount, topSpendDays, range, "",
                    Collections.emptyList());
        }

        public ChartData(List<ChartPoint> points, List<RankingItemModel> rankings, double totalAmount,
                         double averageAmount, double previousTotalAmount, List<DaySpend> topSpendDays,
                         DateRange range, String periodLabel) {
            this(points, rankings, totalAmount, averageAmount, previousTotalAmount, topSpendDays, range, periodLabel,
                    Collections.emptyList());
        }

        public ChartData(List<ChartPoint> points, List<RankingItemModel> rankings, double totalAmount,
                         double averageAmount, double previousTotalAmount, List<DaySpend> topSpendDays,
                         DateRange range, String periodLabel, List<ChartPoint> periodComparisons) {
            this.points = points;
            this.rankings = rankings;
            this.totalAmount = totalAmount;
            this.averageAmount = averageAmount;
            this.previousTotalAmount = previousTotalAmount;
            this.topSpendDays = topSpendDays;
            this.range = range;
            this.periodLabel = periodLabel == null ? "" : periodLabel;
            this.periodComparisons = periodComparisons == null ? Collections.emptyList() : periodComparisons;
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
        return MoneyMath.fromCents(expenseDao.sumCentsByLedgerTypeAndCategory(ledgerId, type, category, start, end));
    }

    public double[] getDailyIncomeExpense(long ledgerId, Date dayStart, Date dayEnd) {
        if (ledgerId == ALL_LEDGERS_ID) {
            return new double[]{
                    MoneyMath.fromCents(expenseDao.getTotalCentsByType(TYPE_INCOME, dayStart, dayEnd)),
                    MoneyMath.fromCents(expenseDao.getTotalCentsByType(TYPE_EXPENSE, dayStart, dayEnd))
            };
        }
        return new double[]{
                MoneyMath.fromCents(expenseDao.getTotalCentsByLedgerAndType(ledgerId, TYPE_INCOME, dayStart, dayEnd)),
                MoneyMath.fromCents(expenseDao.getTotalCentsByLedgerAndType(ledgerId, TYPE_EXPENSE, dayStart, dayEnd))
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

    public List<NoteFrequency> frequentNotes(long ledgerId, int type, int limit) {
        long targetId = ledgerId == ALL_LEDGERS_ID ? resolveWriteLedgerId() : ledgerId;
        return expenseDao.frequentNotes(targetId, type, limit);
    }

    public List<DeletedTransaction> listRecycleBin() { return bin.listRecycleBin(); }
    public void restoreExpense(long id) throws Exception { bin.restoreExpense(id); }
    public void purgeExpense(long id) { bin.purgeExpense(id); }
    public void purgeExpired() { bin.purgeExpired(); }

    public static class DaySpend {
        public final String label;
        public final double amount;

        public DaySpend(String label, double amount) {
            this.label = label;
            this.amount = amount;
        }
    }

    public void saveExpenseImages(long expenseId, List<String> uris) {
        records.saveExpenseImages(expenseId, uris);
    }

    public List<Expense> getExpensesForLedger(long ledgerId) {
        return ledgerId == ALL_LEDGERS_ID
                ? expenseDao.getAllExpenses()
                : expenseDao.getAllExpensesByLedger(ledgerId);
    }

    public List<ExpenseImage> listExpenseImages(long expenseId) {
        return records.listExpenseImages(expenseId);
    }
}
