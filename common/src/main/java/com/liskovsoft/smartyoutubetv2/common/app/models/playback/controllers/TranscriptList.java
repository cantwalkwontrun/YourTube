package com.liskovsoft.smartyoutubetv2.common.app.models.playback.controllers;

import android.app.Activity;
import android.app.Dialog;
import android.text.SpannableString;
import android.text.style.ForegroundColorSpan;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.ListView;
import android.widget.TextView;

import com.liskovsoft.smartyoutubetv2.common.R;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.controllers.Transcript.Cue;

/** Shared cue display. The owning screen decides whether and where a tap may seek. */
public final class TranscriptList extends ListView {
    public interface Seek {
        void to(long millis);
    }

    private final Activity host;
    private final Transcript request = new Transcript();
    private final ArrayAdapter<Cue> rows;
    private final int gap;

    public TranscriptList(Activity host) {
        super(host);
        this.host = host;
        setVerticalScrollBarEnabled(false);
        gap = Math.round(16 * getResources().getDisplayMetrics().density);
        rows = new ArrayAdapter<Cue>(host, android.R.layout.simple_list_item_1) {
            @Override public View getView(int position, View reuse, ViewGroup parent) {
                TextView row = reuse instanceof TextView ? (TextView) reuse : new TextView(host);
                row.setPadding(gap, gap, gap, gap);
                row.setTextSize(15);
                row.setTextColor(0xffeeeeee);
                String line = getItem(position).toString();
                SpannableString styled = new SpannableString(line);
                styled.setSpan(new ForegroundColorSpan(0xffff7972), 0, line.indexOf(' '), 0);
                row.setText(styled);
                return row;
            }
        };
        setAdapter(rows);
    }

    public void load(Dialog dialog, TextView heading, String videoId, Seek seek) {
        load(dialog, heading, videoId, seek, null);
    }

    void load(Dialog dialog, TextView heading, String videoId, Seek seek, Runnable ready) {
        heading.setText(R.string.yt_transcript_loading);
        setOnItemClickListener((parent, view, index, itemId) -> {
            long position = rows.getItem(index).millis;
            dialog.dismiss();
            seek.to(position);
        });
        request.start(videoId, (title, cues) -> host.runOnUiThread(() -> {
            if (request.isCancelled() || !dialog.isShowing() || host.isFinishing() || host.isDestroyed()) return;
            heading.setText(title);
            rows.addAll(cues);
            if (ready != null) ready.run();
        }));
    }

    void focusAt(long position) {
        if (rows.isEmpty()) return;
        int selected = 0;
        while (selected + 1 < rows.getCount() && rows.getItem(selected + 1).millis <= position) selected++;
        requestFocus();
        setSelectionFromTop(selected, 2 * gap);
    }

    public void cancel() {
        request.cancel();
    }
}
