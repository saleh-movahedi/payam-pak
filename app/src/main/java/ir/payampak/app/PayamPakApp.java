package ir.payampak.app;

import android.app.Application;

import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.os.LocaleListCompat;

import com.google.android.material.color.DynamicColors;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import ir.payampak.app.data.RecycleBin;
import ir.payampak.app.util.Notifications;

public class PayamPakApp extends Application {

    private ExecutorService executor;

    @Override
    public void onCreate() {
        super.onCreate();
        // The UI is Persian, so keep layout direction, dialogs and dates in Persian.
        AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags("fa-IR"));
        // Material You colors on Android 12 and newer; the built-in palette is used below that.
        DynamicColors.applyToActivitiesIfAvailable(this);
        executor = Executors.newSingleThreadExecutor();
        Notifications.ensureChannel(this);
        // Also drops expired recycle bin entries when the alarm was missed or lost.
        executor.execute(() -> RecycleBin.purgeExpired(this));
    }

    public ExecutorService executor() {
        return executor;
    }
}
