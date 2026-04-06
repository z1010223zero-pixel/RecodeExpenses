package com.example.recordexpenses.adapter;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.ImageView;
import android.widget.TextView;

import com.example.recordexpenses.R;
import com.example.recordexpenses.model.Category;

import java.util.List;

public class CategoryAdapter extends BaseAdapter {
    private final Context context;
    private final List<Category> categories;
    private final OnCategoryClickListener listener;
    private String selectedCategoryName;

    public interface OnCategoryClickListener {
        void onCategoryClick(Category category);
    }

    public CategoryAdapter(Context context, List<Category> categories, OnCategoryClickListener listener) {
        this.context = context;
        this.categories = categories;
        this.listener = listener;
    }

    public void setSelectedCategoryName(String selectedCategoryName) {
        this.selectedCategoryName = selectedCategoryName;
        notifyDataSetChanged();
    }

    @Override
    public int getCount() {
        return categories.size();
    }

    @Override
    public Object getItem(int position) {
        return categories.get(position);
    }

    @Override
    public long getItemId(int position) {
        return categories.get(position).getId();
    }

    @Override
    public View getView(int position, View convertView, ViewGroup parent) {
        View view = convertView;
        if (view == null) {
            view = LayoutInflater.from(context).inflate(R.layout.item_category, parent, false);
        }

        Category category = categories.get(position);
        ImageView ivIcon = view.findViewById(R.id.iv_icon);
        TextView tvName = view.findViewById(R.id.tv_name);

        ivIcon.setImageResource(category.getIconResId());
        ivIcon.setContentDescription(category.getName());
        tvName.setText(category.getName());
        boolean isSelected = category.getName().equals(selectedCategoryName);
        ivIcon.setBackgroundResource(isSelected ? R.drawable.category_icon_bg_selected : R.drawable.category_icon_bg);
        tvName.setTextColor(context.getResources().getColor(isSelected ? R.color.primaryDark : R.color.textPrimary));

        view.setOnClickListener(v -> listener.onCategoryClick(category));

        return view;
    }
}
