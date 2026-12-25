package ir.payampak.app.util;

import android.content.Context;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

import ir.payampak.app.R;

public final class Formatters {

    public static final Locale FA_LOCALE = Locale.forLanguageTag("fa-IR");
    private static final char[] FA_DIGITS = {
            '۰', '۱', '۲', '۳', '۴', '۵', '۶', '۷', '۸', '۹'
    };
    private static final DateTimeFormatter TIME_FORMAT =
            DateTimeFormatter.ofPattern("HH:mm", FA_LOCALE);
    private static final DateTimeFormatter DATE_NO_YEAR =
            DateTimeFormatter.ofPattern("d MMMM", FA_LOCALE);
    private static final DateTimeFormatter DATE_WITH_YEAR =
            DateTimeFormatter.ofPattern("d MMMM yyyy", FA_LOCALE);
    private static final DateTimeFormatter NUMERIC_DATE_TIME =
            DateTimeFormatter.ofPattern("yyyy/MM/dd HH:mm:ss", Locale.US);

    private Formatters() {
    }

    /** Converts Latin digits in a string to Persian digits. */
    public static String fa(String text) {
        if (text == null) {
            return "";
        }
        StringBuilder out = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c >= '0' && c <= '9') {
                out.append(FA_DIGITS[c - '0']);
            } else {
                out.append(c);
            }
        }
        return out.toString();
    }

    public static String fa(long number) {
        return fa(Long.toString(number));
    }

    /**
     * Formats a phone number for display and converts its digits to Persian.
     * Returns an empty string when the address is missing.
     */
    public static String phone(String raw) {
        if (raw == null) {
            return "";
        }
        String value = raw.trim();
        if (value.isEmpty()) {
            return "";
        }
        String compact = value.replaceAll("[\\s\\-()]", "");
        if (compact.matches("\\+?[0-9]+")) {
            String number;
            if (compact.startsWith("+98")) {
                number = "0" + compact.substring(3);
            } else if (compact.startsWith("0098")) {
                number = "0" + compact.substring(4);
            } else if (compact.startsWith("98") && compact.length() == 12) {
                number = "0" + compact.substring(2);
            } else {
                number = compact;
            }
            if (number.matches("0\\d{10}")) {
                number = number.substring(0, 4) + " " + number.substring(4, 7) + " "
                        + number.substring(7);
            }
            return fa(number);
        }
        return fa(value);
    }

    /** Returns one character for the avatar circle. */
    public static String initial(String displayPhone) {
        if (displayPhone == null) {
            return "؟";
        }
        String value = displayPhone.trim().replaceFirst("^\\+", "");
        if (value.isEmpty()) {
            return "؟";
        }
        char c = value.charAt(0);
        if (Character.isLetter(c)) {
            return String.valueOf(Character.toUpperCase(c));
        }
        return String.valueOf(c);
    }

    /** Numeric date in left-to-right order: year, month, day, hour, minute, second. */
    public static String numericDateTime(long millis) {
        ZonedDateTime zdt = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault());
        return fa(NUMERIC_DATE_TIME.format(zdt));
    }

    public static String dateTime(Context context, long millis) {
        ZoneId zone = ZoneId.systemDefault();
        ZonedDateTime zdt = Instant.ofEpochMilli(millis).atZone(zone);
        LocalDate date = zdt.toLocalDate();
        LocalDate today = LocalDate.now(zone);
        if (date.equals(today)) {
            return context.getString(R.string.today_time, fa(zdt.format(TIME_FORMAT)));
        }
        if (date.equals(today.minusDays(1))) {
            return context.getString(R.string.yesterday_time, fa(zdt.format(TIME_FORMAT)));
        }
        DateTimeFormatter formatter =
                date.getYear() == today.getYear() ? DATE_NO_YEAR : DATE_WITH_YEAR;
        return fa(formatter.format(zdt));
    }
}
