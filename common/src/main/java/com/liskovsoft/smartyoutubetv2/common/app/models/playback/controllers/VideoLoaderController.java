package com.liskovsoft.smartyoutubetv2.common.app.models.playback.controllers;

import android.os.Build.VERSION;

import com.liskovsoft.mediaserviceinterfaces.MediaItemService;
import com.liskovsoft.mediaserviceinterfaces.ServiceManager;
import com.liskovsoft.mediaserviceinterfaces.data.MediaFormat;
import com.liskovsoft.mediaserviceinterfaces.data.MediaItemFormatInfo;
import com.liskovsoft.sharedutils.helpers.Helpers;
import com.liskovsoft.sharedutils.helpers.MessageHelpers;
import com.liskovsoft.sharedutils.mylogger.Log;
import com.liskovsoft.sharedutils.rx.RxHelper;
import com.liskovsoft.smartyoutubetv2.common.R;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Playlist;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.BasePlayerController;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.manager.PlayerConstants;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.AppDialogPresenter;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.dialogs.VideoActionPresenter;
import com.liskovsoft.smartyoutubetv2.common.app.views.PlaybackView;
import com.liskovsoft.smartyoutubetv2.common.misc.MediaServiceManager;
import com.liskovsoft.smartyoutubetv2.common.prefs.PlayerData;
import com.liskovsoft.smartyoutubetv2.common.utils.Utils;
import com.liskovsoft.youtubeapi.service.YouTubeServiceManager;

import io.reactivex.disposables.Disposable;

public class VideoLoaderController extends BasePlayerController {
    private static final String TAG = VideoLoaderController.class.getSimpleName();
    private final Playlist mPlaylist;
    private Video mPendingVideo;
    private SuggestionsController mSuggestionsController;
    private ErrorFixerController mErrorFixerController;
    private Disposable mFormatInfoAction;
    private final Runnable mReloadVideo = () -> {
        getMainController().onNewVideo(getVideo());
    };
    private Runnable mBackoffRetry;
    private Runnable mLoadNext;
    private long mLoadGeneration;
    private Runnable mMetadataSync;
    private long pendingEndRevision = -1;
    private int metadataWaits;
    private final Runnable mRestartEngine = () -> {
        if (getPlayer() != null) {
            getPlayer().restartEngine(); // properly save position of the current track
        }
    };
    private Runnable mPendingDialogEnd;
    private final Runnable mOnApplyPlaybackMode = () -> {
        Runnable completion = mPendingDialogEnd;
        mPendingDialogEnd = null;
        if (completion != null) completion.run();
    };
    private final Runnable mShowProgressBar = () -> {
        if (getPlayer() != null) {
            getPlayer().showProgressBar(true);
        }
    };

    public VideoLoaderController() {
        mPlaylist = Playlist.instance();
    }

    @Override
    public void onInit() {
        mSuggestionsController = getController(SuggestionsController.class);
        mErrorFixerController = getController(ErrorFixerController.class);
    }

    @Override
    public void onNewVideo(Video item) {
        if (item == null) {
            return;
        }

        cancelBackoff();
        if (item.playDownload && mPlaylist.contains(item)) {
            // The Downloads screen seeds the complete queue before opening a row.
            // Re-adding a selected row would move it behind the remaining items.
            item.fromQueue = false;
        } else if (item.isRemote && !item.fromQueue) {
            mPlaylist.selectRemote(item);
        } else if (!item.fromQueue && !item.belongsToPlaybackQueue()) {
            mPlaylist.add(item);
        } else {
            item.fromQueue = false;
        }

        if (getPlayer() != null && getPlayer().isEngineInitialized()) { // player is initialized
            // Fix improperly resized video after exit from PIP (Device Formuler Z8 Pro)
            mPendingVideo = null;
            loadVideo(item); // force play immediately even the same video
        } else {
            mPendingVideo = item;
        }
    }

    public void cancelRemoteLoad(Video video) {
        if (mPendingVideo == video) mPendingVideo = null;
        disposeActions();
    }

