package com.liskovsoft.smartyoutubetv2.common.app.views;

import com.liskovsoft.smartyoutubetv2.common.app.models.playback.manager.PlayerManager;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.listener.PlayerEventListener;

/** Explicit play and pause commands may precede track loading. Preserve intent during temporary pauses. */
public interface PlaybackView extends PlayerManager {
    void showProgressBar(boolean show);

    default void togglePlaybackFromUser() {
        setPlayWhenReady(!getPlayWhenReady());
    }
}
