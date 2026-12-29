package com.liskovsoft.smartyoutubetv2.common.app.models.playback.controllers;

import android.os.SystemClock;

import com.liskovsoft.mediaserviceinterfaces.data.MediaItemMetadata;
import com.liskovsoft.sharedutils.helpers.Helpers;
import com.liskovsoft.sharedutils.mylogger.Log;
import com.liskovsoft.smartyoutubetv2.common.R;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Playlist;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.BasePlayerController;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.manager.PlayerUI;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.service.VideoStateService.State;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.AppDialogPresenter;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.PlaybackPresenter;
import com.liskovsoft.smartyoutubetv2.common.exoplayer.selector.FormatItem;
import com.liskovsoft.smartyoutubetv2.common.misc.MediaServiceManager;
import com.liskovsoft.smartyoutubetv2.common.misc.ScreensaverManager;
import com.liskovsoft.smartyoutubetv2.common.prefs.AppPrefs;
import com.liskovsoft.smartyoutubetv2.common.prefs.GeneralData;
import com.liskovsoft.smartyoutubetv2.common.utils.AppDialogUtil;
import com.liskovsoft.smartyoutubetv2.common.utils.Utils;

import javax.annotation.Nullable;

public class VideoStateController extends BasePlayerController {
    private static final String TAG = VideoStateController.class.getSimpleName();
    private static final long MUSIC_VIDEO_MAX_DURATION_MS = 6 * 60 * 1000;
    private static final long NEAR_LIVE_EDGE_MS = 60_000;
    private static final long OFFICIAL_LIVE_BUFFER_MS = 15_000; // Official app buffer
    private static final long LIVE_BUFFER_MS = OFFICIAL_LIVE_BUFFER_MS;
    private static final long SHORT_LIVE_BUFFER_MS = 0; // Note, on buffer lower than the 60sec you'll notice segment skip
    private static final long BEGIN_THRESHOLD_MS = 10_000;
    private static final long EMBED_THRESHOLD_MS = 30_000;
    private static final int HISTORY_UPDATE_INTERVAL_MINUTES = 3; // Sync history every x minutes
    private boolean mIsPlayEnabled;
    private boolean mIsPlayBlocked;
    private int mTickleCount;
    private boolean mIncognito;
    private boolean mRestoringSpeed;
    private float mItemSpeed;
    private final Runnable mUpdateHistory = this::saveState;
    private String mHistoryScope;
    private String mHistoryAccount;
    private long mNewVideoTimeMs;
    @Nullable
    private Boolean mRestoreLiveEdge;
    private static final long SLEEP_TIMER_EXPIRED = -1;
    private long mSleepTimerStartMs = SLEEP_TIMER_EXPIRED;

    @Override
    public void onInit() {
        mSleepTimerStartMs = SystemClock.elapsedRealtime();
    }

    /**
     * Fired after user clicked on video in browse activity<br/>
     * or video is opened from the intent
     */
    // Keep the latest explicit command for this occurrence until tracks attach.
    // Player state changes alone cannot distinguish a command from initial buffering.
    private Video attaching;
    private Boolean pendingPlay;
    private boolean pendingRestart;

    public static void openFromStart(PlaybackPresenter presenter, Video item) {
        item.playFromStart = true;
        try {
            presenter.openVideo(item);
        } finally {
            // A rejected open must not change how the next click on this card behaves.
            item.playFromStart = false;
        }
    }

    private boolean deferPlayIfAttaching(boolean play) {
        if (!isAttaching()) return false;
        pendingPlay = play;
        return true;
    }

    public boolean deferNearbyPlay(boolean play) {
        return deferPlayIfAttaching(play);
    }

    @Override
    public void onPlayClicked() {
        deferPlayIfAttaching(true);
    }

    @Override
    public void onPauseClicked() {
        deferPlayIfAttaching(false);
    }

    /** The engine can still report the previous item or its initial stopped state. */
    public boolean requestedPlayback(boolean enginePlayWhenReady) {
        return isAttaching() ? playAfterLoad(attaching) : enginePlayWhenReady;
    }

