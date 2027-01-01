package com.liskovsoft.youtubeapi.block.data;

import com.liskovsoft.googlecommon.common.converters.jsonpath.JsonPath;

import java.util.List;

/** Groups the reported segments returned for a video. */
public class SegmentList {
    @JsonPath(value = "$", objectArray = true)
    private List<Segment> mSegments;

    public static SegmentList empty() {
        SegmentList result=new SegmentList();
        result.mSegments=java.util.Collections.emptyList();
        return result;
    }

    public List<Segment> getSegments() {
        return mSegments;
    }
}
