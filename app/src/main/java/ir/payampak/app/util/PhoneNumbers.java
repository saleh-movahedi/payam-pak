package ir.payampak.app.util;

import java.util.LinkedHashSet;

/** Helpers for comparing phone numbers that are stored in different formats. */
public final class PhoneNumbers {

    private PhoneNumbers() {
    }

    /** Converts Persian and Arabic digits to Latin digits. */
    public static String toLatinDigits(String text) {
        if (text == null) {
            return "";
        }
        StringBuilder out = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c >= '\u06F0' && c <= '\u06F9') {
                out.append((char) ('0' + (c - '\u06F0')));
            } else if (c >= '\u0660' && c <= '\u0669') {
                out.append((char) ('0' + (c - '\u0660')));
            } else {
                out.append(c);
            }
        }
        return out.toString();
    }

    /**
     * Normalizes a phone number to digits only. Iranian numbers become
     * 0xxxxxxxxxx so that +98, 0098 and 98 forms compare equal.
     */
    public static String normalize(String raw) {
        if (raw == null) {
            return "";
        }
        String value = toLatinDigits(raw).trim();
        StringBuilder digits = new StringBuilder();
        boolean plus = false;
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c == '+' && digits.length() == 0) {
                plus = true;
            } else if (c >= '0' && c <= '9') {
                digits.append(c);
            }
        }
        if (digits.length() == 0) {
            return "";
        }
        String d = digits.toString();
        if (d.startsWith("0098") && d.length() == 14) {
            return "0" + d.substring(4);
        }
        if (d.startsWith("98") && d.length() == 12) {
            return "0" + d.substring(2);
        }
        return plus ? "+" + d : d;
    }

    /** All address spellings an SMS provider row may use for this number. */
    public static String[] variants(String raw) {
        LinkedHashSet<String> set = new LinkedHashSet<>();
        if (raw != null) {
            String trimmed = raw.trim();
            if (!trimmed.isEmpty()) {
                set.add(trimmed);
            }
        }
        String norm = normalize(raw);
        if (!norm.isEmpty()) {
            set.add(norm);
            if (norm.matches("0\\d{10}")) {
                String rest = norm.substring(1);
                set.add(rest);
                set.add("+98" + rest);
                set.add("0098" + rest);
                set.add("98" + rest);
            }
        }
        return set.toArray(new String[0]);
    }

    /** True when the text looks like a phone number (digits, optional +). */
    public static boolean looksLikePhone(String raw) {
        String norm = normalize(raw);
        return norm.matches("\\+?\\d{5,15}");
    }
}
