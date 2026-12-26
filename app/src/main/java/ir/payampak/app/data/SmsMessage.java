package ir.payampak.app.data;

/** One SMS in a conversation, incoming or outgoing, with its body. */
public final class SmsMessage {

    public final long id;
    public final String address;
    public final String body;
    public final long date;
    public final boolean incoming;

    public SmsMessage(long id, String address, String body, long date, boolean incoming) {
        this.id = id;
        this.address = address == null ? "" : address;
        this.body = body == null ? "" : body;
        this.date = date;
        this.incoming = incoming;
    }
}
