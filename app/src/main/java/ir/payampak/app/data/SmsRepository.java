package ir.payampak.app.data;

import android.content.ContentResolver;
import android.content.ContentUris;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.provider.Telephony;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import ir.payampak.app.util.PhoneNumbers;

/**
 * All reads and writes to the SMS provider. Writes work only while this app
 * holds the default SMS role.
 */
public final class SmsRepository {

    private static final Uri SMS_URI = Telephony.Sms.CONTENT_URI;
    private final Context context;
    private final ContentResolver resolver;

    public SmsRepository(Context context) {
        this.context = context.getApplicationContext();
        this.resolver = this.context.getContentResolver();
    }

    /** Loads inbox messages, newest first. The BODY column is not requested. */
    public List<SmsItem> loadInbox() {
        List<SmsItem> items = new ArrayList<>();
        String[] projection = {
                Telephony.Sms._ID,
                Telephony.Sms.ADDRESS,
                Telephony.Sms.DATE,
                Telephony.Sms.READ
        };
        String selection = Telephony.Sms.TYPE + " = ?";
        String[] args = {String.valueOf(Telephony.Sms.MESSAGE_TYPE_INBOX)};
        Cursor cursor = resolver.query(SMS_URI, projection, selection, args,
                Telephony.Sms.DATE + " DESC");
        if (cursor == null) {
            return items;
        }
        try {
            int idColumn = cursor.getColumnIndexOrThrow(Telephony.Sms._ID);
            int addressColumn = cursor.getColumnIndexOrThrow(Telephony.Sms.ADDRESS);
            int dateColumn = cursor.getColumnIndexOrThrow(Telephony.Sms.DATE);
            int readColumn = cursor.getColumnIndexOrThrow(Telephony.Sms.READ);
            while (cursor.moveToNext()) {
                long id = cursor.getLong(idColumn);
                String address = cursor.isNull(addressColumn) ? "" : cursor.getString(addressColumn);
                long date = cursor.isNull(dateColumn) ? 0L : cursor.getLong(dateColumn);
                boolean read = !cursor.isNull(readColumn) && cursor.getInt(readColumn) != 0;
                items.add(new SmsItem(id, address, date, read));
            }
        } finally {
            cursor.close();
        }
        return items;
    }

    /**
     * Deletes one SMS and returns its old fields. The body is read only here,
     * so it stays in memory for a possible undo.
     */
    public DeletedSms deleteById(long id) {
        DeletedSms deleted = null;
        String[] projection = {
                Telephony.Sms.ADDRESS,
                Telephony.Sms.BODY,
                Telephony.Sms.DATE,
                Telephony.Sms.DATE_SENT,
                Telephony.Sms.READ,
                Telephony.Sms.TYPE
        };
        String[] args = {String.valueOf(id)};
        Cursor cursor = resolver.query(SMS_URI, projection, Telephony.Sms._ID + " = ?", args, null);
        if (cursor != null) {
            try {
                if (cursor.moveToFirst()) {
                    String address = cursor.isNull(0) ? "" : cursor.getString(0);
                    String body = cursor.isNull(1) ? "" : cursor.getString(1);
                    long date = cursor.isNull(2) ? 0L : cursor.getLong(2);
                    long dateSent = cursor.isNull(3) ? 0L : cursor.getLong(3);
                    int read = cursor.isNull(4) ? 0 : cursor.getInt(4);
                    int type = cursor.isNull(5) ? Telephony.Sms.MESSAGE_TYPE_INBOX : cursor.getInt(5);
                    deleted = new DeletedSms(address, body, date, dateSent, read, type);
                }
            } finally {
                cursor.close();
            }
        }
        Uri deleteUri = ContentUris.withAppendedId(SMS_URI, id);
        int rows = resolver.delete(deleteUri, null, null);
        return rows > 0 ? deleted : null;
    }

