package ir.payampak.app.ui;

import android.content.Context;
import android.os.Bundle;
import android.text.Selection;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.UnderlineSpan;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.ViewConfiguration;
import android.view.accessibility.AccessibilityNodeInfo;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.widget.AppCompatTextView;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Selectable message text. Runs of digits longer than four characters are
 * underlined, and a tap on one selects it so the system copy menu can be used.
 */
public class CopyableNumberTextView extends AppCompatTextView {

    private static final Pattern NUMBER =
            Pattern.compile("[0-9\\u06F0-\\u06F9\\u0660-\\u0669]+");
    private static final int MIN_NUMBER_LENGTH = 5;

    private final List<int[]> numberRanges = new ArrayList<>();
    private final int touchSlop;
    private float downX;
    private float downY;
    private boolean moved;

    public CopyableNumberTextView(Context context) {
        this(context, null);
    }

    public CopyableNumberTextView(Context context, @Nullable AttributeSet attrs) {
        this(context, attrs, android.R.attr.textViewStyle);
    }

    public CopyableNumberTextView(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();
        setTextIsSelectable(true);
    }

    /** Shows plain text and underlines each long run of digits. */
    public void setMessageText(String text) {
        numberRanges.clear();
        SpannableStringBuilder builder = new SpannableStringBuilder(text == null ? "" : text);
        Matcher matcher = NUMBER.matcher(builder);
        while (matcher.find()) {
            if (matcher.end() - matcher.start() < MIN_NUMBER_LENGTH) {
                continue;
            }
            numberRanges.add(new int[]{matcher.start(), matcher.end()});
            builder.setSpan(new UnderlineSpan(), matcher.start(), matcher.end(),
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        setText(builder);
    }

    @Override
    public boolean onTouchEvent(@NonNull MotionEvent event) {
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            downX = event.getX();
            downY = event.getY();
            moved = false;
        } else if (action == MotionEvent.ACTION_MOVE) {
            if (Math.abs(event.getX() - downX) > touchSlop
                    || Math.abs(event.getY() - downY) > touchSlop) {
                moved = true;
            }
        } else if (action == MotionEvent.ACTION_UP) {
            boolean tap = !moved;
            int offset = getOffsetForPosition(event.getX(), event.getY());
            boolean handled = super.onTouchEvent(event);
            if (tap) {
                int[] range = rangeAt(offset);
                if (range != null) {
                    selectRange(range[0], range[1]);
                    return true;
                }
            }
            return handled;
        }
        return super.onTouchEvent(event);
    }

    @Nullable
    private int[] rangeAt(int offset) {
        CharSequence text = getText();
        if (text == null || offset < 0) {
            return null;
        }
        for (int[] range : numberRanges) {
            if (offset >= range[0] && offset < range[1] && range[1] <= text.length()) {
                return range;
            }
        }
        return null;
    }

    /** Selects the range and opens the system text selection menu for copying. */
    private void selectRange(int start, int end) {
        Bundle args = new Bundle();
        args.putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT, start);
        args.putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT, end);
        if (!performAccessibilityAction(AccessibilityNodeInfo.ACTION_SET_SELECTION, args)) {
            requestFocus();
            CharSequence text = getText();
            if (text instanceof android.text.Spannable) {
                Selection.setSelection((android.text.Spannable) text, start, end);
            }
        }
        performHapticFeedback(android.view.HapticFeedbackConstants.TEXT_HANDLE_MOVE);
    }
}