    @Override
    public void onEngineInitialized() {
        if (getPlayer() == null) {
            return;
        }
        
        loadVideo(Helpers.firstNonNull(mPendingVideo, getVideo()));
        getPlayer().setButtonState(R.id.action_repeat, getPlayerData().getPlaybackMode());
        mPendingVideo = null;
    }

    @Override
    public void onEngineReleased() {
        disposeActions();
    }

    @Override
    public void onFinish() {
        cancelBackoff();
    }

    @Override
    public void onPlay() {
        cancelBackoff();
    }

    @Override
    public void onVideoLoaded(Video video) {
        if (getPlayer() == null || video == null || video != getVideo()) {
            return;
        }
        
        getPlayer().setButtonState(R.id.action_repeat, video.finishOnEnded ? PlayerConstants.PLAYBACK_MODE_CLOSE : getPlayerData().getPlaybackMode());
        // Can't set title at this point
        //checkSleepTimer();
    }

    @Override
    public boolean onPreviousClicked() {
        loadPrevious();

        return true;
    }

    @Override
    public boolean onNextClicked() {
        if (getGeneralData().isChildModeEnabled()) {
            onPlayEnd();
        } else {
            loadNext();
        }

        return true;
    }

    public void loadPrevious() {
        if (getPlayer() == null) {
            return;
        }

        openPrevious(mSuggestionsController.getPrevious());
    }

    private void openPrevious(Video previous) {
        if (previous == null) return;
        mPlaylist.selectPrevious(previous);
        openVideoInt(previous);

        if (getPlayerTweaksData().isPlayerUiOnNextEnabled()) {
            getPlayer().showOverlay(true);
        }
    }

    public void loadNext() {
        loadNext(false);
    }

    void loadNext(boolean playbackEnded) {
        if (getPlayer() == null || getVideo() == null) {
            return;
        }

        Video current = getVideo();
        if (current.isRemote && mSuggestionsController.awaitingPhoneQueue()) {
            CastJournal.event("next_wait",current,getPlayer().getPositionMs(),"");
            // Phone Next and the remote button share this bounded metadata wait.
            // A manual Next must not replace the completion that stops an exhausted queue.
            if (playbackEnded) {
                retryEnd(current, 100, endTolerance(current));
            } else if (mMetadataSync == null || pendingEndRevision != getPlayer().transportRevision()) {
                Utils.removeCallbacks(mMetadataSync);
                pendingEndRevision = -1;
                mMetadataSync = transportCallback(this::loadNext);
                Utils.postDelayed(mMetadataSync, 100);
            }
            return;
        }

        Video next = mSuggestionsController.getNext();
        if (current.isRemote) CastJournal.event("next_choice",current,getPlayer().getPositionMs(),
                "chosen="+CastJournal.id(next==null ? null : next.videoId)+" upcoming="+CastJournal.videos(mPlaylist.getAllAfterCurrent()));

        if (next != null) {
            openVideoInt(next);
        } else if (!current.playDownload && !current.isSynced) {
            waitMetadataSync(current, true, playbackEnded);
        } else if (playbackEnded) {
            // Only an actual completion (including a missing final segment) clears
            // playback intent. A manual Next with no successor is a no-op.
            getPlayer().setPlayWhenReady(false);
        }

        if (getPlayerTweaksData().isPlayerUiOnNextEnabled()) {
            getPlayer().showOverlay(true);
        }
    }

