package com.example.recordexpenses;

import android.content.Context;
import android.net.Uri;

import com.example.recordexpenses.database.AppDatabase;
import com.example.recordexpenses.database.DatabaseProvider;
import com.example.recordexpenses.model.Expense;
import com.example.recordexpenses.model.Ledger;

import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.io.BufferedWriter;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.HashMap;
import java.util.Map;
import java.util.Locale;
import java.util.Set;

public class DataTransferManager {

    public static final int SCOPE_ALL_TIME = 0;
    public static final int SCOPE_CURRENT_MONTH = 1;
    public static final int SCOPE_CURRENT_YEAR = 2;

    private static final String[] HEADERS = {"日期", "分类", "类型", "金额", "备注", "账本", "标签"};
    private static final String TYPE_EXPENSE = "支出";
    private static final String TYPE_INCOME = "收入";
    private static final Charset CHARSET_GBK = Charset.forName("GBK");

    /** 测试可注入的持久化端口；生产路径经 AndroidStore 委托给 Room / ExpenseRepository / ProfileStore。 */
    interface Store {
        List<Expense> getAllExpenses();
        List<Ledger> getAllLedgers();
        long createLedger(String name);
        long resolveWriteLedgerId();
        void insertExpense(Expense expense);
        void insertExpensesInTransaction(List<Expense> expenses);
        default void runInTransaction(Runnable action) {
            action.run();
        }
        boolean hasImportedCsvHash(String sha256);
        void recordImportedCsvHash(String sha256);
    }

    private static final class AndroidStore implements Store {
        private final Context context;
        private final ExpenseRepository expenseRepository;
        private final ProfileStore profileStore;

        AndroidStore(Context context) {
            this.context = context;
            this.expenseRepository = new ExpenseRepository(context);
            this.profileStore = new ProfileStore(context);
        }

        @Override
        public List<Expense> getAllExpenses() {
            return DatabaseProvider.getDatabase(context).expenseDao().getAllExpenses();
        }

        @Override
        public List<Ledger> getAllLedgers() {
            return expenseRepository.getAllLedgers();
        }

        @Override
        public long createLedger(String name) {
            return expenseRepository.createLedger(name);
        }

        @Override
        public long resolveWriteLedgerId() {
            return expenseRepository.resolveWriteLedgerId();
        }

        @Override
        public void insertExpense(Expense expense) {
            DatabaseProvider.getDatabase(context).expenseDao().insertExpense(expense);
        }

        @Override
        public void insertExpensesInTransaction(List<Expense> expenses) {
            runInTransaction(() -> {
                AppDatabase database = DatabaseProvider.getDatabase(context);
                for (Expense expense : expenses) {
                    database.expenseDao().insertExpense(expense);
                }
            });
        }

        @Override
        public void runInTransaction(Runnable action) {
            DatabaseProvider.getDatabase(context).runInTransaction(action);
        }

        @Override
        public boolean hasImportedCsvHash(String sha256) {
            return profileStore.hasImportedCsvHash(sha256);
        }

        @Override
        public void recordImportedCsvHash(String sha256) {
            profileStore.recordImportedCsvHash(sha256);
        }
    }

    private final Context context;
    private final Store store;
    /** 导入/导出失败记录的可变状态，可能被不同 IO 协程线程访问，统一加锁。 */
    private final Object importLock = new Object();
    private final List<String> lastImportErrors = new ArrayList<>();
    private final List<CsvRetryEngine.FailedRow> failedImportRows = new ArrayList<>();
    private long lastImportLedgerId;

    public static final class ImportBatch {
        public final long ledgerId;
        public final CsvRetryEngine.RetryOutcome outcome;

        private ImportBatch(long ledgerId, CsvRetryEngine.RetryOutcome outcome) {
            this.ledgerId = ledgerId;
            this.outcome = outcome;
        }
    }

    public ImportBatch importForReview(Uri uri) throws Exception {
        byte[] bytes = readAllBytes(uri);
        synchronized (importLock) {
            int count = importFromCsvBytes(bytes);
            return new ImportBatch(lastImportLedgerId,
                    new CsvRetryEngine.RetryOutcome(count, getLastImportErrors(), getFailedRows()));
        }
    }

