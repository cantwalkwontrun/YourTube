package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Application;
import com.liskovsoft.smartyoutubetv2.common.prefs.*;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28,application=Application.class)
public class MobileResetsTest {
    @Test public void unsupportedActionsCannotResetAnything(){
        assertFalse(MobileResets.supports("Channel rules"));
        assertFalse(MobileResets.supports("Accounts and sign-in"));
        assertFalse(MobileResets.supports("Downloads"));
        assertTrue(MobileResets.supports("Player controls"));
        assertTrue(MobileResets.supports("Watch on TV"));
    }
    @Test public void homeResetPreservesOtherPagesAndUserCriteria() throws Exception {
        Application app=RuntimeEnvironment.getApplication();
        AppPrefs prefs=AppPrefs.instance(app);
        String original=prefs.getProfileData(FeedOptions.KEY);
        try{
            JSONObject sample=new JSONObject().put("channels",new JSONObject().put("a",42))
                .put("watched",false).put("views",4).put("mixes",true).put("voice",false).put("future",17);
            assertTrue(prefs.setProfileData(FeedOptions.KEY,sample.toString()));
            assertTrue(MobileResets.apply(app,"Home filters"));
            JSONObject after=new JSONObject(prefs.getProfileData(FeedOptions.KEY));
            assertFalse(after.has("watched"));assertFalse(after.has("views"));
            assertEquals(42,after.getJSONObject("channels").getInt("a"));
            assertEquals(17,after.getInt("future"));assertFalse(after.getBoolean("voice"));
        }finally{prefs.setProfileData(FeedOptions.KEY,original==null?"{}":original);}
    }
    @Test public void resettingNearbyLinkOnlyChangesVolumeControls(){
        Application app=RuntimeEnvironment.getApplication();
        AppPrefs prefs=AppPrefs.instance(app);
        String key="mobile.v1.saved.resetTest";
        String old=prefs.getProfileData(key);
        try{
            prefs.setProfileData(key,"fixture");
            prefs.setProfileData("mobile.v1.singleVolumeStep","1");
            assertTrue(MobileResets.apply(app,"Nearby link"));
            assertEquals("0",prefs.getProfileData("mobile.v1.singleVolumeStep"));
            assertEquals("fixture",prefs.getProfileData(key));
        }finally{prefs.setProfileData(key,old==null?"":old);}
    }
}
