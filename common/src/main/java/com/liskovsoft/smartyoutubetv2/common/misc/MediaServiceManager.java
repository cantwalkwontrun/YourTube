package com.liskovsoft.smartyoutubetv2.common.misc;

import android.content.Context;
import android.util.Pair;

import com.liskovsoft.mediaserviceinterfaces.ContentService;
import com.liskovsoft.mediaserviceinterfaces.MediaItemService;
import com.liskovsoft.mediaserviceinterfaces.ServiceManager;
import com.liskovsoft.mediaserviceinterfaces.NotificationsService;
import com.liskovsoft.mediaserviceinterfaces.SignInService;
import com.liskovsoft.mediaserviceinterfaces.SignInService.OnAccountChange;
import com.liskovsoft.mediaserviceinterfaces.oauth.Account;
import com.liskovsoft.mediaserviceinterfaces.data.MediaGroup;
import com.liskovsoft.mediaserviceinterfaces.data.MediaItem;
import com.liskovsoft.mediaserviceinterfaces.data.MediaItemFormatInfo;
import com.liskovsoft.mediaserviceinterfaces.data.MediaItemMetadata;
import com.liskovsoft.mediaserviceinterfaces.data.NotificationState;
import com.liskovsoft.mediaserviceinterfaces.data.PlaylistInfo;
import com.liskovsoft.sharedutils.helpers.MessageHelpers;
import com.liskovsoft.sharedutils.mylogger.Log;
import com.liskovsoft.sharedutils.rx.RxHelper;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.VideoGroup;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.service.VideoStateService;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.ChannelPresenter;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.ChannelUploadsPresenter;
import com.liskovsoft.smartyoutubetv2.common.prefs.AccountsData;
import com.liskovsoft.smartyoutubetv2.common.prefs.AppPrefs;
import com.liskovsoft.smartyoutubetv2.common.prefs.GeneralData;
import com.liskovsoft.smartyoutubetv2.common.prefs.MainUIData;
import com.liskovsoft.smartyoutubetv2.common.utils.LoadingManager;
import com.liskovsoft.smartyoutubetv2.common.utils.Utils;
import com.liskovsoft.youtubeapi.service.YouTubeServiceManager;

import io.reactivex.Observable;
import io.reactivex.disposables.Disposable;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

public class MediaServiceManager implements OnAccountChange {
    private static final String TAG = MediaServiceManager.class.getSimpleName();
    private static MediaServiceManager sInstance;
    private final MediaItemService mItemService;
    private final ContentService mContentService;
    private final SignInService mSignInService;
    private final NotificationsService mNotificationsService;
    private Disposable mMetadataAction;
    private Disposable mUploadsAction;
    private Disposable mRowsAction;
    private Disposable mSubscribedChannelsAction;
    private Disposable mFormatInfoAction;
    private Disposable mPlaylistGroupAction;
    private Disposable mPlaylistInfosAction;
    private final HistoryWrites mHistoryWrites = new HistoryWrites();
    private static final int MIN_GRID_GROUP_SIZE = 13;
    private static final int MIN_ROW_GROUP_SIZE = 5;
    private static final int MIN_SCALED_GRID_GROUP_SIZE = 35;
    private static final int MIN_SCALED_ROW_GROUP_SIZE = 10;
    private final Map<Integer, Pair<Integer, Long>> mContinuations = new HashMap<>();
    private final List<AccountChangeListener> mAccountListeners = new CopyOnWriteArrayList<>();

    public interface OnMetadata {
        void onMetadata(MediaItemMetadata metadata);
    }

    public interface OnMediaGroup {
        void onMediaGroup(MediaGroup group);
    }

    public interface OnMediaGroupList {
        void onMediaGroupList(List<MediaGroup> groupList);
    }

    public interface OnFormatInfo {
        void onFormatInfo(MediaItemFormatInfo formatInfo);
    }

    public interface OnAccountList {
        void onAccountList(List<Account> accountList);
    }

    public interface OnPlaylistInfos {
        void onPlaylistInfos(List<PlaylistInfo> playlistInfos);
    }

    public interface AccountChangeListener {
        void onAccountChanged(Account account);
    }

    public interface OnError {
        void onError(Throwable error);
    }

