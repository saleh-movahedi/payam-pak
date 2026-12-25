package ir.payampak.app.data;

/** A deleted SMS kept in memory only, so the user can undo the deletion. */
public final class DeletedSms {

    public final String address;
    public final String body;
    public final long date;
    public final long dateSent;
    public final int read;
    public final int type;

    public DeletedSms(String address, String body, long date, long dateSent, int read, int type) {
        this.address = address == null ? "" : address;
        this.body = body == null ? "" : body;
        this.date = date;
        this.dateSent = dateSent;
        this.read = read;
        this.type = type;
    }
}
