package com.liskovsoft.smartyoutubetv2.common.misc;

import android.content.Context;
import android.util.Pair;

import com.liskovsoft.mediaserviceinterfaces.MediaItemService;
import com.liskovsoft.mediaserviceinterfaces.ServiceManager;
import com.liskovsoft.sharedutils.helpers.Helpers;
import com.liskovsoft.sharedutils.mylogger.Log;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.VideoGroup;
import com.liskovsoft.smartyoutubetv2.common.prefs.DeArrowData;
import com.liskovsoft.smartyoutubetv2.common.prefs.MainUIData;
import com.liskovsoft.smartyoutubetv2.common.prefs.common.DataChangeBase.OnDataChange;
import com.liskovsoft.youtubeapi.service.YouTubeServiceManager;

import java.util.ArrayList;
import java.util.List;

import io.reactivex.Observable;

public class UnlocalizedTitleProcessor implements OnDataChange, BrowseProcessor {
    private static final String TAG = UnlocalizedTitleProcessor.class.getSimpleName();
    private final OnItemReady mOnItemReady;
    private final MediaItemService mItemService;
    private final MainUIData mMainUIData;
    private final DeArrowData mDeArrowData;
    private final BrowseRequests mRequests = new BrowseRequests();

    public UnlocalizedTitleProcessor(Context context, OnItemReady onItemReady) {
        mOnItemReady = onItemReady;
        ServiceManager service = YouTubeServiceManager.instance();
        mItemService = service.getMediaItemService();
        mMainUIData = MainUIData.instance(context);
        mMainUIData.setOnChange(this);
        mDeArrowData = DeArrowData.instance(context);
        mDeArrowData.setOnChange(this);
    }

    @Override
    public void onDataChange() {
        if (!useOriginalTitles()) dispose();
    }

    private boolean useOriginalTitles() {
        // Older profiles can restore both sources. Prefer DeArrow in that case.
        return mMainUIData.isUnlocalizedTitlesEnabled() &&
                !(mDeArrowData.isDeArrowEnabled() && mDeArrowData.isReplaceTitlesEnabled());
    }

    @Override
    public void process(VideoGroup videoGroup) {
        if (!useOriginalTitles() || videoGroup == null || videoGroup.isEmpty()) {
            return;
        }

        List<Video> pending = new ArrayList<>();
        List<String> videoIds = getVideoIds(videoGroup, pending);
        if (videoIds.isEmpty()) return;
        mRequests.subscribe(Observable.fromIterable(videoIds)
                .flatMap(videoId -> mItemService.getUnlocalizedTitleObserve(videoId)
                        .map(newTitle -> new Pair<>(videoId, newTitle))
                        .doOnError(error -> Log.d(TAG, "Unlocalized title unavailable"))
                        .onErrorResumeNext(Observable.empty()))
                .doOnDispose(() -> {
                    for (Video video : pending) video.originalLanguageProcessed = false;
                }),
                title -> {
                    Video video = videoGroup.findVideoById(title.first);
                    if (video == null || !useOriginalTitles()) {
                        return;
                    }
                    video.unlocalizedTitle = title.second;
                    if (!Helpers.equals(video.title, video.unlocalizedTitle)) {
                        mOnItemReady.onItemReady(video);
                    }
                },
                error -> {
                    Log.d(TAG, "Unlocalized title: Cannot process the video");
                });
    }

    @Override
    public void dispose() {
        mRequests.clear();
    }

    private List<String> getVideoIds(VideoGroup videoGroup, List<Video> pending) {
        List<String> result = new ArrayList<>();

        for (Video video : videoGroup.getVideos()) {
            if (video.videoId == null || video.videoId.isEmpty() || video.originalLanguageProcessed) {
                continue;
            }
            video.originalLanguageProcessed = true;
            pending.add(video);
            result.add(video.videoId);
        }

        return result;
    }
}
