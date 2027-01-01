package com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui;

import android.graphics.Color;

/** Start and end are fractions of the video duration. Color is an Android color value. */
public class SeekBarSegment {
    public float startProgress;
    public float endProgress;
    public int color = Color.GREEN;
}
