package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import org.junit.Test;
import static org.junit.Assert.*;

public class FeedExposureTest {
    @Test public void tapCancelAndHold(){
        assertTrue(FeedExposure.tap(70));
        assertEquals(0f,FeedExposure.progress(70),0f);
        assertFalse(FeedExposure.tap(550));
        assertTrue(FeedExposure.progress(550)>0 && FeedExposure.progress(550)<1);
        assertEquals(1f,FeedExposure.progress(900),0f);
        assertEquals(1f,FeedExposure.progress(1500),0f);
    }
}