    @Override
    public void onPlayEnd() {
        if (getPlayer() == null) {
            return;
        }

        if (getVideo()!=null && (getVideo().playDownload || mPlaylist.inDownloads())) {
            Video next = mSuggestionsController.getNext();
            int mode = getPlaybackMode();
            if (next == null && mode == PlayerConstants.PLAYBACK_MODE_PAUSE) {
                stopPlayback();
                return;
            }
            boolean repeatLast = next == null && mode == PlayerConstants.PLAYBACK_MODE_ONE;
            if (repeatLast || (getPlayerTweaksData().isQueueRespectsPlaybackMode() &&
                    (mode == PlayerConstants.PLAYBACK_MODE_ONE || mode == PlayerConstants.PLAYBACK_MODE_PAUSE || mode == PlayerConstants.PLAYBACK_MODE_CLOSE))) {
                applyPlaybackMode(mode);
                return;
            }
            if (next != null) {
                openVideoInt(next);
                return;
            }
            getPlayer().setPlayWhenReady(false);
            getPlayer().finishReally();
            return;
        }
        // A pending dialog must not delay the child-mode boundary or start a recommendation.
        Video current = getVideo();
        if (current != null && getGeneralData().isChildModeEnabled() && !current.hasNextPlaylist()
                && mPlaylist.getNext() == null && !current.isRemote && !isEmbedPlayer()) {
            stopPlayback();
            return;
        }
        // Stop the playback if the user is browsing options or reading comments
        int playbackMode = getPlaybackMode();
        if (getAppDialogPresenter().isDialogShown() && !getAppDialogPresenter().isOverlay() && playbackMode != PlayerConstants.PLAYBACK_MODE_ONE) {
            // Dialog callbacks are stored separately from the Handler and can outlive a load.
            getAppDialogPresenter().setOnFinish(deferDialogEnd());
        } else {
            applyPlaybackMode(playbackMode);
        }
    }

    @Override
    public void onSuggestionItemClicked(Video item) {
        openVideoInt(item);

        if (getPlayer() != null)
            getPlayer().showControls(false);
    }

    @Override
    public boolean onKeyDown(int keyCode) {
        // The player passes -1 to refresh the controls timer after a handled input.
        if (keyCode != -1) Utils.removeCallbacks(mRestartEngine);

        return false;
    }

    /**
     * Force load and play!
     */
    private void loadVideo(Video item) {
        if (getPlayer() != null && item != null) {
            mPlaylist.setCurrent(item);
            getPlayer().setVideo(item);
            getPlayer().resetPlayerState();
            loadFormatInfo(item);
        }
    }

    // Keep one listener per dialog, but use the latest end position and transport revision.
    Runnable deferDialogEnd() {
        mPendingDialogEnd = endCallback(getVideo(), endTolerance(getVideo()), true);
        return mOnApplyPlaybackMode;
    }

    private Runnable transportCallback(Runnable action) {
        long generation = mLoadGeneration;
        Video current = getVideo();
        PlaybackView player = getPlayer();
        long revision = player.transportRevision();
        return () -> {
            if (generation == mLoadGeneration && current == getVideo() && player == getPlayer() &&
                    revision == player.transportRevision()) action.run();
        };
    }

    private static long endTolerance(Video video) {
        // ErrorFixer also dispatches completion for a missing final media segment.
        if (video != null && video.isLiveEnd) return ErrorFixerController.STREAM_END_THRESHOLD_MS - 1;
        return ErrorFixerController.VIDEO_END_THRESHOLD_MS - 1;
    }

    private Runnable endCallback(Video video, long toleranceMs, boolean afterDialog) {
        long generation = mLoadGeneration;
        PlaybackView player = getPlayer();
        long revision = player != null ? player.transportRevision() : 0;
        long endPosition = player != null ? player.getPositionMs() : 0;
        return () -> {
            if (generation != mLoadGeneration || video == null || getVideo() != video || player == null || player != getPlayer()) return;
            long duration = getPlayer().getDurationMs();
            long position = getPlayer().getPositionMs();
            if (!getPlayer().getPlayWhenReady() || revision != getPlayer().transportRevision()) return;
            if (duration <= 0 || position < 0 || position < endPosition || duration - position > toleranceMs) return;
            if (afterDialog) applyPlaybackMode(getPlaybackMode());
            else onPlayEnd(); // Recheck playback mode, open dialogs and any new phone edits.
        };
    }

