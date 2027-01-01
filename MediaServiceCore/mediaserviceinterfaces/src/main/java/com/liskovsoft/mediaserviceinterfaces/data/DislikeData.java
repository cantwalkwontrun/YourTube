package com.liskovsoft.mediaserviceinterfaces.data;

/** Video engagement counts including dislikes. */
public interface DislikeData {
    String getVideoId();
    String getLikeCount();
    String getDislikeCount();
    long getViewCount();
}
