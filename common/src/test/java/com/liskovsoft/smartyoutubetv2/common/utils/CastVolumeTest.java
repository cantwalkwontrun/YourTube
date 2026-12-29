package com.liskovsoft.smartyoutubetv2.common.utils;

import android.content.Context;
import android.media.AudioManager;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.manager.PlayerManager;
import java.lang.reflect.Proxy;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.Implementation;
import org.robolectric.annotation.Implements;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28,shadows=CastVolumeTest.Audio.class)
public class CastVolumeTest {
    @Implements(AudioManager.class)
    public static class Audio {
        static int level = 90;
        static boolean denyWrite = true;
        @Implementation public boolean isVolumeFixed() { return false; }
        @Implementation public int getStreamMaxVolume(int stream) { return 100; }
        @Implementation public int getStreamVolume(int stream) { return level; }
        @Implementation public void setStreamVolume(int stream, int index, int flags) {
            if (denyWrite) throw new SecurityException();
            level = index;
        }
        @Implementation public void adjustStreamVolume(int stream, int direction, int flags) {
            throw new SecurityException();
        }
    }

    private float gain = .20f;
    private final PlayerManager player = (PlayerManager) Proxy.newProxyInstance(
            PlayerManager.class.getClassLoader(), new Class<?>[]{PlayerManager.class}, (proxy, method, args) -> {
                if ("getVolume".equals(method.getName())) return gain;
                if ("setVolume".equals(method.getName())) gain = (float) args[0];
                return null;
            });

    @Test public void deniedStepUsesPlayerGainForAdjustmentAndReadback() {
        Context context = RuntimeEnvironment.getApplication();
        Audio.denyWrite = true;
        Audio.level = 90;
        Utils.setVolume(context, player, 85, -5);
        assertEquals(.15f, gain, .001f);
        assertEquals(15, Utils.getVolume(context, player));
        Audio.denyWrite = false;
        Utils.volumeUp(context, player, true);
        assertEquals(16, Utils.getVolume(context, player));
        assertEquals(90, Audio.level);
    }

    @Test public void deniedAbsoluteWriteCannotRaiseQuietPlayerOnHandoff() {
        Audio.denyWrite = true;
        Utils.setVolume(RuntimeEnvironment.getApplication(), player, 85);
        assertEquals(.20f, gain, .001f);
    }

    @Test public void deniedVolumeOverlayCannotDoubleApplySuccessfulWrite() {
        Audio.denyWrite = false;
        Context context = RuntimeEnvironment.getApplication();
        Utils.setVolume(context, player, 75);
        assertEquals(75, Utils.getVolume(context, player));
        assertEquals(.20f, gain, .001f);
    }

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
