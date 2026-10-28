package com.example.recordexpenses;

import android.app.DatePickerDialog;
import android.app.TimePickerDialog;
import android.content.Intent;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.ViewConfiguration;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AbsListView;
import android.widget.EditText;
import android.widget.GridView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.FragmentActivity;
import androidx.lifecycle.ViewModelProvider;

import com.example.recordexpenses.adapter.CategoryAdapter;
import com.example.recordexpenses.adapter.ExpenseAdapter;
import com.example.recordexpenses.model.Category;
import com.example.recordexpenses.model.Expense;
import com.example.recordexpenses.ui.DetailsViewModel;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class DetailsScreenController {

    private static final String TAG = "DetailsScreen";

    private final FragmentActivity activity;
    private final DetailsViewModel viewModel;
    private final ProfileStore profileStore;
    private final List<Expense> expenses = new ArrayList<>();
    private final ExpenseAdapter adapter;
    private final TextView tvDate;
    private final TextView tvIncomeAmount;
    private final TextView tvExpenseAmount;
    private final ImageView ivAmountVisibility;
    private final ListView lvExpenses;
    private final int monthSwitchTriggerDistance;
    private int selectedYear;
    private int selectedMonth;
    private boolean bottomReached;
    private boolean switchPreviousMonthArmed;
    private boolean topReached;
    private boolean switchNextMonthArmed;
    private boolean isSwitchingMonth;
    private int refreshGeneration;
    private boolean hasUserTouchedList;
    private boolean isUserScrollingList;
    private boolean amountsHidden;
    private double currentIncomeAmount;
    private double currentExpenseAmount;
    private float lastTouchY;
    private float bottomArmY;
    private float topArmY;

    public DetailsScreenController(FragmentActivity activity, View rootView) {
        this.activity = activity;
        AppContainer container = ((RecordExpensesApp) activity.getApplication()).getContainer();
        viewModel = new ViewModelProvider(activity, container.getViewModelFactory())
                .get(DetailsViewModel.class);
        profileStore = new ProfileStore(activity);
        tvDate = rootView.findViewById(R.id.tv_date);
        tvIncomeAmount = rootView.findViewById(R.id.tv_income_amount);
        tvExpenseAmount = rootView.findViewById(R.id.tv_expense_amount);
        ivAmountVisibility = rootView.findViewById(R.id.iv_amount_visibility);
        lvExpenses = rootView.findViewById(R.id.lv_expenses);
        adapter = new ExpenseAdapter(activity, expenses);
        lvExpenses.setAdapter(adapter);
        monthSwitchTriggerDistance = ViewConfiguration.get(activity).getScaledTouchSlop() * 3;
        amountsHidden = profileStore.isDetailsAmountHidden();
        if (ivAmountVisibility != null) {
            ivAmountVisibility.setOnClickListener(v -> toggleAmountsHidden());
            updateAmountVisibilityIcon();
        }
        lvExpenses.setOnTouchListener((v, event) -> {
            if (event.getAction() == MotionEvent.ACTION_DOWN) {
                hasUserTouchedList = true;
                lastTouchY = event.getY();
                bottomArmY = 0F;
                topArmY = 0F;
            } else if (event.getAction() == MotionEvent.ACTION_MOVE) {
                float currentY = event.getY();
                float deltaY = currentY - lastTouchY;
                handleMonthSwitchGesture(currentY, deltaY);
                lastTouchY = currentY;
            } else if (event.getAction() == MotionEvent.ACTION_UP
                    || event.getAction() == MotionEvent.ACTION_CANCEL) {
                isUserScrollingList = false;
                bottomArmY = 0F;
                topArmY = 0F;
                if (!isAtListBottom()) {
                    bottomReached = false;
                    switchPreviousMonthArmed = false;
                }
                if (!isAtListTop()) {
                    topReached = false;
                    switchNextMonthArmed = false;
                }
            }
            return false;
        });
        lvExpenses.setOnScrollListener(new AbsListView.OnScrollListener() {
            @Override
            public void onScrollStateChanged(AbsListView view, int scrollState) {
                isUserScrollingList = scrollState != AbsListView.OnScrollListener.SCROLL_STATE_IDLE;
                if (scrollState == AbsListView.OnScrollListener.SCROLL_STATE_IDLE) {
                    if (!isAtListBottom()) {
                        bottomReached = false;
                        switchPreviousMonthArmed = false;
                    }
                    if (!isAtListTop()) {
                        topReached = false;
                        switchNextMonthArmed = false;
                    }
                }
            }

            @Override
            public void onScroll(AbsListView view, int firstVisibleItem, int visibleItemCount, int totalItemCount) {
                boolean atBottom = isAtListBottom();
                if (atBottom && !bottomReached) {
                    bottomReached = true;
                } else if (!atBottom) {
                    bottomReached = false;
                    switchPreviousMonthArmed = false;
                    bottomArmY = 0F;
                }

                boolean atTop = isAtListTop();
                if (atTop && !topReached) {
                    topReached = true;
                } else if (!atTop) {
                    topReached = false;
                    switchNextMonthArmed = false;
                    topArmY = 0F;
                }
            }
        });
        lvExpenses.setOnItemLongClickListener((parent, view, position, id) -> {
            Expense expense = adapter.getExpenseAt(position);
            if (expense == null) {
                return false;
            }
            showExpenseActions(expense);
            return true;
        });
        lvExpenses.setOnItemClickListener((parent, view, position, id) -> {
            Expense expense = adapter.getExpenseAt(position);
            if (expense == null) {
                return;
            }
            showQuickAmountEditDialog(expense);
        });

        LinearLayout actionBill = rootView.findViewById(R.id.action_bill);
        LinearLayout actionChart = rootView.findViewById(R.id.action_chart);
        LinearLayout actionRecord = rootView.findViewById(R.id.action_record);
        LinearLayout actionMore = rootView.findViewById(R.id.action_more);

        if (actionBill != null) {
            actionBill.setOnClickListener(v -> activity.startActivity(new Intent(activity, BillActivity.class)));
        }
        if (actionChart != null) {
            actionChart.setOnClickListener(v -> {
                Intent openCharts = new Intent(activity, NavigationActivity.class);
                openCharts.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
                openCharts.putExtra("open_tab_charts", true);
                activity.startActivity(openCharts);
            });
        }
        if (actionRecord != null) {
            actionRecord.setOnClickListener(v -> activity.startActivity(new Intent(activity, RecordActivity.class)));
        }
        if (actionMore != null) {
            actionMore.setOnClickListener(v -> activity.startActivity(new Intent(activity, BillActivity.class)));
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
                    bottomReached = false;
                    switchPreviousMonthArmed = false;
                    topReached = false;
                    switchNextMonthArmed = false;
                    hasUserTouchedList = false;
                    isUserScrollingList = false;
                    refresh();
                }
        ));
    }

    public void refresh() {
        isSwitchingMonth = true;
        // 代际标记去重：快速连续切月时旧响应直接丢弃，避免旧数据覆盖新月份
        int generation = ++refreshGeneration;
        SimpleDateFormat dateFormat = new SimpleDateFormat("yyyy年\nMM月", Locale.getDefault());
        viewModel.loadMonth(selectedYear, selectedMonth, overview -> {
            if (generation != refreshGeneration) {
                return;
            }
            tvDate.setText(dateFormat.format(overview.range.start));
            currentIncomeAmount = overview.income;
            currentExpenseAmount = overview.expense;
            renderAmounts(currentIncomeAmount, currentExpenseAmount);
            expenses.clear();
            expenses.addAll(overview.expenses);
            adapter.setExpenses(expenses);
            lvExpenses.setSelection(0);
            bottomReached = false;
            switchPreviousMonthArmed = false;
            topReached = false;
            switchNextMonthArmed = false;
            hasUserTouchedList = false;
            isUserScrollingList = false;
            bottomArmY = 0F;
            topArmY = 0F;
            isSwitchingMonth = false;
        }, error -> {
            Log.e(TAG, "refresh failed", error);
            if (generation == refreshGeneration) {
                isSwitchingMonth = false;
            }
        });
    }

    private String formatAmount(double amount) {
        return String.format(Locale.getDefault(), "%.2f", amount);
    }

    private void renderAmounts(double income, double expense) {
        if (amountsHidden) {
            String hiddenMask = activity.getString(R.string.amount_hidden_mask);
            tvIncomeAmount.setText(hiddenMask);
            tvExpenseAmount.setText(hiddenMask);
            return;
        }
        tvIncomeAmount.setText(formatAmount(income));
        tvExpenseAmount.setText(formatAmount(expense));
    }

    private void toggleAmountsHidden() {
        amountsHidden = !amountsHidden;
        profileStore.setDetailsAmountHidden(amountsHidden);
        updateAmountVisibilityIcon();
        renderAmounts(currentIncomeAmount, currentExpenseAmount);
    }

    private void updateAmountVisibilityIcon() {
        if (ivAmountVisibility == null) {
            return;
        }
        ivAmountVisibility.setImageResource(amountsHidden
                ? R.drawable.ic_visibility_off
                : R.drawable.ic_visibility_on);
    }

    private void showEditExpenseDialog(Expense expense) {
        // 转账记录无分类语义，编辑入口降级为快速金额编辑
        if (expense.getType() == 2) {
            showQuickAmountEditDialog(expense);
            return;
        }
        viewModel.loadCategories(expense.getType(),
                categories -> showExpenseEditor(expense, categories, true),
                error -> onLoadCategoriesFailed(error));
    }

    private void showQuickAmountEditDialog(Expense expense) {
        viewModel.loadCategories(expense.getType(),
                categories -> showExpenseEditor(expense, categories, false),
                error -> onLoadCategoriesFailed(error));
    }

    private void onLoadCategoriesFailed(Throwable error) {
        Log.e(TAG, "loadCategories failed", error);
        Toast.makeText(activity, "分类加载失败，请重试", Toast.LENGTH_SHORT).show();
    }

    private void showExpenseEditor(Expense expense, List<Category> categories, boolean fullEdit) {
        if (categories.isEmpty()) {
            Toast.makeText(activity, "当前类型没有可用分类", Toast.LENGTH_SHORT).show();
            return;
        }

        View contentView = LayoutInflater.from(activity).inflate(R.layout.dialog_expense_editor, null, false);
        AlertDialog dialog = new AlertDialog.Builder(activity)
                .setView(contentView)
                .create();

        EditorState state = new EditorState(expense);
        TextView tvCancel = contentView.findViewById(R.id.tv_editor_cancel);
        TextView tvCategory = contentView.findViewById(R.id.tv_editor_category);
        TextView tvAmount = contentView.findViewById(R.id.tv_editor_amount);
        TextView tvTime = contentView.findViewById(R.id.tv_editor_time);
        TextView tvNote = contentView.findViewById(R.id.tv_editor_note);
        View metaLayout = contentView.findViewById(R.id.layout_editor_meta);
        GridView gvCategories = contentView.findViewById(R.id.gv_editor_categories);

        final CategoryAdapter[] categoryAdapterHolder = new CategoryAdapter[1];
        CategoryAdapter categoryAdapter = new CategoryAdapter(activity, categories, category -> {
            state.categoryName = category.getName();
            tvCategory.setText(state.categoryName);
            tvCategory.setContentDescription(state.categoryName);
            categoryAdapterHolder[0].setSelectedCategoryName(state.categoryName);
        });
        categoryAdapterHolder[0] = categoryAdapter;
        categoryAdapter.setSelectedCategoryName(state.categoryName);
        gvCategories.setAdapter(categoryAdapter);
        gvCategories.setVisibility(fullEdit ? View.VISIBLE : View.GONE);
        metaLayout.setVisibility(fullEdit ? View.VISIBLE : View.GONE);
        tvCategory.setText(fullEdit ? state.categoryName : "修改金额");

        bindEditorKeypad(contentView, state, tvAmount);
        updateEditorMeta(state, tvTime, tvNote);

        if (fullEdit) {
            tvTime.setOnClickListener(v -> pickExpenseDateTime(state, tvTime));
            tvNote.setOnClickListener(v -> editExpenseNote(state, tvNote));
        }

        tvCancel.setOnClickListener(v -> dialog.dismiss());
        contentView.findViewById(R.id.key_done).setOnClickListener(v -> {
            Double amount = parseAmount(state.amountText);
            if (amount == null) {
                Toast.makeText(activity, "金额格式不正确", Toast.LENGTH_SHORT).show();
                return;
            }
            if (amount <= 0D) {
                Toast.makeText(activity, "金额必须大于 0", Toast.LENGTH_SHORT).show();
                return;
            }
            dialog.dismiss();
            saveEditedExpense(expense, state.categoryName, amount, state.date, state.note);
        });

        dialog.show();
    }

    private void bindEditorKeypad(View rootView, EditorState state, TextView tvAmount) {
        updateEditorAmountDisplay(state, tvAmount);
        bindEditorAppendKey(rootView, R.id.key_0, "0", state, tvAmount);
        bindEditorAppendKey(rootView, R.id.key_1, "1", state, tvAmount);
        bindEditorAppendKey(rootView, R.id.key_2, "2", state, tvAmount);
        bindEditorAppendKey(rootView, R.id.key_3, "3", state, tvAmount);
        bindEditorAppendKey(rootView, R.id.key_4, "4", state, tvAmount);
        bindEditorAppendKey(rootView, R.id.key_5, "5", state, tvAmount);
        bindEditorAppendKey(rootView, R.id.key_6, "6", state, tvAmount);
        bindEditorAppendKey(rootView, R.id.key_7, "7", state, tvAmount);
        bindEditorAppendKey(rootView, R.id.key_8, "8", state, tvAmount);
        bindEditorAppendKey(rootView, R.id.key_9, "9", state, tvAmount);
        bindEditorAppendKey(rootView, R.id.key_00, "00", state, tvAmount);
        bindEditorAppendKey(rootView, R.id.key_dot, ".", state, tvAmount);
        rootView.findViewById(R.id.key_clear).setOnClickListener(v -> {
            state.amountText = "0";
            updateEditorAmountDisplay(state, tvAmount);
        });
        rootView.findViewById(R.id.key_delete).setOnClickListener(v -> {
            state.amountText = deleteAmountCharacter(state.amountText);
            updateEditorAmountDisplay(state, tvAmount);
        });
    }

    private void bindEditorAppendKey(View rootView, int viewId, String value, EditorState state, TextView tvAmount) {
        rootView.findViewById(viewId).setOnClickListener(v -> {
            state.amountText = appendAmountValue(state.amountText, value);
            updateEditorAmountDisplay(state, tvAmount);
        });
    }

    private void updateEditorAmountDisplay(EditorState state, TextView tvAmount) {
        tvAmount.setText(formatAmountTextForDisplay(state.amountText));
    }

    private String appendAmountValue(String current, String value) {
        String amountText = current;
        if (".".equals(value)) {
            if (amountText.contains(".")) {
                return amountText;
            }
            amountText += ".";
            return amountText;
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
        return amountText;
    }

    private String deleteAmountCharacter(String current) {
        if (current.length() <= 1) {
            return "0";
        }
        String amountText = current.substring(0, current.length() - 1);
        if (amountText.endsWith(".")) {
            amountText = amountText.substring(0, amountText.length() - 1);
        }
        return amountText.isEmpty() ? "0" : amountText;
    }

    private String formatAmountTextForDisplay(String amountText) {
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
        return displayValue;
    }

    private Double parseAmount(String amountText) {
        try {
            return Double.parseDouble(formatAmountTextForDisplay(amountText));
        } catch (NumberFormatException exception) {
            return null;
        }
    }

    private void updateEditorMeta(EditorState state, TextView tvTime, TextView tvNote) {
        SimpleDateFormat dateTimeFormat = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault());
        tvTime.setText(dateTimeFormat.format(state.date));
        String noteText = state.note == null || state.note.trim().isEmpty()
                ? activity.getString(R.string.add_note_hint)
                : "备注：" + state.note.trim();
        tvNote.setText(noteText);
    }

    private void editExpenseNote(EditorState state, TextView tvNote) {
        EditText editText = new EditText(activity);
        editText.setHint(R.string.note_hint);
        editText.setText(state.note);
        editText.setSelection(editText.getText().length());

        new AlertDialog.Builder(activity)
                .setTitle(R.string.note_title)
                .setView(editText)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.confirm, (dialog, which) -> {
                    state.note = editText.getText().toString().trim();
                    updateEditorMeta(state, (TextView) tvNote.getRootView().findViewById(R.id.tv_editor_time), tvNote);
                })
                .show();
    }

    private void pickExpenseDateTime(EditorState state, TextView tvTime) {
        Calendar calendar = Calendar.getInstance();
        calendar.setTime(state.date);
        new DatePickerDialog(activity, (view, year, month, dayOfMonth) -> {
            Calendar picked = Calendar.getInstance();
            picked.setTime(state.date);
            new TimePickerDialog(activity, (timeView, hourOfDay, minute) -> {
                picked.set(Calendar.YEAR, year);
                picked.set(Calendar.MONTH, month);
                picked.set(Calendar.DAY_OF_MONTH, dayOfMonth);
                picked.set(Calendar.HOUR_OF_DAY, hourOfDay);
                picked.set(Calendar.MINUTE, minute);
                picked.set(Calendar.SECOND, 0);
                picked.set(Calendar.MILLISECOND, 0);
                state.date = picked.getTime();
                updateEditorMeta(state, tvTime, (TextView) tvTime.getRootView().findViewById(R.id.tv_editor_note));
            }, picked.get(Calendar.HOUR_OF_DAY), picked.get(Calendar.MINUTE), true).show();
        }, calendar.get(Calendar.YEAR), calendar.get(Calendar.MONTH), calendar.get(Calendar.DAY_OF_MONTH)).show();
    }

    private void saveEditedExpense(Expense expense, String categoryName, double amount, Date date, String note) {
        Expense updatedExpense = copyExpense(expense);
        updatedExpense.setCategory(categoryName);
        updatedExpense.setAmount(amount);
        updatedExpense.setDate(date);
        updatedExpense.setNote(note);
        viewModel.updateExpense(updatedExpense, () -> {
            Toast.makeText(activity, "账单已更新", Toast.LENGTH_SHORT).show();
            refresh();
        }, error -> {
            Log.e(TAG, "updateExpense failed", error);
            Toast.makeText(activity, "账单更新失败，请重试", Toast.LENGTH_SHORT).show();
        });
    }

    private static class EditorState {
        String categoryName;
        String amountText;
        Date date;
        String note;

        EditorState(Expense expense) {
            categoryName = expense.getCategory();
            amountText = normalizeAmountText(expense.getAmount());
            date = expense.getDate() == null ? new Date() : new Date(expense.getDate().getTime());
            note = expense.getNote() == null ? "" : expense.getNote();
        }

        private static String normalizeAmountText(double amount) {
            String value = String.format(Locale.US, "%.2f", amount);
            while (value.contains(".") && (value.endsWith("0") || value.endsWith("."))) {
                value = value.substring(0, value.length() - 1);
                if (value.endsWith(".")) {
                    value = value.substring(0, value.length() - 1);
                    break;
                }
            }
            return value.isEmpty() ? "0" : value;
        }
    }

    private void confirmDeleteExpense(Expense expense) {
        new AlertDialog.Builder(activity)
                .setTitle("删除账单")
                .setMessage("确认删除这笔记录吗？")
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.delete, (dialog, which) -> deleteExpense(expense))
                .show();
    }

    private void showExpenseActions(Expense expense) {
        String[] actions = {"查看明细", "修改", "删除"};
        new AlertDialog.Builder(activity)
                .setTitle("账单操作")
                .setItems(actions, (dialog, which) -> {
                    if (which == 0) {
                        showExpenseDetail(expense);
                    } else if (which == 1) {
                        showEditExpenseDialog(expense);
                    } else if (which == 2) {
                        confirmDeleteExpense(expense);
                    }
                })
                .show();
    }

    private void showExpenseDetail(Expense expense) {
        View detailView = android.view.LayoutInflater.from(activity)
                .inflate(R.layout.dialog_expense_detail, null, false);
        TextView tvSummary = detailView.findViewById(R.id.tv_expense_detail_summary);
        android.widget.GridView gvReceipts = detailView.findViewById(R.id.gv_detail_receipts);
        String tags = expense.getTags() == null || expense.getTags().trim().isEmpty()
                ? "无" : expense.getTags();
        String detail = "日期：" + new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(expense.getDate())
                + "\n类目：" + expense.getCategory()
                + "\n类型：" + (expense.getType() == ExpenseRepository.TYPE_INCOME ? "收入"
                        : expense.getType() == 2 ? "转账" : "支出")
                + "\n金额：" + String.format(Locale.getDefault(), "%.2f", expense.getAmount())
                + "\n备注：" + (expense.getNote() == null || expense.getNote().trim().isEmpty() ? "无" : expense.getNote())
                + "\n标签：" + tags;
        tvSummary.setText(detail);
        new AlertDialog.Builder(activity)
                .setTitle("账单明细")
                .setView(detailView)
                .setPositiveButton(R.string.confirm, null)
                .show();

        viewModel.loadReceipts(expense.getId(), images -> {
            if (images.isEmpty()) {
                gvReceipts.setVisibility(View.GONE);
                return;
            }
            gvReceipts.setAdapter(new ReceiptThumbAdapter(images));
            gvReceipts.setVisibility(View.VISIBLE);
        }, error -> Log.e(TAG, "loadReceipts failed", error));
    }

    /** 票据缩略图适配器：加载失败显示占位图。 */
    private class ReceiptThumbAdapter extends android.widget.BaseAdapter {
        private final List<com.example.recordexpenses.model.ExpenseImage> images;

        ReceiptThumbAdapter(List<com.example.recordexpenses.model.ExpenseImage> images) {
            this.images = images;
        }

        @Override
        public int getCount() {
            return images.size();
        }

        @Override
        public Object getItem(int position) {
            return images.get(position);
        }

        @Override
        public long getItemId(int position) {
            return position;
        }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            android.widget.ImageView imageView = convertView instanceof android.widget.ImageView
                    ? (android.widget.ImageView) convertView
                    : new android.widget.ImageView(activity);
            imageView.setLayoutParams(new android.widget.GridView.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    Math.round(90 * activity.getResources().getDisplayMetrics().density)));
            imageView.setScaleType(android.widget.ImageView.ScaleType.CENTER_CROP);
            imageView.setBackgroundResource(R.drawable.discover_media_placeholder_bg);
            try {
                imageView.setImageURI(android.net.Uri.parse(images.get(position).getUri()));
            } catch (Exception ignored) {
                // 解析失败走占位图
            }
            if (imageView.getDrawable() == null) {
                imageView.setImageResource(android.R.drawable.ic_menu_report_image);
            }
            return imageView;
        }
    }

    private void deleteExpense(Expense expense) {
        viewModel.deleteExpense(expense, () -> {
            Toast.makeText(activity, "账单已删除", Toast.LENGTH_SHORT).show();
            refresh();
        }, error -> {
            Log.e(TAG, "deleteExpense failed", error);
            Toast.makeText(activity, "账单删除失败，请重试", Toast.LENGTH_SHORT).show();
        });
    }

    private Expense copyExpense(Expense source) {
        Expense copy = new Expense(
                source.getLedgerId(),
                source.getCategory(),
                source.getAmount(),
                source.getType(),
                source.getDate(),
                source.getNote(),
                source.getAccountName(),
                source.getSource(),
                source.getStatus(),
                source.getCreatedAt(),
                source.getUpdatedAt()
        );
        copy.setId(source.getId());
        return copy;
    }

    private void showPreviousMonth() {
        Calendar calendar = Calendar.getInstance();
        calendar.set(selectedYear, selectedMonth, 1);
        calendar.add(Calendar.MONTH, -1);
        selectedYear = calendar.get(Calendar.YEAR);
        selectedMonth = calendar.get(Calendar.MONTH);
        refresh();
    }

    private void showNextMonth() {
        Calendar calendar = Calendar.getInstance();
        calendar.set(selectedYear, selectedMonth, 1);
        Calendar now = Calendar.getInstance();
        int currentYear = now.get(Calendar.YEAR);
        int currentMonth = now.get(Calendar.MONTH);
        if (calendar.get(Calendar.YEAR) == currentYear && calendar.get(Calendar.MONTH) == currentMonth) {
            return;
        }
        calendar.add(Calendar.MONTH, 1);
        selectedYear = calendar.get(Calendar.YEAR);
        selectedMonth = calendar.get(Calendar.MONTH);
        refresh();
    }

    private boolean isAtListBottom() {
        if (lvExpenses.getChildCount() == 0 || adapter.getCount() == 0) {
            return true;
        }
        int lastVisiblePosition = lvExpenses.getLastVisiblePosition();
        if (lastVisiblePosition < adapter.getCount() - 1) {
            return false;
        }
        View lastChild = lvExpenses.getChildAt(lvExpenses.getChildCount() - 1);
        return lastChild != null && lastChild.getBottom() <= lvExpenses.getHeight();
    }

    private boolean isAtListTop() {
        if (lvExpenses.getChildCount() == 0 || adapter.getCount() == 0) {
            return true;
        }
        if (lvExpenses.getFirstVisiblePosition() > 0) {
            return false;
        }
        View firstChild = lvExpenses.getChildAt(0);
        return firstChild != null && firstChild.getTop() >= 0;
    }

    private void handleMonthSwitchGesture(float currentY, float deltaY) {
        if (isSwitchingMonth) {
            return;
        }

        if (isAtListBottom()) {
            topReached = false;
            switchNextMonthArmed = false;
            topArmY = 0F;
            if (deltaY < 0) {
                if (!bottomReached) {
                    bottomReached = true;
                    Toast.makeText(activity, "继续上滑查看上个月账单", Toast.LENGTH_SHORT).show();
                }
                if (!switchPreviousMonthArmed) {
                    switchPreviousMonthArmed = true;
                    bottomArmY = currentY;
                } else if (bottomArmY - currentY >= monthSwitchTriggerDistance) {
                    switchPreviousMonthArmed = false;
                    bottomArmY = 0F;
                    showPreviousMonth();
                }
                return;
            }
        }

        if (isAtListTop()) {
            bottomReached = false;
            switchPreviousMonthArmed = false;
            bottomArmY = 0F;
            if (deltaY > 0) {
                if (!topReached) {
                    topReached = true;
                    Toast.makeText(activity, "继续下滑查看下个月账单", Toast.LENGTH_SHORT).show();
                }
                if (!switchNextMonthArmed) {
                    switchNextMonthArmed = true;
                    topArmY = currentY;
                } else if (currentY - topArmY >= monthSwitchTriggerDistance) {
                    switchNextMonthArmed = false;
                    topArmY = 0F;
                    showNextMonth();
                }
                return;
            }
        }

        if (!isAtListBottom()) {
            bottomReached = false;
            switchPreviousMonthArmed = false;
            bottomArmY = 0F;
        }
        if (!isAtListTop()) {
            topReached = false;
            switchNextMonthArmed = false;
            topArmY = 0F;
        }
    }
}
