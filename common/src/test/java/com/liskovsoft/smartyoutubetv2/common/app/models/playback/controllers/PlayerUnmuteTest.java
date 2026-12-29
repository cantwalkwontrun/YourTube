package com.liskovsoft.smartyoutubetv2.common.app.models.playback.controllers;

import android.content.Context;
import com.liskovsoft.smartyoutubetv2.common.R;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.listener.PlayerEventListener;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.manager.PlayerUI;
import com.liskovsoft.smartyoutubetv2.common.app.views.PlaybackView;
import com.liskovsoft.smartyoutubetv2.common.exoplayer.selector.FormatItem;
import com.liskovsoft.smartyoutubetv2.common.prefs.PlayerData;
import com.liskovsoft.smartyoutubetv2.common.prefs.PlayerTweaksData;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.LooperMode;

import java.lang.reflect.Proxy;

import static org.junit.Assert.assertEquals;

@RunWith(RobolectricTestRunner.class)
@LooperMode(LooperMode.Mode.PAUSED)
@Config(sdk = 28, manifest = Config.NONE)
public class PlayerUnmuteTest {
    @Test public void zeroGainUnmutePreservesTrackAndAppliesShortsNormalization() {
        Context context = RuntimeEnvironment.getApplication();
        PlayerData prefs = PlayerData.instance(context);
        PlayerTweaksData tweaks = PlayerTweaksData.instance(context);
        Video video = Video.from("fixture");
        video.isShorts = true;
        video.volume = .8f;
        float[] output = {0f};
        PlaybackView view = (PlaybackView) Proxy.newProxyInstance(PlaybackView.class.getClassLoader(),
                new Class<?>[]{PlaybackView.class}, (proxy, method, args) -> {
                    switch (method.getName()) {
                        case "getAudioFormat": return FormatItem.AUDIO_HQ_MP4A;
                        case "setVolume": output[0] = (float) args[0]; return null;
                        case "setButtonState": assertEquals(PlayerUI.BUTTON_OFF, (int) args[1]); return null;
                        default: throw new AssertionError(method.getName());
                    }
                });
        VideoStateController state = new VideoStateController() {
            @Override public Context getContext() { return context; }
            @Override public Video getVideo() { return video; }
            @Override public PlaybackView getPlayer() { return view; }
        };
        PlayerUIController ui = new PlayerUIController() {
            @Override public Context getContext() { return context; }
            @Override public PlaybackView getPlayer() { return view; }
            @Override protected <T extends PlayerEventListener> T getController(Class<T> type) {
                return type.cast(state);
            }
        };
        float gain = prefs.getPlayerVolume();
        boolean auto = tweaks.isPlayerAutoVolumeEnabled();
        try {
            prefs.setPlayerVolume(0f);
            tweaks.setPlayerAutoVolumeEnabled(true);
            ui.onButtonClicked(R.id.action_sound_off, PlayerUI.BUTTON_ON);
            assertEquals(1f, prefs.getPlayerVolume(), .001f);
            assertEquals(.4f, output[0], .001f);
        } finally {
            prefs.setPlayerVolume(gain);
            tweaks.setPlayerAutoVolumeEnabled(auto);
        }
    }
}
