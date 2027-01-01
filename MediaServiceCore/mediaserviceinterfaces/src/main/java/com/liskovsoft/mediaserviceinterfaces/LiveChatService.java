package com.liskovsoft.mediaserviceinterfaces;

import com.liskovsoft.mediaserviceinterfaces.data.ChatItem;
import io.reactivex.Observable;

/** Opens a stream of chat messages for a live chat key. */
public interface LiveChatService {
    Observable<ChatItem> openLiveChatObserve(String chatKey);
}
