package ir.payampak.app.receiver;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Handler;
import android.os.Looper;
import android.provider.Telephony;
import android.util.Log;
import android.widget.Toast;

import java.util.concurrent.ExecutorService;

import ir.payampak.app.PayamPakApp;
import ir.payampak.app.R;
import ir.payampak.app.data.DeletedSms;
import ir.payampak.app.data.RecycleBin;
import ir.payampak.app.data.SmsRepository;
import ir.payampak.app.util.Notifications;

/** Handles the "Delete" and "Mark read" actions on the SMS notification. */
public class DeleteActionReceiver extends BroadcastReceiver {

    private static final String TAG = "PayamPak";

    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null) {
            return;
        }
        final String action = intent.getAction();
        final boolean isDelete = Notifications.ACTION_DELETE.equals(action);
        final boolean isMarkRead = Notifications.ACTION_MARK_READ.equals(action);
        if (!isDelete && !isMarkRead) {
            return;
        }

        final long smsId = intent.getLongExtra(Notifications.EXTRA_SMS_ID, -1L);
        final int notificationId = intent.getIntExtra(Notifications.EXTRA_NOTIFICATION_ID, 0);
        final Context app = context.getApplicationContext();
        final PendingResult pending = goAsync();
        ExecutorService executor = ((PayamPakApp) app).executor();
        executor.execute(() -> {
            boolean success = false;
            boolean denied = false;
            boolean missing = false;
            try {
                SmsRepository repository = new SmsRepository(app);
                if (isDelete) {
                    DeletedSms deleted = repository.deleteById(smsId);
                    success = deleted != null;
                    if (success) {
                        RecycleBin.add(app, deleted);
                    } else {
                        // The row may already be gone (deleted in the list or by cleanup).
                        missing = !repository.exists(smsId);
                    }
                } else {
                    success = repository.markRead(smsId) > 0;
                    if (!success) {
                        // Update can report 0 when the row is already read, or when it is gone.
                        if (repository.exists(smsId)) {
                            success = true;
                        } else {
                            missing = true;
                        }
                    }
                }
            } catch (SecurityException e) {
                denied = true;
                Log.w(TAG, "SMS action denied", e);
            } catch (Exception e) {
                Log.e(TAG, "SMS action failed", e);
            }

            final boolean done = success;
            final boolean gone = missing;
            final boolean wasDenied = denied;
            if (done || gone) {
                // Remove the notification when the action worked or the message no longer exists.
                Notifications.cancel(app, notificationId);
            } else {
                boolean isDefaultSms = app.getPackageName()
                        .equals(Telephony.Sms.getDefaultSmsPackage(app));
                int messageId;
                if (wasDenied || !isDefaultSms) {
                    messageId = R.string.error_not_default;
                } else {
                    messageId = isDelete ? R.string.error_delete : R.string.error_mark_read;
                }
                final String message = app.getString(messageId);
                new Handler(Looper.getMainLooper()).post(
                        () -> Toast.makeText(app, message, Toast.LENGTH_SHORT).show());
            }
            pending.finish();
        });
    }
}
