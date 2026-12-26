package ir.payampak.app.ui;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.ContentObserver;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Telephony;
import android.text.TextUtils;
import android.util.Log;
import android.view.MenuItem;
import android.view.View;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.appbar.MaterialToolbar;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;

import ir.payampak.app.PayamPakApp;
import ir.payampak.app.R;
import ir.payampak.app.data.ContactsRepository;
import ir.payampak.app.data.SmsMessage;
import ir.payampak.app.data.SmsRepository;
import ir.payampak.app.util.Formatters;

/** Shows the whole SMS history (incoming and sent) for one phone number. */
public class ConversationActivity extends AppCompatActivity {

    public static final String EXTRA_ADDRESS = "extra_address";
    private static final String TAG = "PayamPak";

    private String address = "";
    private String contactName = "";
    private MaterialToolbar toolbar;
    private RecyclerView list;
    private View emptyView;
    private ConversationAdapter adapter;
    private SmsRepository repository;
    private ContactsRepository contactsRepository;
    private ExecutorService executor;
    private Handler handler;
    private boolean observerRegistered = false;
    private boolean started = false;

    private final ContentObserver smsObserver = new ContentObserver(new Handler(Looper.getMainLooper())) {
        @Override
        public void onChange(boolean selfChange) {
            scheduleRefresh();
        }
    };

    private final Runnable refreshRunnable = () -> refresh();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        setContentView(R.layout.activity_conversation);

        View root = findViewById(R.id.conversationRoot);
        toolbar = findViewById(R.id.toolbar);
        list = findViewById(R.id.conversationList);
        emptyView = findViewById(R.id.conversationEmpty);

        ViewCompat.setOnApplyWindowInsetsListener(root, (view, insets) -> {
            Insets bars = insets.getInsets(
                    WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return insets;
        });

        String extra = getIntent().getStringExtra(EXTRA_ADDRESS);
        address = extra == null ? "" : extra.trim();
        toolbar.setTitle(displayAddress());
        toolbar.setNavigationOnClickListener(v -> finish());
        MenuItem composeItem = toolbar.getMenu().add(0, 1, 0, R.string.compose_title);
        composeItem.setIcon(R.drawable.ic_compose);
        composeItem.setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS);
        toolbar.setOnMenuItemClickListener(item -> {
            if (item.getItemId() == 1) {
                Intent intent = new Intent(this, ComposeActivity.class);
                intent.putExtra(ComposeActivity.EXTRA_RECIPIENT, address);
                if (!contactName.isEmpty()) {
                    intent.putExtra(ComposeActivity.EXTRA_NAME, contactName);
                }
                startActivity(intent);
                return true;
            }
            return false;
        });

        repository = new SmsRepository(this);
        contactsRepository = new ContactsRepository(this);
        executor = ((PayamPakApp) getApplication()).executor();
        handler = new Handler(Looper.getMainLooper());

        adapter = new ConversationAdapter();
        list.setLayoutManager(new LinearLayoutManager(this));
        list.setAdapter(adapter);

        loadContactName();
    }

    @Override
    protected void onStart() {
        super.onStart();
        started = true;
        if (!observerRegistered) {
            try {
                getContentResolver().registerContentObserver(
                        Telephony.Sms.CONTENT_URI, true, smsObserver);
                observerRegistered = true;
            } catch (Exception e) {
                Log.w(TAG, "Cannot observe SMS provider", e);
            }
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        refresh();
    }

    @Override
    protected void onStop() {
        started = false;
        if (observerRegistered) {
            try {
                getContentResolver().unregisterContentObserver(smsObserver);
            } catch (Exception ignored) {
                // Nothing to do.
            }
            observerRegistered = false;
        }
        super.onStop();
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        super.onDestroy();
    }

    private String displayAddress() {
        return TextUtils.isEmpty(address)
                ? getString(R.string.unknown_sender)
                : Formatters.phone(address);
    }

    private void applyTitle() {
        if (contactName.isEmpty()) {
            toolbar.setTitle(displayAddress());
            toolbar.setSubtitle(null);
        } else {
            toolbar.setTitle(contactName);
            toolbar.setSubtitle(displayAddress());
        }
    }

    private void loadContactName() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_CONTACTS)
                != PackageManager.PERMISSION_GRANTED) {
            return;
        }
        executor.execute(() -> {
            String name = "";
            try {
                name = contactsRepository.lookupDisplayName(address);
            } catch (Exception e) {
                Log.w(TAG, "Cannot look up contact", e);
            }
            final String found = name;
            handler.post(() -> {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                contactName = found;
                applyTitle();
            });
        });
    }

    private void scheduleRefresh() {
        if (!started) {
            return;
        }
        handler.removeCallbacks(refreshRunnable);
        handler.postDelayed(refreshRunnable, 150L);
    }

    private void refresh() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_SMS)
                != PackageManager.PERMISSION_GRANTED) {
            adapter.submitList(new ArrayList<>());
            emptyView.setVisibility(View.VISIBLE);
            list.setVisibility(View.GONE);
            return;
        }
        executor.execute(() -> {
            List<SmsMessage> loaded = null;
            try {
                loaded = repository.loadConversation(address);
            } catch (Exception e) {
                Log.w(TAG, "Cannot load conversation", e);
            }
            final List<SmsMessage> result = loaded == null ? new ArrayList<>() : loaded;
            handler.post(() -> {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                adapter.submitList(result);
                boolean isEmpty = result.isEmpty();
                emptyView.setVisibility(isEmpty ? View.VISIBLE : View.GONE);
                list.setVisibility(isEmpty ? View.GONE : View.VISIBLE);
                if (!isEmpty) {
                    list.scrollToPosition(result.size() - 1);
                }
            });
        });
    }
}
