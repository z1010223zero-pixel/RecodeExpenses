package com.example.recordexpenses.notify

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.example.recordexpenses.domain.PaymentNotificationPolicy

/**
 * 支付通知监听（P6-3，实验性）：用户授权通知使用权后，
 * 读取微信/支付宝/云闪付的支付通知，解析出金额后发本地提醒引导记账；
 * 不直接落库，金额与分类最终由用户在记账页确认。
 */
class PaymentNotificationListenerService : NotificationListenerService() {

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val notification = sbn?.notification ?: return
        if (sbn.packageName == packageName) {
            return
        }
        val sourceLabel = PaymentNotificationPolicy.sourceLabel(sbn.packageName) ?: return
        val extras = notification.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()
        val text = (extras.getCharSequence(Notification.EXTRA_TEXT)
                ?: extras.getCharSequence(Notification.EXTRA_BIG_TEXT))?.toString()
        val notice = PaymentNotificationPolicy.parse(title, text, sourceLabel) ?: return

        val key = listOf(sbn.packageName, title, text).joinToString("|")
        val now = System.currentTimeMillis()
        synchronized(dedupeLock) {
            if (PaymentNotificationPolicy.isDuplicate(lastKey, lastAt, key, now)) {
                return
            }
            lastKey = key
            lastAt = now
        }
        PaymentNoticeNotifier.showCandidate(this, notice, sourceLabel)
    }

    private companion object {
        private val dedupeLock = Any()
        private var lastKey: String? = null
        private var lastAt = 0L
    }
}
