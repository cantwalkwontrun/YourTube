package com.liskovsoft.smartyoutubetv2.common.app.models.playback.controllers;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.drawable.ColorDrawable;
import android.view.Gravity;
import android.view.Window;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.liskovsoft.smartyoutubetv2.common.app.presenters.PlaybackPresenter;
import com.liskovsoft.smartyoutubetv2.common.app.views.PlaybackView;
import com.liskovsoft.smartyoutubetv2.common.utils.YourTubeDialog;

/** Checks the active player before displaying a transcript received asynchronously. */
final class TvTranscript {
    static void show(Activity host, String id) {
        if (id == null || host.isFinishing() || host.isDestroyed()) return;
        int theme = android.os.Build.VERSION.SDK_INT >= 21
                ? android.R.style.Theme_Material_NoActionBar : android.R.style.Theme_Holo_NoActionBar;
        Dialog dialog = YourTubeDialog.trackedDialog(host, theme);
        LinearLayout root = new LinearLayout(host);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(0xf5111111);
        int gap = Math.round(16 * host.getResources().getDisplayMetrics().density);
        TextView headingView = new TextView(host);
        headingView.setPadding(gap, gap, gap, gap);
        headingView.setTextColor(0xffffffff);
        headingView.setTextSize(20);
        root.addView(headingView, -1, -2);
        TranscriptList list = new TranscriptList(host);
        list.setDivider(null);
        list.setSelector(new ColorDrawable(0xff454545));
        root.addView(list, new LinearLayout.LayoutParams(-1, 0, 1));
        dialog.setContentView(root);
        dialog.setOnDismissListener(d -> list.cancel());
        dialog.show();
        Window window = dialog.getWindow();
        window.setGravity(Gravity.END);
        window.setDimAmount(0.12f);
        window.setLayout(host.getResources().getDisplayMetrics().widthPixels / 2, -1);

        list.load(dialog, headingView, id, position -> {
            PlaybackView player = currentPlayer(host, id);
            if (player != null) player.setPositionMs(position);
        }, () -> {
            PlaybackView player = currentPlayer(host, id);
            if (player == null) dialog.dismiss();
            else list.focusAt(player.getPositionMs());
        });
    }

    private static PlaybackView currentPlayer(Activity host, String id) {
        PlaybackView player = PlaybackPresenter.instance(host).getPlayer();
        return player != null && player.getVideo() != null && id.equals(player.getVideo().videoId) ? player : null;
    }
}
