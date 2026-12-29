package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Activity;
import android.app.Application;
import android.app.Dialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.SharedPreferences;
import android.os.PowerManager;
import android.os.SystemClock;
import android.view.View;
import com.liskovsoft.sharedutils.prefs.GlobalPreferences;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.controllers.CastJournal;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.PlaybackPresenter;
import com.liskovsoft.smartyoutubetv2.common.app.views.PlaybackView;
import com.liskovsoft.smartyoutubetv2.common.prefs.GeneralData;
import com.liskovsoft.smartyoutubetv2.common.utils.YourTubeDialog;
import java.lang.reflect.Proxy;
import java.util.Calendar;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.LooperMode;
import org.robolectric.util.ReflectionHelpers;

import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;
import static org.robolectric.util.ReflectionHelpers.ClassParameter.from;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28, application=Application.class)
@LooperMode(LooperMode.Mode.PAUSED)
public class PhoneWatchReminderTest {
    private Activity host;
    private PowerManager power;
    private PhoneScreen screen;
    private PlaybackView player;
    private Video video;
    private boolean playing = true, buffering;
    private long revision;
    private WatchTime watch;
    private SharedPreferences store;

    @Before public void attach() {
        host = Robolectric.buildActivity(Activity.class).setup().get();
        power = (PowerManager) host.getSystemService(Context.POWER_SERVICE);
        shadowOf(power).setIsInteractive(true);
        GlobalPreferences.instance(host);
        screen = ReflectionHelpers.callConstructor(PhoneScreen.class, from(Activity.class, host));
        host.setContentView(screen);
        screen.removeCallbacks(ReflectionHelpers.getField(screen, "tick"));
        Object info = ReflectionHelpers.getField(screen, "mAttachInfo");
        ReflectionHelpers.setField(info, "mWindowVisibility", View.VISIBLE);
        ReflectionHelpers.setField(info, "mHasWindowFocus", true);
        store = host.getSharedPreferences("test_phone_watch_reminder", Context.MODE_PRIVATE);
        store.edit().clear().commit();
        watch = new WatchTime(store);
        ReflectionHelpers.setField(screen, "watchTime", watch);
        video = Video.from("abcdefghij1");
        attachPlayer();
    }

    private void attachPlayer() {
        player = (PlaybackView) Proxy.newProxyInstance(PlaybackView.class.getClassLoader(),
                new Class<?>[]{PlaybackView.class}, (proxy, method, args) -> {
                    switch (method.getName()) {
                        case "getVideo": return video;
                        case "isEngineInitialized": return true;
                        case "getPlayWhenReady": return playing;
                        case "isPlaying": return playing && !buffering;
                        case "isBuffering": return buffering;
                        case "transportRevision": return revision;
                        case "setPlayWhenReady":
                            revision++;
                            playing = (boolean) args[0];
                            return null;
                        case "equals": return proxy == args[0];
                        case "hashCode": return System.identityHashCode(proxy);
                        default: throw new AssertionError(method.getName());
                    }
                });
        PlaybackPresenter.instance(host).setView(player);
    }

    @After public void close() {
        if (screen != null) ReflectionHelpers.callInstanceMethod(screen, "closeWatchTime");
        if (store != null) store.edit().clear().commit();
        if (host != null) {
            PlaybackPresenter.instance(host).setView(null);
            host.finish();
        }
    }

    private void tick() {
        SystemClock.sleep(500);
        ReflectionHelpers.callInstanceMethod(screen, "watchTick", from(PlaybackView.class, player));
    }

    private long total() {
        long sum = 0;
        for (long value : watch.totals(Calendar.getInstance())) sum += value;
        return sum;
    }