    public static class RetryResult {
        public final int successCount;
        public final List<String> failedErrors;

        RetryResult(int successCount, List<String> failedErrors) {
            this.successCount = successCount;
            this.failedErrors = failedErrors;
        }
    }

    public DataTransferManager(Context context) {
        this(context.getApplicationContext(), new AndroidStore(context.getApplicationContext()));
    }

    DataTransferManager(Context context, Store store) {
        this.context = context;
        this.store = store;
    }

    // 为兼容现有调用，方法名保留，默认导出全部时间与全部账本。
    public void exportToExcel(Uri uri) throws Exception {
        exportToExcel(uri, SCOPE_ALL_TIME, false);
    }

    /**
     * 按时间范围（全部 / 本月 / 本年）与账本范围（全部账本 / 当前账本）筛选导出 CSV（PRD §5.6.1）。
     *
     * @return 实际导出的账单条数
     */
    public int exportToExcel(Uri uri, int timeScope, boolean currentLedgerOnly) throws Exception {
        if (context == null) {
            throw new IllegalStateException("Output stream unavailable");
        }
        OutputStream outputStream = context.getContentResolver().openOutputStream(uri);
        if (outputStream == null) {
            throw new IllegalStateException("Output stream unavailable");
        }
        return exportToStream(outputStream, timeScope, currentLedgerOnly);
    }

    int exportToStream(OutputStream outputStream, int timeScope, boolean currentLedgerOnly) throws Exception {
        if (outputStream == null) {
            throw new IllegalStateException("Output stream unavailable");
        }
        List<Expense> filtered = queryFilteredExpenses(timeScope, currentLedgerOnly);
        SimpleDateFormat dateFormat = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US);

