package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.content.Context;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Playlist;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.controllers.CastJournal;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.service.VideoStateService;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.service.VideoStateService.State;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/** Main-thread snapshots. Only portable fields cross the device boundary. */
final class SyncPlayback {
    // Local-only signal. A new process has no evidence the user cleared the queue.
    static final class EmptySession extends JSONObject {
        EmptySession() throws JSONException {put("queue",new JSONArray());}
    }
    private static final int LIMIT = 300;
    private static final long MAX_DURATION = 7 * 86400000L;
    private static final Pattern ID = Pattern.compile("[A-Za-z0-9_-]{11}");

    static JSONObject capture(Context c, String category) throws Exception {
        JSONArray rows = new JSONArray();
        if ("progress".equals(category)) {
            List<State> states = new ArrayList<>(VideoStateService.instance(c).getStates());
            // A video can appear under multiple item types locally. Keep one resume point per ID.
            Collections.reverse(states); // The latest entry wins when saved timestamps tie.
            Collections.sort(states, (a, b) -> Long.compare(b.updatedAtMs, a.updatedAtMs));
            Set<String> ids = new HashSet<>();
            for (State state : states) {
                if (rows.length() == LIMIT) break;
                Video video = state.video;
                if (!valid(video) || video.isLive || !validProgress(state.positionMs, state.durationMs, state.updatedAtMs)) continue;
                if (!ids.add(video.videoId)) continue;
                JSONObject row = card(video).put("positionMs", state.positionMs)
                        .put("durationMs", state.durationMs).put("updatedAtMs", state.updatedAtMs);
                if (state.measuredPositionMs != state.positionMs) row.put("measuredPositionMs", state.measuredPositionMs);
                rows.put(row);
            }
        } else if ("queue".equals(category)) {
            List<Video> tail = portableTail(Playlist.instance());
            if (tail == null) return null;
            if (tail.isEmpty() && Playlist.instance().getCurrent() == null && !Playlist.instance().wasQueueCleared())
                return new EmptySession();
            for (Video video : tail) rows.put(card(video));
        } else throw new IllegalArgumentException("Unknown playback category");
        return new JSONObject().put(category, rows);
    }

    static void apply(Context c, String category, JSONObject data) throws Exception {
        JSONArray rows = data.getJSONArray(category);
        if (rows.length() > LIMIT) throw new JSONException("Too many playback rows");
        Playlist playlist = Playlist.instance();
        if ("progress".equals(category)) {
            List<State> incoming = new ArrayList<>();
            Set<String> ids = new HashSet<>();
            for (int i = 0; i < rows.length(); i++) {
                JSONObject row = rows.getJSONObject(i);
                Video video = readCard(row);
                long position = number(row, "positionMs");
                long duration = number(row, "durationMs");
                long updated = number(row, "updatedAtMs");
                if (!ids.add(video.videoId) || !validProgress(position, duration, updated))
                    throw new JSONException("Invalid progress");
                long measured = row.has("measuredPositionMs") ? number(row, "measuredPositionMs") : position;
                State state = new State(video, position, duration, 1f, updated, measured);
                if (state.measuredPositionMs != measured) throw new JSONException("Invalid measured progress");
                incoming.add(state);
            }
            Video current = playlist.getCurrent();
            VideoStateService.instance(c).mergeProgress(incoming, current == null ? null : current.videoId);
        } else if ("queue".equals(category)) {
            List<Video> tail = new ArrayList<>();
            for (int i = 0; i < rows.length(); i++) tail.add(readCard(rows.getJSONObject(i)));
            List<Video> local = portableTail(playlist);
            if (local == null) throw new IllegalStateException("Queue unavailable for sync");
            // Preserve richer local metadata and queue revisions when the order already matches.
            if (!sameOrder(local, tail) && !playlist.restoreTail(tail))
                throw new IllegalStateException("Could not restore queue");
        } else throw new IllegalArgumentException("Unknown playback category");
    }

    private static boolean sameOrder(List<Video> local, List<Video> incoming) {
        if (local.size() != incoming.size()) return false;
        for (int i = 0; i < local.size(); i++)
            if (!local.get(i).videoId.equals(incoming.get(i).videoId)) return false;
        return true;
    }

    private static List<Video> portableTail(Playlist playlist) {
        if (playlist.inDownloads() || CastJournal.isPrivatePlayback() || NearbyLink.casting()) return null;
        Video current = playlist.getCurrent();
        if (current != null && (current.isRemote || current.incognito || current.playDownload)) return null;
        List<Video> tail = playlist.getAllAfterCurrent();
        if (tail == null) return Collections.emptyList();
        if (tail.size() > LIMIT) return null;
        for (Video video : tail)
            if (!valid(video) || video.playDownload || video.insertedDownload || video.isRemote) return null;
        return tail;
    }

    private static boolean valid(Video video) {
        return video != null && !video.incognito && video.videoId != null && ID.matcher(video.videoId).matches();
    }

    private static boolean validProgress(long position, long duration, long updated) {
        return duration > 0 && duration <= MAX_DURATION && position >= 0 && position <= duration
                && updated >= 0 && updated <= System.currentTimeMillis() + 300000L;
    }

    private static long number(JSONObject row, String key) throws JSONException {
        Object value = row.get(key);
        if (!(value instanceof Integer || value instanceof Long)) throw new JSONException("Invalid playback time");
        return ((Number) value).longValue();
    }

    // Titles are persisted in a delimiter-based legacy format by VideoStateService.
    private static boolean validTitle(String title) {
        return title != null && title.length() <= 160 && !title.isEmpty() && !title.contains("&vi;")
                && !title.contains("&sf;") && !title.contains("&si;") && !title.contains("%OB%");
    }

    private static JSONObject card(Video video) throws JSONException {
        JSONObject row = new JSONObject().put("id", video.videoId);
        if (validTitle(video.title) && !video.videoId.equals(video.title)) row.put("title", video.title);
        return row;
    }

    private static Video readCard(JSONObject row) throws JSONException {
        if (!(row.get("id") instanceof String)) throw new JSONException("Invalid video ID");
        Video video = Video.from(row.getString("id"));
        if (!valid(video)) throw new JSONException("Invalid video ID");
        String title = row.optString("title", null);
        video.title = validTitle(title) ? title : video.videoId;
        video.cardImageUrl = "https://i.ytimg.com/vi/" + video.videoId + "/hqdefault.jpg";
        return video;
    }
}