    private boolean playAfterLoad(Video item) {
        RemoteController remote = getController(RemoteController.class);
        if (remote != null && remote.pausePending(item)) return false;
        return attaching == item && pendingPlay != null ? pendingPlay : isPlayEnabled();
    }

    public boolean isAttaching() {
        return attaching != null && attaching == getVideo();
    }

    @Override
    public void onNewVideo(Video item) {
        // The loader can retry the same occurrence before its first tracks attach.
        if (attaching != item) {
            pendingPlay = null;
            pendingRestart = false;
        }
        attaching = item;
        if (item == null) {
            return;
        }

        // A deferred pause or seek belongs to the outgoing video.
        Utils.removeCallbacks(mUpdateHistory);
        // Ensure that we aren't running on presenter init stage
        if (getPlayer() != null && getPlayer().containsMedia()) {
            //if (!item.equals(getVideo())) { // a video might be opened twice (when remote connection enabled). Fix for that.

            // NOTE: even for the same videos it's good to save state (switch from embed, video reload etc)
            // Reset auto-save history timer
            mTickleCount = 0;
            // Save state of the previous video.
            // In case video opened from phone and other stuff.
            saveState();
        }

        if (!item.equals(getVideo())) {
            mRestoreLiveEdge = null;
            mNewVideoTimeMs = System.currentTimeMillis();
        }

        // An explicit restart can reuse the active object, even when paused.
        // Keep the seek across loader retries but let later transport commands win.
        if (item.playFromStart) {
            item.playFromStart = false;
            item.pendingPosMs = 0;
            pendingRestart = true;
            pendingPlay = true;
            mRestoreLiveEdge = false;
        }

        boolean retry = item == getVideo();
        // The player still exposes the previous video during dispatch. Save it
        // under its original owner before binding a different occurrence.
        if (!retry || mHistoryScope == null) {
            mHistoryScope = AppPrefs.instance(getContext()).historyScope();
            mHistoryAccount = AppPrefs.accountKey(getServiceManager().getSelectedAccount());
        }
        if (!retry) {
            mItemSpeed = 0;
            setPlayEnabled(true);
        }

        if (!retry) getPlayerData().setTempVideoFormat(null);

        enableIncognitoIfNeeded(item);

        // Don't do reset on videoLoaded state because this will influences minimized music videos.
        if (!retry && !mIncognito) {
            if (!pendingRestart) resetPositionIfNeeded(item);
            resetGlobalSpeedIfNeeded();
        }
    }

    @Override
    public boolean onPreviousClicked() {
        // Seek to the start on prev
        if (getPlayer() != null && getPlayer().getPositionMs() > BEGIN_THRESHOLD_MS) {
            saveState(); // in case the user wants to go to previous video
            getPlayer().setPositionMs(100);
            mRestoreLiveEdge = false;
            return true;
        }

        // Pass to others handlers
        return false;
    }

    @Override
    public boolean onNextClicked() {
        // Seek to the actual live position on next
        if (trySeekToLiveEdge()) {
            return true;
        }

        setPlayEnabled(true);

        saveState();

        // The queue, shuffle or section may win over the recommendation.
        // onNewVideo applies resume settings to the item actually opened.

        return false;
    }

    @Override
    public void onSuggestionItemClicked(Video item) {
        setPlayEnabled(true); // autoplay video from suggestions

        saveState();
    }

    @Override
    public void onEngineInitialized() {
        if (attaching == null) attaching = getVideo();
        // Reset auto-save history timer
        mTickleCount = 0;

        mSleepTimerStartMs = SystemClock.elapsedRealtime();
    }

    @Override
    public void onEngineReleased() {
        Utils.removeCallbacks(mUpdateHistory);
        if (getPlayer() == null) {
            return;
        }

        // Save previous state
        if (getPlayer().containsMedia()) {
            setPlayEnabled(getPlayer().getPlayWhenReady());
            saveState();
        }
    }