        Map<Long, String> ledgers = ledgerNames();
        int count = 0;
        try (BufferedWriter writer = new BufferedWriter(new OutputStreamWriter(outputStream, StandardCharsets.UTF_8))) {
            writer.write(String.join(",", HEADERS));
            writer.newLine();
            for (Expense expense : filtered) {
                if (expense.getDate() == null) {
                    continue;
                }
                writer.write(exportLine(expense, dateFormat, ledgers, true));
                writer.newLine();
                count++;
            }
            writer.flush();
        }
        return count;
    }

    /** 生成全量 CSV 文本（供整包 ZIP 备份复用）。 */
    public String buildFullCsvString() {
        return buildFullCsvString(store.getAllExpenses());
    }

    String buildFullCsvString(List<Expense> expenses) {
        Map<Long, String> ledgers = ledgerNames();
        SimpleDateFormat dateFormat = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US);
        StringBuilder sb = new StringBuilder();
        sb.append(String.join(",", HEADERS)).append("\n");
        for (Expense expense : expenses) {
            if (expense.getDate() == null) {
                continue;
            }
            sb.append(exportLine(expense, dateFormat, ledgers, false)).append("\n");
        }
        return sb.toString();
    }

    private List<Expense> queryFilteredExpenses(int timeScope, boolean currentLedgerOnly) {
        List<Expense> all = store.getAllExpenses();
        long targetLedgerId = currentLedgerOnly
                ? store.resolveWriteLedgerId()
                : ExpenseRepository.ALL_LEDGERS_ID;

        Date start = null;
        Date end = null;
        Calendar now = Calendar.getInstance();
        if (timeScope == SCOPE_CURRENT_MONTH) {
            Calendar s = Calendar.getInstance();
            s.set(now.get(Calendar.YEAR), now.get(Calendar.MONTH), 1, 0, 0, 0);
            s.set(Calendar.MILLISECOND, 0);
            Calendar e = (Calendar) s.clone();
            e.set(Calendar.DAY_OF_MONTH, e.getActualMaximum(Calendar.DAY_OF_MONTH));
            e.set(Calendar.HOUR_OF_DAY, 23);
            e.set(Calendar.MINUTE, 59);
            e.set(Calendar.SECOND, 59);
            e.set(Calendar.MILLISECOND, 999);
            start = s.getTime();
            end = e.getTime();
        } else if (timeScope == SCOPE_CURRENT_YEAR) {
            Calendar s = Calendar.getInstance();
            s.set(now.get(Calendar.YEAR), Calendar.JANUARY, 1, 0, 0, 0);
            s.set(Calendar.MILLISECOND, 0);
            Calendar e = Calendar.getInstance();
            e.set(now.get(Calendar.YEAR), Calendar.DECEMBER, 31, 23, 59, 59);
            e.set(Calendar.MILLISECOND, 999);
            start = s.getTime();
            end = e.getTime();
        }

        List<Expense> result = new ArrayList<>();
        for (Expense expense : all) {
            Date d = expense.getDate();
            if (d == null) {
                continue;
            }
            if (targetLedgerId != ExpenseRepository.ALL_LEDGERS_ID && expense.getLedgerId() != targetLedgerId) {
                continue;
            }
            if (start != null && end != null && (d.before(start) || d.after(end))) {
                continue;
            }
            result.add(expense);
        }
        return result;
    }

    /** 单行序列化：输出 7 列（日期,分类,类型,金额,备注,账本,标签）。guardFormulas=true 用于外部表格导出防公式注入。 */
    private String exportLine(Expense expense, SimpleDateFormat dateFormat, Map<Long, String> ledgers, boolean guardFormulas) {
        String category = escapeCsv(expense.getCategory(), guardFormulas);
        String type;
        String note = expense.getNote() == null ? "" : expense.getNote().trim();
        if (expense.getType() == ExpenseRepository.TYPE_INCOME) {
            type = TYPE_INCOME;
            note = escapeCsv(note, guardFormulas);
        } else if (expense.getType() == CsvExpenseParser.TYPE_TRANSFER) {
            type = CsvExpenseParser.TYPE_TRANSFER_TEXT;
            String targetName = ledgers.get(expense.getToLedgerId());
            String transferNote = targetName == null
                    ? note
                    : (CsvExpenseParser.TRANSFER_NOTE_PREFIX + targetName
                        + (note.isEmpty() ? "" : " " + note));
            note = escapeCsv(transferNote.trim(), guardFormulas);
        } else {
            type = TYPE_EXPENSE;
            note = escapeCsv(note, guardFormulas);
        }
        String ledgerName = ledgers.get(expense.getLedgerId());
        String escapedLedger = escapeCsv(ledgerName == null ? "" : ledgerName, guardFormulas);
        String escapedTags = escapeCsv(expense.getTags() == null ? "" : expense.getTags(), guardFormulas);
        return dateFormat.format(expense.getDate()) + "," + category + "," + type + ","
                + expense.getAmount() + "," + note + "," + escapedLedger + "," + escapedTags;
    }

    private Map<Long, String> ledgerNames() {
        Map<Long, String> names = new HashMap<>();
        for (Ledger ledger : store.getAllLedgers()) {
            names.put(ledger.getId(), ledger.getName());
        }
        return names;
    }

    private Map<String, Long> ledgerIdsByName() {
        Map<String, Long> ids = new HashMap<>();
        for (Ledger ledger : store.getAllLedgers()) {
            ids.put(ledger.getName(), ledger.getId());
        }
        return ids;
    }

    private Long findLedgerIdByName(String name) {
        if (name == null || name.isEmpty()) {
            return null;
        }
        return ledgerIdsByName().get(name);
    }

    private long resolveOrCreateLedgerByName(String name, long fallbackLedgerId) {
        if (name == null || name.trim().isEmpty()) {
            return fallbackLedgerId;
        }
        Long existing = findLedgerIdByName(name.trim());
        if (existing != null) {
            return existing;
        }
        return store.createLedger(name.trim());
    }

    public List<String> getLastImportErrors() {
        synchronized (importLock) {
            return new ArrayList<>(lastImportErrors);
        }
    }

    public List<CsvRetryEngine.FailedRow> getFailedRows() {
        synchronized (importLock) {
            return new ArrayList<>(failedImportRows);
        }
    }

    public CsvRetryEngine.RetryOutcome retrySnapshot(List<CsvRetryEngine.FailedRow> rows,
            int lineNo, String correction, long ledgerId) {
        synchronized (importLock) {
            if (store.resolveWriteLedgerId() != ledgerId) {
                throw new IllegalStateException("当前账本已变更，请切回原账本后重试");
            }
            CsvRetryEngine.RowSink sink = createRowSink(ledgerId);
            return lineNo == 0
                    ? CsvRetryEngine.retryRows(rows, createRowParser(), sink)
                    : CsvRetryEngine.retrySingleRow(rows, lineNo, correction, createRowParser(), sink);
        }
    }

    public RetryResult retryFailedRows() {
        synchronized (importLock) {
            if (failedImportRows.isEmpty()) {
                return new RetryResult(0, new ArrayList<String>());
            }
            CsvRetryEngine.RetryOutcome outcome = CsvRetryEngine.retryRows(
                    failedImportRows, createRowParser(), createRowSink());
            failedImportRows.clear();
            failedImportRows.addAll(outcome.remainingRows);
            return new RetryResult(outcome.successCount, outcome.failedErrors);
        }
    }

    public RetryResult retryCorrectedRow(int lineNo, String correctedLine) {
        synchronized (importLock) {
            CsvRetryEngine.RetryOutcome outcome = CsvRetryEngine.retrySingleRow(
                    failedImportRows, lineNo, correctedLine, createRowParser(), createRowSink());
            failedImportRows.clear();
            failedImportRows.addAll(outcome.remainingRows);
            return new RetryResult(outcome.successCount, outcome.failedErrors);
        }
    }

    public RetryResult retryFromCorrectedFile(Uri uri) throws Exception {
        int successCount = importFromExcel(uri);
        return new RetryResult(successCount, getLastImportErrors());
    }

    private CsvRetryEngine.RowParser createRowParser() {
        return new CsvRetryEngine.RowParser() {
            @Override
            public CsvExpenseParser.ParseOutcome parse(String rawLine) {
                return CsvExpenseParser.parse(rawLine);
            }
        };
    }

    private CsvRetryEngine.RowSink createRowSink() {
        return createRowSink(store.resolveWriteLedgerId());
    }

    private static final class PreparedImportRow {
        final Expense expense;
        final String pendingLedgerName;
        final long existingLedgerId;
        final String pendingToLedgerName;

        PreparedImportRow(Expense expense, String pendingLedgerName, long existingLedgerId, String pendingToLedgerName) {
            this.expense = expense;
            this.pendingLedgerName = pendingLedgerName;
            this.existingLedgerId = existingLedgerId;
            this.pendingToLedgerName = pendingToLedgerName;
        }
    }

    private CsvRetryEngine.RowSink createRowSink(final long fallbackLedgerId) {
        return new CsvRetryEngine.RowSink() {
            @Override
            public void insert(CsvExpenseParser.ParsedRow row) throws Exception {
                PreparedImportRow prepared = prepareRowForInsert(
                        row, fallbackLedgerId, ledgerIdsByName(), Collections.<String>emptySet());
                if (prepared == null) {
                    throw new IllegalStateException("转账行缺少有效的「转入:账本名」标记");
                }
                commitPreparedRows(Collections.singletonList(prepared));
            }
        };
    }

    /** 首次导入与重试共用的行组装：支持行内指定账本名与标签，未指定时归入当前写入账本。 */
    Expense buildExpenseForInsert(CsvExpenseParser.ParsedRow row, long fallbackLedgerId) {
        PreparedImportRow prepared = prepareRowForInsert(
                row, fallbackLedgerId, ledgerIdsByName(), Collections.<String>emptySet());
        if (prepared == null) {
            return null;
        }
        long targetLedgerId = prepared.pendingLedgerName != null
                ? resolveOrCreateLedgerByName(prepared.pendingLedgerName, fallbackLedgerId)
                : prepared.existingLedgerId;
        prepared.expense.setLedgerId(targetLedgerId);
        return prepared.expense;
    }

    private PreparedImportRow prepareRowForInsert(
            CsvExpenseParser.ParsedRow row,
            long fallbackLedgerId,
            Map<String, Long> existingLedgers,
            Set<String> plannedNewLedgers) {
        String trimmedLedger = row.ledgerName == null ? "" : row.ledgerName.trim();
        long existingLedgerId;
        String pendingLedgerName;
        if (trimmedLedger.isEmpty()) {
            existingLedgerId = fallbackLedgerId;
            pendingLedgerName = null;
        } else if (existingLedgers.containsKey(trimmedLedger)) {
            existingLedgerId = existingLedgers.get(trimmedLedger);
            pendingLedgerName = null;
        } else {
            existingLedgerId = -1L;
            pendingLedgerName = trimmedLedger;
        }

        if (row.type == CsvExpenseParser.TYPE_TRANSFER) {
            PreparedImportRow transfer = prepareTransferRow(
                    row, existingLedgerId, pendingLedgerName, existingLedgers, plannedNewLedgers);
            if (transfer != null && row.tags != null && !row.tags.isEmpty()) {
                transfer.expense.setTags(row.tags);
            }
            return transfer;
        }
        Expense expense = toExpense(row);
        if (pendingLedgerName == null) {
            expense.setLedgerId(existingLedgerId);
        }
        if (row.tags != null && !row.tags.isEmpty()) {
            expense.setTags(row.tags);
        }
        return new PreparedImportRow(expense, pendingLedgerName, existingLedgerId, null);
    }

    private PreparedImportRow prepareTransferRow(
            CsvExpenseParser.ParsedRow row,
            long activeLedgerId,
            String pendingLedgerName,
            Map<String, Long> existingLedgers,
            Set<String> plannedNewLedgers) {
        String note = row.note == null ? "" : row.note.trim();
        if (!note.startsWith(CsvExpenseParser.TRANSFER_NOTE_PREFIX)) {
            return null;
        }
        String rest = note.substring(CsvExpenseParser.TRANSFER_NOTE_PREFIX.length()).trim();
        Long toLedgerId = existingLedgers.get(rest);
        String pendingToLedgerName = (toLedgerId == null && plannedNewLedgers.contains(rest)) ? rest : null;
        String remainNote = "";
        if (toLedgerId == null && pendingToLedgerName == null) {
            int spaceIndex = rest.indexOf(' ');
            if (spaceIndex > 0) {
                String candidate = rest.substring(0, spaceIndex);
                toLedgerId = existingLedgers.get(candidate);
                if (toLedgerId == null && plannedNewLedgers.contains(candidate)) {
                    pendingToLedgerName = candidate;
                }
                remainNote = rest.substring(spaceIndex + 1).trim();
            }
        }
        if (toLedgerId == null && pendingToLedgerName == null) {
            return null;
        }
        if (pendingLedgerName == null && toLedgerId != null && toLedgerId == activeLedgerId) {
            return null;
        }
        if (pendingLedgerName != null && pendingLedgerName.equals(pendingToLedgerName)) {
            return null;
        }
        Expense expense = new Expense("转账", row.amount, CsvExpenseParser.TYPE_TRANSFER,
                row.date, remainNote);
        if (pendingLedgerName == null) {
            expense.setLedgerId(activeLedgerId);
        }
        if (toLedgerId != null) {
            expense.setToLedgerId(toLedgerId);
        }
        return new PreparedImportRow(expense, pendingLedgerName, activeLedgerId, pendingToLedgerName);
    }

    private void commitPreparedRows(List<PreparedImportRow> preparedRows) {
        if (preparedRows.isEmpty()) {
            return;
        }
        store.runInTransaction(() -> {
            Map<String, Long> ledgerByName = ledgerIdsByName();
            for (PreparedImportRow prepared : preparedRows) {
                long ledgerId;
                if (prepared.pendingLedgerName != null) {
                    Long resolved = ledgerByName.get(prepared.pendingLedgerName);
                    if (resolved == null) {
                        resolved = store.createLedger(prepared.pendingLedgerName);
                        ledgerByName.put(prepared.pendingLedgerName, resolved);
                    }
                    ledgerId = resolved;
                } else {
                    ledgerId = prepared.existingLedgerId;
                }
                prepared.expense.setLedgerId(ledgerId);
                if (prepared.pendingToLedgerName != null) {
                    Long targetId = ledgerByName.get(prepared.pendingToLedgerName);
                    if (targetId == null) {
                        targetId = store.createLedger(prepared.pendingToLedgerName);
                        ledgerByName.put(prepared.pendingToLedgerName, targetId);
                    }
                    prepared.expense.setToLedgerId(targetId);
                }
                store.insertExpense(prepared.expense);
            }
        });
    }

    private Expense toExpense(CsvExpenseParser.ParsedRow row) {
        int type = row.type == CsvExpenseParser.TYPE_INCOME
                ? ExpenseRepository.TYPE_INCOME : ExpenseRepository.TYPE_EXPENSE;
        return new Expense(row.category, row.amount, type, row.date, row.note);
    }

    private void recordFailedLine(int lineNo, String line, String reason) {
        String excerpt = line.length() > 60 ? line.substring(0, 60) + "..." : line;
        lastImportErrors.add("第" + lineNo + "行导入失败（" + reason + "）: " + excerpt);
        failedImportRows.add(new CsvRetryEngine.FailedRow(lineNo, line));
    }

    /** 导入预览：只读解析，统计行数、日期范围并比对 SHA-256 文件指纹判断是否重复导入。 */
    public CsvExpenseParser.ImportStats analyzeImport(Uri uri) throws Exception {
        return analyzeCsvBytes(readAllBytes(uri));
    }

    CsvExpenseParser.ImportStats analyzeCsvBytes(byte[] bytes) {
        String fileHash = sha256Hex(bytes);
        boolean isDuplicate = store.hasImportedCsvHash(fileHash);
        String content = decodeCsvBytes(bytes);
        List<String> records = CsvExpenseParser.splitCsvRecords(content);
        CsvExpenseParser.ImportStats base = CsvExpenseParser.analyzeLines(
                records.subList(records.isEmpty() ? 0 : 1, records.size()));
        return new CsvExpenseParser.ImportStats(
                base.totalLines,
                base.validCount,
                base.failedCount,
                base.minDate,
                base.maxDate,
                fileHash,
                isDuplicate
        );
    }

    public int importFromExcel(Uri uri) throws Exception {
        byte[] bytes = readAllBytes(uri);
        return importFromCsvBytes(bytes);
    }

    private static final class ParsedLineEntry {
        final int lineNo;
        final String rawLine;
        final CsvExpenseParser.ParseOutcome outcome;

        ParsedLineEntry(int lineNo, String rawLine, CsvExpenseParser.ParseOutcome outcome) {
            this.lineNo = lineNo;
            this.rawLine = rawLine;
            this.outcome = outcome;
        }
    }

    /**
     * 导入 CSV 字节流（契约）：
     * 1. 转账行的「转入:账本名」允许前向引用同一 CSV 中任意合法非转账行（或经已解析转账行传递）首次声明的新账本，结果与行顺序无关；
     * 2. 无效行不声明账本、不会创建空账本；未知目标、自转以及无非转账锚点的转账环均一致拒绝；
     * 3. 全部有效行在同一事务内提交，事务失败整体回滚。
     */
    public int importFromCsvBytes(byte[] bytes) {
        String fileHash = sha256Hex(bytes);
        synchronized (importLock) {
            String content = decodeCsvBytes(bytes);
            long fallbackLedgerId = store.resolveWriteLedgerId();
            lastImportLedgerId = fallbackLedgerId;
            lastImportErrors.clear();
            failedImportRows.clear();

            Map<String, Long> existingLedgers = ledgerIdsByName();
            Set<String> plannedNewLedgers = new HashSet<>();
            List<ParsedLineEntry> entries = new ArrayList<>();
            List<String> records = CsvExpenseParser.splitCsvRecords(content);
            int lineNo = 0;
            for (String line : records) {
                lineNo++;
                if (lineNo == 1) {
                    continue; // 表头
                }
                CsvExpenseParser.ParseOutcome parseResult = CsvExpenseParser.parse(line);
                entries.add(new ParsedLineEntry(lineNo, line, parseResult));
                // Pass 1：仅合法非转账行预声明新账本名（无效行与未锚定转账环不声明）
                if (parseResult.success && parseResult.row.type != CsvExpenseParser.TYPE_TRANSFER) {
                    String declaredLedger = parseResult.row.ledgerName == null
                            ? "" : parseResult.row.ledgerName.trim();
                    if (!declaredLedger.isEmpty() && !existingLedgers.containsKey(declaredLedger)) {
                        plannedNewLedgers.add(declaredLedger);
                    }
                }
            }

            // Pass 2（不动点）：反复解析转账行，直到没有新的转账行或源新账本可被解锁
            PreparedImportRow[] resolvedByIndex = new PreparedImportRow[entries.size()];
            boolean progressed = true;
            while (progressed) {
                progressed = false;
                for (int i = 0; i < entries.size(); i++) {
                    if (resolvedByIndex[i] != null) {
                        continue;
                    }
                    ParsedLineEntry entry = entries.get(i);
                    if (!entry.outcome.success || entry.outcome.row.type != CsvExpenseParser.TYPE_TRANSFER) {
                        continue;
                    }
                    PreparedImportRow prepared = prepareRowForInsert(
                            entry.outcome.row, fallbackLedgerId, existingLedgers, plannedNewLedgers);
                    if (prepared != null) {
                        resolvedByIndex[i] = prepared;
                        if (prepared.pendingLedgerName != null) {
                            plannedNewLedgers.add(prepared.pendingLedgerName);
                        }
                        progressed = true;
                    }
                }
            }

            // Pass 3：严格按原始行序输出待提交列表或错误报告
            List<PreparedImportRow> toInsert = new ArrayList<>();
            for (int i = 0; i < entries.size(); i++) {
                ParsedLineEntry entry = entries.get(i);
                if (!entry.outcome.success) {
                    recordFailedLine(entry.lineNo, entry.rawLine, entry.outcome.errorMessage);
                    continue;
                }
                if (entry.outcome.row.type == CsvExpenseParser.TYPE_TRANSFER) {
                    PreparedImportRow prepared = resolvedByIndex[i];
                    if (prepared == null) {
                        recordFailedLine(entry.lineNo, entry.rawLine, "转账行缺少有效的「转入:账本名」标记");
                    } else {
                        toInsert.add(prepared);
                    }
                } else {
                    PreparedImportRow prepared = prepareRowForInsert(
                            entry.outcome.row, fallbackLedgerId, existingLedgers, plannedNewLedgers);
                    if (prepared == null) {
                        recordFailedLine(entry.lineNo, entry.rawLine, "记录无法解析");
                    } else {
                        toInsert.add(prepared);
                    }
                }
            }
            if (!toInsert.isEmpty()) {
                commitPreparedRows(toInsert);
                store.recordImportedCsvHash(fileHash);
            }
            return toInsert.size();
        }
    }

    private byte[] readAllBytes(Uri uri) throws Exception {
        try (InputStream stream = context.getContentResolver().openInputStream(uri)) {
            if (stream == null) throw new IllegalStateException("无法读取 CSV 文件");
            return ArchiveIO.INSTANCE.read(stream, ArchiveIO.MAX_TEXT);
        }
    }

    static String decodeCsvBytes(byte[] bytes) {
        try {
            return stripBom(StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString());
        } catch (CharacterCodingException invalidUtf8) {
            try {
                return stripBom(CHARSET_GBK.newDecoder().decode(ByteBuffer.wrap(bytes)).toString());
            } catch (CharacterCodingException invalidGbk) {
                throw new IllegalArgumentException("CSV 编码无效，请使用 UTF-8 或 GBK");
            }
        }
    }

    private String sha256Hex(byte[] bytes) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(bytes);
            StringBuilder hex = new StringBuilder(hash.length * 2);
            for (byte b : hash) {
                hex.append(String.format(Locale.US, "%02x", b & 0xff));
            }
            return hex.toString();
        } catch (Exception ignored) {
            return "";
        }
    }

    private static String stripBom(String text) {
        if (text != null && !text.isEmpty() && text.charAt(0) == '\uFEFF') {
            return text.substring(1);
        }
        return text;
    }

    static String escapeCsv(String value, boolean guardFormulas) {
        if (value == null) {
            return "";
        }
        String normalized = value.replace("\r\n", "\n").replace("\r", "\n").trim();
        if (guardFormulas && !normalized.isEmpty()) {
            char first = normalized.charAt(0);
            if (first == '=' || first == '+' || first == '-' || first == '@') {
                normalized = "'" + normalized;
            }
        }
        if (normalized.contains(",") || normalized.contains("\"") || normalized.contains("\n")) {
            return "\"" + normalized.replace("\"", "\"\"") + "\"";
        }
        return normalized;
    }
}
