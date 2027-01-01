package com.liskovsoft.youtubeapi.block;

import com.liskovsoft.youtubeapi.block.data.SegmentList;
import com.liskovsoft.googlecommon.common.converters.jsonpath.WithJsonPath;

import retrofit2.Call;
import retrofit2.http.GET;
import retrofit2.http.Query;

/** Reads the reported segments for a video. */
@WithJsonPath
public interface SponsorBlockApi {
    String ACTIONS = "?actionType=skip&actionType=mute&actionType=poi&actionType=chapter&actionType=full";
    @GET
    Call<SegmentList> read(@retrofit2.http.Url String url, @Query("videoID") String videoId,
                           @Query("categories") String categories);
}
