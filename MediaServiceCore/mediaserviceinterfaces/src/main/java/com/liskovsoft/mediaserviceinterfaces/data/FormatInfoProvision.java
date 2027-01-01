package com.liskovsoft.mediaserviceinterfaces.data;

/** Tracks playback request context, cache freshness and synchronization. */
interface FormatInfoProvision {
    boolean isSynced();
    boolean isAuth();
    String getEventId();
    String getVisitorMonitoringData();
    String getOfParam();
    String getClickTrackingParams();
    void setClickTrackingParams(String clickTrackingParams);
    boolean isCacheActual();
    void sync(MediaItemFormatInfo formatInfo);
}
