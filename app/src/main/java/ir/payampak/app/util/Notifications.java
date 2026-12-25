package ir.payampak.app.util;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.text.TextUtils;

import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;

import ir.payampak.app.R;
import ir.payampak.app.receiver.DeleteActionReceiver;
import ir.payampak.app.ui.MainActivity;

/** Builds the incoming-SMS notification with quick delete and mark-read actions. */
public final class Notifications {

    public static final String CHANNEL_ID = "incoming_sms";
    public static final String ACTION_DELETE = "ir.payampak.app.action.DELETE_SMS";
    public static final String ACTION_MARK_READ = "ir.payampak.app.action.MARK_READ";
    public static final String EXTRA_SMS_ID = "extra_sms_id";
    public static final String EXTRA_NOTIFICATION_ID = "extra_notification_id";

    private Notifications() {
    }

    public static void ensureChannel(Context context) {
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        if (manager == null) {
            return;
        }
        NotificationChannel channel = new NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.channel_name),
                NotificationManager.IMPORTANCE_HIGH);
        channel.setDescription(context.getString(R.string.channel_description));
        channel.setLockscreenVisibility(Notification.VISIBILITY_PRIVATE);
        channel.enableVibration(true);
        manager.createNotificationChannel(channel);
    }

    public static boolean canNotify(Context context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            return false;
        }
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) {
            return false;
        }
        ensureChannel(context);
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        if (manager != null) {
            NotificationChannel channel = manager.getNotificationChannel(CHANNEL_ID);
            if (channel != null && channel.getImportance() == NotificationManager.IMPORTANCE_NONE) {
                return false;
            }
        }
        return true;
    }

    public static int idFor(long smsId) {
        if (smsId > 0) {
            return (int) (smsId % 1_000_000_000L) + 1;
        }
        return 2_000_000_000 + (int) (System.currentTimeMillis() % 1_000_000L);
    }

    public static void notifyIncoming(Context context, long smsId, String address, String body) {
        if (smsId <= 0) {
            return;
        }
        Context app = context.getApplicationContext();
        if (!canNotify(app)) {
            return;
        }

        int notificationId = idFor(smsId);
        String sender = TextUtils.isEmpty(address)
                ? app.getString(R.string.unknown_sender)
                : Formatters.phone(address);

        Intent openIntent = new Intent(app, MainActivity.class)
                .setFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP)
                .putExtra(EXTRA_SMS_ID, smsId);
        PendingIntent contentIntent = PendingIntent.getActivity(app, 0, openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        PendingIntent deleteIntent = actionIntent(app, ACTION_DELETE, smsId, notificationId, 1);
        PendingIntent readIntent = actionIntent(app, ACTION_MARK_READ, smsId, notificationId, 2);

        String text = TextUtils.isEmpty(body)
                ? app.getString(R.string.notification_text)
                : body;

        Notification notification = new NotificationCompat.Builder(app, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_sms)
                .setContentTitle(sender)
                .setContentText(text)
                .setStyle(new NotificationCompat.BigTextStyle().bigText(text))
                .setContentIntent(contentIntent)
                .setAutoCancel(true)
                .setCategory(NotificationCompat.CATEGORY_MESSAGE)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                .setColor(ContextCompat.getColor(app, R.color.md_theme_primary))
                .setWhen(System.currentTimeMillis())
                .setShowWhen(true)
                .addAction(0, app.getString(R.string.delete), deleteIntent)
                .addAction(0, app.getString(R.string.mark_read), readIntent)
                .build();
        try {
            NotificationManagerCompat.from(app).notify(notificationId, notification);
        } catch (SecurityException ignored) {
            // Notification permission was revoked between the check and notify().
        }
    }

    private static PendingIntent actionIntent(Context app, String action, long smsId,
                                              int notificationId, int requestOffset) {
        Intent intent = new Intent(app, DeleteActionReceiver.class)
                .setAction(action)
                .putExtra(EXTRA_SMS_ID, smsId)
                .putExtra(EXTRA_NOTIFICATION_ID, notificationId);
        return PendingIntent.getBroadcast(app, notificationId + requestOffset, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    public static void cancel(Context context, int notificationId) {
        if (notificationId != 0) {
            NotificationManagerCompat.from(context).cancel(notificationId);
        }
    }

    /** Cancels the notification that belongs to this SMS row, if it is still shown. */
    public static void cancelForSms(Context context, long smsId) {
        if (smsId > 0) {
            cancel(context, idFor(smsId));
        }
    }
}
