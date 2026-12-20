package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

/** Count foreground time for one Home result set, including appended pages. */
final class FeedExposure {
    private long remaining=30_000;
    private long since=-1;

    long update(long now, boolean visible) {
        if (since>=0) remaining=Math.max(0, remaining-(now-since));
        since=visible ? now : -1;
        return remaining;
    }

    void reset() {
        remaining=30_000;
        since=-1;
    }
}