    /** Returns one inbox SMS without its body, or null when it is missing. */
    public SmsItem findById(long id) {
        String[] projection = {
                Telephony.Sms._ID,
                Telephony.Sms.ADDRESS,
                Telephony.Sms.DATE,
                Telephony.Sms.READ
        };
        Cursor cursor = resolver.query(SMS_URI, projection,
                Telephony.Sms._ID + " = ?", new String[]{String.valueOf(id)}, null);
        if (cursor == null) {
            return null;
        }
        try {
            if (!cursor.moveToFirst()) {
                return null;
            }
            String address = cursor.isNull(1) ? "" : cursor.getString(1);
            long date = cursor.isNull(2) ? 0L : cursor.getLong(2);
            boolean read = !cursor.isNull(3) && cursor.getInt(3) != 0;
            return new SmsItem(id, address, date, read);
        } finally {
            cursor.close();
        }
    }

    /** Returns the body of one SMS row, or an empty string when it is missing. */
    public String getBody(long id) {
        Cursor cursor = resolver.query(SMS_URI, new String[]{Telephony.Sms.BODY},
                Telephony.Sms._ID + " = ?", new String[]{String.valueOf(id)}, null);
        if (cursor == null) {
            return "";
        }
        try {
            if (cursor.moveToFirst() && !cursor.isNull(0)) {
                return cursor.getString(0);
            }
            return "";
        } finally {
            cursor.close();
        }
    }

    /** Returns true when an SMS row with this id still exists. */
    public boolean exists(long id) {
        Cursor cursor = resolver.query(SMS_URI, new String[]{Telephony.Sms._ID},
                Telephony.Sms._ID + " = ?", new String[]{String.valueOf(id)}, null);
        if (cursor == null) {
            return false;
        }
        try {
            return cursor.moveToFirst();
        } finally {
            cursor.close();
        }
    }

    /** Puts a deleted SMS back into the provider. Returns null on failure. */
    public Uri restore(DeletedSms sms) {
        ContentValues values = new ContentValues();
        values.put(Telephony.Sms.ADDRESS, sms.address);
        values.put(Telephony.Sms.BODY, sms.body);
        values.put(Telephony.Sms.DATE, sms.date);
        values.put(Telephony.Sms.DATE_SENT, sms.dateSent);
        values.put(Telephony.Sms.READ, sms.read);
        values.put(Telephony.Sms.SEEN, sms.read != 0 ? 1 : 0);
        values.put(Telephony.Sms.TYPE, sms.type);
        return resolver.insert(SMS_URI, values);
    }

    public int markRead(long id) {
        ContentValues values = new ContentValues();
        values.put(Telephony.Sms.READ, 1);
        values.put(Telephony.Sms.SEEN, 1);
        Uri updateUri = ContentUris.withAppendedId(SMS_URI, id);
        return resolver.update(updateUri, values, null, null);
    }

    /** Deletes every read inbox SMS outside the archive and returns them for the recycle bin. */
    public List<DeletedSms> deleteAllRead(Set<Long> excludeIds) {
        return deleteMatching(Telephony.Sms.TYPE + " = ? AND " + Telephony.Sms.READ + " = 1",
                new String[]{String.valueOf(Telephony.Sms.MESSAGE_TYPE_INBOX)}, excludeIds);
    }

    /** Deletes every inbox SMS outside the archive and returns them for the recycle bin. */
    public List<DeletedSms> deleteAllInbox(Set<Long> excludeIds) {
        return deleteMatching(Telephony.Sms.TYPE + " = ?",
                new String[]{String.valueOf(Telephony.Sms.MESSAGE_TYPE_INBOX)}, excludeIds);
    }

    private List<DeletedSms> deleteMatching(String selection, String[] args, Set<Long> excludeIds) {
        List<Long> ids = new ArrayList<>();
        Cursor cursor = resolver.query(SMS_URI,
                new String[]{Telephony.Sms._ID}, selection, args, null);
        if (cursor != null) {
            try {
                while (cursor.moveToNext()) {
                    ids.add(cursor.getLong(0));
                }
            } finally {
                cursor.close();
            }
        }
        List<DeletedSms> deleted = new ArrayList<>();
        for (long id : ids) {
            if (excludeIds != null && excludeIds.contains(id)) {
                continue;
            }
            DeletedSms sms = deleteById(id);
            if (sms != null) {
                deleted.add(sms);
            }
        }
        return deleted;
    }

