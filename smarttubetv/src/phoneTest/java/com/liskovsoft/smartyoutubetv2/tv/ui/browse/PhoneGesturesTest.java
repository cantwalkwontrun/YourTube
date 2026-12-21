package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Application;
import android.view.ViewConfiguration;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28,application=Application.class)
public class PhoneGesturesTest {
    @Test public void burstsSeekFromLastRequestedTarget(){
        long first=PhoneGestures.seek(1000,1,10,30000);
        long second=PhoneGestures.seek(first,1,10,30000);
        assertEquals(21000L,second);
        assertEquals(30000L,PhoneGestures.seek(second,1,10,30000));
        assertEquals(0L,PhoneGestures.seek(second,-1,30,30000));
    }
    @Test public void changingSidesOrTimeoutEndsBurst(){
        long start=3000L;
        long end=start+ViewConfiguration.getDoubleTapTimeout();
        assertTrue(PhoneGestures.continues(start,end,1,1));
        assertFalse(PhoneGestures.continues(start,end,-1,1));
        assertFalse(PhoneGestures.continues(start,end+1,-1,-1));
        assertFalse(PhoneGestures.continues(-1,0,-1,-1));
    }
    @Test public void brightnessHasFloorAndVolumeCanMute(){
        assertEquals(.04f,PhoneGestures.level(.2f,-.5f,.04f),.001f);
        assertEquals(0f,PhoneGestures.level(.2f,-.5f,0f),.001f);
        assertEquals(1f,PhoneGestures.level(.7f,.6f,.04f),.001f);
        assertEquals(.5f,PhoneGestures.level(.5f,0f,.04f),.001f);
    }
}