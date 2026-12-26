package ir.payampak.app.ui;

import android.Manifest;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.telephony.SmsManager;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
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
import ir.payampak.app.data.ContactsRepository;
import ir.payampak.app.data.SmsMessage;
import ir.payampak.app.data.SmsRepository;
import ir.payampak.app.util.Formatters;
import ir.payampak.app.util.PhoneNumbers;

/**
 * Composer for the default SMS role. Other apps send ACTION_SENDTO intents
 * here after this app becomes the default SMS app. The screen also searches
 * phone contacts and shows the message history for the chosen recipient.
 */
public class ComposeActivity extends AppCompatActivity {

    private static final String TAG = "PayamPak";
    private static final int REQ_SEND = 2001;
    private static final int REQ_CONTACTS = 2002;
    private static final String PREFS = "setup";
    private static final String KEY_ASKED_SEND = "asked_send";
    private static final String KEY_ASKED_CONTACTS = "asked_contacts";
    private static final int MAX_SUGGESTIONS = 8;
    private static final int MAX_HISTORY_BUBBLES = 20;

    public static final String EXTRA_RECIPIENT = "extra_recipient";
    public static final String EXTRA_NAME = "extra_name";

    private TextInputLayout contactSearchLayout;
    private TextInputEditText contactSearchInput;
    private LinearLayout contactResults;
    private View historySection;
    private LinearLayout historyContainer;
    private TextInputLayout recipientLayout;
    private TextInputLayout messageLayout;
    private TextInputEditText recipientInput;
    private TextInputEditText messageInput;

    private List<String> pendingRecipients;
    private String pendingMessage;

    private SmsRepository repository;
    private ContactsRepository contactsRepository;
    private ExecutorService executor;
    private Handler mainHandler;
    private List<ContactsRepository.Contact> contacts;
    private boolean contactsLoading = false;
    private int historySeq = 0;

    private final Runnable historyRunnable = () -> refreshHistory();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        setContentView(R.layout.activity_compose);

        View root = findViewById(R.id.composeRoot);
        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        contactSearchLayout = findViewById(R.id.contactSearchLayout);
        contactSearchInput = findViewById(R.id.contactSearchInput);
        contactResults = findViewById(R.id.contactResults);
        historySection = findViewById(R.id.composeHistorySection);
        historyContainer = findViewById(R.id.composeHistoryContainer);
        recipientLayout = findViewById(R.id.recipientLayout);
        messageLayout = findViewById(R.id.messageLayout);
        recipientInput = findViewById(R.id.recipientInput);
        messageInput = findViewById(R.id.messageInput);
        MaterialButton btnSend = findViewById(R.id.btnSend);

        repository = new SmsRepository(this);
        contactsRepository = new ContactsRepository(this);
        executor = ((PayamPakApp) getApplication()).executor();
        mainHandler = new Handler(Looper.getMainLooper());

        ViewCompat.setOnApplyWindowInsetsListener(root, (view, insets) -> {
            Insets bars = insets.getInsets(
                    WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            Insets ime = insets.getInsets(WindowInsetsCompat.Type.ime());
            view.setPadding(bars.left, bars.top, bars.right, Math.max(bars.bottom, ime.bottom));
            return insets;
        });

        toolbar.setNavigationOnClickListener(v -> finish());
        btnSend.setOnClickListener(v -> attemptSend());

        contactSearchInput.setOnClickListener(v -> ensureContactsAccess());
        contactSearchInput.addTextChangedListener(new SimpleWatcher() {
            @Override
            public void afterTextChanged(Editable s) {
                showContactResults(s == null ? "" : s.toString());
            }
        });
        recipientInput.addTextChangedListener(new SimpleWatcher() {
            @Override
            public void afterTextChanged(Editable s) {
                scheduleHistory();
            }
        });

        String prefilledRecipient = getIntent().getStringExtra(EXTRA_RECIPIENT);
        if (!TextUtils.isEmpty(prefilledRecipient)) {
            recipientInput.setText(prefilledRecipient);
        }
        fillFromIntent(getIntent());

        if (hasContactsPermission()) {
            loadContactsIfNeeded();
        }
        refreshHistory();
    }

    @Override
    protected void onDestroy() {
        mainHandler.removeCallbacksAndMessages(null);
        super.onDestroy();
    }

    // ------------------------------------------------------------ contacts

    private boolean hasContactsPermission() {
        return ContextCompat.checkSelfPermission(this, Manifest.permission.READ_CONTACTS)
                == PackageManager.PERMISSION_GRANTED;
    }

    private void ensureContactsAccess() {
        if (hasContactsPermission()) {
            loadContactsIfNeeded();
            showContactResults(textOf(contactSearchInput));
            return;
        }
        SharedPreferences prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        boolean asked = prefs.getBoolean(KEY_ASKED_CONTACTS, false);
        boolean canAskAgain = ActivityCompat.shouldShowRequestPermissionRationale(
                this, Manifest.permission.READ_CONTACTS);
        if (asked && !canAskAgain) {
            Toast.makeText(this, R.string.contact_permission_needed, Toast.LENGTH_LONG).show();
            return;
        }
        prefs.edit().putBoolean(KEY_ASKED_CONTACTS, true).apply();
        ActivityCompat.requestPermissions(this, new String[]{
                Manifest.permission.READ_CONTACTS
        }, REQ_CONTACTS);
    }

    private void loadContactsIfNeeded() {
        if (contacts != null || contactsLoading || !hasContactsPermission()) {
            return;
        }
        contactsLoading = true;
        executor.execute(() -> {
            List<ContactsRepository.Contact> loaded = null;
            try {
                loaded = contactsRepository.loadAll();
            } catch (Exception e) {
                Log.w(TAG, "Cannot load contacts", e);
            }
            final List<ContactsRepository.Contact> result = loaded;
            mainHandler.post(() -> {
                contactsLoading = false;
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                contacts = result == null ? new ArrayList<>() : result;
                showContactResults(textOf(contactSearchInput));
            });
        });
    }

