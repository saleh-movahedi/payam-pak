package ir.payampak.app.ui;

import android.Manifest;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.telephony.SmsManager;
import android.text.TextUtils;
import android.view.View;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;

import ir.payampak.app.PayamPakApp;
import ir.payampak.app.R;
import ir.payampak.app.data.SmsRepository;

/**
 * Minimal composer for the default SMS role. Other apps send ACTION_SENDTO
 * intents here after this app becomes the default SMS app.
 */
public class ComposeActivity extends AppCompatActivity {

    private static final int REQ_SEND = 2001;
    private static final String PREFS = "setup";
    private static final String KEY_ASKED_SEND = "asked_send";

    private TextInputLayout recipientLayout;
    private TextInputLayout messageLayout;
    private TextInputEditText recipientInput;
    private TextInputEditText messageInput;

    private List<String> pendingRecipients;
    private String pendingMessage;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        setContentView(R.layout.activity_compose);

        View root = findViewById(R.id.composeRoot);
        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        recipientLayout = findViewById(R.id.recipientLayout);
        messageLayout = findViewById(R.id.messageLayout);
        recipientInput = findViewById(R.id.recipientInput);
        messageInput = findViewById(R.id.messageInput);
        MaterialButton btnSend = findViewById(R.id.btnSend);

        ViewCompat.setOnApplyWindowInsetsListener(root, (view, insets) -> {
            Insets bars = insets.getInsets(
                    WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            Insets ime = insets.getInsets(WindowInsetsCompat.Type.ime());
            view.setPadding(bars.left, bars.top, bars.right, Math.max(bars.bottom, ime.bottom));
            return insets;
        });

        toolbar.setNavigationOnClickListener(v -> finish());
        btnSend.setOnClickListener(v -> attemptSend());
        fillFromIntent(getIntent());
    }

    private void fillFromIntent(Intent intent) {
        if (intent == null || intent.getData() == null) {
            return;
        }
        String scheme = intent.getData().getScheme();
        if (scheme == null) {
            return;
        }
        scheme = scheme.toLowerCase(Locale.ROOT);
        if (!scheme.equals("sms") && !scheme.equals("smsto")
                && !scheme.equals("mms") && !scheme.equals("mmsto")) {
            return;
        }
        String ssp = intent.getData().getSchemeSpecificPart();
        if (ssp == null) {
            return;
        }
        String recipient = ssp;
        String body = null;
        int queryStart = ssp.indexOf('?');
        if (queryStart >= 0) {
            recipient = ssp.substring(0, queryStart);
            String query = ssp.substring(queryStart + 1);
            for (String pair : query.split("&")) {
                int equals = pair.indexOf('=');
                if (equals > 0) {
                    String key = Uri.decode(pair.substring(0, equals));
                    if ("body".equals(key)) {
                        body = Uri.decode(pair.substring(equals + 1));
                    }
                }
            }
        }
        if (body == null) {
            body = intent.getStringExtra("sms_body");
        }
        if (body == null) {
            body = intent.getStringExtra(Intent.EXTRA_TEXT);
        }
        if (!recipient.isEmpty() && recipientInput.getText().length() == 0) {
            recipientInput.setText(Uri.decode(recipient));
        }
        if (body != null && messageInput.getText().length() == 0) {
            messageInput.setText(body);
        }
    }

    private void attemptSend() {
        String rawRecipients = textOf(recipientInput).trim();
        String message = textOf(messageInput);

        recipientLayout.setError(null);
        messageLayout.setError(null);

        boolean valid = true;
        if (rawRecipients.isEmpty()) {
            recipientLayout.setError(getString(R.string.recipient_required));
            valid = false;
        }
        if (message.trim().isEmpty()) {
            messageLayout.setError(getString(R.string.message_required));
            valid = false;
        }
        if (!valid) {
            return;
        }

        List<String> recipients = parseRecipients(rawRecipients);
        if (recipients.isEmpty()) {
            recipientLayout.setError(getString(R.string.recipient_required));
            return;
        }

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.SEND_SMS)
                != PackageManager.PERMISSION_GRANTED) {
            pendingRecipients = recipients;
            pendingMessage = message;
            requestSendPermission();
            return;
        }
        sendSms(recipients, message);
    }

    private void requestSendPermission() {
        SharedPreferences prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        boolean asked = prefs.getBoolean(KEY_ASKED_SEND, false);
        boolean canAskAgain = ActivityCompat.shouldShowRequestPermissionRationale(
                this, Manifest.permission.SEND_SMS);
        if (asked && !canAskAgain) {
            pendingRecipients = null;
            pendingMessage = null;
            Toast.makeText(this, R.string.send_permission_needed, Toast.LENGTH_LONG).show();
            try {
                startActivity(new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.fromParts("package", getPackageName(), null)));
            } catch (Exception ignored) {
                // Nothing more we can do.
            }
            return;
        }
        prefs.edit().putBoolean(KEY_ASKED_SEND, true).apply();
        ActivityCompat.requestPermissions(this, new String[]{
                Manifest.permission.SEND_SMS
        }, REQ_SEND);
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions,
                                           @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode != REQ_SEND) {
            return;
        }
        boolean granted = grantResults.length > 0
                && grantResults[0] == PackageManager.PERMISSION_GRANTED;
        if (granted && pendingRecipients != null && pendingMessage != null) {
            List<String> recipients = pendingRecipients;
            String message = pendingMessage;
            pendingRecipients = null;
            pendingMessage = null;
            sendSms(recipients, message);
        } else {
            pendingRecipients = null;
            pendingMessage = null;
            Toast.makeText(this, R.string.send_permission_needed, Toast.LENGTH_SHORT).show();
        }
    }

    private static String textOf(TextInputEditText input) {
        return input.getText() == null ? "" : input.getText().toString();
    }

    private static List<String> parseRecipients(String raw) {
        List<String> recipients = new ArrayList<>();
        for (String part : raw.split("[,;\\n]")) {
            String cleaned = part.replaceAll("[\\s\\-()]", "");
            if (!cleaned.isEmpty()) {
                recipients.add(cleaned);
            }
        }
        return recipients;
    }

    private void sendSms(List<String> recipients, String message) {
        try {
            SmsManager smsManager = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                    ? getSystemService(SmsManager.class)
                    : SmsManager.getDefault();
            if (smsManager == null) {
                Toast.makeText(this, R.string.send_failed, Toast.LENGTH_SHORT).show();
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
            Toast.makeText(this, R.string.sending, Toast.LENGTH_SHORT).show();
            finish();
        } catch (Exception e) {
            Toast.makeText(this, R.string.send_failed, Toast.LENGTH_SHORT).show();
        }
    }
}
