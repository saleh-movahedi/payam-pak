package ir.payampak.app.data;

import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.provider.ContactsContract;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import ir.payampak.app.util.PhoneNumbers;

/** Reads phone contacts for search and name lookup. Requires READ_CONTACTS. */
public final class ContactsRepository {

    public static final class Contact {
        public final String name;
        public final String number;
        public final String normalized;

        public Contact(String name, String number, String normalized) {
            this.name = name == null ? "" : name;
            this.number = number == null ? "" : number;
            this.normalized = normalized == null ? "" : normalized;
        }

        public String displayName() {
            return name.isEmpty() ? number : name;
        }
    }

    private final Context context;

    public ContactsRepository(Context context) {
        this.context = context.getApplicationContext();
    }

    /** Loads every phone contact, sorted by name. Duplicate numbers are skipped. */
    public List<Contact> loadAll() {
        List<Contact> contacts = new ArrayList<>();
        String[] projection = {
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                ContactsContract.CommonDataKinds.Phone.NUMBER
        };
        Cursor cursor = context.getContentResolver().query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                projection,
                ContactsContract.CommonDataKinds.Phone.NUMBER + " IS NOT NULL",
                null,
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " COLLATE NOCASE ASC");
        if (cursor == null) {
            return contacts;
        }
        Set<String> seen = new HashSet<>();
        try {
            int nameColumn = cursor.getColumnIndexOrThrow(
                    ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME);
            int numberColumn = cursor.getColumnIndexOrThrow(
                    ContactsContract.CommonDataKinds.Phone.NUMBER);
            while (cursor.moveToNext()) {
                String name = cursor.isNull(nameColumn) ? "" : cursor.getString(nameColumn);
                String number = cursor.isNull(numberColumn) ? "" : cursor.getString(numberColumn);
                String normalized = PhoneNumbers.normalize(number);
                if (normalized.isEmpty()) {
                    continue;
                }
                if (!seen.add(name + "|" + normalized)) {
                    continue;
                }
                contacts.add(new Contact(name, number, normalized));
            }
        } finally {
            cursor.close();
        }
        return contacts;
    }

    /** Returns the saved contact name for this number, or an empty string. */
    public String lookupDisplayName(String address) {
        if (address == null || address.trim().isEmpty()) {
            return "";
        }
        Uri uri = Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI,
                Uri.encode(address.trim()));
        Cursor cursor = context.getContentResolver().query(uri,
                new String[]{ContactsContract.PhoneLookup.DISPLAY_NAME}, null, null, null);
        if (cursor == null) {
            return "";
        }
        try {
            if (cursor.moveToFirst() && !cursor.isNull(0)) {
                String name = cursor.getString(0);
                return name == null ? "" : name;
            }
            return "";
        } finally {
            cursor.close();
        }
    }
}
