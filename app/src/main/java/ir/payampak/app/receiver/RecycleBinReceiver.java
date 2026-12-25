package ir.payampak.app.receiver;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.util.Log;

import ir.payampak.app.PayamPakApp;
import ir.payampak.app.data.RecycleBin;

/** Runs when a recycle bin entry reaches the end of its ten minutes. */
public class RecycleBinReceiver extends BroadcastReceiver {

    private static final String TAG = "PayamPak";

    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null || !RecycleBin.ACTION_PURGE.equals(intent.getAction())) {
            return;
        }
        final Context app = context.getApplicationContext();
        final PendingResult pending = goAsync();
        ((PayamPakApp) app).executor().execute(() -> {
            try {
                RecycleBin.purgeExpired(app);
            } catch (Exception e) {
                Log.w(TAG, "Recycle bin purge failed", e);
            } finally {
                pending.finish();
            }
        });
    }
}