    private void retryEnd(Video video, int delayMs, long toleranceMs) {
        Utils.removeCallbacks(mMetadataSync);
        pendingEndRevision = getPlayer().transportRevision();
        Runnable completion = endCallback(video, toleranceMs, false);
        mMetadataSync = () -> {
            pendingEndRevision = -1;
            completion.run();
        };
        Utils.postDelayed(mMetadataSync, delayMs);
    }

    private void waitMetadataSync(Video current, boolean showLoadingMsg, boolean playbackEnded) {
        if (current == null) {
            return;
        }

        // The queue may have arrived while waiting for metadata. Use the same
        // precedence and fromQueue flag as a normal Next click.
        Video next = mSuggestionsController.getNext();
        if (next != null) {
            openVideoInt(next);
        } else if (!current.isSynced) { // Maybe there's nothing left. E.g. when casting from phone
            if (showLoadingMsg && metadataWaits == 0) {
                MessageHelpers.showMessage(getContext(), R.string.wait_data_loading);
            }
            // Only count scheduled end retries. The sender's metadata can fail permanently.
            if (playbackEnded && getPlayer() != null && getPlayer().getDurationMs() > 0 &&
                    Math.abs(getPlayer().getDurationMs() - getPlayer().getPositionMs()) <= endTolerance(current)) {
                if (metadataWaits >= 6) {
                    Utils.removeCallbacks(mMetadataSync);
                    mMetadataSync = null;
                    getPlayer().setPlayWhenReady(false);
                    return;
                }
                metadataWaits++;
                retryEnd(current, 1_000, endTolerance(current));
            }
        }
    }

    private void loadFormatInfo(Video video) {
        if (getPlayer() == null) {
            return;
        }

        // Fix no progress on next video (the engine may still buffering a bit)
        //getPlayer().showProgressBar(true);
        disposeActions();
        if (video.playDownload) {
            java.io.File file=VERSION.SDK_INT>=21 ?
                    com.liskovsoft.smartyoutubetv2.common.app.models.playback.service.DownloadStore.playable(getContext(),video) : null;
            if(file!=null && file.isFile()) {
                getPlayer().openUrlList(java.util.Collections.singletonList(android.net.Uri.fromFile(file).toString()));
                getPlayer().showBackground(null);
                getPlayer().showProgressBar(false);
                return;
            }
            getPlayer().setPlayWhenReady(false);
            getPlayer().showProgressBar(false);
            android.widget.Toast.makeText(getContext(),"Download unavailable",android.widget.Toast.LENGTH_SHORT).show();
            return;
        }
        long generation = mLoadGeneration;
        Utils.post(mShowProgressBar);

        ServiceManager service = YouTubeServiceManager.instance();
        service.allowRestrictedVideos(!getGeneralData().isChildModeEnabled());
        MediaItemService mediaItemManager = service.getMediaItemService();
        mFormatInfoAction = mediaItemManager.getFormatInfoObserve(video.videoId)
                .subscribe(info -> {
                               if (generation != mLoadGeneration || video != getVideo()) return;
                               Utils.removeCallbacks(mShowProgressBar);
                               processFormatInfo(info);
                           },
                           error -> {
                               if (generation != mLoadGeneration || video != getVideo() || getPlayer() == null) return;
                               Utils.removeCallbacks(mShowProgressBar);
                               getPlayer().showProgressBar(false);
                               mErrorFixerController.runFormatErrorAction(error);
                           });
    }