    public interface OnComplete {
        void onComplete();
    }

    private MediaServiceManager() {
        ServiceManager service = YouTubeServiceManager.instance();
        mItemService = service.getMediaItemService();
        mContentService = service.getContentService();
        mSignInService = service.getSignInService();
        mNotificationsService = service.getNotificationsService();

        historyProfile = AppPrefs.accountKey(mSignInService.getSelectedAccount());
        mSignInService.addOnAccountChange(this);
    }

    public static MediaServiceManager instance() {
        if (sInstance == null) {
            sInstance = new MediaServiceManager();
        }

        return sInstance;
    }

    public void loadMetadata(MediaItem mediaItem, OnMetadata onMetadata) {
        loadMetadata(mediaItem, onMetadata, null, null);
    }

    /**
     * NOTE: Load suggestions from MediaItem isn't robust. Because playlistId may be initialized from RemoteControlManager.
     */
    public void loadMetadata(MediaItem mediaItem, OnMetadata onMetadata, OnError onError, OnComplete onComplete) {
        loadMetadata(Video.from(mediaItem), onMetadata, onError, onComplete);
    }

    public void loadMetadata(Video video, OnMetadata onMetadata) {
        loadMetadata(video, onMetadata, null, null);
    }

    public void loadMetadata(Video video, OnMetadata onMetadata, OnError onError, OnComplete onComplete) {
        if (video == null) {
            return;
        }

        RxHelper.disposeActions(mMetadataAction);

        Observable<MediaItemMetadata> observable;

        // NOTE: Load suggestions from mediaItem isn't robust. Because playlistId may be initialized from RemoteControlManager.
        // Video might be loaded from Channels section (has playlistParams)
        if (video.mediaItem != null) {
            // Use additional data like playlist id
            observable = mItemService.getMetadataObserve(video.mediaItem);
        } else {
            // Simply load
            observable = mItemService.getMetadataObserve(video.videoId, video.getPlaylistId(), video.playlistIndex, video.playlistParams);
        }

        mMetadataAction = observable
                .subscribe(
                        onMetadata::onMetadata,
                        error -> {
                            Log.e(TAG, "loadMetadata error: %s", error.getMessage());
                            if (onError != null) {
                                onError.onError(error);
                            }
                        },
                        () -> {
                            if (onComplete != null) {
                                onComplete.onComplete();
                            }
                        }
                );
    }

    public void loadChannelUploads(Video item, OnMediaGroup onMediaGroup) {
        if (item == null) {
            return;
        }

        loadChannelUploads(item.mediaItem, onMediaGroup);
    }

    public void loadChannelUploads(MediaItem item, OnMediaGroup onMediaGroup) {
        if (item == null) {
            return;
        }

        RxHelper.disposeActions(mUploadsAction);

        Observable<MediaGroup> observable = mContentService.getGroupObserve(item);

        mUploadsAction = observable
                .subscribe(
                        onMediaGroup::onMediaGroup,
                        error -> {
                            onMediaGroup.onMediaGroup(null);
                            Log.e(TAG, "loadChannelUploads error: %s", error.getMessage());
                        }
                );
    }

    public void loadSubscribedChannels(OnMediaGroup onMediaGroup) {
        RxHelper.disposeActions(mSubscribedChannelsAction);

        Observable<MediaGroup> observable = mContentService.getSubscribedChannelsByNewContentObserve();

        mSubscribedChannelsAction = observable
                .subscribe(
                        onMediaGroup::onMediaGroup,
                        error -> Log.e(TAG, "loadSubscribedChannels error: %s", error.getMessage())
                );
    }

    private void loadChannelRows(Video item, OnMediaGroupList onMediaGroupList) {
        loadChannelRows(item, onMediaGroupList, null, null);
    }

    private void loadChannelRows(Video item, OnMediaGroupList onMediaGroupList, OnError onError, OnComplete onComplete) {
        if (item == null) {
            return;
        }

        RxHelper.disposeActions(mRowsAction);

        Observable<List<MediaGroup>> observable = item.mediaItem != null ?
                mContentService.getChannelObserve(item.mediaItem) : mContentService.getChannelObserve(item.channelId);

        mRowsAction = observable
                .subscribe(
                        onMediaGroupList::onMediaGroupList,
                        error -> {
                            Log.e(TAG, "loadChannelRows error: %s", error.getMessage());
                            if (onError != null) {
                                onError.onError(error);
                            }
                        },
                        () -> {
                            if (onComplete != null) {
                                onComplete.onComplete();
                            }
                        }
                );
    }

