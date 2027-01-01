package com.liskovsoft.mediaserviceinterfaces;

import com.liskovsoft.mediaserviceinterfaces.data.CommentGroup;
import io.reactivex.Observable;

/** Loads comment or reply pages by key and submits votes. */
public interface CommentsService {
    Observable<CommentGroup> getCommentsObserve(String key);
    Observable<Void> toggleLikeObserve(String key);
    default Observable<Void> setLikedObserve(String key, boolean liked) { return toggleLikeObserve(key); }
    default Observable<Void> setVoteObserve(com.liskovsoft.mediaserviceinterfaces.data.CommentItem item, boolean dislike, boolean selected) {
        return Observable.error(new UnsupportedOperationException("Comment votes unavailable"));
    }
    Observable<Void> toggleDislikeObserve(String key);
}