    @Override
    public boolean onKeyDown(int keyCode) {
        mSleepTimerStartMs = SystemClock.elapsedRealtime();

        // Remove error msg if needed
        if (getPlayer() != null && getPlayerData().getSleepTimerHours() > 0) {
            getPlayer().setVideo(getVideo());
        }

        return false;
    }

    @Override
    public void onTickle() {
        if (getPlayer() == null || !getPlayer().isEngineInitialized()) {
            return;
        }

        if (++mTickleCount > HISTORY_UPDATE_INTERVAL_MINUTES && getPlayer().isPlaying()) {
            mTickleCount = 0;
            saveState();
        }

        checkSleepTimer();
    }

    private void checkSleepTimer() {
        if (getPlayer() == null) {
            return;
        }

        float sleepHours = getPlayerData().getSleepTimerHours();
        if (sleepHours > 0 && mSleepTimerStartMs != SLEEP_TIMER_EXPIRED &&
                SystemClock.elapsedRealtime() - mSleepTimerStartMs >= sleepHours * 3_600_000L) {
            mSleepTimerStartMs = SLEEP_TIMER_EXPIRED;
            // Closing a seek preview may restore its previous playback state.
            getPlayer().showOverlay(true);
            getPlayer().setPlayWhenReady(false);
            getPlayer().setTitle(getContext().getString(R.string.player_sleep_timer)
                    + " (" + getContext().getResources().getQuantityString(R.plurals.hours, (int) sleepHours, Helpers.toString(sleepHours)) + ")");
            Helpers.enableScreensaver(getActivity());
        }
    }

    @Override
    public void onMetadata(MediaItemMetadata metadata) {
        // Channel info should be loaded at this point
        if (getVideo() != null && !getVideo().isRemote) {
            restoreSubtitleFormat();
        }

        // Need to contain channel id
        restoreSpeedAndPositionIfNeeded();

        // NOTE: needed for the restore after oom crash?
        saveState(); // start watching?
    }

    @Override
    public void onSeekPositionChanged(long positionMs) {
        // Need a delay while player internal state changed
        Utils.post(mUpdateHistory);
        mRestoreLiveEdge = false;
    }

    @Override
    public void onEngineError(int type, int rendererIndex, Throwable error) {
        if (getPlayer() == null) {
            return;
        }

        // Oops. Error happens while playing (network lost etc).
        if (getPlayer().getPositionMs() > 1_000) {
            saveState();
        }
    }

    @Override
    public void onVideoLoaded(Video item) {
        if (item == null || item != getVideo()) return;
        restoreState();
        if (attaching == item) {
            attaching = null;
            pendingPlay = null;
            pendingRestart = false;
        }
    }

    @Override
    public void onPlay() {
        // Cast and media-session Play can resume after expiry without a local key.
        // Ordinary READY events during autoplay must preserve the current deadline.
        if (mSleepTimerStartMs == SLEEP_TIMER_EXPIRED) {
            mSleepTimerStartMs = SystemClock.elapsedRealtime();
            Video video = getVideo();
            if (getPlayer() != null && video != null && video.getTitleFull() != null) {
                getPlayer().setTitle(video.getTitleFull());
            }
        }
        setPlayEnabled(true);
        showHideScreensaver(false);
        // throttle seeking calls
        Utils.removeCallbacks(mUpdateHistory);

        if (shouldRestoreLiveEdge()) {
            trySeekToLiveEdge();
        }
    }

    @Override
    public void onPause() {
        setPlayEnabled(false);
        showHideScreensaver(true);
        // Capture the local playhead even if Play cancels the delayed history request.
        saveState(true);
        Utils.postDelayed(mUpdateHistory, 10_000);
    }