    /** Stores a new incoming SMS as unread. Returns -1 when the insert fails. */
    public long insertInbox(String address, String body, long dateSent) {
        long now = System.currentTimeMillis();
        ContentValues values = new ContentValues();
        values.put(Telephony.Sms.ADDRESS, address == null ? "" : address);
        values.put(Telephony.Sms.BODY, body == null ? "" : body);
        values.put(Telephony.Sms.DATE, now);
        values.put(Telephony.Sms.DATE_SENT, dateSent > 0 ? dateSent : now);
        values.put(Telephony.Sms.READ, 0);
        values.put(Telephony.Sms.SEEN, 0);
        values.put(Telephony.Sms.TYPE, Telephony.Sms.MESSAGE_TYPE_INBOX);
        Uri uri = resolver.insert(SMS_URI, values);
        if (uri == null) {
            return -1L;
        }
        try {
            return ContentUris.parseId(uri);
        } catch (NumberFormatException e) {
            return -1L;
        }
    }

    /** Saves a sent SMS in the provider's sent folder. */
    public void insertSent(String address, String body) {
        long now = System.currentTimeMillis();
        ContentValues values = new ContentValues();
        values.put(Telephony.Sms.ADDRESS, address);
        values.put(Telephony.Sms.BODY, body);
        values.put(Telephony.Sms.DATE, now);
        values.put(Telephony.Sms.DATE_SENT, now);
        values.put(Telephony.Sms.READ, 1);
        values.put(Telephony.Sms.SEEN, 1);
        values.put(Telephony.Sms.TYPE, Telephony.Sms.MESSAGE_TYPE_SENT);
        resolver.insert(SMS_URI, values);
    }

    /**
     * Loads every message (incoming and outgoing) exchanged with this number,
     * oldest first. All stored spellings of the number are matched.
     */
    public List<SmsMessage> loadConversation(String address) {
        List<SmsMessage> messages = new ArrayList<>();
        String[] variants = PhoneNumbers.variants(address);
        if (variants.length == 0) {
            return messages;
        }
        StringBuilder placeholders = new StringBuilder();
        for (int i = 0; i < variants.length; i++) {
            if (i > 0) {
                placeholders.append(',');
            }
            placeholders.append('?');
        }
        String selection = Telephony.Sms.ADDRESS + " IN (" + placeholders + ")";
        String[] projection = {
                Telephony.Sms._ID,
                Telephony.Sms.ADDRESS,
                Telephony.Sms.BODY,
                Telephony.Sms.DATE,
                Telephony.Sms.TYPE
        };
        Cursor cursor = resolver.query(SMS_URI, projection, selection, variants,
                Telephony.Sms.DATE + " ASC");
        if (cursor == null) {
            return messages;
        }
        try {
            int idColumn = cursor.getColumnIndexOrThrow(Telephony.Sms._ID);
            int addressColumn = cursor.getColumnIndexOrThrow(Telephony.Sms.ADDRESS);
            int bodyColumn = cursor.getColumnIndexOrThrow(Telephony.Sms.BODY);
            int dateColumn = cursor.getColumnIndexOrThrow(Telephony.Sms.DATE);
            int typeColumn = cursor.getColumnIndexOrThrow(Telephony.Sms.TYPE);
            while (cursor.moveToNext()) {
                long id = cursor.getLong(idColumn);
                String rowAddress = cursor.isNull(addressColumn)
                        ? "" : cursor.getString(addressColumn);
                String body = cursor.isNull(bodyColumn) ? "" : cursor.getString(bodyColumn);
                long date = cursor.isNull(dateColumn) ? 0L : cursor.getLong(dateColumn);
                int type = cursor.isNull(typeColumn)
                        ? Telephony.Sms.MESSAGE_TYPE_INBOX : cursor.getInt(typeColumn);
                boolean incoming = type == Telephony.Sms.MESSAGE_TYPE_INBOX;
                messages.add(new SmsMessage(id, rowAddress, body, date, incoming));
            }
        } finally {
            cursor.close();
        }
        return messages;
    }
}
