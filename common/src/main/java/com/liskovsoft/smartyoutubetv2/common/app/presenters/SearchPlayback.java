package com.liskovsoft.smartyoutubetv2.common.app.presenters;

import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.VideoGroup;

/** A play intent belongs to just one submission, even when it has no results. */
final class SearchPlayback {
    private String pending;
    private boolean looking;

    void request(String query) {
        pending = query;
        looking = false;
    }

    void submit(String query) {
        looking = pending != null && pending.equals(query);
        pending = null;
    }

    Video take(VideoGroup group) {
        if (!looking || group == null || group.isEmpty()) return null;
        for (Video video : group.getVideos()) {
            if (video != null && video.videoId != null && !video.videoId.trim().isEmpty()) {
                looking = false;
                return video;
            }
        }
        return null;
    }
}
