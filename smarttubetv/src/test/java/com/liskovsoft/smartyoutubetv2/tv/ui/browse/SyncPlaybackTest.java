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

    @Test public void syncPreservesMeasuredProgressNearEndAndLegacyCompletions() throws Exception {
        FeedOptions options=new FeedOptions(context);
        options.f.hideWatched=true;
        options.f.freshOnly=false;
        options.f.threshold=90;
        service.save(State.completed(Video.from(A),7192,8000,1));
        service.save(State.completed(Video.from(B),7200,8000,1));
        service.save(new State(Video.from(C),8000,8000));
        JSONObject data=SyncPlayback.capture(context,"progress");
        service.clear();
        SyncPlayback.apply(context,"progress",data);
        service.beforeProfileChange();
        service.onProfileChanged();
        assertEquals(8000,service.getByVideoId(A).positionMs);
        assertEquals(7192,service.getByVideoId(A).measuredPositionMs);
        assertTrue(options.accept(Video.from(A),0));
        assertFalse(options.accept(Video.from(B),0));
        assertFalse(options.accept(Video.from(C),0));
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

    private static JSONObject batch(JSONObject... rows) throws JSONException {
        return new JSONObject().put("progress", new JSONArray(Arrays.asList(rows)));
    }

    @Test public void sameRevisionRepairsLegacyCompletionInEitherDirection() throws Exception {
        Video card = Video.from(A);
        card.title = "Local title";
        State legacy = new State(card, 8000, 8000, 1.5f, 42);
        legacy.markWatched("owner", 17);
        service.save(legacy);
        JSONObject before = SyncPlayback.capture(context, "progress");
        JSONObject richer = batch(progress(A, 8000, 42).put("durationMs", 8000)
                .put("measuredPositionMs", 7192).put("title", "Peer title"));
        JSONObject push = SyncPlan.progress(before, richer);
        JSONObject pull = SyncPlan.progress(richer, before);
        assertFalse(before.getJSONArray("progress").getJSONObject(0).has("measuredPositionMs"));
        assertEquals("Local title", push.getJSONArray("progress").getJSONObject(0).getString("title"));
        for (JSONObject merged : Arrays.asList(push, pull)) {
            assertEquals(7192, merged.getJSONArray("progress").getJSONObject(0).getLong("measuredPositionMs"));
        }
        SyncPlayback.apply(context, "progress", richer);
        State result = service.getByVideoId(A);
        assertEquals(7192, result.measuredPositionMs);
        assertEquals(8000, result.positionMs);
        assertEquals(42, result.updatedAtMs);
        assertEquals(legacy.timestamp, result.timestamp);
        assertEquals(1.5f, result.speed, 0f);
        assertEquals(17, result.watchTime("owner"));
        assertSame(card, result.video);
        SyncPlayback.apply(context, "progress", before);
        assertSame(result, service.getByVideoId(A));
    }

    @Test public void measurementRepairPreservesOtherCardTypesAndLocalSaveOrder() throws Exception {
        State link = new State(Video.from(A), 8000, 8000, 1f, 42);
        Video card = Video.from(A);
        card.itemType = com.liskovsoft.mediaserviceinterfaces.data.MediaItem.TYPE_VIDEO;
        State legacy = new State(card, 8000, 8000, 1.5f, 42);
        State last = new State(Video.from(B), 100, 500, 1f, 10).withSpeed(1.25f);
        service.save(link);
        service.save(legacy);
        service.save(last);

        SyncPlayback.apply(context, "progress", batch(progress(A, 8000, 42)
                .put("durationMs", 8000).put("measuredPositionMs", 7192)));

        assertEquals(3, service.getStates().size());
        assertSame(link, service.getStates().get(0));
        State repaired = service.getStates().get(1);
        assertSame(card, repaired.video);
        assertEquals(7192, repaired.measuredPositionMs);
        assertSame(last, service.getLastState());
    }

    @Test public void tiedMeasurementRequiresSameKnownCompletionAndSkipsActivePlayer() throws Exception {
        JSONObject richer = batch(progress(A, 8000, 42).put("durationMs", 8000).put("measuredPositionMs", 7192));
        for (State local : Arrays.asList(new State(Video.from(A), 7000, 8000, 1f, 42),
                new State(Video.from(A), 8000, 9000, 1f, 42), new State(Video.from(A), 8000, 8000, 1f, 43),
                new State(Video.from(A), 8000, 8000, 1f, 42, 7300), new State(Video.from(A), 8000, 8000, 1f, 0))) {
            service.save(local);
            richer.getJSONArray("progress").getJSONObject(0).put("updatedAtMs", local.updatedAtMs == 0 ? 0 : 42);
            JSONObject before = SyncPlayback.capture(context, "progress");
            assertEquals(before.toString(), SyncPlan.progress(before, richer).toString());
            SyncPlayback.apply(context, "progress", richer);
            assertSame(local, service.getByVideoId(A));
        }
        State active = new State(Video.from(A), 8000, 8000, 1f, 42);
        service.save(active);
        playlist.setCurrent(active.video);
        richer.getJSONArray("progress").getJSONObject(0).put("updatedAtMs", 42);
        SyncPlayback.apply(context, "progress", richer);
        assertSame(active, service.getByVideoId(A));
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

    @Test public void invalidMeasuredPositionRejectsEntireBatch() throws Exception {
        for (long measured : new long[]{-1, 100, 8001}) {
            JSONArray rows = new JSONArray().put(progress(A, 20, 10)).put(progress(B, 8000, 15)
                    .put("durationMs",8000).put("measuredPositionMs",measured));
            try {
                SyncPlayback.apply(context, "progress", new JSONObject().put("progress", rows));
                fail();
            } catch (JSONException expected) {
                assertTrue(service.isEmpty());
            }
        }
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

    private DeviceSync selectedSync(String... selected) {
        DeviceSync sync = new DeviceSync(context);
        android.content.SharedPreferences.Editor editor = sync.prefs.edit().putBoolean("trusted_phone", true);
        for (String key : SyncPlan.KEYS) editor.putBoolean(key, Arrays.asList(selected).contains(key));
        editor.apply();
        return sync;
    }

    @Test public void skippedCategoryKeepsItsLastSharedBaseline() throws Exception {
        DeviceSync sync = selectedSync("playback", "appearance");
        JSONObject original = new JSONObject().put("speed", 1);
        JSONObject all = new JSONObject().put("playback", original).put("appearance", new JSONObject());
        JSONObject partial = new JSONObject().put("appearance", new JSONObject().put("menu", "Options"));
        for (String peer : new String[]{"local-off", "peer-off"}) {
            sync.checkpoint(peer, all, DeviceSync.revisions(all));
            boolean omittedHere = "local-off".equals(peer);
            sync.checkpoint(peer, omittedHere ? partial : all, DeviceSync.revisions(omittedHere ? all : partial));
            JSONObject base = new JSONObject(sync.prefs.getString(DeviceSync.checkpoint(peer), "{}"));
            String rev = SyncPlan.fingerprint(original);
            assertEquals(rev + "/" + rev, base.getString("playback"));
            SyncPlan plan = new SyncPlan(SyncPlan.Mode.AUTO, new JSONObject().put("settings", all),
                    java.util.Collections.singletonMap("playback", new JSONObject().put("speed", 2)),
                    java.util.Collections.singletonMap("playback", base.getString("playback")), "phone", 100L);
            assertTrue(plan.write);
            assertFalse(plan.imports.containsKey("playback"));
        }
    }

    @Test public void unsharedProgressCannotLeakChangeOrInterruptAnExchange() throws Exception {
        DeviceSync tv = selectedSync("appearance", "progress");
        service.save(new State(Video.from(A), 100, 500, 1f, 123));
        JSONObject request = new JSONObject().put("auto", false).put("categories", new JSONArray().put("appearance"));
        JSONObject first = tv.respond("phone", request).getJSONObject("settings");
        assertTrue(first.has("appearance"));
        assertFalse(first.has("progress"));
        service.save(new State(Video.from(B), 200, 500, 1f, 124));
        JSONObject excluded = new JSONObject().put("progress", new JSONArray().put(progress(C, 100, 125)));
        JSONObject ack = tv.respond("phone", new JSONObject(request.toString())
                .put("expected", SyncPlan.fingerprint(first)).put("revision", DeviceSync.revisions(first))
                .put("patch", new JSONObject().put("progress", excluded)));
        assertFalse(ack.has("conflict"));
        assertFalse(ack.getJSONObject("settings").has("progress"));
        request.getJSONArray("categories").put("progress");
        assertEquals(2, tv.respond("phone", request).getJSONObject("settings")
                .getJSONObject("progress").getJSONArray("progress").length());
    }

    @Test public void previewIncludesOnlyRestorableCategoriesAndRejectsNoOverlap() throws Exception {
        DeviceSync sync = selectedSync("appearance");
        JSONObject file = new JSONObject().put("progress", SyncPlayback.capture(context, "progress"));
        JSONObject empty = sync.incoming(file);
        assertEquals("", SyncMenu.restoreDetails(empty));
        try {
            sync.replace(empty, file);
            fail();
        } catch (IllegalStateException expected) {
            assertEquals(0, empty.length());
        }
        file.put("appearance", sync.snapshot().get("appearance"));
        JSONObject before = sync.incoming(file);
        assertEquals("\n• Appearance and navigation (replace)", SyncMenu.restoreDetails(before));
        sync.prefs.edit().putBoolean("appearance", false).putBoolean("progress", true).apply();
        assertEquals("\n• Watch progress (merge)", SyncMenu.restoreDetails(sync.incoming(file)));
        try {
            sync.replace(before, file);
            fail();
        } catch (SyncPlan.Conflict expected) {
            assertTrue(service.isEmpty());
        }
    }

    @Test public void freshQueueReceivesRepeatsButCannotPublishAnImplicitClear() throws Exception {
        DeviceSync sync = selectedSync("queue");
        playlist.setCurrent(Video.from(A));
        assertTrue(playlist.restoreTail(Arrays.asList(Video.from(B), Video.from(B), Video.from(C))));
        JSONObject file = sync.snapshot();
        playlist.clear();
        assertTrue(DeviceSync.revisions(sync.snapshot(true)).has("queue"));
        JSONObject before = sync.incoming(file);
        assertTrue(before.get("queue") instanceof SyncPlayback.EmptySession);
        try {
            sync.snapshot();
            fail();
        } catch (IllegalStateException expected) {
            assertNull(playlist.getCurrent());
        }
        sync.replace(before, file);
        assertNull(playlist.getCurrent());
        assertEquals(Arrays.asList(Video.from(B), Video.from(B), Video.from(C)), playlist.getAll());
        assertNotSame(playlist.getAll().get(0), playlist.getAll().get(1));
        playlist.clear();
        Video privateVideo = Video.from(A);
        privateVideo.incognito = true;
        playlist.setCurrent(privateVideo);
        assertEquals(0, sync.incoming(file).length());
        assertSame(privateVideo, playlist.getCurrent());
        playlist.clear();
        sync.prefs.edit().putBoolean("queue", false).apply();
        assertEquals(0, sync.incoming(file).length());
    }

    @Test public void onlyExplicitSendCanFillAnEmptyRespondingQueue() throws Exception {
        DeviceSync sync = selectedSync("queue", "progress");
        JSONObject request = new JSONObject().put("auto", false).put("categories", new JSONArray().put("queue"));
        assertFalse(sync.respond("phone", request).getJSONObject("settings").has("queue"));
        JSONObject target = sync.respond("phone", request.put("send", true)).getJSONObject("settings");
        assertTrue(target.has("queue"));
        JSONObject tail = new JSONObject().put("queue", new JSONArray().put(new JSONObject().put("id", A)));
        JSONObject patch = new JSONObject().put("queue", tail);
        sync.respond("phone", request.put("expected", SyncPlan.fingerprint(target))
                .put("revision", DeviceSync.revisions(patch)).put("patch", patch));
        assertNull(playlist.getCurrent());
        assertEquals(Arrays.asList(Video.from(A)), playlist.getAll());
    }

    @Test public void markedWatchedProgressSurvivesSerialization() throws Exception {
        State complete=new State(Video.from(A),60000,60000);
        for(State state:Arrays.asList(complete,State.from(complete.toString()))){
            service.clear();
            service.save(state);
            JSONObject item=SyncPlayback.capture(context,"progress").getJSONArray("progress").getJSONObject(0);
            assertEquals(60000,item.getLong("positionMs"));
            assertEquals(60000,item.getLong("durationMs"));
            FeedOptions options=new FeedOptions(context);
            options.f.hideWatched=true;
            options.f.freshOnly=false;
            options.f.threshold=100;
            assertFalse(options.accept(Video.from(A),System.currentTimeMillis()));
        }
    }

    @Test public void stoppedQueueExplicitClearIsAnEditButAProfileResetIsNot() throws Exception {
        DeviceSync sync = selectedSync("queue");
        for (boolean clearAll : new boolean[]{true, false}) {
            assertTrue(playlist.restoreTail(Arrays.asList(Video.from(A))));
            JSONObject original = sync.snapshot();
            String previous = SyncPlan.fingerprint(original.getJSONObject("queue"));
            long revision = playlist.orderRevision();
            if (clearAll) assertTrue(playlist.clearQueue(revision, false));
            else assertTrue(playlist.editQueueRow(revision, 0, A, 0));
            assertNull(playlist.getCurrent());
            JSONObject after = sync.snapshot(true).getJSONObject("queue");
            SyncPlan plan = new SyncPlan(SyncPlan.Mode.AUTO, new JSONObject().put("settings", original),
                    java.util.Collections.singletonMap("queue", after),
                    java.util.Collections.singletonMap("queue", previous + "/" + previous), "phone", 100L);
            assertTrue(plan.write);
            assertFalse(plan.imports.containsKey("queue"));
            assertEquals(0, sync.snapshot().getJSONObject("queue").getJSONArray("queue").length());
            playlist.clear();
            assertTrue(sync.snapshot(true).get("queue") instanceof SyncPlayback.EmptySession);
        }
    }

    @Test public void failedRestoreKeepsTheOriginalQueueAndRepeatMode() throws Exception {
        DeviceSync sync = selectedSync("queue", "progress");
        Video current = Video.from(A), next = Video.from(B);
        next.channelId = "rich-local-metadata";
        playlist.setCurrent(current);
        playlist.restoreTail(Arrays.asList(next));
        assertTrue(playlist.queueControl(playlist.orderRevision(), "loopQueue"));
        JSONObject patch = new JSONObject()
                .put("queue", new JSONObject().put("queue", new JSONArray()))
                .put("progress", new JSONObject().put("progress", new JSONArray().put(progress(C, 501, 10))));
        try {
            sync.replace(sync.incoming(patch), patch);
            fail();
        } catch (JSONException invalid) {
            assertSame(current, playlist.getCurrent());
            assertSame(next, playlist.getNext());
            assertTrue(playlist.isLoopingQueue());
            assertTrue(service.isEmpty());
        }
    }

    @Test
    public void removingLastUpcomingVideoByIdentityOrIdIsAnEdit() throws Exception {
        DeviceSync sync = selectedSync("queue");
        for (boolean cloned : new boolean[]{false, true}) {
            Video item = Video.from(A);
            playlist.restoreTail(Arrays.asList(item));
            assertFalse(playlist.wasQueueCleared());
            assertTrue(playlist.removeUpcoming(cloned ? Video.from(A) : item));
            assertEquals(0, sync.snapshot().getJSONObject("queue").getJSONArray("queue").length());
        }
    }

    @Test public void equalTimestampsUseTheMostRecentLocalOccurrence() throws Exception {
        Video card=Video.from(A);
        card.itemType=com.liskovsoft.mediaserviceinterfaces.data.MediaItem.TYPE_VIDEO;
        service.save(new State(card,400,500,1f,0));
        service.save(new State(Video.from(A),10,500,1f,0));
        JSONArray progress=SyncPlayback.capture(context,"progress").getJSONArray("progress");
        assertEquals(1,progress.length());
        assertEquals(10,progress.getJSONObject(0).getLong("positionMs"));
    }
}
