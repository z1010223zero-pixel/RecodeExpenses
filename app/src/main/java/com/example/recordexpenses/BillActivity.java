package com.example.recordexpenses;

import androidx.appcompat.app.AppCompatActivity;

import android.os.Bundle;
import android.widget.ListView;
import android.widget.TextView;

import androidx.core.content.ContextCompat;

import com.example.recordexpenses.adapter.MonthDataAdapter;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;

public class BillActivity extends AppCompatActivity {

    private TextView tvYear, tvMonthBill, tvYearBill;
    private TextView tvBalanceTitle, tvBalanceAmount, tvBalanceSummary;
    private ListView lvMonthData;
    private MonthDataAdapter adapter;
    private List<MonthDataAdapter.MonthData> monthDataList = new ArrayList<>();
    private boolean isMonthBill = true;
    private ExpenseRepository repository;
    private int selectedYear;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_bill);

        repository = new ExpenseRepository(this);
        selectedYear = Calendar.getInstance().get(Calendar.YEAR);
        initViews();
        setupListeners();
        updateYear();
        loadBillData();
    }

    @Override
    protected void onResume() {
        super.onResume();
        loadBillData();
    }

    private void initViews() {
        tvYear = findViewById(R.id.tv_year);
        tvMonthBill = findViewById(R.id.tv_month_bill);
        tvYearBill = findViewById(R.id.tv_year_bill);
        tvBalanceTitle = findViewById(R.id.tv_balance_title);
        tvBalanceAmount = findViewById(R.id.tv_balance_amount);
        tvBalanceSummary = findViewById(R.id.tv_balance_summary);
        lvMonthData = findViewById(R.id.lv_month_data);

        adapter = new MonthDataAdapter(this, monthDataList);
        lvMonthData.setAdapter(adapter);
    }

    private void setupListeners() {
        tvYear.setOnClickListener(v -> DatePickerDialogs.showYearPicker(
                this,
                selectedYear,
                2020,
                Calendar.getInstance().get(Calendar.YEAR),
                year -> {
                    selectedYear = year;
                    updateYear();
                    loadBillData();
                }
        ));

        tvMonthBill.setOnClickListener(v -> {
            if (!isMonthBill) {
                isMonthBill = true;
                tvMonthBill.setBackgroundResource(R.drawable.tab_selected);
                tvMonthBill.setTextColor(ContextCompat.getColor(this, R.color.textPrimary));
                tvYearBill.setBackgroundResource(0);
                tvYearBill.setTextColor(ContextCompat.getColor(this, R.color.textSecondary));
                loadBillData();
            }
        });

        tvYearBill.setOnClickListener(v -> {
            if (isMonthBill) {
                isMonthBill = false;
                tvYearBill.setBackgroundResource(R.drawable.tab_selected);
                tvYearBill.setTextColor(ContextCompat.getColor(this, R.color.textPrimary));
                tvMonthBill.setBackgroundResource(0);
                tvMonthBill.setTextColor(ContextCompat.getColor(this, R.color.textSecondary));
                loadBillData();
            }
        });
    }

    private void updateYear() {
        tvYear.setText(selectedYear + "年");
    }

    private void loadBillData() {
        new Thread(() -> {
            List<MonthDataAdapter.MonthData> dataList = new ArrayList<>();
            Calendar calendar = Calendar.getInstance();
            int currentYear = calendar.get(Calendar.YEAR);
            int currentMonth = calendar.get(Calendar.MONTH);

            if (isMonthBill) {
                int endMonth = selectedYear == currentYear ? currentMonth : 11;
                for (ExpenseRepository.BillRow row : repository.getMonthBillRows(selectedYear, endMonth)) {
                    dataList.add(new MonthDataAdapter.MonthData(row.label, row.income, row.expense));
                }
            } else {
                for (ExpenseRepository.BillRow row : repository.getYearBillRows()) {
                    dataList.add(new MonthDataAdapter.MonthData(row.label, row.income, row.expense));
                }
            }

            ExpenseRepository.BillSummary summary = repository.getYearSummary(selectedYear);

            runOnUiThread(() -> {
                monthDataList.clear();
                monthDataList.addAll(dataList);
                adapter.notifyDataSetChanged();

                tvBalanceTitle.setText(isMonthBill ? "年结余" : "累计结余");
                tvBalanceSummary.setText(getString(
                        isMonthBill ? R.string.bill_summary_year : R.string.bill_summary_total,
                        String.format(Locale.getDefault(), "%.2f", summary.income),
                        String.format(Locale.getDefault(), "%.2f", summary.expense)
                ));

                if (summary.getBalance() >= 0) {
                    tvBalanceAmount.setTextColor(ContextCompat.getColor(this, R.color.textIncome));
                    tvBalanceAmount.setText("+" + String.format(Locale.getDefault(), "%.2f", summary.getBalance()));
                } else {
                    tvBalanceAmount.setTextColor(ContextCompat.getColor(this, R.color.textExpense));
                    tvBalanceAmount.setText(String.format(Locale.getDefault(), "%.2f", summary.getBalance()));
                }
            });
        }).start();
    }
}