    @Override
    public void onTrackSelected(FormatItem track) {
        //if (!getPlayer().isInPIPMode()) {
        //    if (track.getType() == FormatItem.TYPE_VIDEO) {
        //        if (getPlayerData().getFormat(FormatItem.TYPE_VIDEO).isPreset()) {
        //            mTempVideoFormat = track;
        //        } else {
        //            mTempVideoFormat = null;
        //            getPlayerData().setFormat(track);
        //        }
        //    } else {
        //        getPlayerData().setFormat(track);
        //    }
        //}

        //if (!getPlayer().isInPIPMode()) {
        //    if (track.getType() == FormatItem.TYPE_VIDEO) {
        //        mTempVideoFormat = getPlayerData().getFormat(FormatItem.TYPE_VIDEO).isPreset() ? track : null;
        //    }
        //}
    }

    @Override
    public void onPlayEnd() {
        Utils.removeCallbacks(mUpdateHistory);
        saveState();

        // Don't enable screensaver here, or you'll brake 'screen off' logic.
        showHideScreensaver(true);
    }

    @Override
    public void onBuffering() {
        // Restore speed on LIVE end or after seek
        restoreSpeedAndPositionIfNeeded();

        // Live stream starts to buffer after the end
        showHideScreensaver(true);

        initRestoreLiveEdge();
    }

    @Override
    public void onSourceChanged(Video item) {
        if (item == null || item != getVideo()) return;
        // At this stage video isn't loaded yet. So format switch isn't take any resources.
        restoreFormats();
    }

    @Override
    public void onSpeedChanged(float speed) {
        if (getVideo() == null || mRestoringSpeed) {
            return;
        }

        mItemSpeed = speed;
        if (!mIncognito) getPlayerData().setSpeed(getVideo().channelId, speed);
    }

    @Override
    public void onButtonClicked(int buttonId, int buttonState) {
        if (buttonId == R.id.action_video_speed) {
            onSpeedClicked(buttonState == PlayerUI.BUTTON_ON);
        }
    }

    @Override
    public void onButtonLongClicked(int buttonId, int buttonState) {
        if (buttonId == R.id.action_video_speed) {
            onSpeedLongClicked(buttonState == PlayerUI.BUTTON_ON);
        }
    }

    private void onSpeedClicked(boolean enabled) {
        if (getPlayer() == null || getVideo() == null) {
            return;
        }

        fitVideoIntoDialog();

        float lastSpeed = getPlayerData().getSpeed(getVideo().channelId);
        if (Helpers.floatEquals(lastSpeed, 1.0f)) {
            lastSpeed = getPlayerData().getLastSpeed();
        }
        State state = getStateService().getByVideoId(getVideo() != null ? getVideo().videoId : null);
        if (!mIncognito && state != null && getPlayerData().isSpeedPerVideoEnabled()) {
            lastSpeed = !Helpers.floatEquals(1.0f, state.speed) ? state.speed : lastSpeed;
            getStateService().save(new State(state.video, state.positionMs, state.durationMs, enabled ? 1.0f : lastSpeed, state.updatedAtMs));
        }

        if (Helpers.floatEquals(lastSpeed, 1.0f) || getPlayerTweaksData().isSpeedButtonOldBehaviorEnabled()) {
            onSpeedLongClicked(enabled);
        } else {
            getPlayer().setSpeed(enabled ? 1.0f : lastSpeed);
        }
    }

    private void onSpeedLongClicked(boolean enabled) {
        fitVideoIntoDialog();

        AppDialogPresenter settingsPresenter = AppDialogPresenter.instance(getContext());

        // suppose live stream if buffering near the end
        // boolean isStream = Math.abs(player.getDuration() - player.getCurrentPosition()) < 10_000;
        settingsPresenter.appendCategory(AppDialogUtil.createSpeedListCategory(getContext(), getPlayer()));

        Video item = getVideo();
        boolean privateSession = mIncognito;
        settingsPresenter.showDialog(getContext().getString(R.string.video_speed), () -> {
            if (privateSession || mIncognito || item == null || item != getVideo() || mItemSpeed <= 0) return;
            State state = getStateService().getByVideoId(item.videoId);
            if (state != null && getPlayerData().isSpeedPerVideoEnabled()) {
                getStateService().save(new State(state.video, state.positionMs, state.durationMs, mItemSpeed, state.updatedAtMs));
            }
        });
    }

