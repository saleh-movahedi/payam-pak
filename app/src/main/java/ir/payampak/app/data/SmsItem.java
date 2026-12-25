package ir.payampak.app.data;

import java.util.Objects;

/** One inbox SMS. The message body is never loaded for the list. */
public final class SmsItem {

    public final long id;
    public final String address;
    public final long date;
    public final boolean read;

    public SmsItem(long id, String address, long date, boolean read) {
        this.id = id;
        this.address = address == null ? "" : address;
        this.date = date;
        this.read = read;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof SmsItem)) {
            return false;
        }
        SmsItem that = (SmsItem) other;
        return id == that.id
                && date == that.date
                && read == that.read
                && Objects.equals(address, that.address);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id, address, date, read);
    }
}