    public void loadChannelPlaylist(Video item, OnMediaGroup callback) {
        loadChannelRows(
                item,
                mediaGroupList -> callback.onMediaGroup(mediaGroupList.get(0))
        );
    }

    public void loadFormatInfo(Video item, OnFormatInfo onFormatInfo) {
        if (item == null) {
            return;
        }

        RxHelper.disposeActions(mFormatInfoAction);

        Observable<MediaItemFormatInfo> observable = mItemService.getFormatInfoObserve(item.videoId);

        mFormatInfoAction = observable
                .subscribe(
                        onFormatInfo::onFormatInfo,
                        error -> Log.e(TAG, "loadFormatInfo error: %s", error.getMessage())
                );
    }

    public void loadPlaylists(Video item, OnMediaGroup onPlaylistGroup) {
        if (item == null) {
            return;
        }

        RxHelper.disposeActions(mPlaylistGroupAction);

        Observable<MediaGroup> observable = mContentService.getPlaylistsObserve();

        mPlaylistGroupAction = observable
                .subscribe(
                        onPlaylistGroup::onMediaGroup,
                        error -> Log.e(TAG, "loadPlaylists error: %s", error.getMessage())
                );
    }

    public void getPlaylistInfos(OnPlaylistInfos onPlaylistInfos) {
        RxHelper.disposeActions(mPlaylistInfosAction);

        Observable<List<PlaylistInfo>> observable = mItemService.getPlaylistsInfoObserve(null);

        mPlaylistInfosAction = observable
                .subscribe(
                        onPlaylistInfos::onPlaylistInfos,
                        error -> Log.e(TAG, "getPlaylistInfos error: %s", error.getMessage())
                );
    }

    public void loadAccounts(OnAccountList onAccountList) {
        onAccountList.onAccountList(mSignInService.getAccounts());
    }

    public void authCheck(Runnable onSuccess, Runnable onError) {
        if (onSuccess == null && onError == null) {
            return;
        }

        if (mSignInService.isSigned()) {
            if (onSuccess != null) {
                onSuccess.run();
            }
        } else {
            if (onError != null) {
                onError.run();
            }
        }
    }

    public void disposeActions() {
        RxHelper.disposeActions(mMetadataAction, mUploadsAction, mRowsAction, mSubscribedChannelsAction);
    }

    /**
     * Most tiny ui has 8 cards in a row or 24 in grid.
     */
    public boolean shouldContinueGridGroup(Context context, VideoGroup group) {
        return shouldContinueTheGroup(context, group, true);
    }

    public boolean shouldContinueRowGroup(Context context, VideoGroup group) {
        return shouldContinueTheGroup(context, group,false);
    }

    /**
     * Most tiny ui has 8 cards in a row or 24 in grid.
     */
    public boolean shouldContinueTheGroup(Context context, VideoGroup group, boolean isGrid) {
        if (group == null || group.getMediaGroup() == null) {
            return false;
        }

        Pair<Integer, Long> sizeTimestamp = mContinuations.get(group.getId());

        long currentTimeMillis = System.currentTimeMillis();
        if (sizeTimestamp != null && currentTimeMillis - sizeTimestamp.second > 3_000) { // seems that section is refreshed
            sizeTimestamp = null;
        }

        int prevSize = sizeTimestamp != null ? sizeTimestamp.first : 0;
        int newSize = Math.max(group.getSize(), 0);
        int totalSize = prevSize + newSize;

        MainUIData mainUIData = MainUIData.instance(context);

        boolean isScaledUIEnabled = mainUIData.getUIScale() < 0.8f || mainUIData.getVideoGridScale() < 0.8f;
        int minScaledSize = isGrid ? MIN_SCALED_GRID_GROUP_SIZE : MIN_SCALED_ROW_GROUP_SIZE;
        int minSize = isGrid ? MIN_GRID_GROUP_SIZE : MIN_ROW_GROUP_SIZE;
        boolean groupTooSmall = isScaledUIEnabled ? totalSize < minScaledSize : totalSize < minSize;

        mContinuations.put(group.getId(), new Pair<>(groupTooSmall ? totalSize : 0, currentTimeMillis));

        return groupTooSmall;
    }

