package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

/** Distinguish a tap, a cancelled hold and a completed pull on the first row. */
final class FeedExposure {
    static final long HOLD_MS=900;
    static boolean tap(long held){return held>=0 && held<400;}
    static float progress(long held){return Math.min(1f,Math.max(0,held-120)/(float)(HOLD_MS-120));}
}
