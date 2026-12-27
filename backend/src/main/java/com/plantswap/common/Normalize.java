package com.plantswap.common;

import java.util.Locale;

/** Input normalisation applied in request DTO constructors, before Bean Validation runs. */
public final class Normalize {

    private static final char BANGLA_ZERO = '০';
    private static final char BANGLA_NINE = '৯';

    private Normalize() {}

    /** EC28: Bangla digits (০-৯) to ASCII; everything else untouched. */
    public static String digits(String s) {
        if (s == null) return null;
        StringBuilder out = new StringBuilder(s.length());
        for (char c : s.toCharArray()) {
            out.append(c >= BANGLA_ZERO && c <= BANGLA_NINE ? (char) ('0' + (c - BANGLA_ZERO)) : c);
        }
        return out.toString();
    }

    /** EC42: trimmed, lower-case. The column is citext too, so case can never split an account. */
    public static String email(String s) {
        return s == null ? null : s.trim().toLowerCase(Locale.ROOT);
    }

    /** Bangladeshi mobile: Bangla digits, spaces/dashes and +88 prefix → 01XXXXXXXXX. Blank → null. */
    public static String phone(String s) {
        if (s == null) return null;
        String p = digits(s).replaceAll("[\\s-]", "");
        if (p.startsWith("+88")) p = p.substring(3);
        return p.isEmpty() ? null : p;
    }

    public static String text(String s) {
        if (s == null) return null;
        String t = s.trim();
        return t.isEmpty() ? null : t;
    }
}
