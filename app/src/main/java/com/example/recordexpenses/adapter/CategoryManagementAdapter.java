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

public class CategoryManagementAdapter extends BaseAdapter {

    public interface CategoryActionListener {
        void onMoveUp(Category category);

        void onMoveDown(Category category);

        void onEdit(Category category);

        void onDelete(Category category);
    }

    private final Context context;
    private final List<Category> categories;
    private final CategoryActionListener listener;

    public CategoryManagementAdapter(Context context, List<Category> categories, CategoryActionListener listener) {
        this.context = context;
        this.categories = categories;
        this.listener = listener;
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
            view = LayoutInflater.from(context).inflate(R.layout.item_manage_category, parent, false);
        }

        Category category = categories.get(position);
        ImageView ivIcon = view.findViewById(R.id.iv_category_icon);
        TextView tvName = view.findViewById(R.id.tv_category_name);
        TextView tvMoveUp = view.findViewById(R.id.action_move_up);
        TextView tvMoveDown = view.findViewById(R.id.action_move_down);
        TextView tvEdit = view.findViewById(R.id.action_edit);
        TextView tvDelete = view.findViewById(R.id.action_delete);

        ivIcon.setImageResource(category.getIconResId());
        tvName.setText(category.getName());

        boolean canMoveUp = position > 0;
        boolean canMoveDown = position < categories.size() - 1;
        tvMoveUp.setEnabled(canMoveUp);
        tvMoveDown.setEnabled(canMoveDown);
        tvMoveUp.setAlpha(canMoveUp ? 1f : 0.4f);
        tvMoveDown.setAlpha(canMoveDown ? 1f : 0.4f);

        tvMoveUp.setOnClickListener(v -> listener.onMoveUp(category));
        tvMoveDown.setOnClickListener(v -> listener.onMoveDown(category));
        tvEdit.setOnClickListener(v -> listener.onEdit(category));
        tvDelete.setOnClickListener(v -> listener.onDelete(category));

        return view;
    }
}
