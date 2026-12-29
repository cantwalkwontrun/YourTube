package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Application;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.controllers.VideoStateController;
import com.liskovsoft.smartyoutubetv2.tv.ui.playback.PlaybackFragment;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, application = Application.class)
public class NearbyPlaybackTest {
    private static final class Receiver extends PlaybackFragment {
        final Video video = Video.from("abcdefghijk");
        boolean buffering = true;
        boolean playing = true;
        @Override public Video getVideo() { return video; }
        @Override public boolean isEngineInitialized() { return true; }
        @Override public boolean getPlayWhenReady() { return playing; }
        @Override public boolean isPlaying() { return true; } // Last frame may still be advancing.
        @Override public boolean isBuffering() { return buffering; }
        @Override public int bufferPercent() { return 43; }
        @Override public float getSpeed() { return 1.5f; }
        @Override public long getPositionMs() { return 12345; }
        @Override public long getDurationMs() { return 60000; }

        JSONObject reply() throws Exception {
            JSONObject result = new JSONObject();
            NearbyLink.appendPlayback(result, this, video, null);
            return result;
        }
    }

    @Test public void aNewOccurrenceCannotInheritOutgoingClockOrBuffer() throws Exception {
        Receiver old = new Receiver();
        Video newItem = Video.from(old.video.videoId);
        VideoStateController state = new VideoStateController() {
            @Override public boolean isAttaching() { return true; }
        };
        assertTrue(state.deferNearbyPlay(false));
        JSONObject reply = new JSONObject();
        NearbyLink.appendPlayback(reply, old, newItem, state);
        assertTrue(reply.getBoolean("buffering"));
        assertFalse(reply.getBoolean("playing"));
        assertFalse(reply.getBoolean("moving"));
        assertFalse(reply.has("position"));
        assertFalse(reply.has("duration"));
        assertFalse(reply.has("speed"));
        assertFalse(reply.has("bufferPercent"));
        assertTrue(state.deferNearbyPlay(true));
        NearbyLink.appendPlayback(reply, null, newItem, state);
        assertTrue(reply.getBoolean("playing"));
        assertFalse(reply.getBoolean("moving"));
    }

    @Test public void pauseAndResumeWhileBufferingStayDistinctFromMovement() throws Exception {
        Receiver tv = new Receiver();
        JSONObject first = tv.reply();
        assertTrue(first.getBoolean("playing"));
        assertFalse(first.getBoolean("moving"));
        assertEquals(43, first.getInt("bufferPercent"));
        tv.playing = false;
        JSONObject paused = tv.reply();
        assertTrue(paused.getBoolean("buffering"));
        assertFalse(paused.getBoolean("playing"));
        assertFalse(paused.getBoolean("moving"));
        assertEquals(12345, paused.getLong("position"));
        tv.buffering = false;
        assertFalse(tv.reply().getBoolean("moving"));
        tv.playing = true;
        JSONObject ready = tv.reply();
        assertTrue(ready.getBoolean("moving"));
        assertFalse(ready.getBoolean("buffering"));
        assertFalse(ready.has("bufferPercent"));
    }
}
