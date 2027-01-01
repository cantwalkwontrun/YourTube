package com.liskovsoft.smartyoutubetv2.common.exoplayer.controller;

import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;

/** Receives video identity and formatted quality information from the controller. */
public interface PlayerView {
    void setQualityInfo(String info);
    void setVideo(Video video);
}
