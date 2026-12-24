package com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui;

import com.liskovsoft.mediaserviceinterfaces.data.ChatItem;

public interface ChatReceiver {
    interface Callback {
        void onChatItem(ChatItem chatItem);
        default void onClosed(boolean failed) {}
    }
    void addChatItem(ChatItem chatItem);
    void close(boolean failed);
    void setCallback(Callback callback);
}
