package com.liskovsoft.smartyoutubetv2.common.app.models.playback.listener;

/** Separates player view attachment from pause and resume events. */
public interface ViewEventListener {
    void onViewCreated();
    void onViewDestroyed();
    void onViewPaused();
    void onViewResumed();
}
