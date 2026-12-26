package ir.payampak.app.ui;

import android.Manifest;
import android.app.role.RoleManager;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.database.ContentObserver;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.provider.Telephony;
import android.text.TextUtils;
import android.util.Log;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import androidx.appcompat.widget.PopupMenu;
import android.widget.PopupWindow;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.recyclerview.widget.ItemTouchHelper;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.snackbar.Snackbar;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;

import ir.payampak.app.PayamPakApp;
import ir.payampak.app.R;
import ir.payampak.app.data.ArchiveStore;
import ir.payampak.app.data.DeletedSms;
import ir.payampak.app.data.RecycleBin;
import ir.payampak.app.data.SmsItem;
import ir.payampak.app.data.SmsRepository;
import ir.payampak.app.util.Changelog;
import ir.payampak.app.util.Formatters;
import ir.payampak.app.util.Notifications;

public class MainActivity extends AppCompatActivity {

    private static final String TAG = "PayamPak";
    private static final int REQ_ROLE = 1001;
    private static final int REQ_SMS = 1002;
    private static final int REQ_NOTIF = 1003;

    private static final String PREFS = "setup";
    private static final String KEY_ASKED_SMS = "asked_sms";
    private static final String KEY_ASKED_NOTIF = "asked_notif";

    private static final int STEP_SMS = 0;
    private static final int STEP_DEFAULT = 1;
    private static final int STEP_NOTIF = 2;

    private enum Filter {
        ALL, UNREAD
    }

    private final List<SmsItem> allItems = new ArrayList<>();
    private Filter filter = Filter.ALL;
    private SmsRepository repository;
    private ExecutorService executor;
    private Handler mainHandler;
    private SmsAdapter adapter;
    private final Set<Long> pendingDeletes = new HashSet<>();

    private View root;
    private TextView subtitleText;
    private ImageButton btnCleanup;
    private MaterialCardView setupCard;
    private TextView setupProgress;
    private TextView setupTitle;
    private TextView setupBody;
    private MaterialButton btnSetupStep;
    private Chip chipAll;
    private Chip chipUnread;
    private RecyclerView smsList;
    private View emptyView;
    private TextView emptyTitle;
    private TextView emptyBody;

    private boolean started = false;
    private boolean observerRegistered = false;

    private final ContentObserver smsObserver = new ContentObserver(new Handler(Looper.getMainLooper())) {
        @Override
        public void onChange(boolean selfChange) {
            scheduleReload();
        }
    };

    private final Runnable reloadRunnable = () -> reload();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        setContentView(R.layout.activity_main);

        repository = new SmsRepository(this);
        executor = ((PayamPakApp) getApplication()).executor();
        mainHandler = new Handler(Looper.getMainLooper());

        root = findViewById(R.id.root);
        subtitleText = findViewById(R.id.subtitleText);
        btnCleanup = findViewById(R.id.btnCleanup);
        setupCard = findViewById(R.id.setupCard);
        setupProgress = findViewById(R.id.setupProgress);
        setupTitle = findViewById(R.id.setupTitle);
        setupBody = findViewById(R.id.setupBody);
        btnSetupStep = findViewById(R.id.btnSetupStep);
        chipAll = findViewById(R.id.chipAll);
        chipUnread = findViewById(R.id.chipUnread);
        smsList = findViewById(R.id.smsList);
        emptyView = findViewById(R.id.emptyView);
        emptyTitle = findViewById(R.id.emptyTitle);
        emptyBody = findViewById(R.id.emptyBody);
        ChipGroup chipGroup = findViewById(R.id.chipGroup);

