package com.liskovsoft.mediaserviceinterfaces.data;

import java.util.List;

/** Feedback panel title and available reasons. */
public interface FeedbackReasons {
    String getTitle();
    List<FeedbackItem> getItems();

    interface FeedbackItem {
        String getTitle();
        String getToken();
    }
}
