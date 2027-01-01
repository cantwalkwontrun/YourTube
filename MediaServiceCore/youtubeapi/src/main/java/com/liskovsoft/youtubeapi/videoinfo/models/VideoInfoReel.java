package com.liskovsoft.youtubeapi.videoinfo.models;

import com.liskovsoft.googlecommon.common.converters.jsonpath.JsonPath;

/** Wraps playback information for a short video. */
public class VideoInfoReel {
    @JsonPath("$.playerResponse")
    private VideoInfo mVideoInfo;

    public VideoInfo getVideoInfo() {
        return mVideoInfo;
    }
}
