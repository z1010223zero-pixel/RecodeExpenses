package com.example.recordexpenses.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.example.recordexpenses.ExpenseRepository
import com.example.recordexpenses.NavigationActivity
import com.example.recordexpenses.R
import com.example.recordexpenses.RecordActivity
import com.example.recordexpenses.domain.BudgetPolicy
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.Locale

/**
 * 桌面快捷记账小组件（阶段八）：
 * 展示「今日支出 / 本月支出与预算状态」，提供「＋ 记一笔」与「🎤 语音记账」一键直达入口，
 * 满足上班族在手机桌面 1 秒启动记账的核心场景（PRD §1）。
 */
class QuickRecordWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        refreshWidgetsAsync(context.applicationContext, appWidgetManager, appWidgetIds)
    }

    companion object {
        @JvmStatic
        fun updateAllWidgets(context: Context) {
            val appContext = context.applicationContext
            val manager = AppWidgetManager.getInstance(appContext)
            val ids = manager.getAppWidgetIds(
                ComponentName(appContext, QuickRecordWidgetProvider::class.java)
            )
            if (ids != null && ids.isNotEmpty()) {
                refreshWidgetsAsync(appContext, manager, ids)
            }
        }

        private fun refreshWidgetsAsync(
            appContext: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetIds: IntArray
        ) {
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    val repo = ExpenseRepository(appContext)
                    val now = Calendar.getInstance()
                    val year = now.get(Calendar.YEAR)
                    val month = now.get(Calendar.MONTH)
                    val overview = repo.getMonthOverview(year, month)

                    val dayStart = Calendar.getInstance().apply {
                        set(Calendar.HOUR_OF_DAY, 0)
                        set(Calendar.MINUTE, 0)
                        set(Calendar.SECOND, 0)
                        set(Calendar.MILLISECOND, 0)
                    }
                    val dayEnd = (dayStart.clone() as Calendar).apply {
                        add(Calendar.DAY_OF_YEAR, 1)
                    }
                    val todayTotals = repo.getDailyIncomeExpense(
                        overview.activeLedgerId,
                        dayStart.time,
                        dayEnd.time
                    )
                    val todayExpense = todayTotals[1]
                    val remainDays = BudgetPolicy.remainingDaysInMonth(year, month)
                    val budgetStatus = BudgetPolicy.evaluate(
                        overview.monthlyBudget,
                        overview.expense,
                        remainDays
                    )

                    val subtitle = when (budgetStatus.level) {
                        BudgetPolicy.BudgetLevel.UNSET -> String.format(
                            Locale.getDefault(),
                            "%s · 本月支出 ¥%,.2f",
                            overview.activeLedgerName,
                            overview.expense
                        )
                        BudgetPolicy.BudgetLevel.OVER_BUDGET -> String.format(
                            Locale.getDefault(),
                            "本月支出 ¥%,.2f · 已超预算 ¥%,.0f",
                            overview.expense,
                            Math.abs(budgetStatus.remaining)
                        )
                        else -> String.format(
                            Locale.getDefault(),
                            "本月已用 %.0f%% · 预算剩余 ¥%,.0f",
                            budgetStatus.usedPercent,
                            budgetStatus.remaining
                        )
                    }
                    val todayText = String.format(Locale.getDefault(), "¥%,.2f", todayExpense)

                    for (widgetId in appWidgetIds) {
                        val views = buildRemoteViews(appContext, todayText, subtitle)
                        appWidgetManager.updateAppWidget(widgetId, views)
                    }
                } catch (_: Exception) {
                }
            }
        }

        private fun buildRemoteViews(
            context: Context,
            todayExpenseText: String,
            subtitleText: String
        ): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_quick_record)
            views.setTextViewText(R.id.tv_widget_today_amount, todayExpenseText)
            views.setTextViewText(R.id.tv_widget_subtitle, subtitleText)

            val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE

            val homeIntent = Intent(context, NavigationActivity::class.java)
            val homePending = PendingIntent.getActivity(context, 1001, homeIntent, flags)
            views.setOnClickPendingIntent(R.id.widget_root, homePending)

            val recordIntent = Intent(context, RecordActivity::class.java)
            val recordPending = PendingIntent.getActivity(context, 1002, recordIntent, flags)
            views.setOnClickPendingIntent(R.id.btn_widget_record, recordPending)

            val voiceIntent = Intent(context, RecordActivity::class.java).apply {
                putExtra(RecordActivity.EXTRA_START_VOICE, true)
            }
            val voicePending = PendingIntent.getActivity(context, 1003, voiceIntent, flags)
            views.setOnClickPendingIntent(R.id.btn_widget_voice, voicePending)

            return views
        }
    }
}
