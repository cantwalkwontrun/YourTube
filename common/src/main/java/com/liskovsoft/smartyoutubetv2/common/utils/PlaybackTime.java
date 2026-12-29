package com.liskovsoft.smartyoutubetv2.common.utils;

/** Playback timestamps use ASCII digits and keep hours even on videos longer than a day. */
public final class PlaybackTime {
    private PlaybackTime() {}

    public static String compact(long millis) {
        return format(millis, false);
    }

    public static String padded(long millis) {
        return format(millis, true);
    }

    // Progress updates and transcript rows should not need a Formatter for each timestamp.
    private static String format(long millis, boolean padMinutes) {
        long seconds = Math.max(0L, millis / 1000);
        long minutes = seconds / 60;
        StringBuilder result = new StringBuilder(8);
        if (minutes >= 60) {
            result.append(minutes / 60).append(':');
            minutes %= 60;
            padMinutes = true;
        }
        if (padMinutes && minutes < 10) result.append('0');
        result.append(minutes).append(':');
        if (seconds % 60 < 10) result.append('0');
        return result.append(seconds % 60).toString();
    }
}