        ViewCompat.setOnApplyWindowInsetsListener(root, (view, insets) -> {
            Insets bars = insets.getInsets(
                    WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return insets;
        });

        smsList.setLayoutManager(new LinearLayoutManager(this));
        adapter = new SmsAdapter(new SmsAdapter.Listener() {
            @Override
            public void onDelete(SmsItem item) {
                deleteSms(item);
            }

            @Override
            public void onMarkRead(SmsItem item) {
                markRead(item);
            }

            @Override
            public void onOpen(SmsItem item) {
                openConversation(item);
            }

            @Override
            public void onPreview(SmsItem item, View anchor) {
                previewMessage(item, anchor);
            }
        });
        smsList.setAdapter(adapter);
        attachSwipeActions();

        chipGroup.setOnCheckedStateChangeListener((group, checkedIds) -> {
            filter = checkedIds.contains(R.id.chipUnread) ? Filter.UNREAD : Filter.ALL;
            updateUi();
        });
        btnCleanup.setOnClickListener(v -> confirmCleanup());
        btnSetupStep.setOnClickListener(v -> handleSetupStep());
        findViewById(R.id.btnMenu).setOnClickListener(v -> showMainMenu(v));

        maybeShowUpdateDialog();
        handleOpenIntent(getIntent());
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleOpenIntent(intent);
    }

    private void showMainMenu(View anchor) {
        androidx.appcompat.widget.PopupMenu menu = new androidx.appcompat.widget.PopupMenu(this, anchor);
        android.view.MenuItem itemCompose = menu.getMenu().add(0, 5, 0, R.string.compose_title);
        itemCompose.setIcon(R.drawable.ic_compose);
        android.view.MenuItem itemRecycle = menu.getMenu().add(0, 1, 1, R.string.menu_recycle_bin);
        itemRecycle.setIcon(R.drawable.ic_recycle_bin);
        android.view.MenuItem itemArchive = menu.getMenu().add(0, 2, 1, R.string.menu_archive);
        itemArchive.setIcon(R.drawable.ic_archive);
        android.view.MenuItem itemDeleteAll = menu.getMenu().add(0, 3, 2, R.string.menu_delete_all);
        itemDeleteAll.setIcon(R.drawable.ic_delete_all);
        android.view.MenuItem itemAbout = menu.getMenu().add(0, 4, 3, R.string.about_menu);
        itemAbout.setIcon(R.drawable.ic_about);
        menu.setForceShowIcon(true);
        menu.setOnMenuItemClickListener(item -> {
            int id = item.getItemId();
            if (id == 1) {
                startActivity(new Intent(this, RecycleBinActivity.class));
                return true;
            }
            if (id == 2) {
                startActivity(new Intent(this, ArchiveActivity.class));
                return true;
            }
            if (id == 3) {
                confirmDeleteAll();
                return true;
            }
            if (id == 4) {
                startActivity(new Intent(this, AboutActivity.class));
                return true;
            }
            if (id == 5) {
                startActivity(new Intent(this, ComposeActivity.class));
                return true;
            }
            return false;
        });
        menu.show();
    }

