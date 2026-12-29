package com.liskovsoft.smartyoutubetv2.common.app.models.playback.controllers;

import com.liskovsoft.mediaserviceinterfaces.data.MediaItemFormatInfo;
import com.liskovsoft.mediaserviceinterfaces.data.MediaSubtitle;
import com.liskovsoft.smartyoutubetv2.common.utils.PlaybackTime;
import com.liskovsoft.youtubeapi.service.YouTubeServiceManager;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.InterruptedIOException;
import java.io.Reader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/** One caption request per open transcript. No activity or player state is shared between requests. */
final class Transcript {
    private static final int MAX_CHARS = 8 * 1024 * 1024;
    private static final Pattern WHITESPACE = Pattern.compile("\\s+");
    private volatile HttpURLConnection active;
    private volatile boolean cancelled;
    private Thread worker;

    static final class Cue {
        final long millis;
        final String text;

        Cue(long millis, String text) {
            this.millis = millis;
            this.text = text;
        }

        @Override public String toString() {
            return PlaybackTime.compact(millis) + "    " + text;
        }
    }

    interface Callback {
        void loaded(String heading, List<Cue> cues);
    }

    void start(String videoId, Callback callback) {
        worker = new Thread(() -> {
            List<Cue> cues = Collections.emptyList();
            String title = "No captions available";
            try {
                MediaItemFormatInfo info = YouTubeServiceManager.instance().getMediaItemService().getFormatInfo(videoId);
                MediaSubtitle track = TranscriptTracks.choose(info == null ? null : info.getSubtitles(), Locale.getDefault());
                if (track != null && !cancelled) {
                    URL url = new URL(timedUrl(track.getBaseUrl()));
                    cues = fetch((HttpURLConnection) url.openConnection());
                    title = cues.isEmpty() ? "No transcript available" :
                            "Transcript" + (track.getName() == null ? "" : " · " + track.getName());
                }
            } catch (IOException | JSONException | RuntimeException failure) {
                title = "Couldn’t load transcript";
            }
            if (!cancelled) callback.loaded(title, cues);
        }, "Transcript");
        worker.start();
    }

    boolean isCancelled() {
        return cancelled;
    }

    void cancel() {
        if (cancelled) return;
        cancelled = true;
        if (worker != null) worker.interrupt();
        HttpURLConnection connection = active;
        // Some implementations block in disconnect. Never wait on the dialog thread.
        if (connection != null) new Thread(connection::disconnect, "TranscriptCancel").start();
    }

    List<Cue> fetch(HttpURLConnection connection) throws IOException, JSONException {
        active = connection;
        try {
            if (cancelled) throw new InterruptedIOException();
            return read(connection);
        } finally {
            active = null;
            connection.disconnect();
        }
    }

    static String timedUrl(String url) {
        // Preserve signed parameters, translation and playback tokens verbatim.
        String converted = url.replaceFirst("([?&])fmt=[^&]*", "$1fmt=json3");
        return converted.equals(url) && !url.contains("fmt=json3")
                ? url + (url.contains("?") ? "&" : "?") + "fmt=json3" : converted;
    }

    private static List<Cue> read(HttpURLConnection connection) throws IOException, JSONException {
        connection.setConnectTimeout(10000);
        connection.setReadTimeout(15000);
        try (Reader input = new InputStreamReader(connection.getInputStream(), "UTF-8")) {
            StringBuilder data = new StringBuilder();
            char[] buffer = new char[8192];
            int count;
            while ((count = input.read(buffer)) != -1) {
                if (Thread.currentThread().isInterrupted()) throw new InterruptedIOException();
                if (data.length() + count > MAX_CHARS) throw new IOException("Transcript too large");
                data.append(buffer, 0, count);
            }
            return parse(data.toString());
        }
    }

    static List<Cue> parse(String data) throws JSONException {
        List<Cue> cues = new ArrayList<>();
        if (data.trim().isEmpty()) return cues;
        JSONArray events = new JSONObject(data).getJSONArray("events");
        for (int i = 0; i < events.length(); i++) {
            JSONObject event = events.optJSONObject(i);
            if (event == null) continue;
            long start = event.optLong("tStartMs", -1);
            JSONArray segments = event.optJSONArray("segs");
            if (start < 0 || segments == null) continue;
            StringBuilder line = new StringBuilder();
            for (int j = 0; j < segments.length(); j++) {
                JSONObject segment = segments.optJSONObject(j);
                if (segment != null && !segment.isNull("utf8")) line.append(segment.optString("utf8"));
            }
            String text = WHITESPACE.matcher(line).replaceAll(" ").trim();
            if (!text.isEmpty()) cues.add(new Cue(start, text));
        }
        return cues;
    }
}