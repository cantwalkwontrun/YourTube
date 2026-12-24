package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Activity;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.controllers.TranscriptTracks;
import android.app.Dialog;
import android.widget.*;
import android.view.*;
import com.liskovsoft.mediaserviceinterfaces.data.MediaItemFormatInfo;
import com.liskovsoft.mediaserviceinterfaces.data.MediaSubtitle;
import com.liskovsoft.youtubeapi.service.YouTubeServiceManager;
import java.io.*;
import java.net.*;
import java.util.*;
import org.json.*;

final class PhoneTranscript {
    interface Seek { void to(long millis); }

    static final class Cue {
        final long millis;
        final String text;
        Cue(long millis, String text) {
            this.millis = millis;
            this.text = text;
        }
        @Override public String toString() {
            long seconds = millis / 1000;
            String stamp = seconds >= 3600
                    ? String.format(Locale.US, "%d:%02d:%02d", seconds/3600, seconds/60%60, seconds%60)
                    : String.format(Locale.US, "%d:%02d", seconds/60, seconds%60);
            return stamp + "    " + text;
        }
    }

    static final class Request {
        private volatile HttpURLConnection active;
        private volatile boolean cancelled;
        private Thread worker;

        void cancel() {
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
    }

    static Request show(Activity host, Dialog dialog, LinearLayout root, TextView headingView, String id, Seek seek) {
        headingView.setText(com.liskovsoft.smartyoutubetv2.common.R.string.yt_transcript_loading);
        root.removeViewAt(root.getChildCount()-1);
        ListView list=new ListView(host);
        int gap=Math.round(16*host.getResources().getDisplayMetrics().density);
        ArrayAdapter<Cue> rows = new ArrayAdapter<Cue>(host, android.R.layout.simple_list_item_1){
            @Override public View getView(int position,View reuse,ViewGroup parent){
                TextView row=reuse instanceof TextView?(TextView)reuse:new TextView(host);
                row.setPadding(gap,gap,gap,gap);
                row.setTextSize(15);
                row.setTextColor(0xffeeeeee);
                String line=getItem(position).toString();
                android.text.SpannableString styled=new android.text.SpannableString(line);
                styled.setSpan(new android.text.style.ForegroundColorSpan(0xffff7972),0,line.indexOf(' '),0);
                row.setText(styled);
                return row;
            }
        };
        list.setAdapter(rows);
        list.setOnItemClickListener((parent,v,index,itemId)->{
            dialog.dismiss();
            seek.to(rows.getItem(index).millis);
        });
        root.addView(list,new LinearLayout.LayoutParams(-1,0,1));
        Request request = new Request();
        request.worker = new Thread(() -> {
            List<Cue> cues = new ArrayList<>();
            String title = "No captions available";
            try {
                MediaItemFormatInfo info = id == null ? null :
                        YouTubeServiceManager.instance().getMediaItemService().getFormatInfo(id);
                MediaSubtitle track = TranscriptTracks.choose(info == null ? null : info.getSubtitles(), Locale.getDefault());
                if (track != null && !request.cancelled) {
                    URL url = new URL(timedUrl(track.getBaseUrl()));
                    cues.addAll(request.fetch((HttpURLConnection) url.openConnection()));
                    title = cues.isEmpty() ? "No transcript available" :
                            "Transcript" + (track.getName() == null ? "" : " · " + track.getName());
                }
            } catch (Exception failure) {
                title = "Couldn’t load transcript";
            }
            if (request.cancelled) return;
            String heading = title;
            host.runOnUiThread(() -> {
                if (request.cancelled || !dialog.isShowing() || host.isFinishing() || host.isDestroyed()) return;
                headingView.setText(heading);
                rows.addAll(cues);
            });
        }, "PhoneTranscript");
        request.worker.start();
        return request;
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
                if (data.length() + count > 8 * 1024 * 1024) throw new IOException();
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
            String text = line.toString().replaceAll("\\s+", " ").trim();
            if (!text.isEmpty()) cues.add(new Cue(start, text));
        }
        return cues;
    }
}