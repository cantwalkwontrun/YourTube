package com.liskovsoft.smartyoutubetv2.common.app.models.playback.controllers;
import android.app.Activity;
import android.app.Dialog;
import com.liskovsoft.smartyoutubetv2.common.utils.YourTubeDialog;
import android.widget.*;
import android.view.*;
import com.liskovsoft.mediaserviceinterfaces.data.MediaItemFormatInfo;
import com.liskovsoft.mediaserviceinterfaces.data.MediaSubtitle;
import com.liskovsoft.youtubeapi.service.YouTubeServiceManager;
import java.io.*;
import java.net.*;
import java.util.*;
import org.json.*;

import com.liskovsoft.smartyoutubetv2.common.app.presenters.PlaybackPresenter;
import com.liskovsoft.smartyoutubetv2.common.app.views.PlaybackView;

final class TvTranscript {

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

    static void show(Activity host, String id) {
        if (host.isFinishing() || host.isDestroyed()) return;
        int theme = android.os.Build.VERSION.SDK_INT >= 21
                ? android.R.style.Theme_Material_NoActionBar : android.R.style.Theme_Holo_NoActionBar;
        Dialog dialog = YourTubeDialog.trackedDialog(host, theme);
        LinearLayout root = new LinearLayout(host);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(0xf5111111);
        int gap = Math.round(16*host.getResources().getDisplayMetrics().density);
        TextView headingView = new TextView(host);
        headingView.setPadding(gap,gap,gap,gap);
        headingView.setTextColor(0xffffffff);
        headingView.setTextSize(20);
        headingView.setText(com.liskovsoft.smartyoutubetv2.common.R.string.yt_transcript_loading);
        root.addView(headingView,-1,-2);
        ListView list = new ListView(host);
        list.setDivider(null);
        list.setSelector(new android.graphics.drawable.ColorDrawable(0xff454545));
        dialog.setContentView(root);
        dialog.show();
        Window window = dialog.getWindow();
        window.setGravity(Gravity.END);
        window.setDimAmount(0.12f);
        window.setLayout(host.getResources().getDisplayMetrics().widthPixels/2,-1);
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
            PlaybackView player = PlaybackPresenter.instance(host).getPlayer();
            if(player!=null && player.getVideo()!=null && id.equals(player.getVideo().videoId))
                player.setPositionMs(rows.getItem(index).millis);
        });
        root.addView(list,new LinearLayout.LayoutParams(-1,0,1));
        Thread task = new Thread(() -> {
            List<Cue> cues = new ArrayList<>();
            String title = "No captions available";
            try {
                MediaItemFormatInfo info = id == null ? null :
                        YouTubeServiceManager.instance().getMediaItemService().getFormatInfo(id);
                MediaSubtitle track = TranscriptTracks.choose(info == null ? null : info.getSubtitles(), Locale.getDefault());
                if (track != null && !Thread.currentThread().isInterrupted()) {
                    cues.addAll(fetch(track.getBaseUrl()));
                    title = cues.isEmpty() ? "No transcript available" :
                            "Transcript" + (track.getName() == null ? "" : " · " + track.getName());
                }
            } catch (Exception failure) {
                title = "Couldn’t load transcript";
            }
            String heading = title;
            host.runOnUiThread(() -> {
                if (!dialog.isShowing() || host.isFinishing() || host.isDestroyed()) return;
                headingView.setText(heading);
                rows.addAll(cues);
                PlaybackView player = PlaybackPresenter.instance(host).getPlayer();
                if(player==null || player.getVideo()==null || !id.equals(player.getVideo().videoId)){
                    dialog.dismiss();
                    return;
                }
                long position = player.getPositionMs();
                int selected = 0;
                while(selected+1<cues.size() && cues.get(selected+1).millis<=position)selected++;
                if(!cues.isEmpty()){
                    list.requestFocus();
                    list.setSelectionFromTop(selected,2*gap);
                }
            });
        }, "TvTranscript");
        dialog.setOnDismissListener(d -> task.interrupt());
        task.start();
    }

    static String timedUrl(String url) {
        // Preserve signed parameters, translation and playback tokens verbatim.
        String converted = url.replaceFirst("([?&])fmt=[^&]*", "$1fmt=json3");
        return converted.equals(url) && !url.contains("fmt=json3")
                ? url + (url.contains("?") ? "&" : "?") + "fmt=json3" : converted;
    }

    private static List<Cue> fetch(String url) throws IOException, JSONException {
        HttpURLConnection connection = (HttpURLConnection) new URL(timedUrl(url)).openConnection();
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
        } finally {
            connection.disconnect();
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