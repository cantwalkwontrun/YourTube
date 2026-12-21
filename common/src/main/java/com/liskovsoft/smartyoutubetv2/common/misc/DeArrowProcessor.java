package com.liskovsoft.smartyoutubetv2.common.misc;

import android.content.Context;

import com.liskovsoft.mediaserviceinterfaces.ServiceManager;
import com.liskovsoft.mediaserviceinterfaces.MediaItemService;
import com.liskovsoft.sharedutils.mylogger.Log;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.VideoGroup;
import com.liskovsoft.smartyoutubetv2.common.prefs.DeArrowData;
import com.liskovsoft.smartyoutubetv2.common.prefs.common.DataChangeBase.OnDataChange;
import com.liskovsoft.youtubeapi.service.YouTubeServiceManager;

import java.util.ArrayList;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;


public class DeArrowProcessor implements OnDataChange, BrowseProcessor {
    private static final String TAG = DeArrowProcessor.class.getSimpleName();
    private final OnItemReady mOnItemReady;
    private final MediaItemService mItemService;
    private final DeArrowData mDeArrowData;
    private boolean mIsReplaceTitlesEnabled;
    private boolean mIsReplaceThumbnailsEnabled;
    private final BrowseRequests mRequests = new BrowseRequests();

    public DeArrowProcessor(Context context, OnItemReady onItemReady) {
        mOnItemReady = onItemReady;
        ServiceManager service = YouTubeServiceManager.instance();
        mItemService = service.getMediaItemService();
        mDeArrowData = DeArrowData.instance(context);
        mDeArrowData.setOnChange(this);
        initData();
    }

    @Override
    public void onDataChange() {
        initData();
        if (!mIsReplaceTitlesEnabled && !mIsReplaceThumbnailsEnabled) dispose();
    }

    private void initData() {
        mIsReplaceTitlesEnabled = mDeArrowData.isDeArrowEnabled() && mDeArrowData.isReplaceTitlesEnabled();
        mIsReplaceThumbnailsEnabled = mDeArrowData.isDeArrowEnabled() && mDeArrowData.isReplaceThumbnailsEnabled();
    }

    @Override
    public void process(VideoGroup videoGroup) {
        if ((!mIsReplaceTitlesEnabled && !mIsReplaceThumbnailsEnabled) || videoGroup == null || videoGroup.isEmpty()) {
            return;
        }

        Map<String,List<Video>> pending = pendingCards(videoGroup);
        if (pending.isEmpty()) return;
        mRequests.subscribe(mItemService.getDeArrowDataObserve(new ArrayList<>(pending.keySet()))
                .doOnComplete(() -> releasePending(pending))
                .doOnDispose(() -> releasePending(pending)),
                data -> {
                    if (!mDeArrowData.isDeArrowEnabled()) return;
                    apply(videoGroup, pending, data, mIsReplaceTitlesEnabled, mIsReplaceThumbnailsEnabled, mOnItemReady);
                },
                error -> {
                    releasePending(pending);
                    Log.d(TAG, "DeArrow cannot process the video");
                });
    }

    @Override
    public void dispose() {
        mRequests.clear();
    }

    static Map<String,List<Video>> pendingCards(VideoGroup group) {
        Map<String,List<Video>> pending = new LinkedHashMap<>();
        for (Video video : group.getVideos()) {
            if (video.videoId == null || video.videoId.isEmpty() || video.deArrowProcessed) continue;
            video.deArrowProcessed = true;
            List<Video> matches = pending.get(video.videoId);
            if (matches == null) pending.put(video.videoId, matches = new ArrayList<>());
            matches.add(video);
        }
        return pending;
    }

    static void releasePending(Map<String,List<Video>> pending) {
        for (List<Video> matches : pending.values()) {
            for (Video video : matches) video.deArrowProcessed = false;
        }
        pending.clear();
    }

    static void apply(VideoGroup group, Map<String,List<Video>> pending,
                      com.liskovsoft.mediaserviceinterfaces.data.DeArrowData data,
                      boolean titles, boolean thumbnails, OnItemReady ready) {
        List<Video> requested = pending.remove(data.getVideoId());
        if (requested == null) return;
        for (Video card : requested) {
            // Video.equals compares IDs. A recycled row may now contain a different card with that ID.
            if (!data.getVideoId().equals(card.videoId) || !stillPresent(group, card)) {
                card.deArrowProcessed = false;
                continue;
            }
            if (titles) card.deArrowTitle = data.getTitle();
            if (thumbnails) card.altCardImageUrl = data.getThumbnailUrl();
            ready.onItemReady(card);
        }
    }

    private static boolean stillPresent(VideoGroup group, Video card) {
        if (!group.isEmpty()) {
            for (Video current : group.getVideos()) if (current == card) return true;
        }
        return false;
    }
}