    private static final java.util.concurrent.Executor ACCOUNT_WRITES =
            java.util.concurrent.Executors.newSingleThreadExecutor();

    public static void changeAccount(Runnable mutation, Runnable completion) {
        ACCOUNT_WRITES.execute(() -> {
            mutation.run();
            new android.os.Handler(android.os.Looper.getMainLooper()).post(completion);
        });
    }

    private volatile Object historyRequest;
    private String historyProfile;
    public long historyRevision() { return mSignInService.selectionRevision(); }

    // A metadata refresh can replace the Account object without switching profiles.
    private boolean sameHistoryProfile(Account owner, Account current, long revision) {
        return revision == historyRevision() && (owner == current ||
                (owner != null && current != null && !owner.isEmpty() && !current.isEmpty() &&
                owner.getProfileKey().equals(current.getProfileKey())));
    }

    public void applyHistoryState(int state) {
        applyHistoryState(getSelectedAccount(), state);
    }

    public void applyHistoryState(Account account, int state) {
        long revision = historyRevision();
        if (!sameHistoryProfile(account, getSelectedAccount(), revision)) return;
        historyProfile = AppPrefs.accountKey(account);
        Object request = new Object();
        historyRequest = request;
        if (state == GeneralData.HISTORY_ENABLED) {
            if (account == null) return;
            RxHelper.runAsyncUser(() -> {
                Account current = getSelectedAccount();
                if (request == historyRequest && sameHistoryProfile(account, current, revision)) {
                    mContentService.resumeHistoryFor(current);
                }
            });
        } else if (state == GeneralData.HISTORY_DISABLED) {
            // Local pause must never disable watch history on other clients.
            mHistoryWrites.clear();
        }
    }

    public void clearHistory(Context context, Account owner, long revision, Runnable onFinish) {
        if (!sameHistoryProfile(owner, getSelectedAccount(), revision)) return;
        mHistoryWrites.clear();
        VideoStateService.instance(context).clear();
        java.util.concurrent.atomic.AtomicBoolean completed = new java.util.concurrent.atomic.AtomicBoolean();
        RxHelper.runAsyncUser(() -> {
            Account current = getSelectedAccount();
            if (!sameHistoryProfile(owner, current, revision)) return;
            if (current != null) mContentService.clearHistoryFor(current);
            completed.set(true);
        }, error -> {
            if (sameHistoryProfile(owner, getSelectedAccount(), revision)) MessageHelpers.showMessage(context, "Could not clear YouTube watch history");
        }, () -> {
            if (completed.get() && sameHistoryProfile(owner, getSelectedAccount(), revision) && onFinish != null) onFinish.run();
        });
    }

    public void confirmClearSearchHistory(Context context, Runnable onSuccess) {
        confirmClearSearchHistory(context, historyRevision(), onSuccess);
    }

    public void confirmClearSearchHistory(Context context, long revision, Runnable onSuccess) {
        Account owner = getSelectedAccount();
        if (revision != historyRevision()) return;
        String warning = owner == null ? "Delete this profile's saved searches on this TV?" :
                "Delete this profile's saved searches on this TV and in the signed-in YouTube account?";
        com.liskovsoft.smartyoutubetv2.common.utils.AppDialogUtil.showConfirmationDialog(context, warning,
                () -> clearSearchHistory(context, owner, revision, onSuccess));
    }

    private void clearSearchHistory(Context context, Account owner, long revision, Runnable onSuccess) {
        if (!sameHistoryProfile(owner, getSelectedAccount(), revision)) return;
        java.util.concurrent.atomic.AtomicBoolean completed = new java.util.concurrent.atomic.AtomicBoolean();
        RxHelper.runAsyncUser(() -> {
            Account current = getSelectedAccount();
            if (!sameHistoryProfile(owner, current, revision)) return;
            mContentService.clearSearchHistoryFor(current, revision);
            completed.set(true);
        }, error -> {
            if (sameHistoryProfile(owner, getSelectedAccount(), revision)) MessageHelpers.showMessage(context, "Could not clear search history");
        }, () -> {
            if (completed.get() && sameHistoryProfile(owner, getSelectedAccount(), revision) && onSuccess != null) onSuccess.run();
        });
    }

