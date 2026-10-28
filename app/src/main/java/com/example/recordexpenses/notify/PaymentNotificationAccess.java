package com.example.recordexpenses.notify;

import android.content.Context;
import android.provider.Settings;

/** 判断系统是否已为本应用开启通知使用权（P6-3）。 */
public final class PaymentNotificationAccess {

    private PaymentNotificationAccess() {
    }

    public static boolean isEnabled(Context context) {
        String enabled = Settings.Secure.getString(
                context.getContentResolver(), "enabled_notification_listeners");
        return enabled != null && enabled.contains(context.getPackageName());
    }
}
