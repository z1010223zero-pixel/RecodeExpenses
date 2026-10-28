package com.example.recordexpenses.adapter;

import android.content.Context;
import android.text.TextUtils;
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
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class ExpenseAdapter extends BaseAdapter {

    private static final int VIEW_TYPE_GROUP = 0;
    private static final int VIEW_TYPE_EXPENSE = 1;

    private final Context context;
    private final LayoutInflater inflater;
    private final List<RowItem> rows = new ArrayList<>();
    private final SimpleDateFormat groupDateFormat = new SimpleDateFormat("MM月dd日", Locale.getDefault());
    private final SimpleDateFormat weekFormat = new SimpleDateFormat("EEEE", Locale.getDefault());
    private final SimpleDateFormat timeFormat = new SimpleDateFormat("HH:mm", Locale.getDefault());

    public ExpenseAdapter(Context context, List<Expense> expenses) {
        this.context = context;
        this.inflater = LayoutInflater.from(context);
        setExpenses(expenses);
    }

    public void setExpenses(List<Expense> expenses) {
        rows.clear();
        if (expenses == null || expenses.isEmpty()) {
            notifyDataSetChanged();
            return;
        }

        Map<String, DayBucket> buckets = new LinkedHashMap<>();
        for (Expense expense : expenses) {
            String key = buildDateKey(expense.getDate());
            DayBucket bucket = buckets.get(key);
            if (bucket == null) {
                bucket = new DayBucket(expense.getDate());
                buckets.put(key, bucket);
            }
            bucket.items.add(expense);
            // 转账（type=2）不计入收支统计（PRD §5.1.4）
            if (expense.getType() == 0) {
                bucket.expenseTotal += expense.getAmount();
            } else if (expense.getType() == 1) {
                bucket.incomeTotal += expense.getAmount();
            }
        }

        for (DayBucket bucket : buckets.values()) {
            rows.add(new GroupRow(bucket.date, bucket.incomeTotal, bucket.expenseTotal));
            for (Expense expense : bucket.items) {
                rows.add(new ExpenseRow(expense));
            }
        }
        notifyDataSetChanged();
    }

    public Expense getExpenseAt(int position) {
        if (position < 0 || position >= rows.size()) {
            return null;
        }
        RowItem rowItem = rows.get(position);
        if (rowItem instanceof ExpenseRow) {
            return ((ExpenseRow) rowItem).expense;
        }
        return null;
    }

    @Override
    public int getCount() {
        return rows.size();
    }

    @Override
    public Object getItem(int position) {
        return rows.get(position);
    }

    @Override
    public long getItemId(int position) {
        RowItem rowItem = rows.get(position);
        if (rowItem instanceof ExpenseRow) {
            return ((ExpenseRow) rowItem).expense.getId();
        }
        return -position - 1L;
    }

    @Override
    public int getViewTypeCount() {
        return 2;
    }

    @Override
    public int getItemViewType(int position) {
        return rows.get(position) instanceof GroupRow ? VIEW_TYPE_GROUP : VIEW_TYPE_EXPENSE;
    }

    @Override
    public boolean isEnabled(int position) {
        return getItemViewType(position) == VIEW_TYPE_EXPENSE;
    }

    @Override
    public View getView(int position, View convertView, ViewGroup parent) {
        if (getItemViewType(position) == VIEW_TYPE_GROUP) {
            return getGroupView((GroupRow) rows.get(position), convertView, parent);
        }
        return getExpenseView((ExpenseRow) rows.get(position), convertView, parent);
    }

    private View getGroupView(GroupRow row, View convertView, ViewGroup parent) {
        GroupViewHolder holder;
        View view = convertView;
        if (view == null) {
            view = inflater.inflate(R.layout.item_expense_group_header, parent, false);
            holder = new GroupViewHolder(view);
            view.setTag(holder);
        } else {
            holder = (GroupViewHolder) view.getTag();
        }

        holder.tvDate.setText(groupDateFormat.format(row.date));
        holder.tvWeekday.setText(weekFormat.format(row.date));

        if (row.incomeTotal > 0D) {
            holder.tvSummary.setText(String.format(
                    Locale.getDefault(),
                    "收入：%s  支出：%s",
                    formatAmount(row.incomeTotal),
                    formatAmount(row.expenseTotal)
            ));
        } else {
            holder.tvSummary.setText(String.format(
                    Locale.getDefault(),
                    "支出：%s",
                    formatAmount(row.expenseTotal)
            ));
        }
        return view;
    }

    private View getExpenseView(ExpenseRow row, View convertView, ViewGroup parent) {
        ExpenseViewHolder holder;
        View view = convertView;
        if (view == null) {
            view = inflater.inflate(R.layout.item_expense, parent, false);
            holder = new ExpenseViewHolder(view);
            view.setTag(holder);
        } else {
            holder = (ExpenseViewHolder) view.getTag();
        }

        Expense expense = row.expense;
        holder.tvCategory.setText(expense.getCategory());
        holder.ivCategory.setImageResource(CategoryCatalog.getIconForName(expense.getCategory()));

        String subtitle = buildSubtitle(expense);
        holder.tvSubtitle.setText(subtitle);
        holder.tvSubtitle.setVisibility(TextUtils.isEmpty(subtitle) ? View.GONE : View.VISIBLE);

        if (expense.getType() == 2) {
            holder.tvAmount.setTextColor(context.getResources().getColor(R.color.textSecondary));
            holder.tvAmount.setText(String.format(Locale.getDefault(), "⇄%s", formatAmount(expense.getAmount())));
        } else if (expense.getType() == 0) {
            holder.tvAmount.setTextColor(context.getResources().getColor(R.color.textExpense));
            holder.tvAmount.setText(String.format(Locale.getDefault(), "-%s", formatAmount(expense.getAmount())));
        } else {
            holder.tvAmount.setTextColor(context.getResources().getColor(R.color.textIncome));
            holder.tvAmount.setText(String.format(Locale.getDefault(), "+%s", formatAmount(expense.getAmount())));
        }

        return view;
    }

    private String buildSubtitle(Expense expense) {
        String time = timeFormat.format(expense.getDate());
        String note = expense.getNote() == null ? "" : expense.getNote().trim();
        String tags = expense.getTags() == null ? "" : expense.getTags().trim();
        StringBuilder subtitle = new StringBuilder(time);
        if (!note.isEmpty()) {
            subtitle.append("  ").append(note);
        }
        if (!tags.isEmpty()) {
            for (String tag : tags.split(",")) {
                String trimmed = tag.trim();
                if (!trimmed.isEmpty()) {
                    subtitle.append("  #").append(trimmed);
                }
            }
        }
        return subtitle.toString();
    }

    private String buildDateKey(Date date) {
        Calendar calendar = Calendar.getInstance();
        calendar.setTime(date);
        return calendar.get(Calendar.YEAR) + "-"
                + calendar.get(Calendar.MONTH) + "-"
                + calendar.get(Calendar.DAY_OF_MONTH);
    }

    private String formatAmount(double amount) {
        return String.format(Locale.getDefault(), "%.2f", amount);
    }

    private static class GroupViewHolder {
        final TextView tvDate;
        final TextView tvWeekday;
        final TextView tvSummary;

        GroupViewHolder(View view) {
            tvDate = view.findViewById(R.id.tv_group_date);
            tvWeekday = view.findViewById(R.id.tv_group_weekday);
            tvSummary = view.findViewById(R.id.tv_group_summary);
        }
    }

    private static class ExpenseViewHolder {
        final ImageView ivCategory;
        final TextView tvCategory;
        final TextView tvSubtitle;
        final TextView tvAmount;

        ExpenseViewHolder(View view) {
            ivCategory = view.findViewById(R.id.iv_category);
            tvCategory = view.findViewById(R.id.tv_category);
            tvSubtitle = view.findViewById(R.id.tv_subtitle);
            tvAmount = view.findViewById(R.id.tv_amount);
        }
    }

    private interface RowItem {
    }

    private static class GroupRow implements RowItem {
        final Date date;
        final double incomeTotal;
        final double expenseTotal;

        GroupRow(Date date, double incomeTotal, double expenseTotal) {
            this.date = date;
            this.incomeTotal = incomeTotal;
            this.expenseTotal = expenseTotal;
        }
    }

    private static class ExpenseRow implements RowItem {
        final Expense expense;

        ExpenseRow(Expense expense) {
            this.expense = expense;
        }
    }

    private static class DayBucket {
        final Date date;
        final List<Expense> items = new ArrayList<>();
        double incomeTotal;
        double expenseTotal;

        DayBucket(Date date) {
            this.date = date;
        }
    }
}