    @Override
    public void onFinish() {
        Playlist.instance().finishDeletedDownload();
        attaching = null;
        pendingPlay = null;
        pendingRestart = false;
        Utils.removeCallbacks(mUpdateHistory);
        mIncognito = false;
        CastJournal.privatePlayback(false);
    }

    /**
     * Reset position of currently opened music and live videos.
     */
    private void resetPositionIfNeeded(Video item) {
        if (getStateService() == null || item == null) {
            return;
        }

        if (item.fromCrashRestorer) {
            item.fromCrashRestorer = false;
            return;
        }

        State state = getStateService().getByVideoId(item.videoId);

        // Reset position of music videos
        boolean isShort = state != null && state.durationMs < MUSIC_VIDEO_MAX_DURATION_MS
                && !getPlayerTweaksData().isRememberPositionOfShortVideosEnabled();
        boolean isVideoEnded = state != null && state.durationMs - state.positionMs < 3_000;
        boolean isLive = item.isLive;

        if (getPlayerTweaksData().isRememberPositionOfLiveVideosEnabled() && item.isFullLive()) {
            isLive = false;
        }

        // Don't reset if doing switch from the embed to the fullscreen one
        boolean sameVideo = item.equals(getVideo());
        if (sameVideo) {
            isShort = false;
        }

        if (isShort || isVideoEnded || isLive) {
            resetPosition(item);
        }
    }

    private void resetGlobalSpeedIfNeeded() {
        if (!getPlayerData().isAllSpeedEnabled()) {
            getPlayerData().setSpeed(1.0f);
        }
    }

    private void resetPosition(Video video) {
        if (video == null) {
            return;
        }

        video.markNotViewed();
        State state = getStateService().getByVideoId(video.videoId);

        if (state != null) {
            if (getPlayerData().isSpeedPerVideoEnabled()) {
                getStateService().save(new State(video, 0, state.durationMs, state.speed));
            } else {
                getStateService().removeByVideoId(video.videoId);
            }
        }
    }

    private void enableIncognitoIfNeeded(Video item) {
        if (item == null) {
            return;
        }

        // Enable incognito per session
        // Reset to default when player finished
        if (item.incognito) {
            mIncognito = true;
            CastJournal.privatePlayback(true);
            item.incognito = false;
        }
    }

    private void restoreVideoFormat() {
        if (getPlayer() == null) {
            return;
        }

        if (getPlayerData().getTempVideoFormat() != null) {
            getPlayer().setFormat(getPlayerData().getTempVideoFormat());
        } else {
            getPlayer().setFormat(getPlayerData().getFormat(FormatItem.TYPE_VIDEO));
        }
    }

    private void restoreAudioFormat() {
        if (getPlayer() == null) {
            return;
        }

        getPlayer().setFormat(getPlayerData().getFormat(FormatItem.TYPE_AUDIO));
    }

    private void restoreSubtitleFormat() {
        if (getPlayer() == null) {
            return;
        }

        FormatItem result = getPlayerData().getFormat(FormatItem.TYPE_SUBTITLE);

        if (getPlayerData().isSubtitlesPerChannelEnabled()) {
            result = getPlayerData().isSubtitlesPerChannelEnabled(getPlayer().getVideo().channelId)
                    ? getPlayerData().getLastSubtitleFormat() : FormatItem.SUBTITLE_NONE;
        }

        getPlayer().setFormat(result);
    }

    private void saveState() {
        saveState(false);
    }

