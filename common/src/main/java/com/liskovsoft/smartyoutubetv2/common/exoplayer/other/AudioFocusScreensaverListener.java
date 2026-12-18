package com.liskovsoft.smartyoutubetv2.common.exoplayer.other;

import com.google.android.exoplayer2.Player;
import com.liskovsoft.smartyoutubetv2.common.misc.ScreensaverManager;

/**
 * Temporary focus loss leaves playWhenReady true. Update only the display policy,
 * without treating suppression as a user pause or changing remote play intent.
 */
public final class AudioFocusScreensaverListener implements Player.EventListener {
    private final Player player;
    private final ScreensaverManager screensaver;

    public AudioFocusScreensaverListener(Player player, ScreensaverManager screensaver) {
        this.player = player;
        this.screensaver = screensaver;
    }

    @Override
    public void onPlaybackSuppressionReasonChanged(int reason) {
        if (!player.getPlayWhenReady() || player.getPlaybackState() != Player.STATE_READY) {
            return;
        }
        if (reason == Player.PLAYBACK_SUPPRESSION_REASON_NONE) {
            screensaver.disableChecked();
        } else {
            screensaver.enableChecked();
        }
    }

    @Override
    public void onPlayerStateChanged(boolean playWhenReady, int state) {
        // The normal READY callback disables dimming even if focus was lost during buffering.
        if (playWhenReady && state == Player.STATE_READY &&
                player.getPlaybackSuppressionReason() != Player.PLAYBACK_SUPPRESSION_REASON_NONE) {
            screensaver.enableChecked();
        }
    }
}
