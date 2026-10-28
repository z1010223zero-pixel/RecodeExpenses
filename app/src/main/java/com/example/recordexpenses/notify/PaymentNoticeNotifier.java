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
import com.example.recordexpenses.domain.PaymentNotificationPolicy;

import java.util.Locale;

/**
 * 支付通知（P6-3）的本地提醒：命中支付通知后提示用户，点击带入记账页预填金额。
 * API 33+ 未授予 POST_NOTIFICATIONS 时静默跳过。
 */
public final class PaymentNoticeNotifier {

    public static final String CHANNEL_PAYMENT = "payment_capture";

    private static final int NOTIFICATION_ID = 4001;

    private PaymentNoticeNotifier() {
    }

    public static void ensureChannel(Context context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            return;
        }
        NotificationChannel channel = new NotificationChannel(
                CHANNEL_PAYMENT,
                context.getString(R.string.payment_notice_channel_name),
                NotificationManager.IMPORTANCE_DEFAULT);
        channel.setDescription(context.getString(R.string.payment_notice_channel_desc));
        context.getSystemService(NotificationManager.class).createNotificationChannel(channel);
    }

    public static void showCandidate(Context context, PaymentNotificationPolicy.PaymentNotice notice,
                                     String sourceLabel) {
        ensureChannel(context);
        if (!canNotify(context)) {
            return;
        }
        String amount = String.format(Locale.US, "%.2f", notice.getAmount());
        String title = context.getString(notice.getType() == 1
                ? R.string.payment_notice_income_title
                : R.string.payment_notice_expense_title);
        String text = context.getString(R.string.payment_notice_content, sourceLabel, amount);

        Intent intent = new Intent(context, RecordActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP
                | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        intent.putExtra(PaymentNotificationPolicy.EXTRA_FROM_PAYMENT, true);
        intent.putExtra(PaymentNotificationPolicy.EXTRA_AMOUNT, notice.getAmount());
        intent.putExtra(PaymentNotificationPolicy.EXTRA_TYPE, notice.getType());
        intent.putExtra(PaymentNotificationPolicy.EXTRA_NOTE, notice.getNote());
        PendingIntent pendingIntent = PendingIntent.getActivity(
                context, NOTIFICATION_ID, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Notification notification = new NotificationCompat.Builder(context, CHANNEL_PAYMENT)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(title)
                .setContentText(text)
                .setAutoCancel(true)
                .setContentIntent(pendingIntent)
                .build();
        NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification);
    }

    private static boolean canNotify(Context context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            return ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
                    == PackageManager.PERMISSION_GRANTED;
        }
        return true;
    }
}
