package com.liskovsoft.smartyoutubetv2.common.app.models.playback.controllers;

import android.content.Context;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.views.PlaybackView;
import com.liskovsoft.smartyoutubetv2.common.prefs.PlayerData;
import java.lang.reflect.Proxy;
import java.time.Duration;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowSystemClock;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28)
public class SleepTimerTest {
    @Test public void remoteResumeAfterExpiryGetsANewTimerWithoutAKeyPress() {
        Context context = RuntimeEnvironment.getApplication();
        PlayerData data = PlayerData.instance(context);
        float previous = data.getSleepTimerHours();
        int[] pauses = {0};
        Video video = new Video();
        video.title = "Remote video";
        String[] title = {video.title};
        PlaybackView view = (PlaybackView) Proxy.newProxyInstance(PlaybackView.class.getClassLoader(),
                new Class<?>[]{PlaybackView.class}, (proxy, method, args) -> {
                    switch (method.getName()) {
                        case "isEngineInitialized": return true;
                        case "isPlaying":
                        case "isEmbedMuted": return false;
                        case "setTitle": title[0] = (String) args[0]; return null;
                        case "showOverlay":
                        case "setVideo": return null;
                        case "setPlayWhenReady":
                            assertEquals(false, args[0]);
                            pauses[0]++;
                            return null;
                        default: throw new AssertionError(method.getName());
                    }
                });
        VideoStateController controller = new VideoStateController() {
            @Override public PlaybackView getPlayer() { return view; }
            @Override public Video getVideo() { return video; }
            @Override public Context getContext() { return context; }
        };
        try {
            data.setSleepTimerHours(0.5f);
            controller.onEngineInitialized();
            org.robolectric.util.ReflectionHelpers.setField(controller, "attaching", video);
            assertTrue(controller.deferNearbyPlay(true));
            ShadowSystemClock.advanceBy(Duration.ofMinutes(29));
            controller.onPlay(); // normal READY transitions must not reset inactivity
            controller.onTickle();
            assertEquals(0, pauses[0]);
            ShadowSystemClock.advanceBy(Duration.ofMinutes(1));
            controller.onTickle();
            assertEquals(1, pauses[0]);
            controller.onTickle();
            assertEquals(1, pauses[0]);

            assertFalse(controller.requestedPlayback(true));
            controller.onPlayClicked();
            assertTrue(controller.requestedPlayback(false));
            assertNotEquals(video.title, title[0]);
            controller.onPlay(); // remote playback resumes without a local key event
            assertEquals(video.title, title[0]);
            ShadowSystemClock.advanceBy(Duration.ofMinutes(1));
            controller.onTickle();
            assertEquals(1, pauses[0]);
            ShadowSystemClock.advanceBy(Duration.ofMinutes(29));
            controller.onTickle();
            assertEquals(2, pauses[0]);

            controller.onKeyDown(0);
            ShadowSystemClock.advanceBy(Duration.ofMinutes(29));
            controller.onKeyDown(0);
            ShadowSystemClock.advanceBy(Duration.ofMinutes(2));
            controller.onTickle();
            assertEquals(2, pauses[0]);
        } finally {
            data.setSleepTimerHours(previous);
        }
    }
}
