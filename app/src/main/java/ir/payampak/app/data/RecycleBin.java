package ir.payampak.app.data;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import ir.payampak.app.receiver.RecycleBinReceiver;

/**
 * Local store for deleted SMS. Each entry keeps the full message for ten
 * minutes so it can be restored, then it is removed for good.
 */
public final class RecycleBin {

    private static final String TAG = "PayamPak";
    private static final String FILE_NAME = "recycle_bin.json";
    public static final long TTL_MS = 10L * 60L * 1000L;
    public static final String ACTION_PURGE = "ir.payampak.app.action.PURGE_RECYCLE_BIN";

    public static final class Entry {
        public final String id;
        public final DeletedSms sms;
        public final long deletedAt;
        public final long expiresAt;

        Entry(String id, DeletedSms sms, long deletedAt, long expiresAt) {
            this.id = id;
            this.sms = sms;
            this.deletedAt = deletedAt;
            this.expiresAt = expiresAt;
        }

        /** Time left before the entry is purged, never negative. */
        public long remainingMs(long now) {
            return Math.max(0L, expiresAt - now);
        }
    }

    private RecycleBin() {
    }

    /** Adds a deleted SMS to the bin and schedules the purge alarm. */
    public static synchronized Entry add(Context context, DeletedSms sms) {
        List<Entry> added = addAll(context, Collections.singletonList(sms));
        return added.isEmpty() ? null : added.get(0);
    }

    public static synchronized List<Entry> addAll(Context context, List<DeletedSms> messages) {
        Context app = context.getApplicationContext();
        long now = System.currentTimeMillis();
        List<Entry> entries = load(app);
        removeExpired(entries, now);
        List<Entry> added = new ArrayList<>();
        for (DeletedSms sms : messages) {
            if (sms == null) {
                continue;
            }
            Entry entry = new Entry(UUID.randomUUID().toString(), sms, now, now + TTL_MS);
            entries.add(entry);
            added.add(entry);
        }
        save(app, entries);
        syncAlarm(app, entries);
        return added;
    }

    /** Returns the entries inside the ten minute window, newest first. */
    public static synchronized List<Entry> list(Context context) {
        Context app = context.getApplicationContext();
        long now = System.currentTimeMillis();
        List<Entry> entries = load(app);
        if (removeExpired(entries, now)) {
            save(app, entries);
        }
        syncAlarm(app, entries);
        List<Entry> result = new ArrayList<>(entries);
        Collections.reverse(result);
        return result;
    }

    /** Removes every expired entry. Returns how many were removed. */
    public static synchronized int purgeExpired(Context context) {
        Context app = context.getApplicationContext();
        long now = System.currentTimeMillis();
        List<Entry> entries = load(app);
        int before = entries.size();
        removeExpired(entries, now);
        int removed = before - entries.size();
        if (removed > 0) {
            save(app, entries);
        }
        syncAlarm(app, entries);
        return removed;
    }

    /** Removes one entry: after an undo, a restore or a permanent delete. */
    public static synchronized boolean remove(Context context, String entryId) {
        Context app = context.getApplicationContext();
        List<Entry> entries = load(app);
        boolean removed = false;
        for (int i = entries.size() - 1; i >= 0; i--) {
            if (entries.get(i).id.equals(entryId)) {
                entries.remove(i);
                removed = true;
            }
        }
        if (removed) {
            save(app, entries);
            syncAlarm(app, entries);
        }
        return removed;
    }

    private static boolean removeExpired(List<Entry> entries, long now) {
        boolean changed = false;
        for (int i = entries.size() - 1; i >= 0; i--) {
            if (entries.get(i).expiresAt <= now) {
                entries.remove(i);
                changed = true;
            }
        }
        return changed;
    }

    /** One alarm for the oldest entry; each alarm sets the next one. */
    private static void syncAlarm(Context app, List<Entry> entries) {
        AlarmManager manager = app.getSystemService(AlarmManager.class);
        if (manager == null) {
            return;
        }
        PendingIntent pending = PendingIntent.getBroadcast(app, 0,
                new Intent(app, RecycleBinReceiver.class).setAction(ACTION_PURGE),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        if (entries.isEmpty()) {
            manager.cancel(pending);
            return;
        }
        long earliest = Long.MAX_VALUE;
        for (Entry entry : entries) {
            if (entry.expiresAt < earliest) {
                earliest = entry.expiresAt;
            }
        }
        boolean exact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S
                || manager.canScheduleExactAlarms();
        if (exact) {
            manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, earliest, pending);
        } else {
            manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, earliest, pending);
        }
    }

    private static File file(Context context) {
        return new File(context.getFilesDir(), FILE_NAME);
    }

    private static List<Entry> load(Context context) {
        List<Entry> entries = new ArrayList<>();
        File file = file(context);
        if (!file.exists()) {
            return entries;
        }
        try (FileInputStream in = new FileInputStream(file)) {
            byte[] data = new byte[(int) file.length()];
            int read = 0;
            while (read < data.length) {
                int n = in.read(data, read, data.length - read);
                if (n < 0) {
                    break;
                }
                read += n;
            }
            String text = new String(data, 0, read, StandardCharsets.UTF_8);
            JSONArray array = new JSONArray(text);
            for (int i = 0; i < array.length(); i++) {
                JSONObject obj = array.optJSONObject(i);
                if (obj == null) {
                    continue;
                }
                String id = obj.optString("id", "");
                if (id.isEmpty()) {
                    continue;
                }
                DeletedSms sms = new DeletedSms(
                        obj.optString("address", ""),
                        obj.optString("body", ""),
                        obj.optLong("date", 0L),
                        obj.optLong("dateSent", 0L),
                        obj.optInt("read", 0),
                        obj.optInt("type", 1));
                entries.add(new Entry(id, sms,
                        obj.optLong("deletedAt", 0L), obj.optLong("expiresAt", 0L)));
            }
        } catch (Exception e) {
            Log.w(TAG, "Cannot read recycle bin", e);
        }
        return entries;
    }

    private static void save(Context context, List<Entry> entries) {
        File file = file(context);
        File tmp = new File(context.getFilesDir(), FILE_NAME + ".tmp");
        try {
            JSONArray array = new JSONArray();
            for (Entry entry : entries) {
                JSONObject obj = new JSONObject();
                obj.put("id", entry.id);
                obj.put("address", entry.sms.address);
                obj.put("body", entry.sms.body);
                obj.put("date", entry.sms.date);
                obj.put("dateSent", entry.sms.dateSent);
                obj.put("read", entry.sms.read);
                obj.put("type", entry.sms.type);
                obj.put("deletedAt", entry.deletedAt);
                obj.put("expiresAt", entry.expiresAt);
                array.put(obj);
            }
            byte[] bytes = array.toString().getBytes(StandardCharsets.UTF_8);
            try (FileOutputStream out = new FileOutputStream(tmp)) {
                out.write(bytes);
            }
            if (!tmp.renameTo(file)) {
                // Some file systems do not replace on rename; write the file directly.
                try (FileOutputStream out = new FileOutputStream(file)) {
                    out.write(bytes);
                }
                //noinspection ResultOfMethodCallIgnored
                tmp.delete();
            }
        } catch (Exception e) {
            Log.w(TAG, "Cannot save recycle bin", e);
        }
    }
}
