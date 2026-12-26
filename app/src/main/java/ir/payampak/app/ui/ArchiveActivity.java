package ir.payampak.app.ui;

import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.TextView;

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

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;

import ir.payampak.app.PayamPakApp;
import ir.payampak.app.R;
import ir.payampak.app.data.ArchiveStore;
import ir.payampak.app.data.SmsItem;
import ir.payampak.app.data.SmsRepository;
import ir.payampak.app.util.Formatters;

/** Lists archived SMS. Archived messages are hidden from the main list and bulk delete. */
public class ArchiveActivity extends AppCompatActivity {

    private static final String TAG = "PayamPak";

    private View root;
    private RecyclerView list;
    private View emptyView;
    private ArchiveAdapter adapter;
    private SmsRepository repository;
    private ExecutorService executor;
    private Handler handler;
    private boolean loading = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        setContentView(R.layout.activity_archive);

        root = findViewById(R.id.archiveRoot);
        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        list = findViewById(R.id.archiveList);
        emptyView = findViewById(R.id.archiveEmpty);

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

        adapter = new ArchiveAdapter(new ArchiveAdapter.Listener() {
            @Override
            public void onUnarchive(SmsItem item) {
                unarchive(item);
            }

            @Override
            public void onOpen(SmsItem item) {
                openMessage(item);
            }
        });
        list.setLayoutManager(new LinearLayoutManager(this));
        list.setAdapter(adapter);
    }

    @Override
    protected void onResume() {
        super.onResume();
        refresh();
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
        executor.execute(() -> {
            List<SmsItem> archived = new ArrayList<>();
            try {
                Set<Long> ids = ArchiveStore.archivedIds(getApplicationContext());
                for (SmsItem item : repository.loadInbox()) {
                    if (ids.contains(item.id)) {
                        archived.add(item);
                    }
                }
            } catch (Exception e) {
                Log.w(TAG, "Cannot load archive", e);
            }
            final List<SmsItem> result = archived;
            handler.post(() -> {
                loading = false;
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                adapter.submitList(result);
                boolean isEmpty = result.isEmpty();
                emptyView.setVisibility(isEmpty ? View.VISIBLE : View.GONE);
                list.setVisibility(isEmpty ? View.GONE : View.VISIBLE);
            });
        });
    }

    private void unarchive(SmsItem item) {
        ArchiveStore.unarchive(this, item.id);
        showSnack(getString(R.string.snack_unarchived));
        refresh();
    }

    private void openMessage(SmsItem item) {
        executor.execute(() -> {
            String body = "";
            try {
                body = repository.getBody(item.id);
            } catch (Exception e) {
                Log.w(TAG, "Cannot load message body", e);
            }
            final String text = body;
            handler.post(() -> {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                View content = LayoutInflater.from(this).inflate(R.layout.dialog_message, null);
                TextView senderView = content.findViewById(R.id.dialogSender);
                TextView dateView = content.findViewById(R.id.dialogDate);
                CopyableNumberTextView bodyView = content.findViewById(R.id.dialogBody);
                senderView.setText(TextUtils.isEmpty(item.address)
                        ? getString(R.string.unknown_sender)
                        : Formatters.phone(item.address));
                dateView.setText(Formatters.numericDateTime(item.date));
                bodyView.setMessageText(TextUtils.isEmpty(text) ? "-" : text);
                new MaterialAlertDialogBuilder(this)
                        .setView(content)
                        .setNegativeButton(R.string.cancel, null)
                        .setPositiveButton(R.string.recycle_restore,
                                (dialog, which) -> unarchive(item))
                        .show();
            });
        });
    }

    private void showSnack(String message) {
        Snackbar.make(root, message, Snackbar.LENGTH_SHORT).show();
    }
}
