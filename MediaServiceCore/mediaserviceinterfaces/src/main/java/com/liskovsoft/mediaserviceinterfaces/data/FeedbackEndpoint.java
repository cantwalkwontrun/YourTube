package com.liskovsoft.mediaserviceinterfaces.data;

/** Panel identifier and parameters for requesting feedback options. */
public interface FeedbackEndpoint {
    String getPanelId();
    String getParams();
}
