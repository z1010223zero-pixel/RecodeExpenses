package com.example.recordexpenses.adapter;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.ImageView;
import android.widget.TextView;

import com.example.recordexpenses.CategoryCatalog;
import com.example.recordexpenses.R;
import com.example.recordexpenses.model.Expense;

import java.text.SimpleDateFormat;
import java.util.List;
import java.util.Locale;

public class ExpenseAdapter extends BaseAdapter {
    private Context context;
    private List<Expense> expenses;
    private SimpleDateFormat dateFormat;

    public ExpenseAdapter(Context context, List<Expense> expenses) {
        this.context = context;
        this.expenses = expenses;
        this.dateFormat = new SimpleDateFormat("MM月dd日 EEEE", Locale.getDefault());
    }

    @Override
    public int getCount() {
        return expenses.size();
    }

    @Override
    public Object getItem(int position) {
        return expenses.get(position);
    }

    @Override
    public long getItemId(int position) {
        return expenses.get(position).getId();
    }

    @Override
    public View getView(int position, View convertView, ViewGroup parent) {
        View view = convertView;
        if (view == null) {
            view = LayoutInflater.from(context).inflate(R.layout.item_expense, parent, false);
        }

        Expense expense = expenses.get(position);
        TextView tvDate = view.findViewById(R.id.tv_date);
        TextView tvCategory = view.findViewById(R.id.tv_category);
        TextView tvAmount = view.findViewById(R.id.tv_amount);
        ImageView ivCategory = view.findViewById(R.id.iv_category);

        tvDate.setText(dateFormat.format(expense.getDate()));
        tvCategory.setText(expense.getCategory());
        ivCategory.setImageResource(CategoryCatalog.getIconForName(expense.getCategory()));
        
        if (expense.getType() == 0) {
            tvAmount.setTextColor(context.getResources().getColor(R.color.textExpense));
            tvAmount.setText(String.format(Locale.getDefault(), "-%.2f", expense.getAmount()));
        } else {
            tvAmount.setTextColor(context.getResources().getColor(R.color.textIncome));
            tvAmount.setText(String.format(Locale.getDefault(), "+%.2f", expense.getAmount()));
        }

        return view;
    }
}
