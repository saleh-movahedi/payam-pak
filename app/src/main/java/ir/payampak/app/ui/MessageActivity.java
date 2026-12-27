package ir.payampak.app.ui;

import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Telephony;
import android.text.TextUtils;
import android.util.Log;
import android.view.MotionEvent;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;

import ir.payampak.app.PayamPakApp;
import ir.payampak.app.R;
import ir.payampak.app.data.DeletedSms;
import ir.payampak.app.data.RecycleBin;
import ir.payampak.app.data.SmsItem;
import ir.payampak.app.data.SmsMessage;
import ir.payampak.app.data.SmsRepository;
import ir.payampak.app.util.Formatters;
import ir.payampak.app.util.Notifications;

/**
 * Shows one current SMS with a delete button for that message only.
 * Swiping down loads older messages of the same contact, read only.
 */
public class MessageActivity extends AppCompatActivity {

    public static final String EXTRA_SMS_ID = "extra_sms_id";
    private static final String TAG = "PayamPak";
    private static final int BATCH_SIZE = 10;

    private View root;
    private MaterialToolbar toolbar;
    private ScrollView scroll;
    private CopyableNumberTextView currentBody;
    private TextView currentDate;
    private MaterialButton btnDelete;
    private MaterialButton btnClose;
    private View historyHint;
    private View historyProgress;
    private View historyEnd;
    private LinearLayout historyContainer;

    private long smsId;
    private SmsItem current;
    private SmsRepository repository;
    private ExecutorService executor;
    private Handler mainHandler;

    private final List<SmsMessage> olderQueue = new ArrayList<>();
    private int olderOffset = 0;
    private boolean historyLoaded = false;
    private boolean loadingHistory = false;
    private boolean dragging = false;
    private float dragStartY = 0f;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        setContentView(R.layout.activity_message);

        smsId = getIntent().getLongExtra(EXTRA_SMS_ID, -1L);
        if (smsId <= 0) {
            finish();
            return;
        }

        root = findViewById(R.id.messageRoot);
        toolbar = findViewById(R.id.toolbar);
        scroll = findViewById(R.id.messageScroll);
        currentBody = findViewById(R.id.currentBody);
        currentDate = findViewById(R.id.currentDate);
        btnDelete = findViewById(R.id.btnDeleteCurrent);
        btnClose = findViewById(R.id.btnClose);
        historyHint = findViewById(R.id.historyHint);
        historyProgress = findViewById(R.id.historyProgress);
        historyEnd = findViewById(R.id.historyEnd);
        historyContainer = findViewById(R.id.historyContainer);

        ViewCompat.setOnApplyWindowInsetsListener(root, (view, insets) -> {
            Insets bars = insets.getInsets(
                    WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return insets;
        });

        repository = new SmsRepository(this);
        executor = ((PayamPakApp) getApplication()).executor();
        mainHandler = new Handler(Looper.getMainLooper());

        toolbar.setNavigationOnClickListener(v -> finish());
        btnClose.setOnClickListener(v -> finish());
        btnDelete.setOnClickListener(v -> deleteCurrent());
        historyHint.setOnClickListener(v -> loadOlder());
        attachPullDownListener();
        loadCurrent();
    }

    @Override
    protected void onDestroy() {
        mainHandler.removeCallbacksAndMessages(null);
        super.onDestroy();
    }