    public void removeSearchTag(String tag, long revision) {
        Account owner = getSelectedAccount();
        if (revision != historyRevision()) return;
        RxHelper.runAsyncUser(() -> {
            // Selection swaps the local search store under this same lock.
            synchronized (mSignInService) {
                if (sameHistoryProfile(owner, getSelectedAccount(), revision)) mContentService.removeSearchTag(tag);
            }
        });
    }

    public void updateHistory(Video video, long positionMs) {
        updateHistory(video, positionMs, AppPrefs.accountKey(getSelectedAccount()));
    }

    public void updateHistory(Video video, long positionMs, String expectedProfile) {
        if (video == null || video.videoId == null) {
            return;
        }

        // Account selection can advance before the main thread reloads local history.
        long revision = historyRevision();
        Account account = getSelectedAccount();
        if (!java.util.Objects.equals(expectedProfile, AppPrefs.accountKey(account))) return;

        Observable<Void> historyObservable;

        if (video.mediaItem != null) {
            historyObservable = mItemService.updateHistoryPositionObserve(video.mediaItem, positionMs / 1_000f);
        } else { // video launched form ATV channels
            historyObservable = mItemService.updateHistoryPositionObserve(video.videoId, positionMs / 1_000f);
        }

        mHistoryWrites.enqueue(video.videoId, Observable.defer(() -> {
            if (!sameHistoryProfile(account, getSelectedAccount(), revision)) return Observable.<Void>empty();
            return historyObservable
                    .doOnError(error -> { if (sameHistoryProfile(account, getSelectedAccount(), revision)) setHistoryBroken(true); })
                    .doOnComplete(() -> { if (sameHistoryProfile(account, getSelectedAccount(), revision)) setHistoryBroken(false); });
        }));
    }

    public void hideNotification(Video item) {
        if (item != null && item.belongsToNotifications()) {
            RxHelper.execute(mNotificationsService.hideNotificationObserve(item.mediaItem));
        }
    }

    public void setNotificationState(NotificationState state, OnError onError) {
        RxHelper.execute(mNotificationsService.setNotificationStateObserve(state), onError::onError);
    }

    public final class Selection {
        private final long revision = historyRevision();
        private final Account account = getSelectedAccount();
        public boolean current() {
            return sameHistoryProfile(account, getSelectedAccount(), revision);
        }
    }

    public Selection selection() { return new Selection(); }

    public void changeWatchLater(Video video, boolean add, Runnable success, Runnable failed) {
        changeWatchLater(video, add, success, success, failed);
    }

    public void changeWatchLater(Video video, boolean add, Runnable success, Runnable moved, Runnable failed) {
        if (Video.isEmpty(video) || !mSignInService.isSigned()) { failed.run(); return; }
        Selection owner = selection();
        String videoId = video.videoId;
        // Keep lookup, mutation and confirmation in one subscription. Never retry the write.
        Observable<Runnable> change = mItemService.getPlaylistsInfoObserve(videoId)
                .firstOrError().flattenAsObservable(items -> items)
                .filter(item -> "WL".equals(item.getPlaylistId())).firstOrError()
                .flatMap(list -> {
                    // Match the writer when a recently edited checkbox is still stale.
                    Boolean recent = mItemService.recentWatchLaterEdit(videoId);
                    boolean selected = recent != null ? recent : list.isSelected();
                    if (!owner.current() || (!add && !selected))
                        return io.reactivex.Single.<Runnable>error(new IllegalStateException("Watch Later unavailable"));
                    return (add ? WatchLater.save(mItemService, videoId, null, owner::current)
                            : WatchLater.remove(mItemService, videoId, owner::current))
                            .map(confirmed -> add && selected ? moved : success);
                }).toObservable();
        RxHelper.execute(change, action -> action.run(), error -> failed.run());
    }

