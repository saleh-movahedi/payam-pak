package ir.payampak.app.ui;

import android.content.Context;
import android.graphics.Color;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.content.ContextCompat;

import com.google.android.material.card.MaterialCardView;

import ir.payampak.app.R;
import ir.payampak.app.data.SmsMessage;
import ir.payampak.app.util.Formatters;

/** Inflates and binds one conversation bubble (incoming on start, outgoing on end). */
public final class BubbleBinder {

    private BubbleBinder() {
    }

    public static View create(Context context, ViewGroup parent) {
        return LayoutInflater.from(context).inflate(R.layout.item_conversation, parent, false);
    }

    public static void bind(View view, SmsMessage message, Context context) {
        LinearLayout row = view.findViewById(R.id.bubbleRow);
        MaterialCardView card = view.findViewById(R.id.bubbleCard);
        TextView text = view.findViewById(R.id.bubbleText);
        TextView time = view.findViewById(R.id.bubbleTime);

        row.setGravity(message.incoming ? Gravity.START : Gravity.END);
        int background = themeColor(context, message.incoming
                ? com.google.android.material.R.attr.colorSurfaceContainerHigh
                : com.google.android.material.R.attr.colorPrimaryContainer);
        int textColor = themeColor(context, message.incoming
                ? com.google.android.material.R.attr.colorOnSurface
                : com.google.android.material.R.attr.colorOnPrimaryContainer);
        int timeColor = themeColor(context, message.incoming
                ? com.google.android.material.R.attr.colorOnSurfaceVariant
                : com.google.android.material.R.attr.colorOnPrimaryContainer);

        card.setCardBackgroundColor(background);
        text.setText(TextUtils.isEmpty(message.body) ? "-" : message.body);
        text.setTextColor(textColor);
        time.setTextColor(timeColor);
        time.setText(Formatters.dateTime(context, message.date));
    }

    static int themeColor(Context context, int attr) {
        TypedValue value = new TypedValue();
        if (context.getTheme().resolveAttribute(attr, value, true)) {
            if (value.resourceId != 0) {
                return ContextCompat.getColor(context, value.resourceId);
            }
            return value.data;
        }
        return Color.GRAY;
    }
}
