package com.example.recordexpenses.notify

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.recordexpenses.RecordExpensesApp
import com.example.recordexpenses.domain.CycleReminderPolicy
import com.example.recordexpenses.domain.ReminderTimePolicy
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * 周期提醒扫描：每日固定时刻跑一次，把当天到期的启用提醒逐条发通知。
 * 常驻任务，不受「每日记账提醒」开关控制；无到期项时空转一次，开销可忽略。
 * 每条提醒的实际触发日期持久化在 prefs：扫描日被 Doze/关机错过时按区间补发。
 */
class CycleReminderWorker(context: Context, params: WorkerParameters) :
    CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val context = applicationContext
        val repository = (context.applicationContext as RecordExpensesApp)
            .container.reminderRepository
        val prefs = context.getSharedPreferences(FIRED_PREFS, Context.MODE_PRIVATE)
        val today = Calendar.getInstance()
        val todayText = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(today.time)
        val reminders = repository.listEnabledCycles()
        for (reminder in reminders) {
            val spec = CycleReminderPolicy.decode(reminder.payload) ?: continue
            val lastFired = prefs.getString(reminder.id.toString(), null)
            if (CycleReminderPolicy.shouldFire(spec, today, lastFired)) {
                ReminderNotifier.showCycleReminder(
                    context, reminder.id, spec.name, spec.note
                )
                prefs.edit().putString(reminder.id.toString(), todayText).apply()
            }
        }
        return Result.success()
    }

    companion object {
        /** 每日扫描时刻；周期提醒不按各自时刻精确触发，由扫描批次统一通知。 */
        private const val SCAN_TIME = "08:30"
        const val WORK_NAME = "cycle_reminder_check"
        private const val FIRED_PREFS = "cycle_reminder_fired"

        /** 幂等注册每日扫描；KEEP 保证重复调用不重建。 */
        @JvmStatic
        fun ensureScheduled(context: Context) {
            val request = PeriodicWorkRequestBuilder<CycleReminderWorker>(1, TimeUnit.DAYS)
                .setInitialDelay(
                    ReminderTimePolicy.nextDelayMillis(Calendar.getInstance(), SCAN_TIME),
                    TimeUnit.MILLISECONDS
                )
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request
            )
        }
    }
}
