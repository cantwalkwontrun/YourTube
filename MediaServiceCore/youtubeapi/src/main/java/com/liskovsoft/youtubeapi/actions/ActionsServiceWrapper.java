package com.liskovsoft.youtubeapi.actions;

import com.liskovsoft.youtubeapi.channelgroups.ChannelGroupServiceImpl;
import com.liskovsoft.youtubeapi.notifications.NotificationStorage;
import com.liskovsoft.youtubeapi.service.internal.MediaServicePrefs;

/** Coordinates account actions and tracks subscription changes. */
public class ActionsServiceWrapper extends ActionsService {
    private static ActionsServiceWrapper sInstance;
    private static final java.util.concurrent.atomic.AtomicLong SUBSCRIPTIONS = new java.util.concurrent.atomic.AtomicLong();
    public static long subscriptionRevision() { return SUBSCRIPTIONS.get(); }

    public static ActionsServiceWrapper instance() {
        if (sInstance == null) {
            sInstance = new ActionsServiceWrapper();
        }

        return sInstance;
    }

    @Override
    public void subscribe(String channelId, String params) {
        long owner = MediaServicePrefs.INSTANCE.getGeneration();
        super.subscribe(channelId, params);
        if (owner == MediaServicePrefs.INSTANCE.getGeneration()) {
            ChannelGroupServiceImpl.subscribe(true, channelId, null, null);
            SUBSCRIPTIONS.incrementAndGet();
        }
    }

    @Override
    public void unsubscribe(String channelId) {
        long owner = MediaServicePrefs.INSTANCE.getGeneration();
        super.unsubscribe(channelId);
        if (owner == MediaServicePrefs.INSTANCE.getGeneration()) {
            ChannelGroupServiceImpl.subscribe(false, channelId, null, null);
            SUBSCRIPTIONS.incrementAndGet();
        }
    }

    @Override
    public void setLike(String videoId) {
        super.setLike(videoId);

        NotificationStorage.setLike(true);
    }

    @Override
    public void removeLike(String videoId) {
        super.removeLike(videoId);

        NotificationStorage.setLike(false);
    }

    @Override
    public void setDislike(String videoId) {
        super.setDislike(videoId);

        NotificationStorage.setLike(false);
    }

    @Override
    public void removeDislike(String videoId) {
        super.removeDislike(videoId);

        NotificationStorage.setLike(true);
    }
}
