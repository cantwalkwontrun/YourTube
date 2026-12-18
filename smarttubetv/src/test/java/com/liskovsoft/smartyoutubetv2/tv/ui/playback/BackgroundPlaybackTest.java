package com.liskovsoft.smartyoutubetv2.tv.ui.playback;

import android.app.Application;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.PlaybackPresenter;
import java.lang.reflect.Field;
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
}
