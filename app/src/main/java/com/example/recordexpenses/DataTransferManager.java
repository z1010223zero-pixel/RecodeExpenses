package com.example.recordexpenses;

import android.content.Context;
import android.net.Uri;

import com.example.recordexpenses.database.DatabaseProvider;
import com.example.recordexpenses.model.Expense;
import com.example.recordexpenses.model.Ledger;

import java.io.ByteArrayOutputStream;
import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class DataTransferManager {

    private static final String[] HEADERS = {"日期", "分类", "类型", "金额", "备注"};
    private static final String TYPE_EXPENSE = "支出";
    private static final String TYPE_INCOME = "收入";
    private static final Charset CHARSET_GBK = Charset.forName("GBK");

    private final Context context;
    private final ExpenseRepository expenseRepository;
    private final SimpleDateFormat dateFormat = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault());
    private final List<String> lastImportErrors = new ArrayList<>();
    private final List<CsvRetryEngine.FailedRow> failedImportRows = new ArrayList<>();

    public static class RetryResult {
        public final int successCount;
        public final List<String> failedErrors;

        RetryResult(int successCount, List<String> failedErrors) {
            this.successCount = successCount;
            this.failedErrors = failedErrors;
        }
    }

    public DataTransferManager(Context context) {
        this.context = context.getApplicationContext();
        this.expenseRepository = new ExpenseRepository(this.context);
    }

    // 为兼容现有调用，方法名保留，但实现改为 CSV。
    public void exportToExcel(Uri uri) throws Exception {
        List<Expense> expenses = DatabaseProvider.getDatabase(context).expenseDao().getAllExpenses();
        OutputStream outputStream = context.getContentResolver().openOutputStream(uri);
        if (outputStream == null) {
            throw new IllegalStateException("Output stream unavailable");
        }

        try (BufferedWriter writer = new BufferedWriter(new OutputStreamWriter(outputStream, StandardCharsets.UTF_8))) {
            writer.write(String.join(",", HEADERS));
            writer.newLine();
            for (Expense expense : expenses) {
                writer.write(exportLine(expense));
                writer.newLine();
            }
            writer.flush();
        }
    }

    /** 单行序列化；转账行类型写「转账」，转入账本以「转入:账本名」编码在备注列。 */
    private String exportLine(Expense expense) {
        String category = escapeCsv(expense.getCategory());
        String type;
        String note = expense.getNote() == null ? "" : expense.getNote().trim();
        if (expense.getType() == ExpenseRepository.TYPE_INCOME) {
            type = TYPE_INCOME;
            note = escapeCsv(note);
        } else if (expense.getType() == CsvExpenseParser.TYPE_TRANSFER) {
            type = CsvExpenseParser.TYPE_TRANSFER_TEXT;
            String targetName = ledgerNameById(expense.getToLedgerId());
            String transferNote = targetName == null
                    ? note
                    : (CsvExpenseParser.TRANSFER_NOTE_PREFIX + targetName
                        + (note.isEmpty() ? "" : " " + note));
            note = escapeCsv(transferNote.trim());
        } else {
            type = TYPE_EXPENSE;
            note = escapeCsv(note);
        }
        return dateFormat.format(expense.getDate()) + "," + category + "," + type + ","
                + expense.getAmount() + "," + note;
    }

    private String ledgerNameById(Long ledgerId) {
        if (ledgerId == null) {
            return null;
        }
        for (Ledger ledger : expenseRepository.getAllLedgers()) {
            if (ledger.getId() == ledgerId) {
                return ledger.getName();
            }
        }
        return null;
    }

    private Long findLedgerIdByName(String name) {
        if (name == null || name.isEmpty()) {
            return null;
        }
        for (Ledger ledger : expenseRepository.getAllLedgers()) {
            if (ledger.getName().equals(name)) {
                return ledger.getId();
            }
        }
        return null;
    }

    public List<String> getLastImportErrors() {
        return new ArrayList<>(lastImportErrors);
    }

    public List<CsvRetryEngine.FailedRow> getFailedRows() {
        return new ArrayList<>(failedImportRows);
    }

    public RetryResult retryFailedRows() {
        if (failedImportRows.isEmpty()) {
            return new RetryResult(0, new ArrayList<String>());
        }
        CsvRetryEngine.RetryOutcome outcome = CsvRetryEngine.retryRows(
                failedImportRows, createRowParser(), createRowSink());
        failedImportRows.clear();
        failedImportRows.addAll(outcome.remainingRows);
        return new RetryResult(outcome.successCount, outcome.failedErrors);
    }

    // 单行修正重试：按原始行号定位失败行，用修正后的内容重新解析并写入。
    // 修正后仍失败时保留修正后的内容，成功后该行从失败列表中移除。
    public RetryResult retryCorrectedRow(int lineNo, String correctedLine) {
        CsvRetryEngine.RetryOutcome outcome = CsvRetryEngine.retrySingleRow(
                failedImportRows, lineNo, correctedLine, createRowParser(), createRowSink());
        failedImportRows.clear();
        failedImportRows.addAll(outcome.remainingRows);
        return new RetryResult(outcome.successCount, outcome.failedErrors);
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
        final long activeLedgerId = expenseRepository.resolveActiveLedgerId();
        return new CsvRetryEngine.RowSink() {
            @Override
            public void insert(CsvExpenseParser.ParsedRow row) throws Exception {
                Expense expense = toExpense(row);
                expense.setLedgerId(activeLedgerId);
                DatabaseProvider.getDatabase(context).expenseDao().insertExpense(expense);
            }
        };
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

    /**
     * 解析转账行：备注格式「转入:账本名 [原备注]」；转入账本不存在等
     * 异常返回 null，由调用方记为失败行。
     */
    private Expense buildTransferExpense(CsvExpenseParser.ParsedRow row, long activeLedgerId) {
        String note = row.note == null ? "" : row.note.trim();
        if (!note.startsWith(CsvExpenseParser.TRANSFER_NOTE_PREFIX)) {
            return null;
        }
        String rest = note.substring(CsvExpenseParser.TRANSFER_NOTE_PREFIX.length()).trim();
        int spaceIndex = rest.indexOf(' ');
        String targetName = spaceIndex > 0 ? rest.substring(0, spaceIndex) : rest;
        String remainNote = spaceIndex > 0 ? rest.substring(spaceIndex + 1).trim() : "";
        Long toLedgerId = findLedgerIdByName(targetName);
        if (toLedgerId == null) {
            return null;
        }
        Expense expense = new Expense("转账", row.amount, CsvExpenseParser.TYPE_TRANSFER,
                row.date, remainNote);
        expense.setLedgerId(activeLedgerId);
        expense.setToLedgerId(toLedgerId);
        return expense;
    }

    // 为兼容现有调用，方法名保留，但实现改为 CSV。

    /** 导入预览：只读解析，不写库；统计行数与日期范围供用户确认。 */
    public CsvExpenseParser.ImportStats analyzeImport(Uri uri) throws Exception {
        InputStream inputStream = context.getContentResolver().openInputStream(uri);
        if (inputStream == null) {
            throw new IllegalStateException("Input stream unavailable");
        }
        String content;
        try (InputStream stream = inputStream) {
            content = decodeCsv(stream);
        }
        List<String> dataLines = new ArrayList<>();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                new java.io.ByteArrayInputStream(content.getBytes(StandardCharsets.UTF_8)),
                StandardCharsets.UTF_8))) {
            String line;
            boolean isFirstLine = true;
            while ((line = reader.readLine()) != null) {
                if (isFirstLine) {
                    isFirstLine = false;
                    continue;
                }
                dataLines.add(line);
            }
        }
        return CsvExpenseParser.analyzeLines(dataLines);
    }

    public int importFromExcel(Uri uri) throws Exception {
        InputStream inputStream = context.getContentResolver().openInputStream(uri);
        if (inputStream == null) {
            throw new IllegalStateException("Input stream unavailable");
        }

        int importedCount = 0;
        long activeLedgerId = expenseRepository.resolveActiveLedgerId();
        lastImportErrors.clear();
        failedImportRows.clear();
        String content;
        try (InputStream stream = inputStream) {
            content = decodeCsv(stream);
        }
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                new java.io.ByteArrayInputStream(content.getBytes(StandardCharsets.UTF_8)),
                StandardCharsets.UTF_8))) {
            String line;
            boolean isFirstLine = true;
            int lineNo = 0;
            while ((line = reader.readLine()) != null) {
                lineNo++;
                if (isFirstLine) {
                    isFirstLine = false;
                    continue;
                }
                CsvExpenseParser.ParseOutcome parseResult = CsvExpenseParser.parse(line);
                if (!parseResult.success) {
                    recordFailedLine(lineNo, line, parseResult.errorMessage);
                    continue;
                }
                if (parseResult.row.type == CsvExpenseParser.TYPE_TRANSFER) {
                    Expense transferExpense = buildTransferExpense(parseResult.row, activeLedgerId);
                    if (transferExpense == null) {
                        recordFailedLine(lineNo, line, "转账行缺少有效的「转入:账本名」标记");
                        continue;
                    }
                    DatabaseProvider.getDatabase(context).expenseDao().insertExpense(transferExpense);
                    importedCount++;
                    continue;
                }
                Expense expense = toExpense(parseResult.row);
                expense.setLedgerId(activeLedgerId);
                DatabaseProvider.getDatabase(context).expenseDao().insertExpense(expense);
                importedCount++;
            }
        }
        return importedCount;
    }

    private String decodeCsv(InputStream inputStream) throws Exception {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        byte[] buffer = new byte[4096];
        int read;
        while ((read = inputStream.read(buffer)) != -1) {
            output.write(buffer, 0, read);
        }
        byte[] bytes = output.toByteArray();
        String utf8 = new String(bytes, StandardCharsets.UTF_8);
        if (looksReadableCsv(utf8)) {
            return stripBom(utf8);
        }
        return stripBom(new String(bytes, CHARSET_GBK));
    }

    private boolean looksReadableCsv(String text) {
        String normalized = stripBom(text);
        if (normalized.contains("�")) {
            return false;
        }
        return normalized.contains("日期") || normalized.contains("收支") || normalized.contains("分类");
    }

    private String stripBom(String text) {
        if (text != null && !text.isEmpty() && text.charAt(0) == '\uFEFF') {
            return text.substring(1);
        }
        return text;
    }

    private String escapeCsv(String value) {
        if (value == null) {
            return "";
        }
        return value.replace(",", "，").replace("\n", " ").trim();
    }
}
