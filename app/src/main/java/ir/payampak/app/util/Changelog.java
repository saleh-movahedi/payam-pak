package ir.payampak.app.util;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.NonNull;

import java.util.ArrayList;
import java.util.List;

import ir.payampak.app.BuildConfig;
import ir.payampak.app.R;

/** Version history shown in the update dialog and on the About screen. */
public final class Changelog {

    public static final class Version {
        public final int code;
        public final String name;
        public final int itemsRes;

        Version(int code, String name, int itemsRes) {
            this.code = code;
            this.name = name;
            this.itemsRes = itemsRes;
        }
    }

    private static final String PREFS = "setup";
    private static final String KEY_SEEN_VERSION = "seen_version_code";

    private Changelog() {
    }

    /** All versions from newest to oldest. */
    public static List<Version> versions() {
        List<Version> list = new ArrayList<>();
        list.add(new Version(18, "1.17", R.array.changelog_1_17));
        list.add(new Version(17, "1.16", R.array.changelog_1_16));
        list.add(new Version(16, "1.15", R.array.changelog_1_15));
        list.add(new Version(15, "1.14", R.array.changelog_1_14));
        list.add(new Version(14, "1.13", R.array.changelog_1_13));
        list.add(new Version(13, "1.12", R.array.changelog_1_12));
        list.add(new Version(12, "1.11", R.array.changelog_1_11));
        list.add(new Version(11, "1.10", R.array.changelog_1_10));
        list.add(new Version(10, "1.9", R.array.changelog_1_9));
        list.add(new Version(9, "1.8", R.array.changelog_1_8));
        list.add(new Version(8, "1.7", R.array.changelog_1_7));
        list.add(new Version(7, "1.6", R.array.changelog_1_6));
        list.add(new Version(6, "1.5", R.array.changelog_1_5));
        list.add(new Version(5, "1.4", R.array.changelog_1_4));
        list.add(new Version(4, "1.3", R.array.changelog_1_3));
        list.add(new Version(3, "1.2", R.array.changelog_1_2));
        list.add(new Version(2, "1.1", R.array.changelog_1_1));
        list.add(new Version(1, "1.0", R.array.changelog_1_0));
        return list;
    }

    public static String[] items(Context context, Version version) {
        return context.getResources().getStringArray(version.itemsRes);
    }

    /** True when this version has not been shown to the user yet. */
    public static boolean shouldShowUpdate(Context context) {
        int seen = prefs(context).getInt(KEY_SEEN_VERSION, 0);
        return seen != BuildConfig.VERSION_CODE;
    }

    public static void markShown(Context context) {
        prefs(context).edit().putInt(KEY_SEEN_VERSION, BuildConfig.VERSION_CODE).apply();
    }

    /**
     * Versions to show in the update dialog: only the current version on a
     * fresh install, otherwise every version newer than the last seen one.
     */
    public static List<Version> versionsSince(Context context) {
        int seen = prefs(context).getInt(KEY_SEEN_VERSION, 0);
        List<Version> result = new ArrayList<>();
        for (Version version : versions()) {
            if (version.code > BuildConfig.VERSION_CODE) {
                continue;
            }
            if (seen == 0) {
                if (version.code == BuildConfig.VERSION_CODE) {
                    result.add(version);
                }
            } else if (version.code > seen) {
                result.add(version);
            }
        }
        return result;
    }

    /** Plain text list of changes for the update dialog. */
    @NonNull
    public static String updateText(Context context, List<Version> versions) {
        StringBuilder out = new StringBuilder();
        boolean many = versions.size() > 1;
        for (int i = 0; i < versions.size(); i++) {
            Version version = versions.get(i);
            if (many) {
                if (i > 0) {
                    out.append('\n');
                }
                out.append(context.getString(R.string.changelog_version_header,
                        Formatters.fa(version.name))).append('\n');
            }
            for (String item : items(context, version)) {
                out.append("• ").append(item).append('\n');
            }
        }
        return out.toString().trim();
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }
}
