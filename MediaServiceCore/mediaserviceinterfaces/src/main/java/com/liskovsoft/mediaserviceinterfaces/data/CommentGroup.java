package com.liskovsoft.mediaserviceinterfaces.data;

import androidx.annotation.Nullable;

import java.util.List;

/** A page of comments and the key for requesting subsequent results. */
public interface CommentGroup {
    @Nullable
    List<CommentItem> getComments();
    @Nullable
    String getNextCommentsKey();
}
