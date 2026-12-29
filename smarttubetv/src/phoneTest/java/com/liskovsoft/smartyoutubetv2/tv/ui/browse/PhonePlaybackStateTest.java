package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Application;

import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, application = Application.class)
public class PhonePlaybackStateTest {
    @Test
    public void detectsInPlaceChangesEvenWhenJoinedTextIsIdentical() {
        PhonePlaybackState state = new PhonePlaybackState();
        Video video = Video.from("abcdefghijk");
        video.title = "Daily News";
        video.author = "Sports Show";
        assertTrue(state.bind(video, 0, false, false, false, null, 0, false));
        assertFalse(state.bind(video, 0, false, false, false, null, 0, false));
        video.title = "Daily NewsS";
        video.author = "ports Show";
        assertTrue(state.bind(video, 0, false, false, false, null, 0, false));
        state.invalidate();
        assertTrue(state.bind(video, 0, false, false, false, null, 0, false));
    }

    @Test
    public void refreshesForTransportAndSettingsChangesOnlyWhenRelevant() {
        PhonePlaybackState state = new PhonePlaybackState();
        Video video = Video.from("abcdefghijk");
        assertTrue(state.bind(video, 0, false, false, false, null, 0, false));
        assertFalse(state.bind(video, 0, false, false, true, null, 0, false));
        video.playDownload = true;
        assertTrue(state.bind(video, 0, false, false, true, null, 0, false));
        assertTrue(state.bind(video, 0, false, false, false, null, 0, false));
        assertTrue(state.bind(video, 0, false, false, false, null, 0, true));
        assertTrue(state.bind(video, 0, false, false, false, null, 1, true));
        assertTrue(state.bind(video, 0, true, false, false, null, 1, true));
    }

    @Test
    public void receiverProgressDoesNotRedrawQueueButLoopPositionAndSourceDo() throws Exception {
        JSONObject receiver = new JSONObject().put("receiver", "A").put("revision", 3)
                .put("queuePosition", 1).put("fullQueue", true).put("queue", new JSONArray().put(1).put(2));
        PhonePlaybackState.Queue first = snapshot(receiver);
        receiver.put("position", 4200);
        assertTrue(snapshot(receiver).matches(first));
        receiver.put("loopQueue", true);
        assertFalse(snapshot(receiver).matches(first));
        receiver.put("loopQueue", false).put("queuePosition", 2);
        assertFalse(snapshot(receiver).matches(first));
        assertTrue(snapshot(receiver).sameSource(first));
        receiver.put("queuePosition", 1).put("receiver", "B");
        assertFalse(snapshot(receiver).sameSource(first));
        assertFalse(snapshot(receiver).matches(first));
    }

    private PhonePlaybackState.Queue snapshot(JSONObject receiver) {
        return new PhonePlaybackState.Queue(receiver, null, false, null);
    }
}
