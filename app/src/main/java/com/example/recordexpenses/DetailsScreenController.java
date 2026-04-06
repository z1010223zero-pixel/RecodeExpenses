package com.example.recordexpenses;

import android.content.Intent;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import androidx.fragment.app.FragmentActivity;

import com.example.recordexpenses.adapter.ExpenseAdapter;
import com.example.recordexpenses.model.Expense;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;

public class DetailsScreenController {

    private final FragmentActivity activity;
    private final ExpenseRepository repository;
    private final List<Expense> expenses = new ArrayList<>();
    private final ExpenseAdapter adapter;
    private final TextView tvDate;
    private final TextView tvIncomeAmount;
    private final TextView tvExpenseAmount;
    private int selectedYear;
    private int selectedMonth;

    public DetailsScreenController(FragmentActivity activity, View rootView) {
        this.activity = activity;
        repository = new ExpenseRepository(activity);
        tvDate = rootView.findViewById(R.id.tv_date);
        tvIncomeAmount = rootView.findViewById(R.id.tv_income_amount);
        tvExpenseAmount = rootView.findViewById(R.id.tv_expense_amount);
        ListView lvExpenses = rootView.findViewById(R.id.lv_expenses);
        adapter = new ExpenseAdapter(activity, expenses);
        lvExpenses.setAdapter(adapter);

        LinearLayout actionBill = rootView.findViewById(R.id.action_bill);
        LinearLayout actionChart = rootView.findViewById(R.id.action_chart);
        LinearLayout actionRecord = rootView.findViewById(R.id.action_record);
        LinearLayout actionMore = rootView.findViewById(R.id.action_more);

        if (actionBill != null) {
            actionBill.setOnClickListener(v -> activity.startActivity(new Intent(activity, BillActivity.class)));
        }
        if (actionChart != null) {
            actionChart.setOnClickListener(v -> activity.startActivity(new Intent(activity, ChartActivity.class)));
        }
        if (actionRecord != null) {
            actionRecord.setOnClickListener(v -> activity.startActivity(new Intent(activity, RecordActivity.class)));
        }
        if (actionMore != null) {
            actionMore.setOnClickListener(v -> activity.startActivity(new Intent(activity, BillActivity.class)));
        }
        View fab = rootView.findViewById(R.id.fab_add);
        if (fab != null) {
            fab.setOnClickListener(v -> activity.startActivity(new Intent(activity, RecordActivity.class)));
        }

        Calendar calendar = Calendar.getInstance();
        selectedYear = calendar.get(Calendar.YEAR);
        selectedMonth = calendar.get(Calendar.MONTH);
        tvDate.setOnClickListener(v -> DatePickerDialogs.showMonthPicker(
                activity,
                selectedYear,
                selectedMonth,
                2020,
                calendar.get(Calendar.YEAR),
                calendar.get(Calendar.YEAR),
                calendar.get(Calendar.MONTH),
                (year, month) -> {
                    selectedYear = year;
                    selectedMonth = month;
                    refresh();
                }
        ));
    }

    public void refresh() {
        new Thread(() -> {
            ExpenseRepository.MonthOverview overview = repository.getMonthOverview(selectedYear, selectedMonth);
            SimpleDateFormat dateFormat = new SimpleDateFormat("yyyy年\nMM月", Locale.getDefault());
            activity.runOnUiThread(() -> {
                tvDate.setText(dateFormat.format(overview.range.start));
                tvIncomeAmount.setText(formatAmount(overview.income));
                tvExpenseAmount.setText(formatAmount(overview.expense));
                expenses.clear();
                expenses.addAll(overview.expenses);
                adapter.notifyDataSetChanged();
            });
        }).start();
    }

    private String formatAmount(double amount) {
        return String.format(Locale.getDefault(), "%.2f", amount);
    }
}
