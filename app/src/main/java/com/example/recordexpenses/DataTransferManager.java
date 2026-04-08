package com.example.recordexpenses;

import android.content.Context;
import android.net.Uri;

import com.example.recordexpenses.database.DatabaseProvider;
import com.example.recordexpenses.model.Expense;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class DataTransferManager {

    private static final String[] HEADERS = {"日期", "分类", "类型", "金额", "备注"};
    private static final String TYPE_EXPENSE = "支出";
    private static final String TYPE_INCOME = "收入";

    private final Context context;
    private final SimpleDateFormat dateFormat = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault());
    private final List<String> lastImportErrors = new ArrayList<>();
    private final List<String> failedImportRows = new ArrayList<>();

    public DataTransferManager(Context context) {
        this.context = context.getApplicationContext();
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

    public int retryFailedRows() {
        if (failedImportRows.isEmpty()) {
            return 0;
        }
        int success = 0;
        List<String> rows = new ArrayList<>(failedImportRows);
        failedImportRows.clear();
        for (String row : rows) {
            Expense expense = parseExpense(row);
            if (expense == null) {
                failedImportRows.add(row);
                continue;
            }
            DatabaseProvider.getDatabase(context).expenseDao().insertExpense(expense);
            success++;
        }
        return success;
    }

    // 为兼容现有调用，方法名保留，但实现改为 CSV。
    public int importFromExcel(Uri uri) throws Exception {
        InputStream inputStream = context.getContentResolver().openInputStream(uri);
        if (inputStream == null) {
            throw new IllegalStateException("Input stream unavailable");
        }

        int importedCount = 0;
        lastImportErrors.clear();
        failedImportRows.clear();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(inputStream, StandardCharsets.UTF_8))) {
            String line;
            boolean isFirstLine = true;
            int lineNo = 0;
            while ((line = reader.readLine()) != null) {
                lineNo++;
                if (isFirstLine) {
                    isFirstLine = false;
                    continue;
                }
                Expense expense = parseExpense(line);
                if (expense == null) {
                    String excerpt = line.length() > 60 ? line.substring(0, 60) + "..." : line;
                    lastImportErrors.add("第" + lineNo + "行格式错误: " + excerpt);
                    failedImportRows.add(line);
                    continue;
                }
                DatabaseProvider.getDatabase(context).expenseDao().insertExpense(expense);
                importedCount++;
            }
        }
        return importedCount;
    }

    private Expense parseExpense(String csvLine) {
        String[] values = splitCsv(csvLine);
        if (values.length < 5) {
            return null;
        }
        try {
            Date date = values[0].trim().isEmpty() ? new Date() : dateFormat.parse(values[0].trim());
            String category = values[1].trim();
            int type = TYPE_INCOME.equals(values[2].trim()) ? ExpenseRepository.TYPE_INCOME : ExpenseRepository.TYPE_EXPENSE;
            double amount = Double.parseDouble(values[3].trim());
            String note = values[4].trim();
            if (category.isEmpty() || amount <= 0) {
                return null;
            }
            return new Expense(category, amount, type, date, note);
        } catch (Exception exception) {
            return null;
        }
    }

    private String[] splitCsv(String line) {
        return line.split(",", -1);
    }

    private String escapeCsv(String value) {
        if (value == null) {
            return "";
        }
        return value.replace(",", "，").replace("\n", " ").trim();
    }
}
