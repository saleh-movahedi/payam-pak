package ir.payampak.app.data;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

/**
 * Local list of archived SMS ids. Archived messages stay in the SMS provider
 * but are hidden from the main list and skipped by bulk delete.
 */
public final class ArchiveStore {

    private static final String PREFS = "archive";
    private static final String KEY_IDS = "ids";

    private ArchiveStore() {
    }

    public static synchronized Set<Long> archivedIds(Context context) {
        Set<Long> ids = new HashSet<>();
        for (String raw : prefs(context).getStringSet(KEY_IDS, Collections.emptySet())) {
            try {
                ids.add(Long.parseLong(raw));
            } catch (NumberFormatException ignored) {
                // Ignore a broken entry.
            }
        }
        return ids;
    }

    public static synchronized void archive(Context context, long id) {
        Set<Long> ids = archivedIds(context);
        if (ids.add(id)) {
            save(context, ids);
        }
    }

    public static synchronized void unarchive(Context context, long id) {
        Set<Long> ids = archivedIds(context);
        if (ids.remove(id)) {
            save(context, ids);
        }
    }

    private static SharedPreferences prefs(Context context) {
        return context.getApplicationContext()
                .getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    private static void save(Context context, Set<Long> ids) {
        Set<String> raw = new HashSet<>();
        for (Long id : ids) {
            raw.add(String.valueOf(id));
        }
        prefs(context).edit().putStringSet(KEY_IDS, raw).apply();
    }
}
