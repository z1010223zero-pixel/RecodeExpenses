package com.example.recordexpenses;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.lifecycle.ViewModelProvider;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.util.Log;
import android.widget.GridView;
import android.widget.TextView;
import android.widget.Toast;

import com.example.recordexpenses.adapter.CategoryAdapter;
import com.example.recordexpenses.domain.AnomalyPolicy;
import com.example.recordexpenses.domain.SaveResult;
import com.example.recordexpenses.model.Category;
import com.example.recordexpenses.model.Expense;
import com.example.recordexpenses.notify.ReminderNotifier;
import com.example.recordexpenses.ui.RecordViewModel;
import com.google.android.material.snackbar.Snackbar;

import java.text.SimpleDateFormat;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class RecordActivity extends AppCompatActivity implements CategoryAdapter.OnCategoryClickListener {

    private static final String TAG = "RecordActivity";

    private TextView tvExpense, tvIncome, tvCancel;
    private TextView tvAmountDisplay;
    private TextView tvSelectedCategory;
    private TextView tvNote;
    private android.view.View amountPanel;
    private GridView gvCategories;
    private CategoryAdapter adapter;
    private List<Category> categories;
    private RecordViewModel viewModel;
    private int currentType = 0; // 0: 支出, 1: 收入
    private Category selectedCategory;
    private String amountText = "0";
    private String noteText = "";
    private Expense lastSavedExpense;
    private int savedCount;
    private int defaultGridBottomPadding;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_record);
        AppContainer container = ((RecordExpensesApp) getApplication()).getContainer();
        viewModel = new ViewModelProvider(this, container.getViewModelFactory())
                .get(RecordViewModel.class);

        initViews();
        initCategories();
        setupListeners();
    }

    private void initViews() {
        tvExpense = findViewById(R.id.tv_expense);
        tvIncome = findViewById(R.id.tv_income);
        tvCancel = findViewById(R.id.tv_cancel);
        tvAmountDisplay = findViewById(R.id.tv_amount_display);
        tvSelectedCategory = findViewById(R.id.tv_selected_category);
        tvNote = findViewById(R.id.tv_note);
        amountPanel = findViewById(R.id.layout_amount_panel);
        gvCategories = findViewById(R.id.gv_categories);
        defaultGridBottomPadding = gvCategories.getPaddingBottom();
    }

    private void initCategories() {
        categories = Collections.emptyList();
        adapter = new CategoryAdapter(this, categories, this);
        gvCategories.setAdapter(adapter);
        loadCategories();
    }

    private void setupListeners() {
        tvExpense.setOnClickListener(v -> switchType(0));
        tvIncome.setOnClickListener(v -> switchType(1));
        tvCancel.setOnClickListener(v -> finishWithResult());
        findViewById(R.id.tv_panel_back).setOnClickListener(v -> hideAmountPanel());
        tvNote.setOnClickListener(v -> showNoteDialog());
        bindKeypad();
    }

    private void switchType(int type) {
        currentType = type;
        selectedCategory = null;
        amountText = "0";
        noteText = "";
        if (type == 0) {
            tvExpense.setBackgroundResource(R.drawable.tab_selected);
            tvExpense.setTextColor(ContextCompat.getColor(this, R.color.textPrimary));
            tvIncome.setBackgroundResource(0);
            tvIncome.setTextColor(ContextCompat.getColor(this, R.color.textSecondary));
        } else {
            tvIncome.setBackgroundResource(R.drawable.tab_selected);
            tvIncome.setTextColor(ContextCompat.getColor(this, R.color.textPrimary));
            tvExpense.setBackgroundResource(0);
            tvExpense.setTextColor(ContextCompat.getColor(this, R.color.textSecondary));
        }
        loadCategories();
        hideAmountPanel();
    }

    private void loadCategories() {
        viewModel.loadCategories(currentType, loadedCategories -> {
            categories = loadedCategories;
            adapter = new CategoryAdapter(this, categories, this);
            gvCategories.setAdapter(adapter);
        }, error -> {
            Log.e(TAG, "loadCategories failed", error);
            Toast.makeText(this, "分类加载失败，请重试", Toast.LENGTH_SHORT).show();
        });
    }

    @Override
    public void onCategoryClick(Category category) {
        selectedCategory = category;
        adapter.setSelectedCategoryName(category.getName());
        showAmountPanel();
        tvSelectedCategory.setText(category.getName());
    }

    private void bindKeypad() {
        bindAppendKey(R.id.key_0, "0");
        bindAppendKey(R.id.key_1, "1");
        bindAppendKey(R.id.key_2, "2");
        bindAppendKey(R.id.key_3, "3");
        bindAppendKey(R.id.key_4, "4");
        bindAppendKey(R.id.key_5, "5");
        bindAppendKey(R.id.key_6, "6");
        bindAppendKey(R.id.key_7, "7");
        bindAppendKey(R.id.key_8, "8");
        bindAppendKey(R.id.key_9, "9");
        bindAppendKey(R.id.key_00, "00");
        bindAppendKey(R.id.key_dot, ".");
        findViewById(R.id.key_delete).setOnClickListener(v -> deleteLastCharacter());
        findViewById(R.id.key_clear).setOnClickListener(v -> {
            amountText = "0";
            updateAmountDisplay();
        });
        findViewById(R.id.key_done).setOnClickListener(v -> saveCurrentExpense());
    }

    private void bindAppendKey(int viewId, String value) {
        findViewById(viewId).setOnClickListener(v -> appendAmount(value));
    }

    private void appendAmount(String value) {
        if (".".equals(value)) {
            if (amountText.contains(".")) {
                return;
            }
            amountText += ".";
            updateAmountDisplay();
            return;
        }

        if ("0".equals(amountText)) {
            amountText = "00".equals(value) ? "0" : value;
        } else {
            amountText += value;
        }

        int dotIndex = amountText.indexOf('.');
        if (dotIndex >= 0 && amountText.length() - dotIndex > 3) {
            amountText = amountText.substring(0, dotIndex + 3);
        }
        updateAmountDisplay();
    }

    private void deleteLastCharacter() {
        if (amountText.length() <= 1) {
            amountText = "0";
        } else {
            amountText = amountText.substring(0, amountText.length() - 1);
            if (amountText.endsWith(".")) {
                amountText = amountText.substring(0, amountText.length() - 1);
            }
            if (amountText.isEmpty()) {
                amountText = "0";
            }
        }
        updateAmountDisplay();
    }

    private void updateAmountDisplay() {
        String displayValue = amountText;
        if (displayValue.endsWith(".")) {
            displayValue += "00";
        } else if (!displayValue.contains(".")) {
            displayValue += ".00";
        } else {
            int decimals = displayValue.length() - displayValue.indexOf('.') - 1;
            if (decimals == 0) {
                displayValue += "00";
            } else if (decimals == 1) {
                displayValue += "0";
            }
        }
        tvAmountDisplay.setText(displayValue);
        tvNote.setText(noteText.isEmpty() ? getString(R.string.add_note_hint) : "备注：" + noteText);
        tvNote.setTextColor(ContextCompat.getColor(this, noteText.isEmpty() ? R.color.textSecondary : R.color.textPrimary));
    }

    private void showAmountPanel() {
        amountPanel.setVisibility(android.view.View.VISIBLE);
        amountPanel.post(() -> {
            gvCategories.setPadding(
                    gvCategories.getPaddingLeft(),
                    gvCategories.getPaddingTop(),
                    gvCategories.getPaddingRight(),
                    amountPanel.getHeight() + dpToPx(12)
            );
            updateAmountDisplay();
        });
    }

    private void hideAmountPanel() {
        amountPanel.setVisibility(android.view.View.GONE);
        gvCategories.setPadding(
                gvCategories.getPaddingLeft(),
                gvCategories.getPaddingTop(),
                gvCategories.getPaddingRight(),
                defaultGridBottomPadding
        );
        selectedCategory = null;
        if (adapter != null) {
            adapter.setSelectedCategoryName(null);
        }
    }

    private void showNoteDialog() {
        final android.widget.EditText editText = new android.widget.EditText(this);
        editText.setHint(R.string.note_hint);
        editText.setText(noteText);
        editText.setSelection(editText.getText().length());

        new AlertDialog.Builder(this)
                .setTitle(R.string.note_title)
                .setView(editText)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.confirm, (dialog, which) -> {
                    noteText = editText.getText().toString().trim();
                    updateAmountDisplay();
                })
                .show();
    }

    private void saveCurrentExpense() {
        if (selectedCategory == null) {
            Toast.makeText(this, "请选择类目", Toast.LENGTH_SHORT).show();
            return;
        }

        double amount;
        try {
            amount = Double.parseDouble(amountText);
        } catch (NumberFormatException exception) {
            Toast.makeText(this, "金额格式不正确", Toast.LENGTH_SHORT).show();
            return;
        }
        if (amount <= 0) {
            Toast.makeText(this, "金额必须大于 0", Toast.LENGTH_SHORT).show();
            return;
        }
        saveExpense(selectedCategory, amount);
    }

    private void saveExpense(Category category, double amount) {
        viewModel.save(currentType, amount, category.getName(), noteText,
                result -> {
                    if (result instanceof SaveResult.Success) {
                        lastSavedExpense = ((SaveResult.Success) result).getExpense();
                        savedCount++;
                        resetEntryForNext();
                        // 保存成功轻提示不打断流（PRD §5.1.2.4），支持撤销（§5.1.3.2）与继续记下一笔（§5.1.2.3）
                        showUndoSnackbar(category.getName());
                        checkAnomalyQuietly(category.getName());
                        return;
                    }
                    if (result instanceof SaveResult.Invalid) {
                        String message = ((SaveResult.Invalid) result).getMessage();
                        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
                    }
                },
                error -> {
                    Log.e(TAG, "saveExpense failed", error);
                    Toast.makeText(this, "保存失败，请重试", Toast.LENGTH_SHORT).show();
                });
    }

    private void resetEntryForNext() {
        amountText = "0";
        noteText = "";
        updateAmountDisplay();
    }

    private void showUndoSnackbar(String categoryName) {
        Snackbar.make(findViewById(android.R.id.content),
                        getString(R.string.record_saved_snackbar, categoryName), Snackbar.LENGTH_LONG)
                .setAction(R.string.undo, v -> undoLastSave())
                .show();
    }

    private void undoLastSave() {
        if (lastSavedExpense == null) {
            return;
        }
        viewModel.undoSave(lastSavedExpense, () -> {
            lastSavedExpense = null;
            savedCount = Math.max(0, savedCount - 1);
            Toast.makeText(this, R.string.record_undo_done, Toast.LENGTH_SHORT).show();
        }, error -> {
            Log.e(TAG, "undoSave failed", error);
            Toast.makeText(this, "撤销失败，请重试", Toast.LENGTH_SHORT).show();
        });
    }

    private void finishWithResult() {
        if (savedCount > 0) {
            setResult(RESULT_OK, new Intent().putExtra("record_saved", true));
        }
        finish();
    }

    @Override
    public void onBackPressed() {
        finishWithResult();
    }

    /** 记账成功后的异常消费检测：静默失败、同日同类只提醒一次（PRD §5.4）。 */
    private void checkAnomalyQuietly(String categoryName) {
        viewModel.checkAnomaly(categoryName, outcome -> {
            if (!outcome.getAnomaly()) {
                return;
            }
            Context appContext = getApplicationContext();
            ProfileStore store = new ProfileStore(appContext);
            String today = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
            String flag = "anomaly_" + categoryName + "_" + today;
            if (store.hasFlag(flag)) {
                return;
            }
            store.setFlag(flag);
            ReminderNotifier.showAnomalyReminder(appContext, categoryName,
                    outcome.getTodayTotal(), outcome.getPriorDailyAvg(), AnomalyPolicy.DEFAULT_THRESHOLD);
        });
    }

    private int dpToPx(int dp) {
        return Math.round(dp * getResources().getDisplayMetrics().density);
    }
}
