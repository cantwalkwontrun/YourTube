package com.liskovsoft.youtubeapi.service;

import android.os.SystemClock;
import android.util.LruCache;

/** Shared between the image loader and worker-side lookups. LruCache operations are thread-safe. */
public final class AvatarCandidates {
    private AvatarCandidates() {}

    private static final LruCache<String, Long> failures = new LruCache<>(128);
    public static LruCache<String, Long> failures() { return failures; }

    public static boolean usable(String url) {
        if (url == null || url.trim().isEmpty()) return false;
        Long until = failures.get(url);
        return until == null || until <= SystemClock.elapsedRealtime();
    }
}