    /** Swipe right deletes a message; swipe left archives it. */
    private void attachSwipeActions() {
        final float density = getResources().getDisplayMetrics().density;
        final float radius = 24f * density;
        Drawable deleteDrawable = ContextCompat.getDrawable(this, R.drawable.ic_delete);
        Drawable archiveDrawable = ContextCompat.getDrawable(this, R.drawable.ic_archive);
        if (deleteDrawable != null) {
            deleteDrawable = deleteDrawable.mutate();
            deleteDrawable.setTint(Color.WHITE);
        }
        if (archiveDrawable != null) {
            archiveDrawable = archiveDrawable.mutate();
            archiveDrawable.setTint(Color.WHITE);
        }
        final Drawable deleteIcon = deleteDrawable;
        final Drawable archiveIcon = archiveDrawable;
        final int deleteColor = Color.parseColor("#C62828");
        final int archiveColor = Color.parseColor("#006B56");
        final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

        ItemTouchHelper.SimpleCallback callback = new ItemTouchHelper.SimpleCallback(0,
                ItemTouchHelper.LEFT | ItemTouchHelper.RIGHT) {
            @Override
            public boolean onMove(@NonNull RecyclerView recyclerView,
                                  @NonNull RecyclerView.ViewHolder viewHolder,
                                  @NonNull RecyclerView.ViewHolder target) {
                return false;
            }

            @Override
            public void onSwiped(@NonNull RecyclerView.ViewHolder viewHolder, int direction) {
                int position = viewHolder.getBindingAdapterPosition();
                if (position == RecyclerView.NO_POSITION) {
                    return;
                }
                SmsItem item = adapter.getItemAt(position);
                if (item == null) {
                    return;
                }
                adapter.notifyItemChanged(position);
                if (direction == ItemTouchHelper.RIGHT) {
                    deleteSms(item);
                } else if (direction == ItemTouchHelper.LEFT) {
                    archiveSms(item);
                }
            }

            @Override
            public void onChildDraw(@NonNull Canvas c, @NonNull RecyclerView recyclerView,
                                    @NonNull RecyclerView.ViewHolder viewHolder,
                                    float dX, float dY, int actionState,
                                    boolean isCurrentlyActive) {
                View itemView = viewHolder.itemView;
                if (actionState == ItemTouchHelper.ACTION_STATE_SWIPE) {
                    int iconSize = (int) (24 * density);
                    int margin = (int) (20 * density);
                    int iconTop = itemView.getTop() + (itemView.getHeight() - iconSize) / 2;
                    if (dX > 0) {
                        paint.setColor(deleteColor);
                        c.drawRoundRect(new RectF(itemView.getLeft(), itemView.getTop(),
                                itemView.getLeft() + dX, itemView.getBottom()),
                                radius, radius, paint);
                        if (deleteIcon != null) {
                            deleteIcon.setBounds(itemView.getLeft() + margin, iconTop,
                                    itemView.getLeft() + margin + iconSize, iconTop + iconSize);
                            deleteIcon.draw(c);
                        }
                    } else if (dX < 0) {
                        paint.setColor(archiveColor);
                        c.drawRoundRect(new RectF(itemView.getRight() + dX, itemView.getTop(),
                                itemView.getRight(), itemView.getBottom()),
                                radius, radius, paint);
                        if (archiveIcon != null) {
                            int right = itemView.getRight() - margin;
                            archiveIcon.setBounds(right - iconSize, iconTop,
                                    right, iconTop + iconSize);
                            archiveIcon.draw(c);
                        }
                    }
                }
                super.onChildDraw(c, recyclerView, viewHolder, dX, dY, actionState,
                        isCurrentlyActive);
            }
        };
        new ItemTouchHelper(callback).attachToRecyclerView(smsList);
    }

    private void archiveSms(SmsItem item) {
        ArchiveStore.archive(this, item.id);
        allItems.remove(item);
        updateUi();
        Snackbar.make(root, getString(R.string.snack_archived), Snackbar.LENGTH_LONG)
                .setAction(R.string.undo, v -> {
                    ArchiveStore.unarchive(this, item.id);
                    scheduleReload();
                })
                .show();
    }

    /** Shows release notes once after the app is installed or updated. */
    private void maybeShowUpdateDialog() {
        if (!Changelog.shouldShowUpdate(this)) {
            return;
        }
        List<Changelog.Version> versions = Changelog.versionsSince(this);
        Changelog.markShown(this);
        if (versions.isEmpty()) {
            return;
        }
        String title = versions.size() == 1
                ? getString(R.string.changelog_update_title,
                        Formatters.fa(versions.get(0).name))
                : getString(R.string.changelog_update_title_general);
        new MaterialAlertDialogBuilder(this)
                .setTitle(title)
                .setMessage(Changelog.updateText(this, versions))
                .setPositiveButton(R.string.ok, null)
                .show();
    }

    /** Opens the full message dialog when the app is started from a notification. */
    private void handleOpenIntent(Intent intent) {
        if (intent == null) {
            return;
        }
        long smsId = intent.getLongExtra(Notifications.EXTRA_SMS_ID, -1L);
        if (smsId > 0) {
            intent.removeExtra(Notifications.EXTRA_SMS_ID);
            showMessageById(smsId);
        }
    }

    @Override
    protected void onStart() {
        super.onStart();
        started = true;
        ensureObserver();
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshSetupCard();
        ensureObserver();
        if (hasReadPermission()) {
            scheduleReload();
        } else {
            allItems.clear();
            updateUi();
        }
    }

    @Override
    protected void onStop() {
        started = false;
        unregisterObserver();
        super.onStop();
    }

