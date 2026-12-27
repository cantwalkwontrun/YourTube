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
    @Test public void liveOverridesAndLoopBelongToVideoSettings(){
        Application app=RuntimeEnvironment.getApplication();
        PlayerTweaksData tweaks=PlayerTweaksData.instance(app);
        tweaks.setLoopShortsEnabled(false);
        tweaks.setHlsStreamsForced(true);
        assertTrue(MobileResets.apply(app,"Downloads"));
        assertTrue(tweaks.isHlsStreamsForced());
        assertFalse(tweaks.isLoopShortsEnabled());
        assertTrue(MobileResets.apply(app,"Video quality and audio"));
        assertFalse(tweaks.isHlsStreamsForced());
        assertTrue(tweaks.isLoopShortsEnabled());
        tweaks.setDashUrlStreamsForced(true);
        tweaks.setLoopShortsEnabled(false);
        assertTrue(MobileResets.apply(app,null));
        assertFalse(tweaks.isDashUrlStreamsForced());
        assertTrue(tweaks.isLoopShortsEnabled());
    }

    @Test public void speedResetRestoresChannelScope(){
        Application app=RuntimeEnvironment.getApplication();
        PlayerData player=PlayerData.instance(app);
        player.setAllSpeedEnabled(true);
        player.setSpeed(1.5f);
        assertTrue(MobileResets.apply(app,"Playback speed"));
        assertEquals(1f,player.getSpeed(),.001f);
        assertFalse(player.isAllSpeedEnabled());
        assertTrue(player.isSpeedPerChannelEnabled());
    }

    @Test public void resetOnlySupportedPreferences(){
        assertFalse(MobileResets.supports("Channel rules"));
        assertFalse(MobileResets.supports("Accounts and sign-in"));

        assertTrue(MobileResets.supports("Player controls"));
        assertTrue(MobileResets.supports("Watch on TV"));

        Application app=RuntimeEnvironment.getApplication();
        AppPrefs prefs=AppPrefs.instance(app);
        String key="mobile.v1.downloadQuality";
        String original=prefs.getProfileData(key);
        String order="mobile.v1.downloadOrder",previousOrder=prefs.getProfileData(order);
        try{
            assertTrue(MobileResets.supports("Downloads"));
            prefs.setProfileData(key,"720");
            prefs.setProfileData(order,"SIZE");
            assertTrue(MobileResets.apply(app,"Downloads"));
            assertEquals("0",prefs.getProfileData(key));
            assertEquals("MANUAL",prefs.getProfileData(order));
        }finally{
            prefs.setProfileData(key,original);
            prefs.setProfileData(order,previousOrder);
        }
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
