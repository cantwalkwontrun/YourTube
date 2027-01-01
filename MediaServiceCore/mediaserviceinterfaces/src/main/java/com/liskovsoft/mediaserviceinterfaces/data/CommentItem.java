package com.liskovsoft.mediaserviceinterfaces.data;

import androidx.annotation.Nullable;

/** A comment with author, reply and voting details. */
public interface CommentItem {
    @Nullable
    String getId();
    @Nullable
    String getMessage();
    @Nullable
    String getAuthorName();
    @Nullable
    String getAuthorPhoto();
    @Nullable
    default String getAuthorChannelId() { return null; }
    @Nullable
    String getPublishedDate();
    @Nullable
    String getNestedCommentsKey();
    default boolean isChannelOwner() { return false; }
    boolean isLiked();
    default boolean isDisliked() { return false; }
    default boolean canVote() { return getNestedCommentsKey()!=null && !getNestedCommentsKey().isEmpty(); }
    @Nullable
    default String voteParams(boolean dislike, boolean remove) { return null; }
    @Nullable
    String getLikeCount();
    @Nullable
    String getReplyCount();
    boolean isEmpty();
}
