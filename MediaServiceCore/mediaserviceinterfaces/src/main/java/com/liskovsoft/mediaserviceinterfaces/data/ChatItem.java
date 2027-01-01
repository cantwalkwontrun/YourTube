package com.liskovsoft.mediaserviceinterfaces.data;

/** A live message and the identity of its author. */
public interface ChatItem {
    String getId();
    String getMessage();
    String getAuthorName();
    String getAuthorPhoto();
}
