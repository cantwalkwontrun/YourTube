package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Application;
import android.content.Context;
import com.liskovsoft.sharedutils.prefs.GlobalPreferences;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Playlist;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.service.VideoStateService;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.service.VideoStateService.State;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import java.util.Arrays;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, application = Application.class)
public class SyncPlaybackTest {
    private static final String A = "aaaaaaaaaaa", B = "bbbbbbbbbbb", C = "ccccccccccc";
    private Context context;
    private Playlist playlist;
    private VideoStateService service;

    @Before public void setup() {
        context = RuntimeEnvironment.getApplication();
        GlobalPreferences.instance(context);
        playlist = Playlist.instance();
        playlist.clear();
        service = VideoStateService.instance(context);
        service.clear();
    }

    @Test public void progressSurvivesRestartButAccountAndTokensStayLocal() throws Exception {
        Video video = Video.from(A);
        video.playlistParams = "privateToken";
        video.cardImageUrl = "https://example.com/privateToken";
        State state = new State(video, 100, 500, 1.5f, 123);
        state.markWatched("privateOwner", 99);
        State restored = State.from(state.toString());
        assertEquals(123, restored.updatedAtMs);
        assertEquals(99, restored.watchTime("privateOwner"));
        assertEquals(0, State.from(A + "&sf;100&sf;500&sf;1.0").updatedAtMs);
        service.save(restored);
        JSONObject export = SyncPlayback.capture(context, "progress");
        assertFalse(export.toString().contains("private"));
        assertEquals(123, export.getJSONArray("progress").getJSONObject(0).getLong("updatedAtMs"));
    }

    private static JSONObject progress(String id, long position, long time) throws JSONException {
        return new JSONObject().put("id", id).put("positionMs", position)
                .put("durationMs", 500).put("updatedAtMs", time);
    }

    @Test public void newerRewindWinsWithoutDisturbingCurrentVideo() throws Exception {
        State first = new State(Video.from(A), 400, 500, 1.5f, 10);
        first.markWatched("owner", 9);
        service.save(first);
        service.save(new State(Video.from(B), 250, 500, 1f, 10));
        service.save(new State(Video.from(C), 100, 500, 1f, 10));
        playlist.setCurrent(Video.from(C));
        JSONArray rows = new JSONArray().put(progress(A, 20, 15))
                .put(progress(B, 500, 8)).put(progress(C, 500, 16));
        SyncPlayback.apply(context, "progress", new JSONObject().put("progress", rows));
        State result = service.getByVideoId(A);
        assertEquals(20, result.positionMs);
        assertEquals(1.5f, result.speed, 0f);
        assertEquals(9, result.watchTime("owner"));
        assertEquals(250, service.getByVideoId(B).positionMs);
        assertEquals(100, service.getByVideoId(C).positionMs);
        assertEquals(C, service.getLastState().video.videoId);
    }

    @Test public void badProgressRejectedBeforeChangingAnyVideo() throws Exception {
        JSONArray rows = new JSONArray().put(progress(A, 20, 10)).put(progress(B, 501, 15));
        try {
            SyncPlayback.apply(context, "progress", new JSONObject().put("progress", rows));
            fail();
        } catch (JSONException expected) {
            assertTrue(service.isEmpty());
        }
    }

    @Test public void onlyUpcomingOccurrencesTransferAndCurrentIsRetained() throws Exception {
        Video current = Video.from(A);
        playlist.setCurrent(current);
        playlist.restoreTail(Arrays.asList(Video.from(B), Video.from(B), Video.from(C)));
        JSONObject export = SyncPlayback.capture(context, "queue");
        assertEquals(3, export.getJSONArray("queue").length());
        playlist.removeAllAfterCurrent();
        SyncPlayback.apply(context, "queue", export);
        assertSame(current, playlist.getCurrent());
        assertEquals(Arrays.asList(current, Video.from(B), Video.from(B), Video.from(C)), playlist.getAll());
        assertNotSame(playlist.getAll().get(1), playlist.getAll().get(2));
        long revision = playlist.orderRevision();
        SyncPlayback.apply(context, "queue", export);
        assertEquals(revision, playlist.orderRevision());
        playlist.getNext().playDownload = true;
        assertNull(SyncPlayback.capture(context, "queue"));
        try {
            SyncPlayback.apply(context, "queue", new JSONObject().put("queue", new JSONArray()));
            fail();
        } catch (IllegalStateException expected) {
            assertSame(current, playlist.getCurrent());
            assertEquals(4, playlist.queueSize());
        }
    }

    @Test public void oversizedQueueRejectedWithoutRemovingExistingRows() throws Exception {
        playlist.add(Video.from(A));
        JSONArray rows = new JSONArray();
        for (int i = 0; i < 301; i++) rows.put(new JSONObject().put("id", B));
        try {
            SyncPlayback.apply(context, "queue", new JSONObject().put("queue", rows));
            fail();
        } catch (JSONException expected) {
            assertEquals(A, playlist.getAll().get(0).videoId);
        }
    }
}
