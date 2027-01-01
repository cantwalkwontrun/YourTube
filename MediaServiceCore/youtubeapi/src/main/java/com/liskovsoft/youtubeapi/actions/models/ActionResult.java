package com.liskovsoft.youtubeapi.actions.models;

import com.liskovsoft.googlecommon.common.converters.jsonpath.JsonPath;

public class ActionResult {
    /**
     * Serves as result health checking
     */
    @JsonPath("$.responseContext.serviceTrackingParams[0].service")
    private String mTrackingParams;

    /**
     * Serves as result health checking
     */
    @JsonPath("$.responseContext.visitorData")
    private String mVisitorData;

    @JsonPath("$.playlistId")
    private String mPlaylistId;

    @JsonPath("$.error.code")
    private int mErrorCode;

    @JsonPath("$.status")
    private String mStatus;

    @JsonPath("$.playlistEditResults[0].playlistEditVideoAddedResultData.videoId")
    private String mAddedVideoId;

    // Only called for a single-video edit, after checking the HTTP response.
    public boolean acknowledgesSave(String playlistId, String videoId) {
        if (mErrorCode != 0 || (mPlaylistId != null && !playlistId.equals(mPlaylistId))
                || (mAddedVideoId != null && !videoId.equals(mAddedVideoId))) return false;
        return "STATUS_SUCCEEDED".equals(mStatus) || (mStatus == null && videoId.equals(mAddedVideoId));
    }

    public String getPlaylistId() {
        return mPlaylistId;
    }

    public static ActionResult confirmed(ActionResult result) {
        if (result == null || result.mErrorCode != 0 || "STATUS_FAILED".equals(result.mStatus)
                || "STATUS_ERROR".equals(result.mStatus)) {
            throw new IllegalStateException("YouTube did not confirm the change");
        }
        return result;
    }
}