    public void addToWatchLaterPlaylist(Video video) {
        addRemoveFromWatchLaterPlaylist(video, true);
    }

    public void removeFromWatchLaterPlaylist(Video video) {
        addRemoveFromWatchLaterPlaylist(video, false);
    }

    public void addRemoveFromWatchLaterPlaylist(Video video, boolean isAdd) {
        changeWatchLater(video, isAdd, () -> {}, () -> Log.e(TAG, "Watch Later update unconfirmed"));
    }

    public void addAccountListener(AccountChangeListener listener) {
        if (!mAccountListeners.contains(listener)) {
            if (listener instanceof AccountsData ||
                listener instanceof AppPrefs) {
                mAccountListeners.add(0, listener); // data classes should be called before regular listeners
            } else {
                mAccountListeners.add(listener);
            }
        }
    }

    public void removeAccountListener(AccountChangeListener listener) {
        mAccountListeners.remove(listener);
    }

    public Account getSelectedAccount() {
        return mSignInService.getSelectedAccount();
    }

    public String printAccountDebugInfo() {
        return mSignInService.printDebugInfo();
    }

    @Override
    public void onAccountChanged(Account account) {
        if (account != getSelectedAccount()) return;
        // Removing an inactive account also publishes an account-list notification.
        // Metadata sync can replace the selected object without changing its profile.
        String profile = AppPrefs.accountKey(account);
        boolean switched = !java.util.Objects.equals(profile, historyProfile);
        if (switched) {
            historyProfile = profile;
            historyRequest = null;
            mHistoryWrites.clear();
        }
        for (AccountChangeListener listener : mAccountListeners) {
            listener.onAccountChanged(account);
        }
        Context context = com.liskovsoft.sharedutils.prefs.GlobalPreferences.context();
        if (switched && context != null) applyHistoryState(account, GeneralData.instance(context).getHistoryState());
    }

    /**
     * Selecting right presenter for the channel.<br/>
     * Channels could be of two types: regular (usr channel) and playlist channel (contains single row, try search: 'Mon mix')
     */
    public static void chooseChannelPresenter(Context context, Video item) {
        if (item.hasVideo() || item.hasReloadPageKey()) { // a channel item from Channels section
            ChannelPresenter.instance(context).openChannel(item);
            return;
        }

        LoadingManager.showLoading(context, true);

        AtomicInteger atomicIndex = new AtomicInteger(-1);

        MediaServiceManager.instance().loadChannelRows(item, groups -> {
            LoadingManager.showLoading(context, false);

            if (groups == null || groups.isEmpty()) {
                return;
            }

            MediaGroup firstGroup = groups.get(0);
            int type = firstGroup.getType();

            if (type == MediaGroup.TYPE_CHANNEL_UPLOADS) {
                if (atomicIndex.incrementAndGet() == 0) {
                    ChannelUploadsPresenter.instance(context).clear();
                    ChannelUploadsPresenter.instance(context).setChannel(item);
                }
                // NOTE: Crashes RecycleView IndexOutOfBoundsException when doing add immediately after clear
                Utils.postDelayed(() -> {
                    ChannelUploadsPresenter presenter = ChannelUploadsPresenter.instance(context);
                    if (presenter.getChannel() == item) presenter.update(firstGroup);
                }, 100);
            } else if (type == MediaGroup.TYPE_CHANNEL) {
                if (atomicIndex.incrementAndGet() == 0) {
                    ChannelPresenter.instance(context).clear();
                    ChannelPresenter.instance(context).setChannel(item);
                }
                // NOTE: Crashes RecycleView IndexOutOfBoundsException when doing add immediately after clear
                Utils.postDelayed(() -> {
                    ChannelPresenter presenter = ChannelPresenter.instance(context);
                    if (presenter.getChannel() == item) presenter.updateRows(groups);
                }, 100);
            } else {
                MessageHelpers.showMessage(context, "Unknown type of channel");
            }
        }, error -> LoadingManager.showLoading(context, false), () -> LoadingManager.showLoading(context, false));
    }

    private void setHistoryBroken(boolean isBroken) {
        VideoStateService stateService = VideoStateService.instance(null);

        if (stateService != null) {
            stateService.setHistoryBroken(isBroken);
        }
    }
}
