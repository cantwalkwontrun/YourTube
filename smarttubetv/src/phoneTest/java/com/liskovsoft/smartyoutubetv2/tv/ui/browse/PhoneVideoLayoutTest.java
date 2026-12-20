package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import org.junit.Test;
import static org.junit.Assert.*;

public class PhoneVideoLayoutTest {
    @Test public void restoreFromPictureInPicture(){
        assertEquals(0,PhoneScreen.videoHeight(590,332,732));
        assertEquals(84,PhoneScreen.videoHeight(2340,1080,732+264));
        assertEquals(607,PhoneScreen.videoHeight(1080,2259,732));
        assertEquals(348,PhoneScreen.videoHeight(2340,1080,732));
        assertEquals(0,PhoneScreen.videoHeight(0,0,732));
    }
}
