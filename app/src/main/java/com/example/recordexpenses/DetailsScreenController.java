package com.example.recordexpenses;

import android.content.Intent;
import android.text.InputType;
import android.util.Log;
import android.view.MotionEvent;
import android.view.ViewConfiguration;
import android.view.View;
import android.widget.AbsListView;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.FragmentActivity;

import com.example.recordexpenses.adapter.ExpenseAdapter;
import com.example.recordexpenses.model.Category;
import com.example.recordexpenses.model.Expense;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;

public class DetailsScreenController {

    private static final String TAG = "DetailsScreen";

    private final FragmentActivity activity;
    private final ExpenseRepository repository;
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
        repository = new ExpenseRepository(activity);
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

        LinearLayout actionBill = rootView.findViewById(R.id.action_bill);
        LinearLayout actionChart = rootView.findViewById(R.id.action_chart);
        LinearLayout actionRecord = rootView.findViewById(R.id.action_record);
        LinearLayout actionMore = rootView.findViewById(R.id.action_more);

        if (actionBill != null) {
            actionBill.setOnClickListener(v -> activity.startActivity(new Intent(activity, BillActivity.class)));
        }
        if (actionChart != null) {
            actionChart.setOnClickListener(v -> activity.startActivity(new Intent(activity, ChartActivity.class)));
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
        new Thread(() -> {
            ExpenseRepository.MonthOverview overview = repository.getMonthOverview(selectedYear, selectedMonth);
            SimpleDateFormat dateFormat = new SimpleDateFormat("yyyy年\nMM月", Locale.getDefault());
            Log.d(TAG, "refresh: selectedYear=" + selectedYear
                    + ", selectedMonth=" + selectedMonth
                    + ", count=" + overview.expenses.size()
                    + ", income=" + overview.income
                    + ", expense=" + overview.expense
                    + ", start=" + overview.range.start.getTime()
                    + ", end=" + overview.range.end.getTime());
            activity.runOnUiThread(() -> {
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
            });
        }).start();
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
        new Thread(() -> {
            List<Category> categories = repository.getCategoriesByType(expense.getType());
            activity.runOnUiThread(() -> showEditDialogOnUi(expense, categories));
        }).start();
    }

    private void showEditDialogOnUi(Expense expense, List<Category> categories) {
        if (categories.isEmpty()) {
            Toast.makeText(activity, "当前类型没有可用分类", Toast.LENGTH_SHORT).show();
            return;
        }

        LinearLayout layout = new LinearLayout(activity);
        layout.setOrientation(LinearLayout.VERTICAL);
        int padding = dpToPx(20);
        layout.setPadding(padding, padding, padding, padding);

        Spinner spinner = new Spinner(activity);
        List<String> categoryNames = new ArrayList<>();
        int selectedIndex = 0;
        for (int i = 0; i < categories.size(); i++) {
            categoryNames.add(categories.get(i).getName());
            if (categories.get(i).getName().equals(expense.getCategory())) {
                selectedIndex = i;
            }
        }
        ArrayAdapter<String> spinnerAdapter = new ArrayAdapter<>(activity, android.R.layout.simple_spinner_item, categoryNames);
        spinnerAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinner.setAdapter(spinnerAdapter);
        spinner.setSelection(selectedIndex);

        EditText amountInput = new EditText(activity);
        amountInput.setHint("金额");
        amountInput.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        amountInput.setText(String.format(Locale.getDefault(), "%.2f", expense.getAmount()));
        amountInput.setSelection(amountInput.getText().length());

        layout.addView(spinner);
        layout.addView(amountInput);

        new AlertDialog.Builder(activity)
                .setTitle("编辑账单")
                .setView(layout)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.confirm, (dialog, which) -> {
                    String amountText = amountInput.getText().toString().trim();
                    if (amountText.isEmpty()) {
                        Toast.makeText(activity, "金额不能为空", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    double amount;
                    try {
                        amount = Double.parseDouble(amountText);
                    } catch (NumberFormatException exception) {
                        Toast.makeText(activity, "金额格式不正确", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    if (amount <= 0) {
                        Toast.makeText(activity, "金额必须大于 0", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    saveEditedExpense(expense, categoryNames.get(spinner.getSelectedItemPosition()), amount);
                })
                .show();
    }

    private void saveEditedExpense(Expense expense, String categoryName, double amount) {
        new Thread(() -> {
            Expense updatedExpense = copyExpense(expense);
            updatedExpense.setCategory(categoryName);
            updatedExpense.setAmount(amount);
            repository.updateExpense(updatedExpense);
            activity.runOnUiThread(() -> {
                Toast.makeText(activity, "账单已更新", Toast.LENGTH_SHORT).show();
                refresh();
            });
        }).start();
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
        String detail = "日期：" + new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(expense.getDate())
                + "\n类目：" + expense.getCategory()
                + "\n类型：" + (expense.getType() == ExpenseRepository.TYPE_INCOME ? "收入" : "支出")
                + "\n金额：" + String.format(Locale.getDefault(), "%.2f", expense.getAmount())
                + "\n备注：" + (expense.getNote() == null || expense.getNote().trim().isEmpty() ? "无" : expense.getNote());
        new AlertDialog.Builder(activity)
                .setTitle("账单明细")
                .setMessage(detail)
                .setPositiveButton(R.string.confirm, null)
                .show();
    }

    private void deleteExpense(Expense expense) {
        new Thread(() -> {
            repository.deleteExpense(expense);
            activity.runOnUiThread(() -> {
                Toast.makeText(activity, "账单已删除", Toast.LENGTH_SHORT).show();
                refresh();
            });
        }).start();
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

    private int dpToPx(int dp) {
        return Math.round(dp * activity.getResources().getDisplayMetrics().density);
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
