package com.liskovsoft.youtubeapi.videoinfo.models.formats;

import com.liskovsoft.googlecommon.common.converters.jsonpath.JsonPath;

/** Represents a combined stream including its audio quality. */
public class RegularVideoFormat extends VideoFormat {
    @JsonPath("$.audioQuality")
    private String mAudioQuality;

    public String getAudioQuality() {
        return mAudioQuality;
    }
}
