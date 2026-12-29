package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Application;
import android.content.Context;
import android.media.AudioManager;
import com.liskovsoft.smartyoutubetv2.common.utils.Utils;
import com.liskovsoft.smartyoutubetv2.tv.ui.playback.PlaybackFragment;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.Implementation;
import org.robolectric.annotation.Implements;

import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28,application=Application.class,shadows=NearbyReceiverVolumeTest.Audio.class)
public class NearbyReceiverVolumeTest {
    @Implements(AudioManager.class)
    public static class Audio {
        @Implementation public boolean isVolumeFixed() { return false; }
        @Implementation public int getStreamMaxVolume(int stream) { return 100; }
        @Implementation public int getStreamVolume(int stream) { return 90; }
        @Implementation public void setStreamVolume(int stream,int level,int flags) {
            throw new SecurityException();
        }
        @Implementation public void adjustStreamVolume(int stream,int direction,int flags) {
            throw new SecurityException();
        }
    }

    private static final class Receiver extends PlaybackFragment {
        float gain=.20f;
        @Override public boolean isEngineInitialized() { return true; }
        @Override public float getVolume() { return gain; }
        @Override public void setVolume(float value) { gain=value; }
    }

    @Test public void sliderDenialSwitchesScaleWithoutRaisingQuietPlayer() throws Exception {
        Context context=RuntimeEnvironment.getApplication();
        Receiver player=new Receiver();
        JSONObject reply=new JSONObject();
        NearbyLink.appendVolume(context,player,reply);
        assertEquals(90,reply.getInt("volumeLevel"));
        assertTrue(NearbyLink.applyTvVolume(context,player,850,0,false));
        assertEquals(.20f,player.gain,.001f);
        NearbyLink.appendVolume(context,player,reply);
        assertTrue(reply.getBoolean("volumeGain"));
        // A second downward drag was sent before the new scale reached the slider.
        assertTrue(NearbyLink.applyTvVolume(context,player,800,0,false));
        assertEquals(.20f,player.gain,.001f);
        assertEquals(20,reply.getInt("volumeMax"));
        assertEquals(4,reply.getInt("volumeLevel"));
        assertEquals(20,Utils.getVolume(context,player));
        assertTrue(NearbyLink.applyTvVolume(context,player,250,0,true));
        assertEquals(.25f,player.gain,.001f);
        assertFalse(NearbyLink.applyTvVolume(context,new Receiver(),250,0,true));
        NearbyLink.appendVolume(context,new Receiver(),reply);
        assertFalse(reply.getBoolean("volumeGain"));
        assertEquals(100,reply.getInt("volumeMax"));
    }

    @Test public void deniedHardwareStepRequiresRunningPlayerAndUsesItsGain() {
        Context context=RuntimeEnvironment.getApplication();
        assertFalse(NearbyLink.applyTvVolume(context,null,0,-1,false));
        Receiver player=new Receiver();
        assertTrue(NearbyLink.applyTvVolume(context,player,0,-1,false));
        assertEquals(.15f,player.gain,.001f);
        assertTrue(Utils.hasVolumeFallback(player));
    }
}
