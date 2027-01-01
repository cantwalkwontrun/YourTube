package com.liskovsoft.mediaserviceinterfaces.data;

/** A named chapter with a start time in milliseconds and a preview image. */
public interface ChapterItem {
    default boolean isAutomatic(){return false;}
    String getTitle();
    long getStartTimeMs();
    String getCardImageUrl();
}