    private void saveState(boolean localOnly) {
        // A profile switch can load a different history before the old engine stops.
        if (mHistoryScope != null && !mHistoryScope.equals(AppPrefs.instance(getContext()).historyScope())) return;
        if (getMainController() instanceof com.liskovsoft.smartyoutubetv2.common.app.presenters.PlaybackPresenter &&
                ((com.liskovsoft.smartyoutubetv2.common.app.presenters.PlaybackPresenter)getMainController()).editingSegment()) return;
        // Skip mini player, but don't save for the previews (mute enabled)
        if (mIncognito || isMutedEmbed()) {
            return;
        }

        Video video = getVideo();
        if (video == null || video.incognito || getPlayer() == null || !getPlayer().containsMedia()) {
            return;
        }

        // During buffering or teardown an unset duration does not mean the video ended.
        long durationMs = getPlayer().getDurationMs();
        long positionMs = getPlayer().getPositionMs();
        if (positionMs < 0 || (durationMs <= 0 && !video.isLive)) {
            return;
        }

        if (durationMs > 0) {
            // A paused cast can reach READY before buffering or metadata restores the rate.
            // Apply it only to this viewer's remote item, before persisting the playhead.
            if (localOnly && video.isRemote && !video.isLive && mItemSpeed <= 0 && getPlayerData().isSpeedPerVideoEnabled()) {
                State saved = getStateService().getByVideoId(video.videoId);
                if (saved != null && saved.speed > 0) {
                    mItemSpeed = saved.speed;
                    if (!Helpers.floatEquals(mItemSpeed, getPlayer().getSpeed())) restoreSpeed(video, false);
                }
            }
            savePosition(video, positionMs, durationMs);
            if (localOnly) getStateService().persistNow();
        }

        // A live stream may have a valid playhead without a seekable window.
        if (!localOnly && !isBeginEmbed()) {
            updateHistory(video, positionMs);
        }
    }

    private void restoreState() {
        if (getPlayer() == null) {
            return;
        }

        restorePosition();
        restorePendingPosition();
        // Player thinks that subs not enabled if I enable it too early (e.g. on source change event).
        //restoreSubtitleFormat();

        restoreVolume();
        restorePitch();
    }

    //private void persistState() {
    //    // Skip mini player, but don't save for the previews (mute enabled)
    //    if (isMutedEmbed() || isBeginEmbed()) {
    //        return;
    //    }
    //
    //    getStateService().persistState();
    //}

    private void savePosition(Video video, long positionMs, long durationMs) {
        // Exceptional cases:
        // 1) Track is ended
        // 2) Pause on end enabled
        // 3) Watching live stream in real time
        long remainsMs = durationMs - positionMs;
        boolean isPositionActual = remainsMs > 1_000;
        boolean isLiveBroken = video.isLive && durationMs <= 30_000; // live without a history
        float speed = mItemSpeed > 0 ? mItemSpeed : getPlayer().getSpeed();
        if (isPositionActual && !isLiveBroken) { // partially viewed
            State state = new State(video, positionMs, durationMs, speed);
            getStateService().save(state);
            // Sync video. You could safely use it later to restore state.
            video.sync(state);
        } else { // fully viewed
            // Mark video as fully viewed. This could help to restore proper progress marker on the video card later.
            getStateService().save(new State(video, durationMs, durationMs, speed));
            video.markFullyViewed();
        }

        Playlist.instance().sync(video);
    }

    private void restorePosition() {
        Video item = getVideo();

        if (getPlayer() == null || item == null) {
            return;
        }

        State state = mIncognito ? null : getStateService().getByVideoId(item.videoId);

        boolean restart = attaching == item && pendingRestart;
        if (restart && !mIncognito && (mHistoryScope == null ||
                mHistoryScope.equals(AppPrefs.instance(getContext()).historyScope()))) {
            // The old player can save this same ID until tracks attach. Reset only now.
            item.markNotViewed();
            getStateService().save(new State(item, 0, state != null ? state.durationMs : getPlayer().getDurationMs(),
                    state != null ? state.speed : getPlayer().getSpeed()));
        }

        boolean stateIsOutdated = !restart && !mIncognito && isStateOutdated(state, item);
        if (stateIsOutdated) { // check that the user logged in
            // Web state is buggy on short videos (e.g. video clips)
            boolean isLongVideo = getPlayer().getDurationMs() > MUSIC_VIDEO_MAX_DURATION_MS;
            if (isLongVideo) {
                state = new State(item, item.getPositionMs());
            }
        }

        // Set actual position for live videos with uncommon length
        if (!restart && item.isLive && (state == null || state.durationMs - state.positionMs < Math.max(NEAR_LIVE_EDGE_MS, getLiveThresholdMs()))) {
            // Add buffer. Should I take into account segment offset???
            state = new State(item, getPlayer().getDurationMs() - getLiveBufferMs());
        }

        if (restart) {
            getPlayer().setPositionMs(0);
        } else if (state != null) {
            getPlayer().setPositionMs(state.positionMs);
        }

        if (!mIsPlayBlocked) {
            boolean playEnabled = playAfterLoad(item);
            if (attaching == item && pendingPlay != null) setPlayEnabled(playEnabled);
            getPlayer().setPlayWhenReady(playEnabled);
            if (!getPlayer().isOverlayShown()) {
                getPlayer().showOverlay(!playEnabled);
            }
        }
    }