    private void processFormatInfo(MediaItemFormatInfo formatInfo) {
        PlaybackView player = getPlayer();

        if (player == null || getVideo() == null) {
            return;
        }

        String bgImageUrl = null;

        getVideo().sync(formatInfo);

        // Fix stretched video for a couple milliseconds (before the onVideoSizeChanged gets called)
        applyAspectRatio(formatInfo);

        if (formatInfo.getPaidContentText() != null && getSponsorBlockData().isPaidContentNotificationEnabled()) {
            MessageHelpers.showMessage(getContext(), formatInfo.getPaidContentText());
        }

        if (formatInfo.isUnplayable()) {
            if (isEmbedPlayer()) {
                player.finish();
                return;
            }

            player.setTitle(formatInfo.getPlayabilityReason());
            player.showProgressBar(false);
            mSuggestionsController.loadSuggestions(getVideo());
            bgImageUrl = getVideo().getBackgroundUrl();

            // 18+ video or the video is hidden/removed
            player.showOverlay(true);
            loadNextVideo(5_000);
        } else if (acceptAdaptiveFormats(formatInfo) && formatInfo.containsDashFormats()) {
            Log.d(TAG, "Loading regular video in dash format...");

            if (getPlayerTweaksData().isHighBitrateFormatsEnabled() && formatInfo.hasExtendedHlsFormats()) {
                player.openMerged(formatInfo, formatInfo.getHlsManifestUrl());
            } else {
                player.openDash(formatInfo);
            }
        } else if (acceptAdaptiveFormats(formatInfo) && formatInfo.containsSabrFormats()) {
            Log.d(TAG, "Loading video in sabr format...");
            player.openSabr(formatInfo);
        } else if (acceptDashLive(formatInfo)) {
            Log.d(TAG, "Loading live video (current or past live stream) in dash format...");
            player.openDashUrl(formatInfo.getDashManifestUrl());
        } else if (formatInfo.isLive() && formatInfo.containsHlsUrl()) {
            Log.d(TAG, "Loading live video (current or past live stream) in hls format...");
            player.openHlsUrl(formatInfo.getHlsManifestUrl());
        } else if (formatInfo.containsUrlFormats()) {
            Log.d(TAG, "Loading url list video. This is always LQ...");
            player.openUrlList(formatInfo.createUrlList());
        } else {
            Log.d(TAG, "Empty format info received. Seems future live translation. No video data to pass to the player.");
            player.setTitle(formatInfo.getPlayabilityReason());
            player.showProgressBar(false);
            mSuggestionsController.loadSuggestions(getVideo());
            bgImageUrl = getVideo().getBackgroundUrl();
            player.showOverlay(true);
            reloadVideo(30 * 1_000);
        }

        player.showBackground(bgImageUrl); // remove bg (if video playing) or set another bg
    }

    void reloadAfterBackoff(int delayMs) {
        cancelBackoff();
        Utils.removeCallbacks(mReloadVideo, mRestartEngine);
        PlaybackView player = getPlayer();
        Video video = getVideo();
        if (player == null || !player.isEngineInitialized() || video == null) return;
        long generation = mLoadGeneration;
        mBackoffRetry = () -> {
            mBackoffRetry = null;
            if (generation == mLoadGeneration && player == getPlayer() && video == getVideo()
                    && player.isEngineInitialized()) mReloadVideo.run();
        };
        Utils.postDelayed(mBackoffRetry, Math.max(1_000, delayMs));
    }

    void cancelBackoff() {
        if (mBackoffRetry == null) return;
        Utils.removeCallbacks(mBackoffRetry);
        mBackoffRetry = null;
    }

    private void reloadVideo(int delayMs) {
        if (getPlayer() == null || mBackoffRetry != null) {
            return;
        }

        if (getPlayer().isEngineInitialized()) {
            Log.d(TAG, "Reloading the video...");
            Utils.postDelayed(mReloadVideo, delayMs);
        }
    }

    private void loadNextVideo(int delayMs) {
        if (getPlayer() == null) {
            return;
        }

        if (getPlayer().isEngineInitialized()) {
            Log.d(TAG, "Starting the next video...");
            Utils.removeCallbacks(mLoadNext);
            mLoadNext = transportCallback(this::advancePastUnplayable);
            Utils.postDelayed(mLoadNext, delayMs);
        }
    }