    @Override
    protected void onDestroy() {
        mainHandler.removeCallbacksAndMessages(null);
        super.onDestroy();
    }

    // ---------------------------------------------------------------- setup

    private List<Integer> missingSteps() {
        List<Integer> steps = new ArrayList<>();
        if (!hasSmsPermissions()) {
            steps.add(STEP_SMS);
        }
        if (!isDefaultSmsApp()) {
            steps.add(STEP_DEFAULT);
        }
        if (!Notifications.canNotify(this)) {
            steps.add(STEP_NOTIF);
        }
        return steps;
    }

    private void refreshSetupCard() {
        List<Integer> steps = missingSteps();
        if (steps.isEmpty()) {
            setupCard.setVisibility(View.GONE);
            return;
        }
        setupCard.setVisibility(View.VISIBLE);
        int step = steps.get(0);
        setupProgress.setText(getString(R.string.setup_progress,
                Formatters.fa(1), Formatters.fa(steps.size())));
        if (step == STEP_SMS) {
            setupTitle.setText(R.string.setup_sms_title);
            setupBody.setText(R.string.setup_sms_body);
            btnSetupStep.setText(R.string.setup_sms_button);
        } else if (step == STEP_DEFAULT) {
            setupTitle.setText(R.string.setup_default_title);
            setupBody.setText(R.string.setup_default_body);
            btnSetupStep.setText(R.string.setup_default_button);
        } else {
            setupTitle.setText(R.string.setup_notif_title);
            setupBody.setText(R.string.setup_notif_body);
            btnSetupStep.setText(R.string.setup_notif_button);
        }
    }

    private void handleSetupStep() {
        List<Integer> steps = missingSteps();
        if (steps.isEmpty()) {
            refreshSetupCard();
            return;
        }
        int step = steps.get(0);
        if (step == STEP_SMS) {
            requestSmsPermissions();
        } else if (step == STEP_DEFAULT) {
            requestDefaultSms();
        } else {
            requestNotificationAccess();
        }
    }

    private boolean hasReadPermission() {
        return ContextCompat.checkSelfPermission(this, Manifest.permission.READ_SMS)
                == PackageManager.PERMISSION_GRANTED;
    }

    private boolean hasSmsPermissions() {
        return ContextCompat.checkSelfPermission(this, Manifest.permission.READ_SMS)
                == PackageManager.PERMISSION_GRANTED
                && ContextCompat.checkSelfPermission(this, Manifest.permission.RECEIVE_SMS)
                == PackageManager.PERMISSION_GRANTED
                && ContextCompat.checkSelfPermission(this, "android.permission.WRITE_SMS")
                == PackageManager.PERMISSION_GRANTED;
    }

    private boolean isDefaultSmsApp() {
        String current = Telephony.Sms.getDefaultSmsPackage(this);
        return getPackageName().equals(current);
    }

    private void requestSmsPermissions() {
        SharedPreferences prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        boolean asked = prefs.getBoolean(KEY_ASKED_SMS, false);
        boolean canAskAgain = ActivityCompat.shouldShowRequestPermissionRationale(
                this, Manifest.permission.READ_SMS)
                || ActivityCompat.shouldShowRequestPermissionRationale(
                this, Manifest.permission.RECEIVE_SMS)
                || ActivityCompat.shouldShowRequestPermissionRationale(
                this, "android.permission.WRITE_SMS");
        if (asked && !canAskAgain) {
            openAppSettings();
            return;
        }
        prefs.edit().putBoolean(KEY_ASKED_SMS, true).apply();
        ActivityCompat.requestPermissions(this, new String[]{
                Manifest.permission.READ_SMS,
                Manifest.permission.RECEIVE_SMS,
                "android.permission.WRITE_SMS"
        }, REQ_SMS);
    }

