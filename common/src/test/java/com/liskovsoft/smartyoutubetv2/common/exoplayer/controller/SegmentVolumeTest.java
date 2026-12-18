package com.liskovsoft.smartyoutubetv2.common.exoplayer.controller;

import org.junit.Test;
import static org.junit.Assert.assertEquals;

public class SegmentVolumeTest {
    @Test public void changingVolumeWhileMutedOnlyAffectsOutputAfterwards() {
        SegmentVolume volume = new SegmentVolume();
        volume.reset(.8f);
        volume.setMuted(true);
        volume.setGain(volume.gain() - .1f);
        assertEquals(0f, volume.output(), 0f);
        volume.setMuted(false);
        assertEquals(.7f, volume.output(), .0001f);
        volume.setMuted(true);
        volume.setGain(0f);
        volume.setMuted(false);
        assertEquals(0f, volume.output(), 0f);
    }

    @Test public void replacementEngineNeverInheritsASegmentMute() {
        SegmentVolume volume = new SegmentVolume();
        volume.setMuted(true);
        volume.reset(.4f);
        assertEquals(.4f, volume.output(), 0f);
    }
}
