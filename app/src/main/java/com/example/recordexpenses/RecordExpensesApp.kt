package com.example.recordexpenses

import android.app.Activity
import android.app.Application
import android.content.Intent
import android.os.Bundle
import com.example.recordexpenses.notify.CycleReminderWorker
import com.example.recordexpenses.notify.ReminderNotifier

class RecordExpensesApp : Application() {

    lateinit var container: AppContainer
        private set

    private var startedCount = 0

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        ReminderNotifier.ensureChannel(this)
        CycleReminderWorker.ensureScheduled(this)
        registerActivityLifecycleCallbacks(LockGateLifecycleCallbacks())
    }

    /**
     * 启动密码闸门（P4）：任何「进入前台」瞬间（冷启动首个 Activity 或从后台返回）
     * 且开关已启用时，把锁屏页盖到最上层。LockActivity 自身恢复不重复触发。
     */
    private inner class LockGateLifecycleCallbacks : ActivityLifecycleCallbacks {
        override fun onActivityStarted(activity: Activity) {
            val enteringForeground = startedCount == 0
            startedCount++
            if (enteringForeground && shouldLock() && activity !is LockActivity) {
                val intent = Intent(this@RecordExpensesApp, LockActivity::class.java)
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                startActivity(intent)
            }
        }

        override fun onActivityStopped(activity: Activity) {
            startedCount--
        }

        override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
        override fun onActivityResumed(activity: Activity) = Unit
        override fun onActivityPaused(activity: Activity) = Unit
        override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
        override fun onActivityDestroyed(activity: Activity) = Unit
    }

    private fun shouldLock(): Boolean {
        val profile = ProfileStore(this)
        return profile.isSecurityEnabled() && profile.getPinHash() != null
    }
}
