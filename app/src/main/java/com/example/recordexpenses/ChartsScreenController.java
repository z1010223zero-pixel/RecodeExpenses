package com.example.recordexpenses;

import android.util.Log;
import android.view.View;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.content.ContextCompat;
import androidx.fragment.app.FragmentActivity;
import androidx.lifecycle.ViewModelProvider;

import com.example.recordexpenses.adapter.RankingAdapter;
import com.example.recordexpenses.ui.ChartsViewModel;
import com.github.mikephil.charting.charts.LineChart;
import com.github.mikephil.charting.components.Legend;
import com.github.mikephil.charting.components.XAxis;
import com.github.mikephil.charting.components.YAxis;
import com.github.mikephil.charting.data.Entry;
import com.github.mikephil.charting.data.LineData;
import com.github.mikephil.charting.data.LineDataSet;
import com.github.mikephil.charting.formatter.IndexAxisValueFormatter;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class ChartsScreenController {

    private final FragmentActivity activity;
    private final ChartsViewModel viewModel;
    private final List<RankingAdapter.RankingItem> rankingItems = new ArrayList<>();
    private final RankingAdapter adapter;
    private final TextView tvExpense;
    private final TextView tvIncome;
    private final TextView tvWeek;
    private final TextView tvMonth;
    private final TextView tvYear;
    private final TextView tvTotalAmount;
    private final TextView tvAverageAmount;
    private final TextView tvRankingTitle;
    private final LineChart chart;
    private TextView tvCompare;
    private android.widget.LinearLayout layoutTopDays;
    private int currentType = ExpenseRepository.TYPE_EXPENSE;
    private int currentPeriod = ExpenseRepository.PERIOD_MONTH;

    public ChartsScreenController(FragmentActivity activity, View rootView) {
        this.activity = activity;
        AppContainer container = ((RecordExpensesApp) activity.getApplication()).getContainer();
        viewModel = new ViewModelProvider(activity, container.getViewModelFactory())
                .get(ChartsViewModel.class);
        tvExpense = rootView.findViewById(R.id.tv_expense);
        tvIncome = rootView.findViewById(R.id.tv_income);
        tvWeek = rootView.findViewById(R.id.tv_week);
        tvMonth = rootView.findViewById(R.id.tv_month);
        tvYear = rootView.findViewById(R.id.tv_year);
        tvTotalAmount = rootView.findViewById(R.id.tv_total_amount);
        tvAverageAmount = rootView.findViewById(R.id.tv_average_amount);
        tvRankingTitle = rootView.findViewById(R.id.tv_ranking_title);
        chart = rootView.findViewById(R.id.chart);
        tvCompare = rootView.findViewById(R.id.tv_compare);
        layoutTopDays = rootView.findViewById(R.id.layout_top_days);
        ListView lvRanking = rootView.findViewById(R.id.lv_ranking);
        adapter = new RankingAdapter(activity, rankingItems);
        lvRanking.setAdapter(adapter);
        setupChart();
        setupListeners();
        updateTabState();
    }

    public void refresh() {
        viewModel.loadChart(currentType, currentPeriod, this::render, error -> {
            Log.e("ChartsScreen", "refresh failed", error);
            Toast.makeText(activity, "图表加载失败，请重试", Toast.LENGTH_SHORT).show();
        });
    }

    private void setupListeners() {
        tvExpense.setOnClickListener(v -> switchType(ExpenseRepository.TYPE_EXPENSE));
        tvIncome.setOnClickListener(v -> switchType(ExpenseRepository.TYPE_INCOME));
        tvWeek.setOnClickListener(v -> switchPeriod(ExpenseRepository.PERIOD_WEEK));
        tvMonth.setOnClickListener(v -> switchPeriod(ExpenseRepository.PERIOD_MONTH));
        tvYear.setOnClickListener(v -> switchPeriod(ExpenseRepository.PERIOD_YEAR));
    }

    private void switchType(int type) {
        if (currentType == type) {
            return;
        }
        currentType = type;
        updateTabState();
        refresh();
    }

    private void switchPeriod(int period) {
        if (currentPeriod == period) {
            return;
        }
        currentPeriod = period;
        updateTabState();
        refresh();
    }

    private void updateTabState() {
        setSelectedState(tvExpense, currentType == ExpenseRepository.TYPE_EXPENSE, R.drawable.tab_selected);
        setSelectedState(tvIncome, currentType == ExpenseRepository.TYPE_INCOME, R.drawable.tab_selected);
        setSelectedState(tvWeek, currentPeriod == ExpenseRepository.PERIOD_WEEK, R.drawable.tab_selected_bottom);
        setSelectedState(tvMonth, currentPeriod == ExpenseRepository.PERIOD_MONTH, R.drawable.tab_selected_bottom);
        setSelectedState(tvYear, currentPeriod == ExpenseRepository.PERIOD_YEAR, R.drawable.tab_selected_bottom);
    }

    private void setSelectedState(TextView view, boolean selected, int backgroundRes) {
        view.setBackgroundResource(selected ? backgroundRes : 0);
        view.setTextColor(ContextCompat.getColor(activity, selected ? R.color.textPrimary : R.color.textSecondary));
    }

    private void setupChart() {
        chart.getDescription().setEnabled(false);
        chart.setNoDataText("暂无账单");
        chart.setTouchEnabled(true);
        chart.setDragEnabled(false);
        chart.setScaleEnabled(false);
        chart.setPinchZoom(false);
        chart.setDrawGridBackground(false);
        chart.setExtraOffsets(8f, 8f, 8f, 8f);
        chart.getLegend().setVerticalAlignment(Legend.LegendVerticalAlignment.TOP);
        chart.getLegend().setHorizontalAlignment(Legend.LegendHorizontalAlignment.RIGHT);

        XAxis xAxis = chart.getXAxis();
        xAxis.setPosition(XAxis.XAxisPosition.BOTTOM);
        xAxis.setDrawGridLines(false);
        xAxis.setGranularity(1f);

        YAxis leftAxis = chart.getAxisLeft();
        leftAxis.setDrawGridLines(true);
        leftAxis.setGridColor(ContextCompat.getColor(activity, R.color.divider));
        leftAxis.setTextColor(ContextCompat.getColor(activity, R.color.textSecondary));
        chart.getAxisRight().setEnabled(false);
    }

    private void render(ExpenseRepository.ChartData data) {
        tvTotalAmount.setText(String.format(Locale.getDefault(), "总%s: %.2f",
                currentType == ExpenseRepository.TYPE_EXPENSE ? "支出" : "收入", data.totalAmount));
        tvAverageAmount.setText(String.format(Locale.getDefault(), "平均值: %.2f", data.averageAmount));
        renderCompare(data);
        renderTopSpendDays(data);
        tvRankingTitle.setText(currentType == ExpenseRepository.TYPE_EXPENSE ? "支出排行榜" : "收入排行榜");

        rankingItems.clear();
        for (ExpenseRepository.RankingItemModel item : data.rankings) {
            rankingItems.add(new RankingAdapter.RankingItem(item.category, item.amount, item.percentage, item.iconResId));
        }
        adapter.notifyDataSetChanged();

        List<Entry> entries = new ArrayList<>();
        List<String> labels = new ArrayList<>();
        for (int i = 0; i < data.points.size(); i++) {
            ExpenseRepository.ChartPoint point = data.points.get(i);
            entries.add(new Entry(i, (float) point.amount));
            labels.add(point.label);
        }

        LineDataSet dataSet = new LineDataSet(entries,
                currentType == ExpenseRepository.TYPE_EXPENSE ? "支出趋势" : "收入趋势");
        dataSet.setColor(ContextCompat.getColor(activity, R.color.chartLine));
        dataSet.setCircleColor(ContextCompat.getColor(activity, R.color.chartPoint));
        dataSet.setLineWidth(2f);
        dataSet.setCircleRadius(3f);
        dataSet.setDrawCircleHole(false);
        dataSet.setValueTextColor(ContextCompat.getColor(activity, R.color.textSecondary));
        dataSet.setValueTextSize(10f);

        chart.setData(new LineData(dataSet));
        chart.getXAxis().setValueFormatter(new IndexAxisValueFormatter(labels));
        chart.invalidate();
    }

    /** 环比（PRD §5.4.3）：本期总额 vs 上期同口径，涨红降绿；上期无数据则隐藏。 */
    private void renderCompare(ExpenseRepository.ChartData data) {
        if (data.previousTotalAmount <= 0) {
            tvCompare.setVisibility(View.GONE);
            return;
        }
        tvCompare.setVisibility(View.VISIBLE);
        double change = data.totalAmount - data.previousTotalAmount;
        double percent = change / data.previousTotalAmount * 100;
        String direction = change >= 0 ? "↑" : "↓";
        int color = ContextCompat.getColor(activity,
                change >= 0 ? R.color.textExpense : R.color.textIncome);
        tvCompare.setText(String.format(Locale.getDefault(),
                "较上期 %s%.2f（%+.1f%%）", direction, Math.abs(change), percent));
        tvCompare.setTextColor(color);
    }

    /** 高消费日（PRD §5.4.4）：Top5 支出日动态行。 */
    private void renderTopSpendDays(ExpenseRepository.ChartData data) {
        layoutTopDays.removeAllViews();
        if (data.topSpendDays.isEmpty()) {
            TextView empty = new TextView(activity);
            empty.setText("暂无支出记录");
            empty.setTextColor(ContextCompat.getColor(activity, R.color.textSecondary));
            empty.setTextSize(13f);
            empty.setPadding(0, dp4(), 0, dp4());
            layoutTopDays.addView(empty);
            return;
        }
        for (ExpenseRepository.DaySpend day : data.topSpendDays) {
            TextView row = new TextView(activity);
            row.setText(String.format(Locale.getDefault(), "%s    %.2f", day.label, day.amount));
            row.setTextColor(ContextCompat.getColor(activity, R.color.textPrimary));
            row.setTextSize(14f);
            row.setPadding(0, dp4(), 0, dp4());
            layoutTopDays.addView(row);
        }
    }

    private int dp4() {
        return Math.round(4 * activity.getResources().getDisplayMetrics().density);
    }
}
