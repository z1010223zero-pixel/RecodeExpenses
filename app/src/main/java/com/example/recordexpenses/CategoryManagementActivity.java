package com.example.recordexpenses;

import android.os.Bundle;
import android.text.InputType;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.ListView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.example.recordexpenses.adapter.CategoryManagementAdapter;
import com.example.recordexpenses.model.Category;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class CategoryManagementActivity extends AppCompatActivity implements CategoryManagementAdapter.CategoryActionListener {

    private final List<Category> categories = new ArrayList<>();
    private ExpenseRepository repository;
    private CategoryManagementAdapter adapter;
    private TextView tvExpenseTab;
    private TextView tvIncomeTab;
    private TextView tvEmptyHint;
    private int currentType = ExpenseRepository.TYPE_EXPENSE;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_category_management);
        repository = new ExpenseRepository(this);
        initViews();
        setupListeners();
        loadCategories();
    }

    private void initViews() {
        tvExpenseTab = findViewById(R.id.tv_tab_expense);
        tvIncomeTab = findViewById(R.id.tv_tab_income);
        tvEmptyHint = findViewById(R.id.tv_empty_hint);
        ListView listView = findViewById(R.id.lv_categories);
        adapter = new CategoryManagementAdapter(this, categories, this);
        listView.setAdapter(adapter);
        updateTabState();
    }

    private void setupListeners() {
        findViewById(R.id.action_back).setOnClickListener(v -> finish());
        tvExpenseTab.setOnClickListener(v -> switchType(ExpenseRepository.TYPE_EXPENSE));
        tvIncomeTab.setOnClickListener(v -> switchType(ExpenseRepository.TYPE_INCOME));
        findViewById(R.id.btn_add_category).setOnClickListener(v -> showCategoryDialog(null));
    }

    private void switchType(int type) {
        if (currentType == type) {
            return;
        }
        currentType = type;
        updateTabState();
        loadCategories();
    }

    private void updateTabState() {
        setSelectedState(tvExpenseTab, currentType == ExpenseRepository.TYPE_EXPENSE);
        setSelectedState(tvIncomeTab, currentType == ExpenseRepository.TYPE_INCOME);
    }

    private void setSelectedState(TextView view, boolean selected) {
        view.setBackgroundResource(selected ? R.drawable.tab_selected : 0);
        view.setTextColor(ContextCompat.getColor(this, selected ? R.color.textPrimary : R.color.textSecondary));
    }

    private void loadCategories() {
        new Thread(() -> {
            List<Category> loaded = repository.getCategoriesByType(currentType);
            runOnUiThread(() -> {
                categories.clear();
                categories.addAll(loaded);
                adapter.notifyDataSetChanged();
                tvEmptyHint.setVisibility(categories.isEmpty() ? View.VISIBLE : View.GONE);
            });
        }).start();
    }

    @Override
    public void onMoveUp(Category category) {
        moveCategory(category, -1);
    }

    @Override
    public void onMoveDown(Category category) {
        moveCategory(category, 1);
    }

    @Override
    public void onEdit(Category category) {
        showCategoryDialog(category);
    }

    @Override
    public void onDelete(Category category) {
        if (categories.size() <= 1) {
            Toast.makeText(this, R.string.category_keep_one, Toast.LENGTH_SHORT).show();
            return;
        }
        showDeleteDialog(category);
    }

    private void moveCategory(Category category, int delta) {
        int currentIndex = categories.indexOf(category);
        int targetIndex = currentIndex + delta;
        if (currentIndex < 0 || targetIndex < 0 || targetIndex >= categories.size()) {
            return;
        }
        Collections.swap(categories, currentIndex, targetIndex);
        persistCurrentOrder();
    }

    private void persistCurrentOrder() {
        List<Long> orderedIds = new ArrayList<>();
        for (Category category : categories) {
            orderedIds.add(category.getId());
        }
        new Thread(() -> {
            try {
                repository.reorderCategories(currentType, orderedIds);
                runOnUiThread(this::loadCategories);
            } catch (Exception exception) {
                runOnUiThread(() -> Toast.makeText(this, exception.getMessage(), Toast.LENGTH_SHORT).show());
            }
        }).start();
    }

    private void showCategoryDialog(Category category) {
        View dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_edit_category, null, false);
        EditText etName = dialogView.findViewById(R.id.et_category_name);
        Spinner spinner = dialogView.findViewById(R.id.spinner_category_icon);

        etName.setInputType(InputType.TYPE_CLASS_TEXT);
        if (category != null) {
            etName.setText(category.getName());
            etName.setSelection(category.getName().length());
        }

        String[] iconLabels = CategoryCatalog.getIconLabels(this);
        ArrayAdapter<String> spinnerAdapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, iconLabels);
        spinnerAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinner.setAdapter(spinnerAdapter);
        int iconResId = category == null ? CategoryCatalog.getDefaultIconForType(currentType) : category.getIconResId();
        spinner.setSelection(CategoryCatalog.findIconIndex(iconResId));

        new AlertDialog.Builder(this)
                .setTitle(category == null ? R.string.category_add : R.string.category_edit)
                .setView(dialogView)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.confirm, (dialog, which) -> {
                    String name = etName.getText().toString().trim();
                    int selectedIcon = CategoryCatalog.getIconResIds()[spinner.getSelectedItemPosition()];
                    saveCategory(category, name, selectedIcon);
                })
                .show();
    }

    private void saveCategory(Category category, String name, int iconResId) {
        new Thread(() -> {
            try {
                if (category == null) {
                    repository.addCategory(currentType, name, iconResId);
                } else {
                    repository.renameCategory(currentType, category.getName(), name, iconResId);
                }
                runOnUiThread(() -> {
                    Toast.makeText(this, R.string.save_success, Toast.LENGTH_SHORT).show();
                    loadCategories();
                });
            } catch (Exception exception) {
                runOnUiThread(() -> Toast.makeText(this, exception.getMessage(), Toast.LENGTH_SHORT).show());
            }
        }).start();
    }

    private void showDeleteDialog(Category category) {
        View dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_delete_category, null, false);
        Spinner spinner = dialogView.findViewById(R.id.spinner_target_category);
        TextView tvSummary = dialogView.findViewById(R.id.tv_delete_summary);

        List<Category> targetCategories = new ArrayList<>();
        List<String> targetNames = new ArrayList<>();
        for (Category item : categories) {
            if (item.getId() != category.getId()) {
                targetCategories.add(item);
                targetNames.add(item.getName());
            }
        }

        ArrayAdapter<String> adapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, targetNames);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinner.setAdapter(adapter);
        tvSummary.setText(getString(R.string.category_delete_summary, category.getName()));

        new AlertDialog.Builder(this)
                .setTitle(R.string.category_delete)
                .setView(dialogView)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.delete, (dialog, which) -> {
                    Category targetCategory = targetCategories.get(spinner.getSelectedItemPosition());
                    deleteCategory(category, targetCategory);
                })
                .show();
    }

    private void deleteCategory(Category sourceCategory, Category targetCategory) {
        new Thread(() -> {
            try {
                repository.mergeAndDeleteCategory(currentType, sourceCategory.getName(), targetCategory.getName());
                runOnUiThread(() -> {
                    Toast.makeText(this, R.string.category_delete_success, Toast.LENGTH_SHORT).show();
                    loadCategories();
                });
            } catch (Exception exception) {
                runOnUiThread(() -> Toast.makeText(this, exception.getMessage(), Toast.LENGTH_SHORT).show());
            }
        }).start();
    }
}
