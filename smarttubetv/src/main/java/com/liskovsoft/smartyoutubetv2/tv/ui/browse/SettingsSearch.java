package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Pattern;

final class SettingsSearch {
    private static final Pattern SEPARATOR=Pattern.compile("[^\\p{L}\\p{N}.%]+");
    private static final Pattern HYPHEN=Pattern.compile("\\p{Pd}");
    private static final Pattern DECIMAL=Pattern.compile("(?<=[0-9])[,\\u066B](?=[0-9])");
    private static String fold(String text) {
        // TV keyboards can emit full-width characters and localised decimal digits.
        String normal=Normalizer.normalize(text, Normalizer.Form.NFKC).toLowerCase(Locale.ROOT);
        StringBuilder result=new StringBuilder(normal.length());
        for (int i=0;i<normal.length();i++) {
            char c=normal.charAt(i);
            int digit=Character.digit(c,10);
            if (digit>=0) result.append(digit);
            else result.append(c=='×' ? 'x' : c);
        }
        return SEPARATOR.matcher(DECIMAL.matcher(result).replaceAll(".")).replaceAll(" ").trim();
    }
    private static final String DURATIONS = durationValues();

    private static String durationValues() {
        StringBuilder values = new StringBuilder("duration minutes runtime time filter custom");
        for (int i = 1; i <= 240; i++) values.append(' ').append(i);
        return values.toString();
    }

    static String durationTerms(boolean minimum) {
        return DURATIONS + (minimum ? " minimum longer more than over above" : " maximum shorter less than under below");
    }

    static boolean matches(String query,String... fields) {
        if (query.trim().isEmpty()) return true;
        String keywords=fold(query);
        if (keywords.isEmpty()) return false;
        StringBuilder haystack=new StringBuilder();
        for (String field:fields) if (field!=null) {
            haystack.append(' ').append(field);
            // The remote keyboard may omit the hyphen in terms such as D-pad.
            if (HYPHEN.matcher(field).find()) haystack.append(' ').append(HYPHEN.matcher(field).replaceAll(""));
        }
        String terms=fold(haystack.toString());
        for (String word:keywords.split(" ")) if (!terms.contains(word)) return false;
        return true;
    }
}
