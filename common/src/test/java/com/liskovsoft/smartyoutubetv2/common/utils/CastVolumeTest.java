package com.liskovsoft.smartyoutubetv2.common.utils;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28,manifest=Config.NONE)
public class CastVolumeTest {
    @Test public void absoluteTargetsUseNearestStepAndReportsUseActualIndex() {
        int actual=0;
        assertEquals(0,Utils.streamPercent(15,actual));
        for(int i=0;i<2;i++) {
            actual=Utils.streamIndex(15,50,0);
            assertEquals(8,actual);
            assertEquals(53,Utils.streamPercent(15,actual));
        }
        // A rejected write leaves the device at its previous index.
        assertEquals(15,Utils.streamIndex(15,100,0));
        assertEquals(53,Utils.streamPercent(15,actual));
        assertEquals(7,Utils.streamIndex(15,52,-1));
        assertEquals(9,Utils.streamIndex(15,54,1));
    }
}
