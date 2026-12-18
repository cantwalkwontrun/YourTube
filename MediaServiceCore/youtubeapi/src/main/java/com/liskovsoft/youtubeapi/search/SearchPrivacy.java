package com.liskovsoft.youtubeapi.search;

/** Keep background queries anonymous until the app's search preferences have loaded. */
public final class SearchPrivacy {
    private static volatile boolean historyEnabled;
    private static volatile boolean popularEnabled;

    private SearchPrivacy() {}

    public static void configure(boolean history, boolean popular) {
        historyEnabled = history;
        popularEnabled = popular;
    }

    public static boolean historyEnabled() {
        return historyEnabled;
    }

    public static boolean allowSuggestions(String query) {
        return historyEnabled && (popularEnabled || (query != null && !query.trim().isEmpty()));
    }
}
