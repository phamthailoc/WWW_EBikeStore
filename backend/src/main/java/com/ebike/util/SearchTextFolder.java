package com.ebike.util;

import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Folds free text for the catalogue search: lower case (Locale.ROOT), accents removed, {@code đ} written as {@code d}. The same
 * function builds {@code products.search_text} and the query a shopper types, so "xe dien" finds "Xe điện".
 */
public final class SearchTextFolder {

    private static final Pattern COMBINING_MARKS = Pattern.compile("\\p{M}+");

    private SearchTextFolder() {
    }

    public static String fold(String text) {
        if (text == null) {
            return "";
        }
        String lower = text.toLowerCase(Locale.ROOT).replace('đ', 'd');
        return COMBINING_MARKS.matcher(Normalizer.normalize(lower, Normalizer.Form.NFD)).replaceAll("");
    }

    /** Escapes the LIKE wildcards of a folded text with {@code escape}, so "%" and "_" typed by a shopper are literal. */
    public static String escapeLike(String text, char escape) {
        StringBuilder out = new StringBuilder(text.length() + 8);
        for (char c : text.toCharArray()) {
            if (c == '%' || c == '_' || c == escape) {
                out.append(escape);
            }
            out.append(c);
        }
        return out.toString();
    }
}