    /** Pull down at the top of the screen to load the next batch of older messages. */
    private void attachPullDownListener() {
        final float threshold = 72f * getResources().getDisplayMetrics().density;
        scroll.setOnTouchListener((v, event) -> {
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    dragStartY = event.getY();
                    dragging = scroll.getScrollY() == 0;
                    break;
                case MotionEvent.ACTION_MOVE:
                    if (dragging) {
                        if (scroll.getScrollY() > 0) {
                            dragging = false;
                        } else if (event.getY() - dragStartY > threshold) {
                            dragging = false;
                            loadOlder();
                        }
                    }
                    break;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    dragging = false;
                    break;
                default:
                    break;
            }
            return false;
        });
    }

    private void loadCurrent() {
        executor.execute(() -> {
            SmsItem item = null;
            String body = "";
            try {
                item = repository.findById(smsId);
                if (item != null) {
                    body = repository.getBody(smsId);
                }
            } catch (Exception e) {
                Log.w(TAG, "Cannot load message", e);
            }
            final SmsItem found = item;
            final String text = body;
            mainHandler.post(() -> {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                if (found == null) {
                    Toast.makeText(this, R.string.error_message_not_found, Toast.LENGTH_SHORT).show();
                    finish();
                    return;
                }
                current = found;
                String sender = TextUtils.isEmpty(found.address)
                        ? getString(R.string.unknown_sender)
                        : Formatters.phone(found.address);
                toolbar.setTitle(sender);
                toolbar.setSubtitle(Formatters.numericDateTime(found.date));
                currentBody.setMessageText(TextUtils.isEmpty(text) ? "-" : text);
                currentDate.setText(Formatters.numericDateTime(found.date));
            });
        });
    }

    private void loadOlder() {
        if (current == null || loadingHistory) {
            return;
        }
        loadingHistory = true;
        historyHint.setVisibility(View.GONE);
        historyProgress.setVisibility(View.VISIBLE);
        if (historyLoaded) {
            appendOlderBatch();
            return;
        }
        final String address = current.address;
        final long currentId = current.id;
        final long currentDate = current.date;
        executor.execute(() -> {
            List<SmsMessage> loaded = null;
            try {
                loaded = repository.loadConversation(address);
            } catch (Exception e) {
                Log.w(TAG, "Cannot load older messages", e);
            }
            final List<SmsMessage> all = loaded == null ? new ArrayList<>() : loaded;
            mainHandler.post(() -> {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                historyLoaded = true;
                int index = -1;
                for (int i = 0; i < all.size(); i++) {
                    if (all.get(i).id == currentId) {
                        index = i;
                        break;
                    }
                }
                olderQueue.clear();
                if (index > 0) {
                    for (int i = index - 1; i >= 0; i--) {
                        olderQueue.add(all.get(i));
                    }
                } else if (index < 0) {
                    for (int i = all.size() - 1; i >= 0; i--) {
                        SmsMessage message = all.get(i);
                        if (message.id != currentId && message.date <= currentDate) {
                            olderQueue.add(message);
                        }
                    }
                }
                appendOlderBatch();
            });
        });
    }

    /** Runs on the main thread. */
    private void appendOlderBatch() {
        int end = Math.min(olderQueue.size(), olderOffset + BATCH_SIZE);
        for (int i = olderOffset; i < end; i++) {
            View bubble = BubbleBinder.create(this, historyContainer);
            BubbleBinder.bind(bubble, olderQueue.get(i), this);
            historyContainer.addView(bubble);
        }
        olderOffset = end;
        loadingHistory = false;
        historyProgress.setVisibility(View.GONE);
        if (olderOffset >= olderQueue.size()) {
            historyHint.setVisibility(View.GONE);
            historyEnd.setVisibility(View.VISIBLE);
        } else {
            historyEnd.setVisibility(View.GONE);
            historyHint.setVisibility(View.VISIBLE);
        }
    }

    private void deleteCurrent() {
        if (current == null) {
            return;
        }
        if (!getPackageName().equals(Telephony.Sms.getDefaultSmsPackage(this))) {
            Toast.makeText(this, R.string.error_not_default, Toast.LENGTH_LONG).show();
            return;
        }
        final long id = current.id;
        btnDelete.setEnabled(false);
        executor.execute(() -> {
            boolean removed = false;
            boolean denied = false;
            try {
                DeletedSms deleted = repository.deleteById(id);
                if (deleted != null) {
                    removed = true;
                    RecycleBin.add(getApplicationContext(), deleted);
                }
            } catch (SecurityException e) {
                denied = true;
            } catch (Exception e) {
                Log.e(TAG, "Delete failed", e);
            }
            final boolean wasRemoved = removed;
            final boolean wasDenied = denied;
            mainHandler.post(() -> {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                btnDelete.setEnabled(true);
                if (wasRemoved) {
                    Notifications.cancelForSms(this, id);
                    String sender = TextUtils.isEmpty(current.address)
                            ? getString(R.string.unknown_sender)
                            : Formatters.phone(current.address);
                    Toast.makeText(this, getString(R.string.snack_deleted, sender),
                            Toast.LENGTH_SHORT).show();
                    finish();
                } else {
                    Toast.makeText(this, wasDenied
                                    ? R.string.error_not_default : R.string.error_delete,
                            Toast.LENGTH_LONG).show();
                }
            });
        });
    }
}
