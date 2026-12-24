package com.liskovsoft.smartyoutubetv2.common.app.models.playback.controllers;

import android.content.Context;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Playlist;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.listener.PlayerEventListener;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.manager.PlayerConstants;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.service.VideoStateService;
import com.liskovsoft.smartyoutubetv2.common.app.views.PlaybackView;
import com.liskovsoft.smartyoutubetv2.common.autoframerate.AutoFrameRateHelper;
import com.liskovsoft.smartyoutubetv2.common.prefs.GeneralData;
import com.liskovsoft.smartyoutubetv2.common.prefs.PlayerData;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.LooperMode;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.Arrays;

import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@LooperMode(LooperMode.Mode.PAUSED)
@Config(sdk = 28, application=android.app.Application.class)
public class PlaybackRetryRegressionTest {
    private final Context context = RuntimeEnvironment.getApplication();
    private final Video video = Video.from("fixture");
    private final PlayerData prefs = PlayerData.instance(context);
    private float speed = 1f;
    private boolean ready = true;
    private long revision;
    private long position = 30_000;
    private int advances;
    private boolean waiting = true;
    private Video opened;
    private final PlaybackView view = (PlaybackView) Proxy.newProxyInstance(PlaybackView.class.getClassLoader(),
            new Class<?>[]{PlaybackView.class}, (proxy, method, args) -> {
                switch (method.getName()) {
                    case "isEmbed": case "isEmbedMuted": return false;
                    case "getPlayWhenReady": return ready;
                    case "setPlayWhenReady": ready = (Boolean) args[0]; revision++; return null;
                    case "transportRevision": return revision;
                    case "isEngineInitialized": case "containsMedia": return true;
                    case "getVideo": return video;
                    case "getDurationMs": return 600_000L;
                    case "getPositionMs": return video.isLive ? 600_000L : position;
                    case "showOverlay": case "setPositionMs": return null;
                    case "getSpeed": return speed;
                    case "setSpeed":
                        speed = (float) args[0];
                        this.state.onSpeedChanged(speed);
                        return null;
                    default: throw new AssertionError(method.getName());
                }
            });
    private final VideoStateController state = new VideoStateController() {
        @Override public Context getContext() { return context; }
        @Override public Video getVideo() { return video; }
        @Override public PlaybackView getPlayer() { return view; }
    };

    private static Field field(Class<?> type, String name) throws Exception {
        Field result = type.getDeclaredField(name);
        result.setAccessible(true);
        return result;
    }

    private class FixtureLoader extends VideoLoaderController {
        @Override public Context getContext() { return context; }
        @Override public PlaybackView getPlayer() { return view; }
        @Override public Video getVideo() { return video; }
    }

    @Test public void keepAvc() throws Exception {
        prefs.setTempVideoFormat(com.liskovsoft.smartyoutubetv2.common.exoplayer.selector.FormatItem.VIDEO_FHD_AVC_30);
        assertNotNull(prefs.getTempVideoFormat());
        state.onNewVideo(video);
        org.junit.Assert.assertNotNull("Same video lost recovery format",prefs.getTempVideoFormat());
    }
    @Test public void pausedLocalCallback() throws Exception {
        video.isRemote=false;
        position=600000;
        VideoLoaderController loader=new FixtureLoader(){
            @Override public void onPlayEnd(){ advances++; }
        };
        java.lang.reflect.Method callback=VideoLoaderController.class.getDeclaredMethod("endCallback",Video.class,long.class,boolean.class);
        callback.setAccessible(true);
        Runnable pending=(Runnable)callback.invoke(loader,video,99L,false);
        view.setPlayWhenReady(false);
        pending.run();
        assertEquals("Pause must invalidate pending local end callback",0,advances);
    }
}
