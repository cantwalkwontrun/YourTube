package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import org.junit.Test;
import static org.junit.Assert.*;

public class FeedExposureTest {
    @Test public void refreshRequiresThirtySecondsOfActualHomeTime() {
        FeedExposure e=new FeedExposure();
        assertEquals(30000,e.update(100000,true));
        assertEquals(10000,e.update(120000,false));
        assertEquals(10000,e.update(190000,true));
        assertEquals(1,e.update(199999,true));
        assertEquals(0,e.update(200000,true));
        assertEquals(0,e.update(250000,true));
        e.reset();
        assertEquals(30000,e.update(260000,true));
    }
}
