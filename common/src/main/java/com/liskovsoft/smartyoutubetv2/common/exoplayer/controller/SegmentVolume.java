package com.liskovsoft.smartyoutubetv2.common.exoplayer.controller;

/** A segment mute affects only output. TV and phone volume steps still adjust gain. */
final class SegmentVolume {
    private float gain = 1f;
    private boolean muted;

    void reset(float gain) {
        muted = false;
        setGain(gain);
    }

    void setGain(float gain) { this.gain = Math.max(0f, Math.min(1f, gain)); }
    void setMuted(boolean muted) { this.muted = muted; }
    float gain() { return gain; }
    float output() { return muted ? 0f : gain; }
}
