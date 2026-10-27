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
import java.util.Calendar
import java.util.concurrent.TimeUnit

/**
 * 周期提醒扫描：每日固定时刻跑一次，把当天到期的启用提醒逐条发通知。
 * 常驻任务，不受「每日记账提醒」开关控制；无到期项时空转一次，开销可忽略。
 */
class CycleReminderWorker(context: Context, params: WorkerParameters) :
    CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val context = applicationContext
        val repository = (context.applicationContext as RecordExpensesApp)
            .container.reminderRepository
        val today = Calendar.getInstance()
        val reminders = repository.listEnabledCycles()
        for (reminder in reminders) {
            val spec = CycleReminderPolicy.decode(reminder.payload) ?: continue
            if (CycleReminderPolicy.shouldFire(spec, today)) {
                ReminderNotifier.showCycleReminder(
                    context, reminder.id, spec.name, spec.note
                )
            }
        }
        return Result.success()
    }

    companion object {
        /** 每日扫描时刻；周期提醒不按各自时刻精确触发，由扫描批次统一通知。 */
        private const val SCAN_TIME = "08:30"
        const val WORK_NAME = "cycle_reminder_check"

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
