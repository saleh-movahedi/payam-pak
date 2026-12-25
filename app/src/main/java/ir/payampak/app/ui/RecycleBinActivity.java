package ir.payampak.app.ui;

import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Telephony;
import android.util.Log;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.snackbar.Snackbar;

import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;

import ir.payampak.app.PayamPakApp;
import ir.payampak.app.R;
import ir.payampak.app.data.RecycleBin;
import ir.payampak.app.ui.CopyableNumberTextView;
import ir.payampak.app.data.SmsRepository;
import ir.payampak.app.util.Formatters;

/** Lists deleted SMS for ten minutes with restore and permanent delete. */
public class RecycleBinActivity extends AppCompatActivity {

    private static final String TAG = "PayamPak";

    private View root;
    private RecyclerView list;
    private View emptyView;
    private RecycleAdapter adapter;
    private SmsRepository repository;
    private ExecutorService executor;
    private Handler handler;
    private boolean visible = false;
    private boolean loading = false;

    private final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            refresh();
            handler.postDelayed(this, 1000L);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        setContentView(R.layout.activity_recycle);

        root = findViewById(R.id.recycleRoot);
        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        list = findViewById(R.id.recycleList);
        emptyView = findViewById(R.id.recycleEmpty);

        ViewCompat.setOnApplyWindowInsetsListener(root, (view, insets) -> {
            Insets bars = insets.getInsets(
                    WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return insets;
        });

        toolbar.setNavigationOnClickListener(v -> finish());

        repository = new SmsRepository(this);
        executor = ((PayamPakApp) getApplication()).executor();
        handler = new Handler(Looper.getMainLooper());

        adapter = new RecycleAdapter(new RecycleAdapter.Listener() {
            @Override
            public void onRestore(RecycleBin.Entry entry) {
                restore(entry);
            }

            @Override
            public void onDeleteNow(RecycleBin.Entry entry) {
                confirmDeleteNow(entry);
            }

            @Override
            public void onOpen(RecycleBin.Entry entry) {
                openMessage(entry);
            }
        });
        list.setLayoutManager(new LinearLayoutManager(this));
        list.setAdapter(adapter);
    }

    @Override
    protected void onResume() {
        super.onResume();
        visible = true;
        handler.removeCallbacks(ticker);
        handler.post(ticker);
    }

    @Override
    protected void onPause() {
        visible = false;
        handler.removeCallbacks(ticker);
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        super.onDestroy();
    }

    private void refresh() {
        if (loading) {
            return;
        }
        loading = true;
        final boolean wasVisible = visible;
        executor.execute(() -> {
            List<RecycleBin.Entry> entries;
            try {
                entries = RecycleBin.list(getApplicationContext());
            } catch (Exception e) {
                Log.w(TAG, "Cannot load recycle bin", e);
                entries = Collections.emptyList();
            }
            final List<RecycleBin.Entry> result = entries;
            handler.post(() -> {
                loading = false;
                if (isFinishing() || isDestroyed() || !wasVisible) {
                    return;
                }
                adapter.submitList(result);
                boolean isEmpty = result.isEmpty();
                emptyView.setVisibility(isEmpty ? View.VISIBLE : View.GONE);
                list.setVisibility(isEmpty ? View.GONE : View.VISIBLE);
            });
        });
    }

    private boolean isDefaultSmsApp() {
        return getPackageName().equals(Telephony.Sms.getDefaultSmsPackage(this));
    }

    private void restore(RecycleBin.Entry entry) {
        if (!isDefaultSmsApp()) {
            showSnack(getString(R.string.recycle_needs_default));
            return;
        }
        executor.execute(() -> {
            boolean ok = false;
            try {
                ok = repository.restore(entry.sms) != null;
                if (ok) {
                    RecycleBin.remove(getApplicationContext(), entry.id);
                }
            } catch (Exception e) {
                Log.w(TAG, "Restore failed", e);
            }
            final boolean done = ok;
            handler.post(() -> {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                showSnack(getString(done
                        ? R.string.recycle_restored
                        : R.string.recycle_restore_failed));
                refresh();
            });
        });
    }

    private void confirmDeleteNow(RecycleBin.Entry entry) {
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.recycle_delete_now_title)
                .setMessage(R.string.recycle_delete_now_message)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.recycle_delete_now, (dialog, which) -> deleteNow(entry))
                .show();
    }

    private void deleteNow(RecycleBin.Entry entry) {
        executor.execute(() -> {
            boolean removed = false;
            try {
                removed = RecycleBin.remove(getApplicationContext(), entry.id);
            } catch (Exception e) {
                Log.w(TAG, "Permanent delete failed", e);
            }
            final boolean done = removed;
            handler.post(() -> {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                if (done) {
                    showSnack(getString(R.string.recycle_removed));
                }
                refresh();
            });
        });
    }

    private void openMessage(RecycleBin.Entry entry) {
        View content = LayoutInflater.from(this).inflate(R.layout.dialog_message, null);
        android.widget.TextView senderView = content.findViewById(R.id.dialogSender);
        android.widget.TextView dateView = content.findViewById(R.id.dialogDate);
        CopyableNumberTextView bodyView = content.findViewById(R.id.dialogBody);
        String address = entry.sms.address;
        senderView.setText(TextUtils.isEmpty(address)
                ? getString(R.string.unknown_sender)
                : Formatters.phone(address));
        dateView.setText(Formatters.numericDateTime(entry.sms.date));
        bodyView.setMessageText(TextUtils.isEmpty(entry.sms.body) ? "-" : entry.sms.body);
        new MaterialAlertDialogBuilder(this)
                .setView(content)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.recycle_restore, (dialog, which) -> restore(entry))
                .show();
    }

    private void showSnack(String message) {
        Snackbar.make(root, message, Snackbar.LENGTH_SHORT).show();
    }
}
