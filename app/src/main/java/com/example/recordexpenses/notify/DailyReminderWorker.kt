package com.example.recordexpenses.notify

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.recordexpenses.ProfileStore
import com.example.recordexpenses.domain.ReminderTimePolicy
import java.util.Calendar
import java.util.concurrent.TimeUnit

/** 每日记账提醒：WorkManager 周期任务，到点后按开关与通知权限决定是否发通知。 */
class DailyReminderWorker(context: Context, params: WorkerParameters) :
    CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val context = applicationContext
        val profile = ProfileStore(context)
        if (!profile.isReminderEnabled()) {
            return Result.success()
        }
        ReminderNotifier.showDailyReminder(context)
        return Result.success()
    }

    companion object {
        const val WORK_NAME = "daily_reminder"

        /** 按 timeOfDay（"HH:mm"）重排每日提醒；周期与延迟整体 REPLACE，保证改时间立即生效。 */
        @JvmStatic
        fun schedule(context: Context, timeOfDay: String) {
            val delay = ReminderTimePolicy.nextDelayMillis(Calendar.getInstance(), timeOfDay)
            val request = PeriodicWorkRequestBuilder<DailyReminderWorker>(1, TimeUnit.DAYS)
                .setInitialDelay(delay, TimeUnit.MILLISECONDS)
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.CANCEL_AND_REENQUEUE,
                request
            )
        }

        @JvmStatic
        fun cancel(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
        }
    }
}