    private void updateHistory(Video video, long positionMs) {
        if (mIncognito
                || (video.isRemote && getRemoteControlData().isRemoteHistoryDisabled())
                || getGeneralData().getHistoryState() == GeneralData.HISTORY_DISABLED) {
            return;
        }

        MediaServiceManager.instance().updateHistory(video, Math.max(positionMs, 3_000), mHistoryAccount); // 0 == fully watched
    }

    /**
     * Restore position from description time code
     */
    private void restorePendingPosition() {
        if (getPlayer() == null || getVideo() == null) {
            return;
        }

        Video item = getVideo();

        if (item.pendingPosMs > 0) {
            getPlayer().setPositionMs(item.pendingPosMs);
            item.pendingPosMs = 0;
        }
    }

    private void restoreSpeedAndPositionIfNeeded() {
        if (getPlayer() == null || getVideo() == null) {
            return;
        }

        Video item = getVideo();

        boolean liveEnd = isLiveEnd();

        // Position
        if (liveEnd) {
            getPlayer().setPositionMs(getPlayer().getDurationMs() - getLiveBufferMs());
        }

        restoreSpeed(item, liveEnd);
    }

    private void restoreSpeed(Video item, boolean liveEnd) {
        // Engine adjustments report onSpeedChanged synchronously, just like user actions.
        float speed = 1.0f;
        if (!mIncognito && mItemSpeed <= 0 && getPlayerData().isSpeedPerVideoEnabled()) {
            State state = getStateService().getByVideoId(item.videoId);
            if (state != null) mItemSpeed = state.speed;
        }
        if (!liveEnd && !isMusicVideo()) {
            if (mItemSpeed > 0) {
                speed = mItemSpeed;
            } else if (getPlayerData().isAllSpeedEnabled() || item.channelId != null) {
                speed = getPlayerData().getSpeed(item.channelId);
            }
        }
        mRestoringSpeed = true;
        try {
            getPlayer().setSpeed(speed);
        } finally {
            mRestoringSpeed = false;
        }
    }

    public void blockPlay(boolean block) {
        mIsPlayBlocked = block;
    }

    public boolean isPlayEnabled() {
        return mIsPlayEnabled;
    }

    public void setPlayEnabled(boolean isPlayEnabled) {
        Log.d(TAG, "setPlayEnabled %s", isPlayEnabled);
        mIsPlayEnabled = isPlayEnabled;
    }

    void restoreVolume() {
        if (getVideo() == null || getPlayer() == null) {
            return;
        }

        float newVolume = getPlayerData().getPlayerVolume();

        if (getPlayerTweaksData().isPlayerAutoVolumeEnabled()) {
            //newVolume *= getVideo().volume;
            //newVolume = getVideo().volume;
            if (newVolume < 1f) {
                newVolume *= getVideo().volume;
            } else {
                newVolume = getVideo().volume;
            }
        }

        if (getVideo().isShorts) {
            newVolume /= 2;
        }

        getPlayer().setVolume(newVolume);
    }

    private void restorePitch() {
        if (getPlayer() == null) {
            return;
        }

        getPlayer().setPitch(getPlayerData().getPitch());
    }