    private void advancePastUnplayable() {
        Video current = getVideo();
        if (current == null) return;
        int mode = getPlaybackMode();
        boolean queued = mPlaylist.getNext() != null;
        // Going backwards may leave the video we just finished in the queue's next slot.
        if (mode == PlayerConstants.PLAYBACK_MODE_REVERSE_LIST && isReverseList(current)) {
            advanceReverse(current);
        } else if (queued && !getPlayerTweaksData().isQueueRespectsPlaybackMode()) {
            loadNext();
        } else if (mode == PlayerConstants.PLAYBACK_MODE_PAUSE || mode == PlayerConstants.PLAYBACK_MODE_CLOSE ||
                mode == PlayerConstants.PLAYBACK_MODE_ONE ||
                (mode == PlayerConstants.PLAYBACK_MODE_LIST && !queued && !current.hasNextPlaylist())) {
            // There is no playable source to repeat or seek to the end.
            getPlayer().setPlayWhenReady(false);
        } else {
            loadNext();
        }
    }

    private boolean isReverseList(Video video) {
        return video.hasPlaylist() || video.belongsToChannelUploads() || video.belongsToChannel();
    }

    private void advanceReverse(Video video) {
        Video previous = mSuggestionsController.getPreviousFromGroup(video);
        if (previous != null) openPrevious(previous);
        else getPlayer().setPlayWhenReady(false);
    }

    private void restartEngine(int delayMs) {
        if (getPlayer() != null && mBackoffRetry == null) {
            Log.d(TAG, "Restarting the engine...");
            Utils.postDelayed(mRestartEngine, delayMs);
        }
    }

    private void openVideoInt(Video item) {
        if (item == null) {
            return;
        }

        disposeActions();

        if (item.hasVideo()) {
            // NOTE: Next clicked: instant playback even a mix
            // NOTE: Bypass PIP fullscreen on next caused by startView
            getMainController().onNewVideo(item);
            //getPlayer().showOverlay(true);
        } else {
            VideoActionPresenter.instance(getContext()).apply(item);
        }
    }

    private boolean isActionsRunning() {
        return RxHelper.isAnyActionRunning(mFormatInfoAction);
    }

    private void disposeActions() {
        mLoadGeneration++;
        cancelBackoff();
        metadataWaits=0;
        MediaServiceManager.instance().disposeActions();
        RxHelper.disposeActions(mFormatInfoAction);
        Utils.removeCallbacks(mReloadVideo, mLoadNext, mRestartEngine, mMetadataSync, mShowProgressBar);
        mLoadNext = null;
        mMetadataSync = null;
        mPendingDialogEnd = null;
    }

    public void restartEngine() {
        restartEngine(1_000);
    }

    public void reloadVideo() {
        reloadVideo(1_000);
    }

    private void applyPlaybackMode(int playbackMode) {
        if (getPlayer() == null) {
            return;
        }

        Video video = getVideo();
        // Fix simultaneous videos loading (e.g. when playback ends and user opens new video)
        if (video == null || isActionsRunning()) {
            return;
        }

        if (isEmbedPlayer()) {
            playbackMode = PlayerConstants.PLAYBACK_MODE_CLOSE;
        } else if (video.isRemote && playbackMode != PlayerConstants.PLAYBACK_MODE_ONE &&
                mSuggestionsController.awaitingPhoneQueue()) {
            retryEnd(video, 100, endTolerance(video));
            return;
        }

        switch (playbackMode) {
            case PlayerConstants.PLAYBACK_MODE_REVERSE_LIST:
                if (isReverseList(video)) {
                    // Stop at the first occurrence. Manual Previous may also use history.
                    advanceReverse(video);
                    break;
                }
            case PlayerConstants.PLAYBACK_MODE_ALL:
            case PlayerConstants.PLAYBACK_MODE_SHUFFLE:
                loadNext(true);
                break;
            case PlayerConstants.PLAYBACK_MODE_ONE:
                if (VERSION.SDK_INT <= 19) {
                    // Fix frozen image on Android 4
                    restartEngine();
                } else {
                    getPlayer().setPositionMs(0);
                }
                break;
            case PlayerConstants.PLAYBACK_MODE_CLOSE:
                // Close player if suggestions not shown
                // Except when playing from queue
                if (mPlaylist.getNext() != null && !getPlayerTweaksData().isQueueRespectsPlaybackMode()) {
                    loadNext(true);
                } else {
                    AppDialogPresenter dialog = getAppDialogPresenter();
                    if (!getPlayer().isSuggestionsShown() && (!dialog.isDialogShown() || dialog.isOverlay())) {
                        dialog.closeDialog();
                        getPlayer().finishReally();
                    }
                }
                break;
            case PlayerConstants.PLAYBACK_MODE_PAUSE:
                // Stop player after each video.
                // Except when playing from queue
                if (mPlaylist.getNext() != null && !getPlayerTweaksData().isQueueRespectsPlaybackMode()) {
                    loadNext(true);
                } else {
                    stopPlayback();
                }
                break;
            case PlayerConstants.PLAYBACK_MODE_LIST:
                // if video has a playlist load next or restart playlist
                if (video.hasNextPlaylist() || mPlaylist.getNext() != null) {
                    loadNext(true);
                } else {
                    stopPlayback();
                }
                break;
            default:
                Log.e(TAG, "Undetected repeat mode " + playbackMode);
                break;
        }
    }

