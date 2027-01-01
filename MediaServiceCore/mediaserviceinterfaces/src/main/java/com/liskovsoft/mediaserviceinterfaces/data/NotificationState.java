package com.liskovsoft.mediaserviceinterfaces.data;

/** A channel notification choice and its selection state. */
public interface NotificationState {
    boolean isSelected();
    String getTitle();
}
