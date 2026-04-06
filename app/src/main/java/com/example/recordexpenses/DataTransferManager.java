package com.example.recordexpenses;

import android.content.Context;
import android.net.Uri;

import com.example.recordexpenses.database.DatabaseProvider;
import com.example.recordexpenses.model.Expense;

import java.io.InputStream;
import java.io.OutputStream;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

import jxl.Cell;
import jxl.CellType;
import jxl.DateCell;
import jxl.Sheet;
import jxl.Workbook;
import jxl.WorkbookSettings;
import jxl.write.DateTime;
import jxl.write.Label;
import jxl.write.Number;
import jxl.write.WritableSheet;
import jxl.write.WritableWorkbook;
import jxl.write.WriteException;

public class DataTransferManager {

    private static final String[] HEADERS = {"日期", "分类", "类型", "金额", "备注"};
    private static final String TYPE_EXPENSE = "支出";
    private static final String TYPE_INCOME = "收入";

    private final Context context;
    private final SimpleDateFormat dateFormat = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault());

    public DataTransferManager(Context context) {
        this.context = context.getApplicationContext();
    }

    public void exportToExcel(Uri uri) throws Exception {
        List<Expense> expenses = DatabaseProvider.getDatabase(context).expenseDao().getAllExpenses();
        OutputStream outputStream = context.getContentResolver().openOutputStream(uri);
        if (outputStream == null) {
            throw new IllegalStateException("Output stream unavailable");
        }

        WritableWorkbook workbook = null;
        try {
            workbook = Workbook.createWorkbook(outputStream);
            WritableSheet sheet = workbook.createSheet("账单", 0);
            writeHeaders(sheet);
            for (int i = 0; i < expenses.size(); i++) {
                writeExpenseRow(sheet, i + 1, expenses.get(i));
            }
            workbook.write();
        } finally {
            if (workbook != null) {
                workbook.close();
            } else {
                outputStream.close();
            }
        }
    }

    public int importFromExcel(Uri uri) throws Exception {
        Workbook workbook = null;
        InputStream inputStream = context.getContentResolver().openInputStream(uri);
        if (inputStream == null) {
            throw new IllegalStateException("Input stream unavailable");
        }

        int importedCount = 0;
        try {
            WorkbookSettings settings = new WorkbookSettings();
            settings.setEncoding("UTF-8");
            workbook = Workbook.getWorkbook(inputStream, settings);
            Sheet sheet = workbook.getSheet(0);
            if (sheet == null) {
                return 0;
            }

            for (int row = 1; row < sheet.getRows(); row++) {
                Expense expense = parseExpense(sheet, row);
                if (expense == null) {
                    continue;
                }
                DatabaseProvider.getDatabase(context).expenseDao().insertExpense(expense);
                importedCount++;
            }
        } finally {
            if (workbook != null) {
                workbook.close();
            } else {
                inputStream.close();
            }
        }
        return importedCount;
    }

    private void writeHeaders(WritableSheet sheet) throws WriteException {
        for (int i = 0; i < HEADERS.length; i++) {
            sheet.addCell(new Label(i, 0, HEADERS[i]));
        }
    }

    private void writeExpenseRow(WritableSheet sheet, int row, Expense expense) throws WriteException {
        sheet.addCell(new DateTime(0, row, expense.getDate()));
        sheet.addCell(new Label(1, row, expense.getCategory()));
        sheet.addCell(new Label(2, row, expense.getType() == ExpenseRepository.TYPE_INCOME ? TYPE_INCOME : TYPE_EXPENSE));
        sheet.addCell(new Number(3, row, expense.getAmount()));
        sheet.addCell(new Label(4, row, expense.getNote() == null ? "" : expense.getNote()));
    }

    private Expense parseExpense(Sheet sheet, int row) throws ParseException {
        String category = getContents(sheet, 1, row);
        String typeText = getContents(sheet, 2, row);
        String amountText = getContents(sheet, 3, row);
        if (category.isEmpty() || typeText.isEmpty() || amountText.isEmpty()) {
            return null;
        }

        int type = TYPE_INCOME.equals(typeText) ? ExpenseRepository.TYPE_INCOME : ExpenseRepository.TYPE_EXPENSE;
        double amount = Double.parseDouble(amountText);
        Date date = getDateValue(sheet, 0, row);
        String note = getContents(sheet, 4, row);
        return new Expense(category, amount, type, date, note);
    }

    private String getContents(Sheet sheet, int column, int row) {
        Cell cell = sheet.getCell(column, row);
        return cell == null ? "" : cell.getContents().trim();
    }

    private Date getDateValue(Sheet sheet, int column, int row) throws ParseException {
        Cell cell = sheet.getCell(column, row);
        if (cell == null || cell.getContents().trim().isEmpty()) {
            return new Date();
        }
        if (cell.getType() == CellType.DATE || cell.getType() == CellType.DATE_FORMULA) {
            return ((DateCell) cell).getDate();
        }
        return dateFormat.parse(cell.getContents().trim());
    }
}
