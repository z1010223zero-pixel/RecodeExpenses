package com.example.recordexpenses;

import android.content.Context;
import android.net.Uri;

import com.example.recordexpenses.database.DatabaseProvider;
import com.example.recordexpenses.model.Expense;

import java.io.ByteArrayOutputStream;
import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.Date;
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
    private final SimpleDateFormat shortDateFormat = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault());
    private final SimpleDateFormat chineseDateFormat = new SimpleDateFormat("yyyy年M月d日", Locale.getDefault());
    private final SimpleDateFormat chineseDateTimeFormat = new SimpleDateFormat("yyyy年M月d日 HH:mm:ss", Locale.getDefault());
    private final List<String> lastImportErrors = new ArrayList<>();
    private final List<FailedImportRow> failedImportRows = new ArrayList<>();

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
                String type = expense.getType() == ExpenseRepository.TYPE_INCOME ? TYPE_INCOME : TYPE_EXPENSE;
                String note = escapeCsv(expense.getNote());
                String category = escapeCsv(expense.getCategory());
                writer.write(dateFormat.format(expense.getDate()) + "," + category + "," + type + "," + expense.getAmount() + "," + note);
                writer.newLine();
            }
            writer.flush();
        }
    }

    public List<String> getLastImportErrors() {
        return new ArrayList<>(lastImportErrors);
    }

    public RetryResult retryFailedRows() {
        if (failedImportRows.isEmpty()) {
            return new RetryResult(0, new ArrayList<>());
        }
        int success = 0;
        long activeLedgerId = expenseRepository.resolveActiveLedgerId();
        List<FailedImportRow> rows = new ArrayList<>(failedImportRows);
        failedImportRows.clear();
        List<String> retryErrors = new ArrayList<>();
        for (FailedImportRow row : rows) {
            ParseResult parseResult = parseExpense(row.rawLine);
            if (!parseResult.success) {
                failedImportRows.add(row);
                retryErrors.add("原第" + row.lineNo + "行重试失败: " + parseResult.errorMessage);
                continue;
            }
            parseResult.expense.setLedgerId(activeLedgerId);
            DatabaseProvider.getDatabase(context).expenseDao().insertExpense(parseResult.expense);
            success++;
        }
        return new RetryResult(success, retryErrors);
    }

    public RetryResult retryFromCorrectedFile(Uri uri) throws Exception {
        int successCount = importFromExcel(uri);
        return new RetryResult(successCount, getLastImportErrors());
    }

    // 为兼容现有调用，方法名保留，但实现改为 CSV。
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
                ParseResult parseResult = parseExpense(line);
                if (!parseResult.success) {
                    String excerpt = line.length() > 60 ? line.substring(0, 60) + "..." : line;
                    lastImportErrors.add("第" + lineNo + "行导入失败（" + parseResult.errorMessage + "）: " + excerpt);
                    failedImportRows.add(new FailedImportRow(lineNo, line));
                    continue;
                }
                parseResult.expense.setLedgerId(activeLedgerId);
                DatabaseProvider.getDatabase(context).expenseDao().insertExpense(parseResult.expense);
                importedCount++;
            }
        }
        return importedCount;
    }

    private ParseResult parseExpense(String csvLine) {
        String[] values = splitCsv(csvLine);
        if (values.length < 5) {
            return ParseResult.fail("字段数量不足");
        }
        try {
            CsvSchema schema = detectSchema(values);
            Date date = parseDate(values[schema.dateIndex]);
            if (date == null) {
                return ParseResult.fail("日期解析失败");
            }
            String category = cleanCell(values[schema.categoryIndex]);
            String typeText = normalizeTypeText(values[schema.typeIndex]);
            int type;
            if (TYPE_INCOME.equals(typeText)) {
                type = ExpenseRepository.TYPE_INCOME;
            } else if (TYPE_EXPENSE.equals(typeText)) {
                type = ExpenseRepository.TYPE_EXPENSE;
            } else {
                return ParseResult.fail("类型仅支持“收入/支出”");
            }
            double amount = Double.parseDouble(cleanCell(values[schema.amountIndex]));
            String note = schema.noteIndex >= 0 && schema.noteIndex < values.length ? cleanCell(values[schema.noteIndex]) : "";
            if (category.isEmpty() || amount <= 0) {
                return ParseResult.fail("分类为空或金额小于等于0");
            }
            return ParseResult.success(new Expense(category, amount, type, date, note));
        } catch (Exception exception) {
            return ParseResult.fail("字段格式不合法");
        }
    }

    private String[] splitCsv(String line) {
        List<String> values = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean inQuotes = false;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (c == '"') {
                if (inQuotes && i + 1 < line.length() && line.charAt(i + 1) == '"') {
                    current.append('"');
                    i++;
                } else {
                    inQuotes = !inQuotes;
                }
                continue;
            }
            if (c == ',' && !inQuotes) {
                values.add(current.toString());
                current.setLength(0);
                continue;
            }
            current.append(c);
        }
        values.add(current.toString());
        return values.toArray(new String[0]);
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

    private Date parseDate(String raw) throws ParseException {
        String value = cleanCell(raw);
        if (value.isEmpty()) {
            return new Date();
        }
        ParseException lastException = null;
        for (SimpleDateFormat format : getSupportedDateFormats()) {
            try {
                format.setLenient(false);
                return format.parse(value);
            } catch (ParseException exception) {
                lastException = exception;
            }
        }
        if (lastException != null) {
            throw lastException;
        }
        return null;
    }

    private List<SimpleDateFormat> getSupportedDateFormats() {
        List<SimpleDateFormat> formats = new ArrayList<>();
        formats.add(dateFormat);
        formats.add(shortDateFormat);
        formats.add(chineseDateTimeFormat);
        formats.add(chineseDateFormat);
        return formats;
    }

    private String cleanCell(String value) {
        return value == null ? "" : stripBom(value).trim();
    }

    private String normalizeTypeText(String value) {
        String normalized = cleanCell(value);
        if ("支出".equals(normalized) || "收入".equals(normalized)) {
            return normalized;
        }
        if (normalized.contains("支")) {
            return TYPE_EXPENSE;
        }
        if (normalized.contains("收")) {
            return TYPE_INCOME;
        }
        return normalized;
    }

    private CsvSchema detectSchema(String[] values) {
        if (values.length >= 6) {
            return new CsvSchema(0, 2, 1, 4, 5);
        }
        return new CsvSchema(0, 1, 2, 3, 4);
    }

    private String escapeCsv(String value) {
        if (value == null) {
            return "";
        }
        return value.replace(",", "，").replace("\n", " ").trim();
    }

    private static class CsvSchema {
        final int dateIndex;
        final int categoryIndex;
        final int typeIndex;
        final int amountIndex;
        final int noteIndex;

        CsvSchema(int dateIndex, int categoryIndex, int typeIndex, int amountIndex, int noteIndex) {
            this.dateIndex = dateIndex;
            this.categoryIndex = categoryIndex;
            this.typeIndex = typeIndex;
            this.amountIndex = amountIndex;
            this.noteIndex = noteIndex;
        }
    }

    private static class FailedImportRow {
        final int lineNo;
        final String rawLine;

        FailedImportRow(int lineNo, String rawLine) {
            this.lineNo = lineNo;
            this.rawLine = rawLine;
        }
    }

    private static class ParseResult {
        final boolean success;
        final Expense expense;
        final String errorMessage;

        private ParseResult(boolean success, Expense expense, String errorMessage) {
            this.success = success;
            this.expense = expense;
            this.errorMessage = errorMessage;
        }

        static ParseResult success(Expense expense) {
            return new ParseResult(true, expense, "");
        }

        static ParseResult fail(String errorMessage) {
            return new ParseResult(false, null, errorMessage);
        }
    }
}