    private void stopPlayback() {
        if (getPlayer() == null) {
            return;
        }

        getPlayer().setPositionMs(getPlayer().getDurationMs());
        getPlayer().setPlayWhenReady(false);
        getPlayer().showSuggestions(true);
    }

    private boolean acceptAdaptiveFormats(MediaItemFormatInfo formatInfo) {
        if (getPlayerData().isLegacyCodecsForced() && formatInfo.containsUrlFormats()) {
            return false;
        }

        if (getPlayerTweaksData().isHlsStreamsForced() && formatInfo.isLive() && formatInfo.containsHlsUrl()) {
            return false;
        }

        if (formatInfo.isLive() && getPlayerTweaksData().isDashUrlStreamsForced() && formatInfo.containsDashUrl()) {
            return false;
        }

        return true;
    }

    private boolean acceptDashLive(MediaItemFormatInfo formatInfo) {
        if (getPlayerTweaksData().isHlsStreamsForced() && formatInfo.isLive() && formatInfo.containsHlsUrl()) {
            return false;
        }

        return formatInfo.isLive() && formatInfo.containsDashUrl();
    }

    private int getPlaybackMode() {
        // Older clients could save unrestricted autoplay while Child mode was active.
        int playbackMode = getGeneralData().isChildModeEnabled() ?
                PlayerConstants.PLAYBACK_MODE_LIST : getPlayerData().getPlaybackMode();

        Video video = getVideo();
        if (video != null && video.finishOnEnded) {
            playbackMode = PlayerConstants.PLAYBACK_MODE_CLOSE;
        } else if (video != null && video.belongsToShortsGroup() && getPlayerTweaksData().isLoopShortsEnabled()) {
            playbackMode = PlayerConstants.PLAYBACK_MODE_ONE;
        }
        return playbackMode;
    }

    /**
     * Fix stretched video for a couple milliseconds (before the onVideoSizeChanged gets called)
     */
    private void applyAspectRatio(MediaItemFormatInfo formatInfo) {
        if (getPlayer() == null) {
            return;
        }

        // Fix stretched video for a couple milliseconds (before the onVideoSizeChanged gets called)
        if (formatInfo.containsDashFormats()) {
            MediaFormat format = formatInfo.getAdaptiveFormats().get(0);
            int width = format.getWidth();
            int height = format.getHeight();
            boolean isShorts = width < height;
            if (width > 0 && height > 0 && (getPlayerData().getAspectRatio() == PlayerData.ASPECT_RATIO_DEFAULT || isShorts)) {
                getPlayer().setAspectRatio((float) width / height);
            } else {
                getPlayer().setAspectRatio(getPlayerData().getAspectRatio());
            }
        }
    }
}
