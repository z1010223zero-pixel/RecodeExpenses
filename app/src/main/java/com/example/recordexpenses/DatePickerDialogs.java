package com.example.recordexpenses;

import android.content.Context;
import android.widget.LinearLayout;
import android.widget.NumberPicker;

import androidx.appcompat.app.AlertDialog;

public final class DatePickerDialogs {

    private DatePickerDialogs() {
    }

    public interface MonthSelectedListener {
        void onMonthSelected(int year, int month);
    }

    public interface YearSelectedListener {
        void onYearSelected(int year);
    }

    public static void showMonthPicker(Context context, int initialYear, int initialMonth, int minYear,
                                       int maxYear, int currentYear, int currentMonth, MonthSelectedListener listener) {
        LinearLayout container = new LinearLayout(context);
        container.setOrientation(LinearLayout.HORIZONTAL);
        int padding = dpToPx(context, 20);
        container.setPadding(padding, padding, padding, 0);

        NumberPicker yearPicker = new NumberPicker(context);
        yearPicker.setMinValue(minYear);
        yearPicker.setMaxValue(maxYear);
        yearPicker.setValue(initialYear);
        yearPicker.setWrapSelectorWheel(false);

        NumberPicker monthPicker = new NumberPicker(context);
        monthPicker.setMinValue(1);
        monthPicker.setWrapSelectorWheel(false);
        updateMonthPicker(monthPicker, initialYear, initialMonth, currentYear, currentMonth);

        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1F);
        container.addView(yearPicker, params);
        container.addView(monthPicker, params);

        yearPicker.setOnValueChangedListener((picker, oldVal, newVal) ->
                updateMonthPicker(monthPicker, newVal, monthPicker.getValue() - 1, currentYear, currentMonth));

        new AlertDialog.Builder(context)
                .setTitle(R.string.select_month)
                .setView(container)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.confirm, (dialog, which) ->
                        listener.onMonthSelected(yearPicker.getValue(), monthPicker.getValue() - 1))
                .show();
    }

    public static void showYearPicker(Context context, int initialYear, int minYear, int maxYear,
                                      YearSelectedListener listener) {
        NumberPicker yearPicker = new NumberPicker(context);
        yearPicker.setMinValue(minYear);
        yearPicker.setMaxValue(maxYear);
        yearPicker.setValue(initialYear);
        yearPicker.setWrapSelectorWheel(false);

        new AlertDialog.Builder(context)
                .setTitle(R.string.select_year)
                .setView(yearPicker)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.confirm, (dialog, which) ->
                        listener.onYearSelected(yearPicker.getValue()))
                .show();
    }

    private static void updateMonthPicker(NumberPicker monthPicker, int selectedYear, int selectedMonth,
                                          int currentYear, int currentMonth) {
        int maxMonth = selectedYear == currentYear ? currentMonth + 1 : 12;
        monthPicker.setMaxValue(maxMonth);
        int clamped = Math.min(Math.max(selectedMonth + 1, 1), maxMonth);
        monthPicker.setValue(clamped);
    }

    private static int dpToPx(Context context, int dp) {
        return Math.round(dp * context.getResources().getDisplayMetrics().density);
    }
}
