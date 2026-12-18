package com.liskovsoft.googlecommon.common.helpers;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Only clocks are durations on a card. A bare number may be a playlist count. */
public final class VideoDurationParser {
    private static final Pattern CLOCK = Pattern.compile(
            "(\\p{Nd}{1,6}):(\\p{Nd}{2})(?::(\\p{Nd}{2}))?");
    private static final Pattern DIRECTION_MARKS = Pattern.compile(
            "[\\u061c\\u200e\\u200f\\u202a-\\u202e\\u2066-\\u2069]");

    private VideoDurationParser() {}

    public static long durationMs(String length, String badge) {
        long duration = clockMs(length);
        return duration > 0 || (length != null && length.equals(badge)) ? duration : clockMs(badge);
    }

    public static long clockMs(String text) {
        if (text == null || text.length() > 64) return -1;
        String clock = DIRECTION_MARKS.matcher(text).replaceAll("")
                .replace('\u00a0', ' ').replace('\u202f', ' ').trim()
                .replace('\uff1a', ':').replace('\u2236', ':');
        Matcher match = CLOCK.matcher(clock);
        if (!match.matches()) return -1;

        // Character.digit handles the decimal digits used in localised clocks.
        int first = number(match.group(1));
        int second = number(match.group(2));
        int third = match.group(3) != null ? number(match.group(3)) : 0;
        if (first < 0 || second < 0 || second >= 60 || third < 0 || third >= 60) return -1;
        long seconds = first * 60L + second;
        if (match.group(3) != null) seconds = seconds * 60 + third;
        return seconds > 0 ? seconds * 1000 : -1;
    }

    private static int number(String value) {
        int result = 0;
        for (int i = 0; i < value.length(); i++) {
            int digit = Character.digit(value.charAt(i), 10);
            if (digit < 0) return -1;
            result = result * 10 + digit;
        }
        return result;
    }
}
