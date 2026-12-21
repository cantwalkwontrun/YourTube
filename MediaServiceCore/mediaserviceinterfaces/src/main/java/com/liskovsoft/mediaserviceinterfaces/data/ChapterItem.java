package com.liskovsoft.mediaserviceinterfaces.data;

public interface ChapterItem {
    default boolean isAutomatic(){return false;}
    String getTitle();
    long getStartTimeMs();
    String getCardImageUrl();
}
