package com.plantswap.common;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Heuristic warnings shown to authors before they submit public text. Warnings never block a save.
 * EC12: the platform is free, so prices/payment hints are flagged. EC15: phone numbers and emails.
 */
public final class TextWarnings {

    public static final String PRICE_MENTIONED = "PRICE_MENTIONED";
    public static final String CONTACT_INFO = "CONTACT_INFO";

    private static final Pattern PRICE = Pattern.compile(
            "৳|টাকা|দাম|মূল্য|বিকাশ|নগদ|\\btaka\\b|\\bprice\\b|\\bbkash\\b|\\bnagad\\b|\\brocket\\b"
                    + "|\\btk\\.?\\s*\\d|\\d\\s*(?:tk|/-)",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);

    // Separators between digits are stripped before matching, so "017-1234 5678" is caught.
    private static final Pattern PHONE = Pattern.compile("(?:\\+?88)?01[3-9]\\d{8}");
    private static final Pattern EMAIL = Pattern.compile("[\\w.+-]+@[\\w-]+\\.[\\w.-]+");

    private TextWarnings() {}

    /** Codes for every field combined; empty when the text is clean. */
    public static List<String> check(String... texts) {
        StringBuilder all = new StringBuilder();
        for (String t : texts) if (t != null) all.append(t).append('\n');
        String text = Normalize.digits(all.toString());
        List<String> codes = new ArrayList<>();
        if (PRICE.matcher(text).find()) codes.add(PRICE_MENTIONED);
        String compactDigits = text.replaceAll("(?<=\\d)[\\s.-]+(?=\\d)", "");
        if (PHONE.matcher(compactDigits).find() || EMAIL.matcher(text).find()) codes.add(CONTACT_INFO);
        return List.copyOf(codes);
    }
}
