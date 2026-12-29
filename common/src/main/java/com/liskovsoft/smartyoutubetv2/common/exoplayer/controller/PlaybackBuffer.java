package com.liskovsoft.smartyoutubetv2.common.exoplayer.controller;

import com.google.android.exoplayer2.DefaultLoadControl;
import com.google.android.exoplayer2.Player;

/** Measures playable media against the load control's target, independently of download size. */
final class PlaybackBuffer {
    private int previousState = Player.STATE_IDLE;
    private boolean rebuffering;

    void reset() {
        previousState = Player.STATE_IDLE;
        rebuffering = false;
    }

    void stateChanged(boolean playWhenReady, int state) {
        // Like ExoPlayer, a pause during a stall resets the resume target to startup.
        if (!playWhenReady || state != previousState) {
            rebuffering = playWhenReady && state == Player.STATE_BUFFERING && previousState == Player.STATE_READY;
        }
        previousState = state;
    }

    // Unknown until data arrives. Decoder preparation and network waits have no fixed duration.
    int percent(long bufferedMs, float speed, long durationMs, long positionMs) {
        if (bufferedMs <= 0 || !(speed > 0) || Float.isInfinite(speed)) return -1;
        int targetMs = rebuffering ? DefaultLoadControl.DEFAULT_BUFFER_FOR_PLAYBACK_AFTER_REBUFFER_MS
                : DefaultLoadControl.DEFAULT_BUFFER_FOR_PLAYBACK_MS;
        double required = targetMs * (double) speed;
        if (durationMs > positionMs && positionMs >= 0) required = Math.min(required, durationMs - positionMs);
        return (int) Math.min(100, bufferedMs * 100.0 / required);
    }
}
