package com.liskovsoft.youtubeapi.feedback;

import com.liskovsoft.mediaserviceinterfaces.data.FeedbackReasons;
import com.liskovsoft.youtubeapi.feedback.models.FeedbackReason;
import com.liskovsoft.youtubeapi.feedback.models.FeedbackResponse;
import java.lang.reflect.Proxy;
import java.util.Collections;
import java.util.List;
import okhttp3.ResponseBody;
import org.junit.Test;
import retrofit2.Call;
import retrofit2.Response;
import static org.junit.Assert.*;

public class FeedbackServiceTest {
    @SuppressWarnings("unchecked")
    private static FeedbackReasons submit(Response<FeedbackResponse> response) {
        Call<FeedbackResponse> call = (Call<FeedbackResponse>) Proxy.newProxyInstance(
                Call.class.getClassLoader(), new Class<?>[]{Call.class}, (proxy, method, args) -> {
                    assertEquals("execute", method.getName());
                    return response;
                });
        return FeedbackService.getFeedbackReasons(call);
    }

    @Test(expected = IllegalStateException.class)
    public void rejectedDismissalDoesNotLookLikeSuccessWithoutReasons() {
        submit(Response.error(403, ResponseBody.create(null, "rejected")));
    }

    @Test(expected = IllegalStateException.class)
    public void missingResponseFails() {
        submit(null);
    }

    @Test(expected = IllegalStateException.class)
    public void missingBodyFails() {
        submit(Response.success(null));
    }

    @Test(expected = IllegalStateException.class)
    public void unprocessedFeedbackFailsEvenOnHttpSuccess() {
        submit(Response.success(new FeedbackResponse()));
    }

    @Test public void processedDismissalCanHaveNoFollowUp() {
        FeedbackReasons reasons = submit(Response.success(new FeedbackResponse() {
            @Override public boolean isProcessed() { return true; }
        }));
        assertNull(reasons.getItems());
    }

    @Test public void processedDismissalPreservesFollowUp() {
        FeedbackReasons reasons = submit(Response.success(new FeedbackResponse() {
            @Override public boolean isProcessed() { return true; }
            @Override public List<FeedbackReason> getReasons() {
                return Collections.singletonList(new FeedbackReason() {
                    @Override public String getTitle() { return "Already watched"; }
                    @Override public String getToken() { return "follow-up"; }
                });
            }
        }));
        assertEquals("Already watched", reasons.getItems().get(0).getTitle());
        assertEquals("follow-up", reasons.getItems().get(0).getToken());
    }
}
