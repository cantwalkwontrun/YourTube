package com.liskovsoft.smartyoutubetv2.tv.ui.playback;

import android.app.Application;
import com.liskovsoft.smartyoutubetv2.common.exoplayer.controller.ExoPlayerController;
import com.liskovsoft.smartyoutubetv2.tv.ui.playback.previewtimebar.StoryboardSeekDataProvider;
import org.robolectric.util.ReflectionHelpers;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.PlaybackPresenter;
import java.lang.reflect.Field;
import android.view.KeyEvent;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.prefs.PlayerData;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, application = Application.class)
public class BackgroundPlaybackTest {
    private static final class RecordingFragment extends PlaybackFragment {
        boolean destroyed;
        boolean released;

        @Override public void onDestroy() {
            destroyed = true;
        }

        @Override public void maybeReleasePlayer() {
            if (!isEngineBlocked()) released = true;
        }
    }

    @Test public void losingVisibleBehindDoesNotDestroyLiveFragment() throws Exception {
        PlaybackActivity activity = new PlaybackActivity();
        RecordingFragment fragment = new RecordingFragment();
        fragment.blockEngine(true);
        Field field = PlaybackActivity.class.getDeclaredField("mPlaybackFragment");
        field.setAccessible(true);
        field.set(activity, fragment);
        activity.onVisibleBehindCanceled();
        assertFalse(fragment.destroyed);
        assertTrue(fragment.released);
    }

    @Test public void forceFinishOverridesPipAndBackgroundRetention() throws Exception {
        RecordingFragment fragment = new RecordingFragment();
        Field field = PlaybackFragment.class.getDeclaredField("mPlaybackPresenter");
        field.setAccessible(true);
        field.set(fragment, PlaybackPresenter.instance(RuntimeEnvironment.getApplication()));
        fragment.blockEngine(true);
        fragment.maybeReleasePlayer();
        assertFalse(fragment.released);
        fragment.onFinish();
        assertFalse(fragment.isEngineBlocked());
        assertTrue(fragment.released);
    }

    @Test public void resetDropsPreviousSeekPositionsBeforeNextMetadataArrives() {
        Application app = RuntimeEnvironment.getApplication();
        StoryboardSeekDataProvider provider = new StoryboardSeekDataProvider(app);
        Object manager = ReflectionHelpers.getField(provider, "mStoryboardManager");
        ReflectionHelpers.setField(manager, "mSeekPositions", new long[12]);
        io.reactivex.disposables.Disposable request = io.reactivex.disposables.Disposables.empty();
        ReflectionHelpers.setField(manager, "mFormatAction", request);
        PlaybackFragment fragment = new PlaybackFragment() {
            @Override StoryboardSeekDataProvider previews() { return provider; }
            @Override public void showBackgroundColor(int colorResId) {}
        };
        ExoPlayerController engine = new ExoPlayerController(app, null);
        ReflectionHelpers.setField(fragment, "mExoPlayerController", engine);
        try {
            assertNotNull(provider.getSeekPositions());
            fragment.resetPlayerState();
            assertNull(provider.getSeekPositions());
            assertTrue(request.isDisposed());
        } finally {
            engine.release();
        }
    }

    @Test public void compactControlsForwardDigitsOnlyOnceForTheDisplayedVideo() {
        PlaybackActivity host = org.robolectric.Robolectric.buildActivity(PlaybackActivity.class).get();
        class Probe extends PlaybackFragment {
            Video item = Video.from("01234567890");
            int hits;
            long duration = 60000L, revision;
            boolean playing = true;
            @Override public Video getVideo() { return item; }
            @Override public boolean isEngineInitialized() { return true; }
            @Override public long getDurationMs() { return duration; }
            @Override public long getPositionMs() { return 0L; }
            @Override public float getSpeed() { return 1f; }
            @Override public boolean getPlayWhenReady() { return playing; }
            @Override public boolean isPlaying() { return playing; }
            @Override public void setPlayWhenReady(boolean value) { playing = value; revision++; }
            @Override public long transportRevision() { return revision; }
            @Override boolean handleMappedButton(int key) {
                assertEquals(KeyEvent.KEYCODE_5, key);
                hits++;
                return false;
            }
        }
        Probe p = new Probe();
        CinemaControls controls = new CinemaControls(host, p);
        PlayerData data = PlayerData.instance(host);
        boolean saved = data.isNumberKeySeekEnabled(), pause = data.isSeekConfirmPauseEnabled();
        KeyEvent digit = new KeyEvent(1, 1, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_5, 0);
        KeyEvent release = new KeyEvent(1, 3, KeyEvent.ACTION_UP, KeyEvent.KEYCODE_5, 0);
        try {
            data.setNumberKeySeekEnabled(true);
            assertFalse(controls.handle(digit)); // Hidden controls defer to Leanback.
            controls.setVisibility(android.view.View.VISIBLE);
            org.robolectric.util.ReflectionHelpers.setField(controls, "playingId", p.item.videoId);
            assertTrue(controls.handle(digit));
            assertTrue(controls.handle(new KeyEvent(1, 2, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_5, 1)));
            assertTrue(controls.handle(release));
            assertEquals(1, p.hits);
            data.setNumberKeySeekEnabled(false);
            assertFalse(controls.handle(digit));
            data.setNumberKeySeekEnabled(true);
            p.duration = 0;
            assertTrue(controls.handle(digit));
            assertTrue(controls.handle(release));
            assertEquals(1, p.hits);
            p.duration = 60000L;
            data.setSeekConfirmPauseEnabled(true);
            assertTrue(controls.handle(new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_UP)));
            assertTrue(controls.handle(new KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DPAD_UP)));
            assertFalse(p.playing);
            p.setPlayWhenReady(false); // A later pause now owns transport.
            assertTrue(controls.handle(digit));
            assertTrue(controls.handle(release));
            assertFalse(p.playing);
            assertEquals(2, p.hits);
            p.item = Video.from("abcdefghijk");
            assertTrue(controls.handle(digit));
            assertTrue(controls.handle(release));
            assertEquals(2, p.hits);
        } finally {
            controls.close();
            data.setNumberKeySeekEnabled(saved);
            data.setSeekConfirmPauseEnabled(pause);
        }
    }
}
