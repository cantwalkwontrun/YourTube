package com.liskovsoft.youtubeapi.feedback;

import com.liskovsoft.googlecommon.common.helpers.RetrofitHelper;
import com.liskovsoft.mediaserviceinterfaces.data.FeedbackReasons;
import com.liskovsoft.mediaserviceinterfaces.data.FeedbackReasons.FeedbackItem;
import com.liskovsoft.youtubeapi.feedback.models.FeedbackReason;
import com.liskovsoft.youtubeapi.feedback.models.FeedbackResponse;
import com.liskovsoft.youtubeapi.track.TrackingService;

import java.util.ArrayList;
import java.util.List;

import retrofit2.Call;

public class FeedbackService {
    private static FeedbackService sInstance;
    private final FeedbackApi mFeedbackApi;

    private FeedbackService() {
        mFeedbackApi = RetrofitHelper.create(FeedbackApi.class);
    }

    public static FeedbackService instance() {
        if (sInstance == null) {
            sInstance = new FeedbackService();
        }

        return sInstance;
    }

    public void markAsNotInterested(String feedbackToken) {
        Call<FeedbackResponse> wrapper = mFeedbackApi.setNotInterested(
                FeedbackApiHelper.getNotInterestedQuery(feedbackToken));
        requireProcessed(wrapper);

        TrackingService.instance().clearCache(); // fix when a user removed video from history and then play it immediately
    }

    private static FeedbackResponse requireProcessed(Call<FeedbackResponse> wrapper) {
        FeedbackResponse response = RetrofitHelper.requireMutation(wrapper);
        if (response == null || !response.isProcessed()) {
            throw new IllegalStateException("YouTube did not confirm the feedback");
        }
        return response;
    }

    public FeedbackReasons getReasons(String feedbackToken) {
        Call<FeedbackResponse> wrapper = mFeedbackApi.setNotInterested(
                FeedbackApiHelper.getNotInterestedQuery(feedbackToken));
        return getFeedbackReasons(wrapper);
    }

    static FeedbackReasons getFeedbackReasons(Call<FeedbackResponse> wrapper) {
        // This request submits the dismissal. Only the follow-up question is optional.
        FeedbackResponse feedbackResponse = requireProcessed(wrapper);
        if (feedbackResponse.getReasons() == null || feedbackResponse.getReasons().isEmpty()) {
            return emptyReasons();
        }

        List<FeedbackItem> feedbackItems = getFeedbackItems(feedbackResponse);

        return new FeedbackReasons() {
            @Override
            public String getTitle() {
                return feedbackResponse.getTitle();
            }

            @Override
            public List<FeedbackItem> getItems() {
                return feedbackItems;
            }
        };
    }
    
    private static List<FeedbackItem> getFeedbackItems(FeedbackResponse feedbackResponse) {
        List<FeedbackItem> feedbackItems = new ArrayList<>();
        for (FeedbackReason reason : feedbackResponse.getReasons()) {
            feedbackItems.add(new FeedbackItem() {
                @Override
                public String getTitle() {
                    return reason.getTitle();
                }

                @Override
                public String getToken() {
                    return reason.getToken();
                }
            });
        }
        return feedbackItems;
    }

    private static FeedbackReasons emptyReasons() {
        return new FeedbackReasons() {
            @Override
            public String getTitle() {
                return null;
            }

            @Override
            public List<FeedbackItem> getItems() {
                return null;
            }
        };
    }
}
