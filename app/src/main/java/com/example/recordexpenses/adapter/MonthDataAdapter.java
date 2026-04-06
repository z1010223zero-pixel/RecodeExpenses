package com.example.recordexpenses.adapter;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.TextView;

import com.example.recordexpenses.R;

import java.util.List;
import java.util.Locale;

public class MonthDataAdapter extends BaseAdapter {
    private Context context;
    private List<MonthData> monthDataList;

    public static class MonthData {
        public String month;
        public double income;
        public double expense;
        public double balance;

        public MonthData(String month, double income, double expense) {
            this.month = month;
            this.income = income;
            this.expense = expense;
            this.balance = income - expense;
        }
    }

    public MonthDataAdapter(Context context, List<MonthData> monthDataList) {
        this.context = context;
        this.monthDataList = monthDataList;
    }

    @Override
    public int getCount() {
        return monthDataList.size();
    }

    @Override
    public Object getItem(int position) {
        return monthDataList.get(position);
    }

    @Override
    public long getItemId(int position) {
        return position;
    }

    @Override
    public View getView(int position, View convertView, ViewGroup parent) {
        View view = convertView;
        if (view == null) {
            view = LayoutInflater.from(context).inflate(R.layout.item_month_data, parent, false);
        }

        MonthData data = monthDataList.get(position);
        TextView tvMonth = view.findViewById(R.id.tv_month);
        TextView tvMonthIncome = view.findViewById(R.id.tv_month_income);
        TextView tvMonthExpense = view.findViewById(R.id.tv_month_expense);
        TextView tvMonthBalance = view.findViewById(R.id.tv_month_balance);

        tvMonth.setText(data.month);
        tvMonthIncome.setText(String.format(Locale.getDefault(), "%.2f", data.income));
        tvMonthExpense.setText(String.format(Locale.getDefault(), "%.2f", data.expense));
        
        if (data.balance >= 0) {
            tvMonthBalance.setTextColor(context.getResources().getColor(R.color.textIncome));
            tvMonthBalance.setText("+" + String.format(Locale.getDefault(), "%.2f", data.balance));
        } else {
            tvMonthBalance.setTextColor(context.getResources().getColor(R.color.textExpense));
            tvMonthBalance.setText(String.format(Locale.getDefault(), "%.2f", data.balance));
        }

        return view;
    }
}