    private void requestDefaultSms() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            RoleManager roleManager = getSystemService(RoleManager.class);
            if (roleManager != null && roleManager.isRoleAvailable(RoleManager.ROLE_SMS)) {
                if (roleManager.isRoleHeld(RoleManager.ROLE_SMS)) {
                    refreshSetupCard();
                    return;
                }
                try {
                    startActivityForResult(
                            roleManager.createRequestRoleIntent(RoleManager.ROLE_SMS), REQ_ROLE);
                    return;
                } catch (Exception e) {
                    Log.w(TAG, "Role request failed", e);
                }
            }
        }
        try {
            Intent intent = new Intent(Telephony.Sms.Intents.ACTION_CHANGE_DEFAULT);
            intent.putExtra(Telephony.Sms.Intents.EXTRA_PACKAGE_NAME, getPackageName());
            startActivityForResult(intent, REQ_ROLE);
        } catch (Exception e) {
            Log.w(TAG, "Default SMS chooser failed", e);
            try {
                startActivity(new Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS));
            } catch (Exception ignored) {
                openAppSettings();
            }
        }
    }

    private void requestNotificationAccess() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            boolean runtimeGranted = ContextCompat.checkSelfPermission(
                    this, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED;
            if (!runtimeGranted) {
                SharedPreferences prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
                boolean asked = prefs.getBoolean(KEY_ASKED_NOTIF, false);
                boolean canAskAgain = ActivityCompat.shouldShowRequestPermissionRationale(
                        this, Manifest.permission.POST_NOTIFICATIONS);
                if (asked && !canAskAgain) {
                    openNotificationSettings();
                    return;
                }
                prefs.edit().putBoolean(KEY_ASKED_NOTIF, true).apply();
                ActivityCompat.requestPermissions(this, new String[]{
                        Manifest.permission.POST_NOTIFICATIONS
                }, REQ_NOTIF);
                return;
            }
        }
        // Runtime permission is granted (or not needed): the system setting may still block alerts.
        openNotificationSettings();
    }

    private void openNotificationSettings() {
        try {
            Intent intent = new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName());
            startActivity(intent);
        } catch (Exception e) {
            openAppSettings();
        }
    }

    private void openAppSettings() {
        try {
            Intent intent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", getPackageName(), null));
            startActivity(intent);
        } catch (Exception e) {
            Log.w(TAG, "Cannot open app settings", e);
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions,
                                           @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_SMS || requestCode == REQ_NOTIF) {
            refreshSetupCard();
            ensureObserver();
            if (hasReadPermission()) {
                scheduleReload();
            } else {
                updateUi();
            }
        }
    }

    // ---------------------------------------------------------------- data

    private void ensureObserver() {
        if (started && !observerRegistered && hasReadPermission()) {
            try {
                getContentResolver().registerContentObserver(
                        Telephony.Sms.CONTENT_URI, true, smsObserver);
                observerRegistered = true;
            } catch (Exception e) {
                Log.w(TAG, "Cannot observe SMS provider", e);
            }
        }
    }

    private void unregisterObserver() {
        if (observerRegistered) {
            try {
                getContentResolver().unregisterContentObserver(smsObserver);
            } catch (Exception ignored) {
                // Nothing to do.
            }
            observerRegistered = false;
        }
    }

    private void scheduleReload() {
        mainHandler.removeCallbacks(reloadRunnable);
        mainHandler.postDelayed(reloadRunnable, 120L);
    }

    private void reload() {
        if (!hasReadPermission()) {
            allItems.clear();
            updateUi();
            return;
        }
        executor.execute(() -> {
            List<SmsItem> loaded = null;
            try {
                loaded = repository.loadInbox();
            } catch (SecurityException e) {
                Log.w(TAG, "Cannot read SMS inbox", e);
            } catch (Exception e) {
                Log.e(TAG, "Failed to load SMS inbox", e);
            }
            final List<SmsItem> result = loaded;
            mainHandler.post(() -> {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                allItems.clear();
                if (result != null) {
                    Set<Long> archived = ArchiveStore.archivedIds(this);
                    for (SmsItem item : result) {
                        if (!archived.contains(item.id)) {
                            allItems.add(item);
                        }
                    }
                }
                updateUi();
            });
        });
    }

    private void updateUi() {
        int total = allItems.size();
        int unread = 0;
        for (SmsItem item : allItems) {
            if (!item.read) {
                unread++;
            }
        }
        int read = total - unread;

        if (total == 0) {
            subtitleText.setText(R.string.summary_empty);
        } else if (unread == 0) {
            subtitleText.setText(getString(R.string.summary_all_read, Formatters.fa(total)));
        } else {
            subtitleText.setText(getString(R.string.summary_unread,
                    Formatters.fa(unread), Formatters.fa(total)));
        }

        chipAll.setText(getString(R.string.filter_all, Formatters.fa(total)));
        chipUnread.setText(getString(R.string.filter_unread, Formatters.fa(unread)));

        boolean cleanupEnabled = read > 0;
        btnCleanup.setEnabled(cleanupEnabled);
        btnCleanup.setAlpha(cleanupEnabled ? 1f : 0.38f);

        List<SmsItem> visible = new ArrayList<>();
        if (filter == Filter.ALL) {
            visible.addAll(allItems);
        } else {
            for (SmsItem item : allItems) {
                if (!item.read) {
                    visible.add(item);
                }
            }
        }
        adapter.submitList(visible);

        boolean isEmpty = visible.isEmpty();
        emptyView.setVisibility(isEmpty ? View.VISIBLE : View.GONE);
        smsList.setVisibility(isEmpty ? View.GONE : View.VISIBLE);
        if (isEmpty) {
            boolean noSmsAtAll = total == 0;
            emptyTitle.setText(noSmsAtAll ? R.string.empty_title : R.string.empty_unread_title);
            emptyBody.setText(noSmsAtAll ? R.string.empty_body : R.string.empty_unread_body);
        }
    }

    // ------------------------------------------------------------- actions

    private int countRead() {
        int read = 0;
        for (SmsItem item : allItems) {
            if (item.read) {
                read++;
            }
        }
        return read;
    }

    private boolean requireDefaultSms() {
        if (isDefaultSmsApp()) {
            return true;
        }
        refreshSetupCard();
        showSnack(getString(R.string.error_not_default));
        return false;
    }

    private void deleteSms(SmsItem item) {
        if (!requireDefaultSms()) {
            return;
        }
        final long id = item.id;
        // Ignore a second tap while the first delete of this row is still running.
        if (!pendingDeletes.add(id)) {
            return;
        }
        executor.execute(() -> {
            boolean removed = false;
            RecycleBin.Entry binEntry = null;
            boolean denied = false;
            boolean missing = false;
            try {
                DeletedSms deleted = repository.deleteById(id);
                if (deleted != null) {
                    removed = true;
                    binEntry = RecycleBin.add(getApplicationContext(), deleted);
                } else {
                    // The row may already be gone (another delete or a bulk cleanup).
                    missing = !repository.exists(id);
                }
            } catch (SecurityException e) {
                denied = true;
            } catch (Exception e) {
                Log.e(TAG, "Delete failed", e);
            }
            final boolean wasRemoved = removed;
            final RecycleBin.Entry result = binEntry;
            final boolean wasDenied = denied;
            final boolean wasMissing = missing;
            mainHandler.post(() -> {
                pendingDeletes.remove(id);
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                if (wasRemoved) {
                    Notifications.cancelForSms(this, id);
                    showUndoSnackbar(result);
                    scheduleReload();
                } else if (wasMissing) {
                    Notifications.cancelForSms(this, id);
                    scheduleReload();
                } else {
                    showSnack(getString(wasDenied
                            ? R.string.error_not_default
                            : R.string.error_delete));
                    refreshSetupCard();
                }
            });
        });
    }

    private void showUndoSnackbar(RecycleBin.Entry entry) {
        if (entry == null) {
            return;
        }
        String sender = TextUtils.isEmpty(entry.sms.address)
                ? getString(R.string.unknown_sender)
                : Formatters.phone(entry.sms.address);
        Snackbar.make(root, getString(R.string.snack_deleted, sender), Snackbar.LENGTH_LONG)
                .setAction(R.string.undo, v -> undoDelete(entry))
                .show();
    }

    private void undoDelete(RecycleBin.Entry entry) {
        if (!requireDefaultSms()) {
            return;
        }
        executor.execute(() -> {
            Uri restored = null;
            try {
                restored = repository.restore(entry.sms);
                if (restored != null) {
                    RecycleBin.remove(getApplicationContext(), entry.id);
                }
            } catch (Exception e) {
                Log.w(TAG, "Restore failed", e);
            }
            final Uri uri = restored;
            mainHandler.post(() -> {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                if (uri != null) {
                    scheduleReload();
                    showSnack(getString(R.string.snack_restored));
                } else {
                    showSnack(getString(R.string.error_restore));
                    refreshSetupCard();
                }
            });
        });
    }

    private void markRead(SmsItem item) {
        if (!requireDefaultSms()) {
            return;
        }
        final long id = item.id;
        executor.execute(() -> {
            boolean ok = false;
            boolean denied = false;
            boolean missing = false;
            try {
                ok = repository.markRead(id) > 0;
                if (!ok) {
                    if (repository.exists(id)) {
                        // The row is already read.
                        ok = true;
                    } else {
                        missing = true;
                    }
                }
            } catch (SecurityException e) {
                denied = true;
            } catch (Exception e) {
                Log.e(TAG, "Mark read failed", e);
            }
            final boolean done = ok;
            final boolean wasDenied = denied;
            final boolean wasMissing = missing;
            mainHandler.post(() -> {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                if (done || wasMissing) {
                    Notifications.cancelForSms(this, id);
                    scheduleReload();
                } else {
                    showSnack(getString(wasDenied
                            ? R.string.error_not_default
                            : R.string.error_mark_read));
                    refreshSetupCard();
                }
            });
        });
    }

    private void openConversation(SmsItem item) {
        if (!hasReadPermission()) {
            refreshSetupCard();
            showSnack(getString(R.string.setup_sms_title));
            return;
        }
        Intent intent = new Intent(this, ConversationActivity.class);
        intent.putExtra(ConversationActivity.EXTRA_ADDRESS, item.address);
        startActivity(intent);
    }

    private void showMessageById(long id) {
        if (!hasReadPermission()) {
            refreshSetupCard();
            showSnack(getString(R.string.setup_sms_title));
            return;
        }
        executor.execute(() -> {
            SmsItem item = null;
            String body = "";
            try {
                item = repository.findById(id);
                if (item != null) {
                    body = repository.getBody(id);
                }
            } catch (Exception e) {
                Log.e(TAG, "Failed to load message", e);
            }
            final SmsItem found = item;
            final String text = body;
            mainHandler.post(() -> {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                if (found == null) {
                    showSnack(getString(R.string.error_message_not_found));
                    scheduleReload();
                    return;
                }
                showMessageDialog(found, text);
            });
        });
    }

    private void showMessageDialog(SmsItem item, String body) {
        View content = LayoutInflater.from(this).inflate(R.layout.dialog_message, null);
        TextView senderView = content.findViewById(R.id.dialogSender);
        TextView dateView = content.findViewById(R.id.dialogDate);
        CopyableNumberTextView bodyView = content.findViewById(R.id.dialogBody);
        senderView.setText(TextUtils.isEmpty(item.address)
                ? getString(R.string.unknown_sender)
                : Formatters.phone(item.address));
        dateView.setText(Formatters.numericDateTime(item.date));
        bodyView.setMessageText(TextUtils.isEmpty(body) ? "-" : body);
        new MaterialAlertDialogBuilder(this)
                .setView(content)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.delete, (dialog, which) -> deleteSms(item))
                .show();
    }

    private void previewMessage(SmsItem item, View anchor) {
        if (!hasReadPermission()) {
            refreshSetupCard();
            showSnack(getString(R.string.setup_sms_title));
            return;
        }
        View popupView = LayoutInflater.from(this).inflate(R.layout.popup_preview, null);
        TextView previewText = popupView.findViewById(R.id.previewText);
        previewText.setText(R.string.loading_message);
        int width = (int) (300 * getResources().getDisplayMetrics().density);
        PopupWindow popup = new PopupWindow(popupView, width,
                ViewGroup.LayoutParams.WRAP_CONTENT, true);
        popup.setOutsideTouchable(true);
        popup.setBackgroundDrawable(new ColorDrawable(0x00000000));
        popup.setElevation(12f);
        try {
            popup.showAsDropDown(anchor, 0, -anchor.getHeight());
        } catch (Exception e) {
            Log.w(TAG, "Cannot show preview", e);
            return;
        }
        executor.execute(() -> {
            String body = repository.getBody(item.id);
            mainHandler.post(() -> {
                if (isFinishing() || isDestroyed()) {
                    popup.dismiss();
                    return;
                }
                previewText.setText(TextUtils.isEmpty(body) ? "-" : body);
            });
        });
    }

    private void confirmCleanup() {
        final int read = countRead();
        if (read == 0) {
            showSnack(getString(R.string.cleanup_none));
            return;
        }
        if (!requireDefaultSms()) {
            return;
        }
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.cleanup_title)
                .setMessage(getString(R.string.cleanup_message, Formatters.fa(read)))
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.delete, (dialog, which) -> cleanupRead())
                .show();
    }

    private void cleanupRead() {
        final List<Long> readIds = new ArrayList<>();
        for (SmsItem item : allItems) {
            if (item.read) {
                readIds.add(item.id);
            }
        }
        executor.execute(() -> {
            int count = 0;
            boolean denied = false;
            try {
                List<DeletedSms> removed = repository.deleteAllRead(
                        ArchiveStore.archivedIds(getApplicationContext()));
                count = removed.size();
                if (count > 0) {
                    RecycleBin.addAll(getApplicationContext(), removed);
                }
            } catch (SecurityException e) {
                denied = true;
            } catch (Exception e) {
                Log.e(TAG, "Cleanup failed", e);
            }
            final int deleted = count;
            final boolean wasDenied = denied;
            mainHandler.post(() -> {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                if (deleted > 0) {
                    // Old notification cards for these rows must not stay clickable.
                    for (long id : readIds) {
                        Notifications.cancelForSms(this, id);
                    }
                    scheduleReload();
                    showSnack(getString(R.string.cleanup_done, Formatters.fa(deleted)));
                } else {
                    showSnack(getString(wasDenied
                            ? R.string.error_not_default
                            : R.string.cleanup_none));
                    refreshSetupCard();
                    scheduleReload();
                }
            });
        });
    }

    private void confirmDeleteAll() {
        final List<Long> ids = new ArrayList<>();
        for (SmsItem item : allItems) {
            ids.add(item.id);
        }
        if (ids.isEmpty()) {
            showSnack(getString(R.string.delete_all_none));
            return;
        }
        if (!requireDefaultSms()) {
            return;
        }
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.delete_all_title)
                .setMessage(getString(R.string.delete_all_message, Formatters.fa(ids.size())))
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.delete_all_confirm,
                        (dialog, which) -> deleteAllInbox(ids))
                .show();
    }

    private void deleteAllInbox(List<Long> ids) {
        executor.execute(() -> {
            int count = 0;
            boolean denied = false;
            try {
                List<DeletedSms> removed = repository.deleteAllInbox(
                        ArchiveStore.archivedIds(getApplicationContext()));
                count = removed.size();
                if (count > 0) {
                    RecycleBin.addAll(getApplicationContext(), removed);
                }
            } catch (SecurityException e) {
                denied = true;
            } catch (Exception e) {
                Log.e(TAG, "Delete all failed", e);
            }
            final int deleted = count;
            final boolean wasDenied = denied;
            mainHandler.post(() -> {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                if (deleted > 0) {
                    for (long id : ids) {
                        Notifications.cancelForSms(this, id);
                    }
                    scheduleReload();
                    showSnack(getString(R.string.delete_all_done, Formatters.fa(deleted)));
                } else {
                    showSnack(getString(wasDenied
                            ? R.string.error_not_default
                            : R.string.delete_all_none));
                    refreshSetupCard();
                    scheduleReload();
                }
            });
        });
    }

    private void showSnack(String message) {
        Snackbar.make(root, message, Snackbar.LENGTH_SHORT).show();
    }
}
