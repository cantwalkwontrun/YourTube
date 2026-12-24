package com.liskovsoft.youtubeapi.actions;

import androidx.annotation.NonNull;

import com.liskovsoft.sharedutils.mylogger.Log;
import com.liskovsoft.youtubeapi.actions.models.ActionResult;
import com.liskovsoft.youtubeapi.browse.v1.BrowseService;
import com.liskovsoft.googlecommon.common.helpers.RetrofitHelper;

import retrofit2.Call;

public class ActionsService {
    private static final String TAG = ActionsService.class.getSimpleName();
    private final ActionsApi mActionsApi;

    public ActionsService() {
        mActionsApi = RetrofitHelper.create(ActionsApi.class);
    }

    public void setLike(String videoId) {
        Call<ActionResult> wrapper =
                mActionsApi.setLike(ActionsApiHelper.getLikeActionQuery(videoId));

        ActionResult.confirmed(RetrofitHelper.requireMutation(wrapper));
    }

    public void removeLike(String videoId) {
        Call<ActionResult> wrapper =
                mActionsApi.removeLike(ActionsApiHelper.getLikeActionQuery(videoId));

        ActionResult.confirmed(RetrofitHelper.requireMutation(wrapper));
    }

    public void setDislike(String videoId) {
        Call<ActionResult> wrapper =
                mActionsApi.setDislike(ActionsApiHelper.getLikeActionQuery(videoId));

        ActionResult.confirmed(RetrofitHelper.requireMutation(wrapper));
    }

    public void removeDislike(String videoId) {
        Call<ActionResult> wrapper =
                mActionsApi.removeDislike(ActionsApiHelper.getLikeActionQuery(videoId));

        ActionResult.confirmed(RetrofitHelper.requireMutation(wrapper));
    }

    /**
     * params needed for mobile notifications
     */
    public void subscribe(String channelId, String params) {
        if (channelId == null || channelId.trim().isEmpty()) {
            throw new IllegalArgumentException("No channel selected");
        }

        Call<ActionResult> wrapper =
                mActionsApi.subscribe(ActionsApiHelper.getSubscribeActionQuery(channelId, params));

        ActionResult.confirmed(RetrofitHelper.requireMutation(wrapper));
    }

    public void unsubscribe(String channelId) {
        if (channelId == null || channelId.trim().isEmpty()) {
            throw new IllegalArgumentException("No channel selected");
        }

        Call<ActionResult> wrapper =
                mActionsApi.unsubscribe(ActionsApiHelper.getSubscribeActionQuery(channelId, null));

        ActionResult.confirmed(RetrofitHelper.requireMutation(wrapper));
    }

    public void pauseWatchHistory() {
        Call<Void> wrapper = mActionsApi.pauseWatchHistory(ActionsApiHelper.getEmptyQuery());
        RetrofitHelper.get(wrapper);
    }

    public void resumeWatchHistory(java.util.Map<String, String> headers) {
        Call<Void> wrapper = mActionsApi.resumeWatchHistory(headers, ActionsApiHelper.getEmptyQuery());
        RetrofitHelper.get(wrapper, false);
    }

    public void clearWatchHistory(java.util.Map<String, String> headers) {
        Call<Void> wrapper = mActionsApi.clearWatchHistory(headers, ActionsApiHelper.getEmptyQuery());
        // Never supplement this owner's headers with a newly selected channel's page ID.
        com.liskovsoft.googlecommon.common.helpers.RetrofitOkHttpHelper.addAuthSkip(wrapper.request());
        RetrofitHelper.requireMutation(wrapper);
    }

    public void clearSearchHistory(java.util.Map<String, String> headers) {
        Call<Void> wrapper = mActionsApi.clearSearchHistory(headers, ActionsApiHelper.getEmptyQuery());
        com.liskovsoft.googlecommon.common.helpers.RetrofitOkHttpHelper.addAuthSkip(wrapper.request());
        RetrofitHelper.requireMutation(wrapper);
    }

    @NonNull
    private static BrowseService getBrowseService() {
        return BrowseService.instance();
    }
}
