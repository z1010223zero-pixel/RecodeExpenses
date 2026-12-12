package com.example.recordexpenses.notify;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;

import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;

import com.example.recordexpenses.R;
import com.example.recordexpenses.RecordActivity;

import java.util.Locale;

/**
 * 提醒类通知统一入口：单一渠道，点击通知进入记账页。
 * API 33+ 发送前检查 POST_NOTIFICATIONS，未授权时静默跳过。
 */
public final class ReminderNotifier {

    public static final String CHANNEL_REMINDERS = "reminders";

    private static final int NOTIFICATION_ID_DAILY = 1001;
    private static final int NOTIFICATION_ID_ANOMALY = 3001;

    private ReminderNotifier() {
    }

    public static void ensureChannel(Context context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            return;
        }
        NotificationChannel channel = new NotificationChannel(
                CHANNEL_REMINDERS,
                context.getString(R.string.reminder_channel_name),
                NotificationManager.IMPORTANCE_DEFAULT);
        channel.setDescription(context.getString(R.string.reminder_channel_desc));
        context.getSystemService(NotificationManager.class).createNotificationChannel(channel);
    }

    public static void showDailyReminder(Context context) {
        if (!canNotify(context)) {
            return;
        }
        Notification notification = baseBuilder(context)
                .setContentTitle(context.getString(R.string.reminder_daily_title))
                .setContentText(context.getString(R.string.reminder_daily_text))
                .build();
        post(context, NOTIFICATION_ID_DAILY, notification);
    }

    static void post(Context context, int id, android.app.Notification notification) {
        try {
            NotificationManagerCompat.from(context).notify(id, notification);
        } catch (SecurityException revoked) {
            // 权限可能在 canNotify 检查后、系统实际发送前被撤销。
        }
    }

    public static void showCycleReminder(Context context, long reminderId, String name, String note) {
        if (!canNotify(context)) {
            return;
        }
        String text = (note == null || note.trim().isEmpty())
                ? name : name + "：" + note.trim();
        Notification notification = baseBuilder(context)
                .setContentTitle(context.getString(R.string.reminder_cycle_title))
                .setContentText(text)
                .build();
        post(context, cycleNotificationId(reminderId), notification);
    }

    public static void showAnomalyReminder(Context context, String category,
                                           double todayAmount, double dailyAvg, double threshold) {
        if (!canNotify(context)) {
            return;
        }
        double ratio = dailyAvg > 0 ? todayAmount / dailyAvg : 0;
        String text = String.format(Locale.getDefault(),
                context.getString(R.string.reminder_anomaly_text),
                category, todayAmount, ratio);
        Notification notification = baseBuilder(context)
                .setContentTitle(context.getString(R.string.reminder_anomaly_title))
                .setContentText(text)
                .setStyle(new NotificationCompat.BigTextStyle().bigText(text))
                .build();
        post(context, NOTIFICATION_ID_ANOMALY, notification);
    }

    /** 周期提醒按提醒 id 分配通知 id，避免同批多条互相覆盖。 */
    public static int cycleNotificationId(long reminderId) {
        return (int) (2000 + reminderId % 100000);
    }

    private static boolean canNotify(Context context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            return ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
                    == PackageManager.PERMISSION_GRANTED;
        }
        return true;
    }

    private static NotificationCompat.Builder baseBuilder(Context context) {
        ensureChannel(context);
        Intent intent = new Intent(context, RecordActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent pendingIntent = PendingIntent.getActivity(
                context, 0, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        return new NotificationCompat.Builder(context, CHANNEL_REMINDERS)
                .setSmallIcon(R.drawable.ic_notification)
                .setAutoCancel(true)
                .setContentIntent(pendingIntent);
    }
}
