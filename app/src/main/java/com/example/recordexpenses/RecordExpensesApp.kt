package com.example.recordexpenses

import android.app.Activity
import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Bundle
import android.view.WindowManager
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ProcessLifecycleOwner
import com.example.recordexpenses.notify.CycleReminderWorker
import com.example.recordexpenses.notify.ReminderNotifier

class RecordExpensesApp : Application() {

    lateinit var container: AppContainer
        private set

    private val profileStore by lazy { ProfileStore(this) }
    private var lockActivityCount = 0

    private val screenOnReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val inForeground = ProcessLifecycleOwner.get().lifecycle
                    .currentState.isAtLeast(Lifecycle.State.STARTED)
            if (inForeground && shouldLock()) {
                showLock()
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        ReminderNotifier.ensureChannel(this)
        CycleReminderWorker.ensureScheduled(this)
        registerActivityLifecycleCallbacks(LockGateLifecycleCallbacks())

        // 启动密码闸门（P4）：交给 ProcessLifecycleOwner 判定「回到前台」。
        // 其内部对 onStop→onStart 有约 700ms 宽限，旋转/深色模式切换等配置变更
        // （旧实例先 onStop、新实例再 onStart）不会被误判为回到前台。
        ProcessLifecycleOwner.get().lifecycle.addObserver(LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_START && shouldLock()) {
                showLock()
            }
        })

        // 息屏不会触发 onStop，前台期间熄屏再亮屏需单独补锁
        ContextCompat.registerReceiver(
                this, screenOnReceiver, IntentFilter(Intent.ACTION_SCREEN_ON),
                ContextCompat.RECEIVER_NOT_EXPORTED)
    }

    private fun showLock() {
        if (lockActivityCount > 0) {
            // 锁屏页已在栈顶（含旋转重建中），避免重复叠加
            return
        }
        val intent = Intent(this, LockActivity::class.java)
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        startActivity(intent)
    }

    private fun shouldLock(): Boolean {
        return profileStore.isSecurityEnabled() && profileStore.getPinHash() != null
    }

    private inner class LockGateLifecycleCallbacks : ActivityLifecycleCallbacks {
        override fun onActivityStarted(activity: Activity) {
            if (activity is LockActivity) {
                lockActivityCount++
            }
        }

        override fun onActivityStopped(activity: Activity) {
            if (activity is LockActivity) {
                lockActivityCount--
            }
        }

        override fun onActivityResumed(activity: Activity) {
            if (activity is LockActivity) {
                activity.window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
            } else {
                // 应用内正常使用不遮蔽（恢复可截屏），锁屏页除外
                activity.window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
            }
        }

        override fun onActivityPaused(activity: Activity) {
            // 暂停瞬间置 FLAG_SECURE，最近任务缩略图不再露出账单内容
            if (activity !is LockActivity && shouldLock()) {
                activity.window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
            }
        }

        override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
        override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
        override fun onActivityDestroyed(activity: Activity) = Unit
    }
}
