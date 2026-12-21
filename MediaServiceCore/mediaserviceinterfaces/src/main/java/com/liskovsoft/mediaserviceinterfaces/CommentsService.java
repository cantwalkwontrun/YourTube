package com.liskovsoft.mediaserviceinterfaces;

import com.liskovsoft.mediaserviceinterfaces.data.CommentGroup;
import io.reactivex.Observable;

public interface CommentsService {
    Observable<CommentGroup> getCommentsObserve(String key);
    Observable<Void> toggleLikeObserve(String key);
    default Observable<Void> setLikedObserve(String key, boolean liked) { return toggleLikeObserve(key); }
    Observable<Void> toggleDislikeObserve(String key);
}
