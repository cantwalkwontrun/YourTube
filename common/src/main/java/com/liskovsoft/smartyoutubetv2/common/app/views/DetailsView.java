package com.liskovsoft.smartyoutubetv2.common.app.views;

import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;

/** Receives the video selected by the details presenter. */
public interface DetailsView {
    void openVideo(Video video);
}
