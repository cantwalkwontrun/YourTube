package com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui;

import com.liskovsoft.mediaserviceinterfaces.data.ChatItem;

/** Retains the first terminal result for a callback attached after the stream closes. */
public class ChatReceiverImpl implements ChatReceiver {
    private Callback mCallback;
    private Boolean failure;

    @Override public synchronized void close(boolean failed) {
        if (failure != null) return;
        failure = failed;
        if (mCallback != null) mCallback.onClosed(failed);
    }

    @Override
    public synchronized void addChatItem(ChatItem chatItem) {
        if (failure == null && mCallback != null) {
            mCallback.onChatItem(chatItem);
        }
    }

    @Override
    public synchronized void setCallback(Callback callback) {
        mCallback = callback;
        if (callback != null && failure != null) callback.onClosed(failure);
    }
}
