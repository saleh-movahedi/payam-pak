package ir.payampak.app.ui;

import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;

import com.google.android.material.appbar.MaterialToolbar;

import java.util.List;

import ir.payampak.app.BuildConfig;
import ir.payampak.app.R;
import ir.payampak.app.util.Changelog;
import ir.payampak.app.util.Formatters;

/** About screen with the release notes of every version. */
public class AboutActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        setContentView(R.layout.activity_about);

        View root = findViewById(R.id.aboutRoot);
        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        TextView versionView = findViewById(R.id.appVersion);
        LinearLayout container = findViewById(R.id.changelogContainer);

        ViewCompat.setOnApplyWindowInsetsListener(root, (view, insets) -> {
            Insets bars = insets.getInsets(
                    WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return insets;
        });

        toolbar.setNavigationOnClickListener(v -> finish());
        versionView.setText(getString(R.string.about_version, Formatters.fa(BuildConfig.VERSION_NAME)));

        List<Changelog.Version> versions = Changelog.versions();
        for (int i = 0; i < versions.size(); i++) {
            Changelog.Version version = versions.get(i);
            if (i > 0) {
                View divider = new View(this);
                LinearLayout.LayoutParams dividerParams = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, Math.max(1,
                        (int) getResources().getDisplayMetrics().density));
                dividerParams.topMargin = dp(16);
                dividerParams.bottomMargin = dp(16);
                divider.setLayoutParams(dividerParams);
                divider.setBackgroundColor(themeColor(com.google.android.material.R.attr.colorOutlineVariant));
                container.addView(divider);
            }

            TextView header = new TextView(this);
            header.setText(getString(R.string.changelog_version_header,
                    Formatters.fa(version.name)));
            header.setTextColor(themeColor(com.google.android.material.R.attr.colorPrimary));
            header.setTextSize(16f);
            header.setTypeface(header.getTypeface(), android.graphics.Typeface.BOLD);
            container.addView(header);

            StringBuilder body = new StringBuilder();
            for (String item : Changelog.items(this, version)) {
                if (body.length() > 0) {
                    body.append('\n');
                }
                body.append("• ").append(item);
            }
            TextView itemsView = new TextView(this);
            itemsView.setText(body.toString());
            itemsView.setTextColor(themeColor(com.google.android.material.R.attr.colorOnSurface));
            itemsView.setTextSize(14f);
            itemsView.setLineSpacing(dp(4), 1f);
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT);
            params.topMargin = dp(6);
            itemsView.setLayoutParams(params);
            container.addView(itemsView);
        }
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private int themeColor(int attr) {
        android.util.TypedValue value = new android.util.TypedValue();
        if (!getTheme().resolveAttribute(attr, value, true)) {
            return 0xFF000000;
        }
        if (value.type >= android.util.TypedValue.TYPE_FIRST_COLOR_INT
                && value.type <= android.util.TypedValue.TYPE_LAST_COLOR_INT) {
            return value.data;
        }
        if (value.resourceId != 0) {
            return getColor(value.resourceId);
        }
        return 0xFF000000;
    }
}
