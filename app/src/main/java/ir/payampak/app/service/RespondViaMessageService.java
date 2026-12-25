package ir.payampak.app.service;

import android.app.Service;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.IBinder;
import android.telephony.SmsManager;
import android.telephony.TelephonyManager;
import android.util.Log;

import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;

import ir.payampak.app.PayamPakApp;
import ir.payampak.app.data.SmsRepository;

/**
 * Handles "reply with a message" during an incoming call. Android requires this
 * service for an app to qualify as the default SMS app.
 */
public class RespondViaMessageService extends Service {

    private static final String TAG = "PayamPak";

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        try {
            if (intent != null
                    && TelephonyManager.ACTION_RESPOND_VIA_MESSAGE.equals(intent.getAction())) {
                handleReply(intent);
            }
        } catch (Exception e) {
            Log.w(TAG, "Respond-via-message failed", e);
        } finally {
            stopSelf(startId);
        }
        return START_NOT_STICKY;
    }

    private void handleReply(Intent intent) {
        String message = intent.getStringExtra(Intent.EXTRA_TEXT);
        Uri data = intent.getData();
        List<String> recipients = parseRecipients(data);
        if (message == null) {
            message = intent.getStringExtra("sms_body");
        }
        if (message == null && data != null) {
            message = queryParameter(data, "body");
        }
        if (message == null || message.trim().isEmpty() || recipients.isEmpty()) {
            return;
        }

        SmsManager smsManager = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                ? getSystemService(SmsManager.class)
                : SmsManager.getDefault();
        if (smsManager == null) {
            return;
        }
        ArrayList<String> parts = smsManager.divideMessage(message);
        for (String recipient : recipients) {
            if (parts.size() > 1) {
                smsManager.sendMultipartTextMessage(recipient, null, parts, null, null);
            } else {
                smsManager.sendTextMessage(recipient, null, message, null, null);
            }
        }

        final List<String> sentTo = new ArrayList<>(recipients);
        final String sentText = message;
        final SmsRepository repository = new SmsRepository(this);
        ExecutorService executor = ((PayamPakApp) getApplication()).executor();
        executor.execute(() -> {
            for (String recipient : sentTo) {
                try {
                    repository.insertSent(recipient, sentText);
                } catch (Exception ignored) {
                    // Saving sent history is best-effort.
                }
            }
        });
    }

    private static List<String> parseRecipients(Uri data) {
        List<String> recipients = new ArrayList<>();
        if (data == null) {
            return recipients;
        }
        String value = data.getSchemeSpecificPart();
        if (value == null) {
            return recipients;
        }
        int queryStart = value.indexOf('?');
        if (queryStart >= 0) {
            value = value.substring(0, queryStart);
        }
        value = Uri.decode(value);
        for (String part : value.split("[,;\\n]")) {
            String cleaned = part.replaceAll("[\\s\\-()]", "");
            if (!cleaned.isEmpty()) {
                recipients.add(cleaned);
            }
        }
        return recipients;
    }

    private static String queryParameter(Uri data, String key) {
        String ssp = data.getSchemeSpecificPart();
        if (ssp == null) {
            return null;
        }
        int queryStart = ssp.indexOf('?');
        if (queryStart < 0) {
            return null;
        }
        for (String pair : ssp.substring(queryStart + 1).split("&")) {
            int equals = pair.indexOf('=');
            if (equals > 0 && key.equals(Uri.decode(pair.substring(0, equals)))) {
                return Uri.decode(pair.substring(equals + 1));
            }
        }
        return null;
    }

    @Nullable
    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
