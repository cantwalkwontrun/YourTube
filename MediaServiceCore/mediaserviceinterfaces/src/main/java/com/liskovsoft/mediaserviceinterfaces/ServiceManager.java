package com.liskovsoft.mediaserviceinterfaces;

/** Provides media services and controls cache and playback client selection. */
public interface ServiceManager {
    SignInService getSignInService();
    RemoteControlService getRemoteControlService();
    ContentService getContentService();
    MediaItemService getMediaItemService();
    LiveChatService getLiveChatService();
    CommentsService getCommentsService();
    NotificationsService getNotificationsService();
    ChannelGroupService getChannelGroupService();
    void invalidateCache();
    void invalidateFormatCache();
    void warmUpCacheIfNeeded();
    void switchNextClient();
    void switchNextClientNow();
    void switchNextSubsFormat();
    void reloadPlayerResponse(String videoId, String reloadPlaybackToken);
    void allowRestrictedVideos(boolean allow);
}
