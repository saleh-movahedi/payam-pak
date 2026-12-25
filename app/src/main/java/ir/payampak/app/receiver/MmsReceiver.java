package ir.payampak.app.receiver;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.provider.Telephony;
import android.util.Log;

/**
 * Declared because Android requires a WAP push receiver to hold the default
 * SMS role. MMS content is not supported by this lightweight app.
 */
public class MmsReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent != null
                && Telephony.Sms.Intents.WAP_PUSH_DELIVER_ACTION.equals(intent.getAction())) {
            Log.d("PayamPak", "Incoming MMS ignored: MMS is not supported");
        }
    }
}