    private void restoreFormats() {
        restoreVideoFormat();
        restoreAudioFormat();
        // We don't know yet do we really need a subs.
        // NOTE: Some subs can hang the app.
        restoreSubtitleFormat();
    }

    private void showHideScreensaver(boolean show) {
        ScreensaverManager screensaverManager = getScreensaverManager();

        // Card previews shouldn't keep the screen on
        if (screensaverManager == null || isEmbedMuted()) {
            return;
        }

        if (show) {
            screensaverManager.enableChecked();
        } else {
            screensaverManager.disableChecked();
        }
    }

    private boolean isMusicVideo() {
        if (getVideo() == null) {
            return false;
        }

        Video item = getVideo();
        return item.belongsToMusic();
    }

    //private void setPositionMs(long positionMs) {
    //    boolean samePositions = Math.abs(positionMs - getPlayer().getPositionMs()) < BEGIN_THRESHOLD_MS;
    //    if (!samePositions) {
    //        getPlayer().setPositionMs(positionMs);
    //    }
    //}

    private boolean isStateOutdated(State state, Video item) {
        if (state == null) {
            return true;
        }

        // Web live position is broken. Ignore it.
        if (item.isLive || item.getPositionMs() <= 0) {
            return false;
        }

        float posPercents1 = state.positionMs * 100f / state.durationMs;
        float posPercents2 = item.getPositionMs() * 100f / item.getDurationMs();

        return (posPercents2 != 0 && Math.abs(posPercents1 - posPercents2) > 3) && state.timestamp < item.timestamp;
    }

    private boolean isLiveEnd() {
        if (getPlayer() == null || getVideo() == null || !getVideo().isLive) {
            return false;
        }

        return getPlayer().getDurationMs() - getPlayer().getPositionMs() <= 1_000;
    }

    private long getLiveThresholdMs() {
        return getLiveBufferMs() + 5_000;
    }

    private long getLiveBufferMs() {
        return getPlayerTweaksData().isBufferOnStreamsDisabled() ? SHORT_LIVE_BUFFER_MS : LIVE_BUFFER_MS;
    }

    private boolean isMutedEmbed() {
        return isEmbedPlayer() && getPlayer() != null && Helpers.floatEquals(getPlayer().getVolume(), 0);
    }

    private boolean isBeginEmbed() {
        return isEmbedPlayer() && System.currentTimeMillis() - mNewVideoTimeMs <= EMBED_THRESHOLD_MS &&
                getPlayer() != null && getPlayer().getPositionMs() < getPlayer().getDurationMs();
    }

    private boolean trySeekToLiveEdge() {
        if (getPlayer() != null && isBehindLiveEdge()) {
            getPlayer().setPositionMs(getPlayer().getDurationMs() - getLiveBufferMs());
            mRestoreLiveEdge = getPlayerTweaksData().isLiveEdgeEnabled();
            return true;
        } else {
            return false;
        }
    }

    private boolean shouldRestoreLiveEdge() {
        return mRestoreLiveEdge != null && mRestoreLiveEdge && isBehindLiveEdge();
    }

    private void initRestoreLiveEdge() {
        if (mRestoreLiveEdge == null && getVideo() != null && getVideo().isLive &&
                getPlayer() != null && getPlayer().getDurationMs() > 0 && getPlayer().getPositionMs() >= 0) {
            mRestoreLiveEdge = getPlayerTweaksData().isLiveEdgeEnabled() && isNearLiveEdge();
        }
    }

    private boolean isBehindLiveEdge() {
        return getVideo() != null && getPlayer() != null && getVideo().isLive && (getPlayer().getDurationMs() - getPlayer().getPositionMs() > getLiveThresholdMs());
    }

    private boolean isNearLiveEdge() {
        return getVideo() != null && getPlayer() != null && getVideo().isLive && (getPlayer().getDurationMs() - getPlayer().getPositionMs() < Math.max(NEAR_LIVE_EDGE_MS, getLiveThresholdMs()));
    }
}
