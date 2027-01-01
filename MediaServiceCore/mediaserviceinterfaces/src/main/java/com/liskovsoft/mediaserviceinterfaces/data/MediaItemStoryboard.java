package com.liskovsoft.mediaserviceinterfaces.data;

/** Seek preview sheets with tile geometry, duration per sheet and indexed URLs. */
public interface MediaItemStoryboard {
    int getGroupDurationMS();
    Size getGroupSize();
    String getGroupUrl(int imgNum);
    interface Size {
        int getDurationEachMS();
        int getStartNum();
        int getWidth();
        int getHeight();
        int getRowCount();
        int getColCount();
    }
}
