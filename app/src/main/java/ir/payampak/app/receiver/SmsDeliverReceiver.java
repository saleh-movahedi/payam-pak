package ir.payampak.app.receiver;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.provider.Telephony;
import android.telephony.SmsMessage;
import android.util.Log;

import java.util.concurrent.ExecutorService;

import ir.payampak.app.PayamPakApp;
import ir.payampak.app.data.SmsRepository;
import ir.payampak.app.util.Notifications;

/**
 * Receives new SMS as the default SMS app, stores the message, and posts a
 * notification with the sender, the message text and quick actions.
 */
public class SmsDeliverReceiver extends BroadcastReceiver {

    private static final String TAG = "PayamPak";

    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null || !Telephony.Sms.Intents.SMS_DELIVER_ACTION.equals(intent.getAction())) {
            return;
        }
        SmsMessage[] messages;
        try {
            messages = Telephony.Sms.Intents.getMessagesFromIntent(intent);
        } catch (Exception e) {
            Log.w(TAG, "Cannot read incoming SMS intent", e);
            return;
        }
        if (messages == null || messages.length == 0) {
            return;
        }

        StringBuilder body = new StringBuilder();
        String sender = null;
        long dateSent = 0L;
        for (SmsMessage message : messages) {
            if (message == null) {
                continue;
            }
            if (sender == null) {
                String candidate = message.getDisplayOriginatingAddress();
                if (candidate == null || candidate.isEmpty()) {
                    candidate = message.getOriginatingAddress();
                }
                if (candidate != null && !candidate.isEmpty()) {
                    sender = candidate;
                }
            }
            String part = message.getDisplayMessageBody();
            if (part == null) {
                part = message.getMessageBody();
            }
            if (part != null) {
                body.append(part);
            }
            if (dateSent == 0L) {
                dateSent = message.getTimestampMillis();
            }
        }

        final Context app = context.getApplicationContext();
        final PendingResult pending = goAsync();
        final String address = sender == null ? "" : sender;
        final String text = body.toString();
        final long sentAt = dateSent;
        ExecutorService executor = ((PayamPakApp) app).executor();
        executor.execute(() -> {
            try {
                SmsRepository repository = new SmsRepository(app);
                long id = -1L;
                try {
                    id = repository.insertInbox(address, text, sentAt);
                } catch (SecurityException e) {
                    Log.w(TAG, "No permission to store incoming SMS", e);
                }
                if (id > 0) {
                    Notifications.notifyIncoming(app, id, address, text);
                } else {
                    Log.w(TAG, "Incoming SMS was not stored; notification skipped");
                }
            } catch (Exception e) {
                Log.e(TAG, "Failed to handle incoming SMS", e);
            } finally {
                pending.finish();
            }
        });
    }
}
