package com.plantswap.article.service;

import java.text.Normalizer;
import java.util.Locale;
import java.util.Map;

/**
 * EC29: URL slugs from Bangla or English text. Bangla is transliterated letter by letter to plain
 * Latin (গোলাপের যত্ন → golaper-jotn); Latin accents are dropped. Empty result → caller falls back.
 * ponytail: phonetic, not a standard romanisation; good enough for URLs, swap for ICU4J if it matters.
 */
public final class Slugs {

    static final int MAX_LENGTH = 80;

    private static final char HASANTA = '্';
    private static final char NUKTA = '়';

    private static final Map<Character, String> CONSONANTS = Map.ofEntries(
            Map.entry('ক', "k"), Map.entry('খ', "kh"), Map.entry('গ', "g"), Map.entry('ঘ', "gh"),
            Map.entry('ঙ', "ng"), Map.entry('চ', "ch"), Map.entry('ছ', "chh"), Map.entry('জ', "j"),
            Map.entry('ঝ', "jh"), Map.entry('ঞ', "n"), Map.entry('ট', "t"), Map.entry('ঠ', "th"),
            Map.entry('ড', "d"), Map.entry('ঢ', "dh"), Map.entry('ণ', "n"), Map.entry('ত', "t"),
            Map.entry('থ', "th"), Map.entry('দ', "d"), Map.entry('ধ', "dh"), Map.entry('ন', "n"),
            Map.entry('প', "p"), Map.entry('ফ', "f"), Map.entry('ব', "b"), Map.entry('ভ', "bh"),
            Map.entry('ম', "m"), Map.entry('য', "j"), Map.entry('র', "r"), Map.entry('ল', "l"),
            Map.entry('শ', "sh"), Map.entry('ষ', "sh"), Map.entry('স', "s"), Map.entry('হ', "h"),
            Map.entry('ৎ', "t"));

    /** Consonant + nukta: ড়, ঢ়, য় stay decomposed even under NFC. */
    private static final Map<Character, String> WITH_NUKTA = Map.of('ড', "r", 'ঢ', "rh", 'য', "y");

    private static final Map<Character, String> VOWELS = Map.ofEntries(
            Map.entry('অ', "o"), Map.entry('আ', "a"), Map.entry('ই', "i"), Map.entry('ঈ', "i"),
            Map.entry('উ', "u"), Map.entry('ঊ', "u"), Map.entry('ঋ', "ri"), Map.entry('এ', "e"),
            Map.entry('ঐ', "oi"), Map.entry('ও', "o"), Map.entry('ঔ', "ou"));

    private static final Map<Character, String> VOWEL_SIGNS = Map.ofEntries(
            Map.entry('া', "a"), Map.entry('ি', "i"), Map.entry('ী', "i"), Map.entry('ু', "u"),
            Map.entry('ূ', "u"), Map.entry('ৃ', "ri"), Map.entry('ে', "e"), Map.entry('ৈ', "oi"),
            Map.entry('ো', "o"), Map.entry('ৌ', "ou"));

    private static final Map<Character, String> MARKS = Map.of('ং', "ng", 'ঃ', "h", 'ঁ', "");

    private Slugs() {}

    /** Lower-case ASCII words joined by '-', at most {@link #MAX_LENGTH} chars; may be empty. */
    public static String of(String text) {
        if (text == null) return "";
        // NFC keeps ো/ৌ as one sign and splits ড়/ঢ়/য় into letter + nukta (composition exclusions).
        String bangla = transliterate(Normalizer.normalize(text, Normalizer.Form.NFC));
        String latin = Normalizer.normalize(bangla, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        String slug = latin.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-").replaceAll("^-+|-+$", "");
        if (slug.length() <= MAX_LENGTH) return slug;
        return slug.substring(0, MAX_LENGTH).replaceAll("-+[^-]*$", "").replaceAll("-+$", "");
    }

    static String transliterate(String s) {
        StringBuilder out = new StringBuilder(s.length() * 2);
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            char next = i + 1 < s.length() ? s.charAt(i + 1) : 0;
            if (CONSONANTS.containsKey(c)) {
                if (next == NUKTA && WITH_NUKTA.containsKey(c)) {
                    out.append(WITH_NUKTA.get(c));
                    i++;
                    next = i + 1 < s.length() ? s.charAt(i + 1) : 0;
                } else if (c == 'য' && i > 0 && s.charAt(i - 1) == HASANTA) {
                    out.append('y'); // য-ফলা: প্ল্যান্ট → plyant
                } else {
                    out.append(CONSONANTS.get(c));
                }
                if (inheritsVowel(next)) out.append('o');
            } else if (VOWELS.containsKey(c)) {
                out.append(VOWELS.get(c));
            } else if (VOWEL_SIGNS.containsKey(c)) {
                out.append(VOWEL_SIGNS.get(c));
            } else if (MARKS.containsKey(c)) {
                out.append(MARKS.get(c));
            } else if (c >= '০' && c <= '৯') {
                out.append((char) ('0' + (c - '০')));
            } else if (c != HASANTA && c != NUKTA && !isBangla(c)) {
                out.append(c);
            }
        }
        return out.toString();
    }

    /** The inherent vowel is spoken unless a vowel sign or hasanta follows, or the word ends (গোলাপ → golap). */
    private static boolean inheritsVowel(char next) {
        return isBangla(next) && next != HASANTA && next != NUKTA && !VOWEL_SIGNS.containsKey(next);
    }

    private static boolean isBangla(char c) {
        return c >= 'ঀ' && c <= '৿';
    }
}