    @Test public void privateRemoteAndBufferingGapsAreExcluded() {
        tick();
        tick();
        assertEquals(500L, total());
        video.incognito = true;
        tick();
        video.incognito = false;
        // VideoStateController clears the video flag when entering a private session.
        boolean saved = CastJournal.isPrivatePlayback();
        try {
            ReflectionHelpers.setStaticField(CastJournal.class, "privatePlayback", true);
            tick();
            tick();
        } finally {
            ReflectionHelpers.setStaticField(CastJournal.class, "privatePlayback", saved);
        }
        video.isRemote = true;
        tick();
        tick();
        video.isRemote = false;
        buffering = true;
        tick();
        tick();
        buffering = false;
        tick();
        assertEquals(500L, total());
        tick();
        assertEquals(1000L, total());
    }

    @Test public void historyDisabledPausesBreakProgressAndDoesNotBridgeTheGap() {
        GeneralData data = GeneralData.instance(host);
        int original = data.getHistoryState();
        try {
            data.setHistoryState(GeneralData.HISTORY_ENABLED);
            watch.setInterval(1);
            tick();
            for (int i = 0; i < 119; i++) tick();
            data.setHistoryState(GeneralData.HISTORY_DISABLED);
            tick();
            tick();
            assertTrue(playing);
            assertEquals(59_500L, total());
            data.setHistoryState(GeneralData.HISTORY_ENABLED);
            tick();
            assertTrue(playing);
            tick();
            assertFalse(playing);
            assertEquals(60_000L, total());
        } finally {
            data.setHistoryState(original);
        }
    }

    @Test public void lockedPipDoesNotCountAudioOrBridgeUnlock() {
        ReflectionHelpers.setField(screen, "inPip", true);
        screen.setVisibility(View.INVISIBLE);
        tick();
        tick();
        assertEquals(500L, total());
        try {
            shadowOf(power).setIsInteractive(false);
            tick();
            tick();
        } finally {
            shadowOf(power).setIsInteractive(true);
        }
        tick();
        assertEquals(500L, total());
        tick();
        assertEquals(1000L, total());
    }

    private YourTubeDialog reminder() {
        Calendar now = Calendar.getInstance();
        watch.setBedtime(now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE));
        tick();
        assertFalse(playing);
        YourTubeDialog dialog = ReflectionHelpers.getField(screen, "watchDialog");
        assertTrue(dialog.isShowing());
        tick();
        assertTrue("The reminder's own pause must leave the dialog open", dialog.isShowing());
        return dialog;
    }

    @Test public void continueResumesUnchangedPlayerAndVideo() {
        reminder().getButton(DialogInterface.BUTTON_POSITIVE).performClick();
        assertTrue(playing);
    }

    @Test public void headsetResumeDismissesReminderWithoutPausingAgain() {
        Dialog dialog = reminder();
        player.setPlayWhenReady(true);
        tick();
        assertFalse(dialog.isShowing());
        assertTrue(playing);
    }

    @Test public void newerPauseInvalidatesContinueBeforeNextTick() {
        YourTubeDialog dialog = reminder();
        player.setPlayWhenReady(true);
        player.setPlayWhenReady(false);
        dialog.getButton(DialogInterface.BUTTON_POSITIVE).performClick();
        assertFalse(playing);
    }

    @Test public void replacementVideoDismissesReminderEvenWhenIdIsUnchanged() {
        Dialog dialog = reminder();
        video = Video.from(video.videoId);
        tick();
        assertFalse(dialog.isShowing());
        assertFalse(playing);
    }

    @Test public void replacementPlayerDismissesReminderForSameVideo() {
        Dialog dialog = reminder();
        attachPlayer();
        tick();
        assertFalse(dialog.isShowing());
        assertFalse(playing);
    }

    @Test public void castingDismissesLocalReminder() {
        Dialog dialog = reminder();
        NearbyLink previous = NearbyLink.current();
        NearbyLink phone = ReflectionHelpers.callConstructor(NearbyLink.class, from(Context.class, host));
        try {
            ReflectionHelpers.setField(phone, "casting", true);
            ReflectionHelpers.setStaticField(NearbyLink.class, "link", phone);
            tick();
            assertFalse(dialog.isShowing());
            assertFalse(playing);
        } finally {
            ReflectionHelpers.setStaticField(NearbyLink.class, "link", previous);
        }
    }
}
