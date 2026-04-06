package com.example.recordexpenses.adapter;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.ImageView;
import android.widget.TextView;

import com.example.recordexpenses.R;

import java.util.List;
import java.util.Locale;

public class RankingAdapter extends BaseAdapter {
    private Context context;
    private List<RankingItem> rankingItems;

    public static class RankingItem {
        public String category;
        public double amount;
        public double percentage;
        public int iconResId;

        public RankingItem(String category, double amount, double percentage, int iconResId) {
            this.category = category;
            this.amount = amount;
            this.percentage = percentage;
            this.iconResId = iconResId;
        }
    }

    public RankingAdapter(Context context, List<RankingItem> rankingItems) {
        this.context = context;
        this.rankingItems = rankingItems;
    }

    @Override
    public int getCount() {
        return rankingItems.size();
    }

    @Override
    public Object getItem(int position) {
        return rankingItems.get(position);
    }

    @Override
    public long getItemId(int position) {
        return position;
    }

    @Override
    public View getView(int position, View convertView, ViewGroup parent) {
        View view = convertView;
        if (view == null) {
            view = LayoutInflater.from(context).inflate(R.layout.item_ranking, parent, false);
        }

        RankingItem item = rankingItems.get(position);
        TextView tvRank = view.findViewById(R.id.tv_rank);
        TextView tvCategory = view.findViewById(R.id.tv_category);
        TextView tvAmount = view.findViewById(R.id.tv_amount);
        TextView tvPercentage = view.findViewById(R.id.tv_percentage);
        ImageView ivCategory = view.findViewById(R.id.iv_category);

        tvRank.setText(String.valueOf(position + 1));
        tvCategory.setText(item.category);
        tvAmount.setText(String.format(Locale.getDefault(), "%.2f", item.amount));
        tvPercentage.setText(String.format(Locale.getDefault(), "%.1f%%", item.percentage));
        ivCategory.setImageResource(item.iconResId);
        ivCategory.setContentDescription(item.category);

        return view;
    }
}