    private void showContactResults(String query) {
        contactResults.removeAllViews();
        String trimmed = query.trim();
        if (trimmed.isEmpty() || contacts == null) {
            contactResults.setVisibility(View.GONE);
            return;
        }
        String lower = trimmed.toLowerCase(Locale.ROOT);
        String digits = PhoneNumbers.toLatinDigits(trimmed).replaceAll("[^0-9]", "");
        List<ContactsRepository.Contact> matches = new ArrayList<>();
        for (ContactsRepository.Contact contact : contacts) {
            if (matches.size() >= MAX_SUGGESTIONS) {
                break;
            }
            boolean nameMatch = !contact.name.isEmpty()
                    && contact.name.toLowerCase(Locale.ROOT).contains(lower);
            boolean numberMatch = !digits.isEmpty() && contact.normalized.contains(digits);
            if (nameMatch || numberMatch) {
                matches.add(contact);
            }
        }
        if (matches.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText(R.string.contacts_not_found);
            empty.setTextColor(BubbleBinder.themeColor(this,
                    com.google.android.material.R.attr.colorOnSurfaceVariant));
            empty.setTextSize(14f);
            int padding = (int) (16 * getResources().getDisplayMetrics().density);
            empty.setPadding(padding, padding, padding, padding);
            contactResults.addView(empty);
            contactResults.setVisibility(View.VISIBLE);
            return;
        }
        LayoutInflater inflater = LayoutInflater.from(this);
        for (ContactsRepository.Contact contact : matches) {
            View row = inflater.inflate(R.layout.item_contact, contactResults, false);
            TextView avatar = row.findViewById(R.id.contactAvatar);
            TextView name = row.findViewById(R.id.contactName);
            TextView number = row.findViewById(R.id.contactNumber);
            String displayName = contact.displayName();
            name.setText(displayName);
            number.setText(Formatters.phone(contact.number));
            avatar.setText(Formatters.initial(displayName));
            avatar.setBackgroundTintList(ColorStateList.valueOf(
                    SmsAdapter.avatarColor(contact.normalized)));
            row.setOnClickListener(v -> selectContact(contact));
            contactResults.addView(row);
        }
        contactResults.setVisibility(View.VISIBLE);
    }

    private void selectContact(ContactsRepository.Contact contact) {
        contactSearchInput.setText("");
        contactResults.setVisibility(View.GONE);
        contactResults.removeAllViews();
        recipientInput.setText(contact.number);
        recipientInput.setSelection(recipientInput.getText() == null
                ? 0 : recipientInput.getText().length());
        refreshHistory();
    }

    // ------------------------------------------------------------- history

    private void scheduleHistory() {
        mainHandler.removeCallbacks(historyRunnable);
        mainHandler.postDelayed(historyRunnable, 250L);
    }

    private void refreshHistory() {
        String recipient = textOf(recipientInput).trim();
        List<String> parts = parseRecipients(recipient);
        if (parts.size() != 1 || !PhoneNumbers.looksLikePhone(parts.get(0))) {
            clearHistory();
            return;
        }
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_SMS)
                != PackageManager.PERMISSION_GRANTED) {
            clearHistory();
            return;
        }
        final String number = parts.get(0);
        final int seq = ++historySeq;
        executor.execute(() -> {
            List<SmsMessage> loaded = null;
            try {
                loaded = repository.loadConversation(number);
            } catch (Exception e) {
                Log.w(TAG, "Cannot load history", e);
            }
            final List<SmsMessage> result = loaded;
            mainHandler.post(() -> {
                if (seq != historySeq || isFinishing() || isDestroyed()) {
                    return;
                }
                showHistory(result);
            });
        });
    }

    private void clearHistory() {
        historySeq++;
        historyContainer.removeAllViews();
        historySection.setVisibility(View.GONE);
    }

    private void showHistory(List<SmsMessage> messages) {
        historyContainer.removeAllViews();
        if (messages == null || messages.isEmpty()) {
            historySection.setVisibility(View.GONE);
            return;
        }
        int start = Math.max(0, messages.size() - MAX_HISTORY_BUBBLES);
        for (int i = start; i < messages.size(); i++) {
            View bubble = BubbleBinder.create(this, historyContainer);
            BubbleBinder.bind(bubble, messages.get(i), this);
            historyContainer.addView(bubble);
        }
        historySection.setVisibility(View.VISIBLE);
    }

    // ------------------------------------------------------------- intent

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

    // -------------------------------------------------------------- send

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
        if (requestCode == REQ_CONTACTS) {
            boolean granted = grantResults.length > 0
                    && grantResults[0] == PackageManager.PERMISSION_GRANTED;
            if (granted) {
                loadContactsIfNeeded();
            } else {
                Toast.makeText(this, R.string.contact_permission_needed, Toast.LENGTH_LONG).show();
            }
            return;
        }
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
            if (sentTo.size() == 1) {
                Intent intent = new Intent(this, ConversationActivity.class);
                intent.putExtra(ConversationActivity.EXTRA_ADDRESS, sentTo.get(0));
                startActivity(intent);
            }
            finish();
        } catch (Exception e) {
            Toast.makeText(this, R.string.send_failed, Toast.LENGTH_SHORT).show();
        }
    }

    private abstract static class SimpleWatcher implements TextWatcher {
        @Override
        public void beforeTextChanged(CharSequence s, int start, int count, int after) {
        }

        @Override
        public void onTextChanged(CharSequence s, int start, int before, int count) {
        }
    }
}
