package com.liskovsoft.smartyoutubetv2.common.app.models.playback.controllers;

import android.content.Context;
import android.content.SharedPreferences;
import android.database.ContentObserver;
import android.os.SystemClock;
import com.liskovsoft.youtubeapi.lounge.SenderQueue;
import io.reactivex.Observable;
import android.view.KeyEvent;
import androidx.annotation.Nullable;
import com.liskovsoft.mediaserviceinterfaces.ServiceManager;
import com.liskovsoft.mediaserviceinterfaces.RemoteControlService;
import com.liskovsoft.mediaserviceinterfaces.data.Command;
import com.liskovsoft.sharedutils.helpers.Helpers;
import com.liskovsoft.sharedutils.helpers.MessageHelpers;
import com.liskovsoft.sharedutils.mylogger.Log;
import com.liskovsoft.sharedutils.rx.RxHelper;
import com.liskovsoft.smartyoutubetv2.common.R;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Playlist;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.BasePlayerController;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.manager.PlayerConstants;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.manager.PlayerEngine;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.manager.PlayerUI;
import com.liskovsoft.smartyoutubetv2.common.exoplayer.selector.FormatItem;
import com.liskovsoft.smartyoutubetv2.common.prefs.common.DataChangeBase.OnDataChange;
import com.liskovsoft.smartyoutubetv2.common.prefs.AppPrefs;
import com.liskovsoft.smartyoutubetv2.common.prefs.RemoteControlData;
import com.liskovsoft.smartyoutubetv2.common.utils.Utils;
import com.liskovsoft.youtubeapi.service.YouTubeServiceManager;
import io.reactivex.disposables.Disposable;
import java.util.List;
import java.util.Locale;

public class RemoteController extends BasePlayerController implements OnDataChange, AppPrefs.ProfileChangeListener {
    private static final String TAG = RemoteController.class.getSimpleName();
    private static final long APP_INIT_DELAY_MS = 10_000;
    private final Runnable mRetryForeground = () -> getViewManager().movePlayerToForeground();
    private final Runnable mStartListeningInt = this::startListeningInt;
    private final RemoteControlService mRemoteControlService;
    private final RemoteControlData mRemoteControlData;
    private Disposable mListeningAction;
    private Disposable mPlaybackPost;
    private boolean mDisconnecting;
    private Disposable mDisconnectPost;
    private Observable<Void> mNextStart;
    private Observable<Void> mNextState;
    private Disposable mSubtitlePost;
    private final SenderQueue mSenderQueue = new SenderQueue();
    private int mGeneration;
    private Object mCastSession = new Object();
    private boolean mBinding;
    private long senderRejoinedAt = -1;
    private String pendingCaption;
    private String pendingCaptionVideo;
    private boolean retryingStatus;
    private boolean retryNeedsIdentity;
    private final Runnable retryStatus = () -> {
        if (isCastConnected() && !mDisconnecting) reportPlayback();
    };
    private long mRetryAt;
    private int mConsecutiveFailures;
    private long mBoundAt;

    public String[] getCastQueueIds(String currentId) {
        return mConnected ? mSenderQueue.from(currentId) : null;
    }

    public String[] getCastQueueIds(String currentId, int playlistIndex) {
        return mConnected ? mSenderQueue.from(currentId, playlistIndex) : null;
    }

    public int getCastQueueIndex(String currentId, int playlistIndex) {
        return mConnected ? mSenderQueue.indexOf(currentId, playlistIndex) : -1;
    }

    public long castQueueRevision() {
        return mSenderQueue.revision();
    }
    private Disposable mPostVolumeAction;
    // A phone can remain connected after stopVideo releases the queue.
    private boolean mSenderPresent;
    private boolean mConnected;
    private String titleId, title;
    @Override
    public void onMetadata(com.liskovsoft.mediaserviceinterfaces.data.MediaItemMetadata metadata) {
        if (metadata != null && getVideo()!=null && !android.text.TextUtils.isEmpty(metadata.getTitle())) {
            titleId = getVideo().videoId;
            title = metadata.getTitle();
        }
    }
    public String currentTitle(String id) {
        return id != null && id.equals(titleId) ? title : null;
    }
    private long lastCommand;
    private int queueChanges;
    private int streamFailures;
    private int streamRenewals;

    public String diagnostics() {
        String last = lastCommand == 0 ? "None this session" :
                (android.os.SystemClock.elapsedRealtime()-lastCommand)/1000 + " seconds ago";
        boolean active = mListeningAction != null && !mListeningAction.isDisposed();
        long delay = mRetryAt - SystemClock.elapsedRealtime();
        String status = delay > 0 ? "retry in " + ((delay + 999) / 1000) + " s" :
                !active ? "offline" : mBinding ? "connecting" : "listening";
        return "Phone link: " + (isCastConnected() ? "connected" : "idle") +
                "\nReceiver: " + status +
                "\nLast message: " + last + "\nQueue updates: " + queueChanges +
                "\nStream renewals: " + streamRenewals + "  ·  Interruptions: " + streamFailures + "\nQueue log: " + CastJournal.status();
    }

    public void refreshCastQueue() {
        Video v=getVideo();
        if (mConnected && v!=null && v.isRemote && getPlayer()!=null &&
                (v.remotePlaylistId!=null || getCastQueueIds(v.videoId, v.playlistIndex)!=null))
            getController(SuggestionsController.class).loadSuggestions(v);
    }

    public void reconnectReceiver() {
        if (!mRemoteControlData.isRemoteListeningEnabled()) return;
        Utils.removeCallbacks(mStartListeningInt);
        invalidateTransport();
        startListeningInt();
    }

    static boolean normalRenewal(boolean completed, long boundMs) {
        return completed && boundMs > 30_000;
    }

    static int retryBaseMs(boolean completed, long boundMs, int failures) {
        // Long, healthy reads can end normally. Minimise the gap for the next
        // bind, but keep exponential backoff for failures or repeated short reads.
        if (normalRenewal(completed, boundMs)) return 150;
        return 2000 << Math.min(4, failures);
    }

    private void retryReceiver(boolean completed) {
        // A successful termination may close the reader before the HTTP reply.
        if (mDisconnecting) return;
        Utils.removeCallbacks(mStartListeningInt);
        if (!mRemoteControlData.isRemoteListeningEnabled()) return;
        long now = SystemClock.elapsedRealtime();
        long boundMs = mBoundAt == 0 ? 0 : now - mBoundAt;
        if (normalRenewal(completed, boundMs)) streamRenewals++;
        else streamFailures++;
        if (boundMs > 30_000) mConsecutiveFailures = 0;
        int backoff = retryBaseMs(completed, boundMs, mConsecutiveFailures);
        if (backoff >= 2000) mConsecutiveFailures = Math.min(4, mConsecutiveFailures + 1);
        int delay = backoff + (int)(Math.random() * backoff / 4);
        invalidateTransport();
        CastJournal.event("rebind",null,-1,"normal="+normalRenewal(completed,boundMs)+" boundMs="+boundMs+" retryMs="+delay);
        mRetryAt = now + delay;
        Utils.postDelayed(mStartListeningInt, delay);
    }

    public boolean ownsCastQueue() {
        return mConnected;
    }

    public boolean isDisconnectingDevice() { return mDisconnecting; }
    public boolean isReconnectingDevice() {
        return !mDisconnecting && (mConnected || mSenderPresent || mRetryAt!=0) && (mBinding || mRetryAt!=0);
    }

    // A listener can be bound without a sender. Active sessions retain ownership across retries.
    public boolean ownsReceiver() {
        return mSenderPresent || mConnected || mDisconnecting || mSenderQueue.hasOrder();
    }

    public boolean isCastConnected() {
        return (mSenderPresent || mConnected) && !mBinding && mRetryAt == 0;
    }

    // Dialogs can outlive both the receiver binding and the current playback target.
    public Object castSession() {
        return isCastConnected() && !mDisconnecting ? mCastSession : null;
    }

    public void pauseAndDisconnect() {
        if (mDisconnecting) return;
        if (!isCastConnected() || !mRemoteControlData.isRemoteListeningEnabled()) {
            MessageHelpers.showLongMessage(getContext(), "No active cast. If reconnecting, try again shortly.");
            return;
        }
        traceCast("tv_disconnect","");
        mDisconnecting = true;
        Utils.removeCallbacks(mRetryForeground, mConfirmPause);
        if (mLoading.matches(getVideo())) mLoading.play = false;
        if (getPlayer() != null) getPlayer().setPlayWhenReady(false);
        // Drain an already dispatched state before sending the final pause.
        mNextStart = mNextState = null;
        drainPlayback();
    }

    private void sendFinalPause() {
        if (mDisconnectPost != null) return;
        final int generation = mGeneration;
        boolean ready = getPlayer() != null && !mLoading.matches(getVideo()) && getPlayer().isEngineInitialized();
        long position = ready ? getPlayer().getPositionMs() : -1;
        long duration = ready ? getPlayer().getDurationMs() : -1;
        mDisconnectPost = mRemoteControlService.pauseAndDisconnectObserve(position, duration)
                .subscribe(ignored -> {}, error -> {
                    if (generation != mGeneration) return;
                    mDisconnectPost = null;
                    mDisconnecting = false;
                    MessageHelpers.showLongMessage(getContext(), "Could not confirm disconnect. Playback paused on TV. Check your phone.");
                    if (mListeningAction == null || mListeningAction.isDisposed()) reconnectReceiver();
                }, () -> {
                    if (generation != mGeneration) return;
                    clearResume();
                    stopListening();
                    getPlaybackPresenter().stopRemoteVideo();
                    MessageHelpers.showLongMessage(getContext(), "Cast disconnected. Pairing saved.");
                    if (mRemoteControlData.isRemoteListeningEnabled()) startListening();
                });
    }
    private final Context mAppContext;
    private final AppPrefs mProfiles;
    private String mScope;
    private String mCastScope;
    private SharedPreferences mResume;
    private final Runnable mSaveResume = this::saveResume;
    private final Runnable mConfirmPause = this::confirmPause;
    private final PendingPlayback<Video> mLoading = new PendingPlayback<>();

    // A cast can send setPlaylist, seekTo and pause in the same frame, before
    // the view attaches. Use object identity: a repeated ID is a different load.
    static final class PendingPlayback<T> {
        private T item;
        long position = -1;
        Boolean play;
        String caption;

        void begin(T next, long start) {
            item = next;
            position = start;
            play = null;
            caption = null;
        }

        void clear() {
            begin(null, -1);
        }

        boolean matches(T current) {
            return item != null && item == current;
        }

        boolean defer(T current, int command, long time) {
            if (!matches(current)) return false;
            switch (command) {
                case Command.TYPE_PLAY: play = true; break;
                case Command.TYPE_PAUSE: play = false; break;
                case Command.TYPE_SEEK: if (time >= 0) position = time; break;
                default: return false;
            }
            return true;
        }
    }

    boolean pausePending(Video item) {
        return mLoading.matches(item) && Boolean.FALSE.equals(mLoading.play);
    }

    private void applyPendingPlayback(Video item) {
        if (!mLoading.matches(item)) return;
        long target = mLoading.position;
        Boolean play = mLoading.play;
        String caption = mLoading.caption;
        mLoading.clear();
        if (target >= 0 && !item.isLive) getPlayer().setPositionMs(target);
        if (play != null) getPlayer().setPlayWhenReady(play);
        if (caption != null) selectCaption(caption);
    }

    private Disposable mActionDown;
    private Disposable mActionUp;
    private ContentObserver mVolumeObserver;
    private int mLastReportedVolume = -1;

    public RemoteController(Context context) {
        // Start receiving a commands as early as possible
        ServiceManager service = YouTubeServiceManager.instance();
        mRemoteControlService = service.getRemoteControlService();
        CastJournal.init(context);
        mAppContext = context.getApplicationContext();
        mProfiles = AppPrefs.instance(mAppContext);
        selectResumeStore();
        mProfiles.addListener(this);
        mRemoteControlData = RemoteControlData.instance(context);
        mRemoteControlData.setOnChange(this);
        if (mRemoteControlData.isRemoteListeningEnabled() && mRemoteControlData.isConnectedBefore()) {
            // Only the first subscription after process creation may announce a
            // saved pause. Five-minute renewals must report the live player.
            startListeningInt(savedCast() != null);
        } else {
            tryListening();
        }
    }

    private void selectResumeStore() {
        mScope = mProfiles.activeScope();
        mCastScope = mProfiles.castScope();
        mResume = mAppContext.getSharedPreferences("cast_resume_" + mCastScope, Context.MODE_PRIVATE);
    }

    @Override
    public void onProfileChanged() {
        // Queue backups follow the account even when playback settings are shared.
        if (mScope.equals(mProfiles.activeScope()) && mCastScope.equals(mProfiles.castScope())) return;
        // Invalidate transport callbacks before releasing the previous profile's player.
        stopListening(false);
        mLoading.clear();
        fallbackOrder = pendingCaption = pendingCaptionVideo = titleId = title = null;
        fallbackVideo = null;
        senderRejoinedAt = -1;
        selectResumeStore();
        if (getVideo() != null && getVideo().isRemote) getPlaybackPresenter().stopRemoteVideo();
        // Local rows and explicit clears also belong to the outgoing profile.
        Playlist queue = Playlist.instance();
        queue.onNewSession();
        queue.clear();
        tryListening();
    }

    @Override
    public void onDataChange() {
        if (!mRemoteControlData.isConnectedBefore() && mRemoteControlData.getLastVideo() == null) clearResume();
        tryListening();
    }

    @Override
    public void onNewVideo(Video item) {
        mCastSession = new Object();
        if (item != null) {
            pendingCaption = pendingCaptionVideo = null;
            Log.d(TAG, "Open video. Is remote connected: %s", mConnected);
            // A paired phone alone does not own a video opened locally.
            if (!item.isRemote) {
                Utils.removeCallbacks(mSaveResume);
                mSenderQueue.replace(null, -1);
                Utils.removeCallbacks(mRetryForeground);
                mLoading.clear();
            } else if (!mLoading.matches(item)) {
                mLoading.begin(item, -1);
            }
        }
    }

    @Override
    public void onInit() {
        tryListening();
    }

    @Override
    public void onViewResumed() {
        tryListening();
    }

    @Override
    public void onVideoLoaded(Video item) {
        if (getPlayer() == null) {
            return;
        }

        if (item == null || item != getVideo()) return;
        applyPendingPlayback(item);
        if (item.isRemote) traceCast("loaded","");
        if (pendingCaption != null && item.videoId != null && item.videoId.equals(pendingCaptionVideo))
            selectCaption(pendingCaption);

        postStartPlaying(item, playbackState(getPlayer()));
        if (mConnected && item.isRemote) {
            mRemoteControlData.setLastVideo(item);
            saveResume();
        }
    }

    @Override
    public void onPlay() {
        if (mConnected && getVideo()!=null && getVideo().isRemote) traceCast("play","");
        if (mDisconnecting) {
            if (getPlayer() != null) getPlayer().setPlayWhenReady(false);
            return;
        }
        saveResume();
        postPlayState(RemoteControlService.STATE_PLAYING);
    }

    @Override
    public void onPause() {
        if (mConnected && getVideo()!=null && getVideo().isRemote) traceCast("pause","");
        saveResume();
        // Refresh the active item and queue index as well as the transport
        // control. Never replace the sender's item with an old loading engine.
        Video current = getVideo();
        if (mConnected && current != null && current.isRemote && current.videoId != null &&
                !mLoading.matches(current) && hasPlaybackTarget() && !getPlayer().getPlayWhenReady()) {
            postStartPlaying(current, RemoteControlService.STATE_PAUSED);
        }
        postPlayState(RemoteControlService.STATE_PAUSED);
    }

    @Override
    public void onPlayEnd() {
        if (mConnected && getVideo()!=null && getVideo().isRemote) traceCast("ended","");
        Utils.removeCallbacks(mSaveResume);
        if (getPlayerData().getPlaybackMode() == PlayerConstants.PLAYBACK_MODE_ONE) {
            postStartPlaying(getVideo(), playbackState(getPlayer()));
        } else {
            // The phone needs an explicit pause even if list or shuffle mode ran out of entries.
            postPlayState(RemoteControlService.STATE_PAUSED);
        }
    }

    @Override
    public void onTrackSelected(FormatItem track) {
        if (track.getType() == FormatItem.TYPE_SUBTITLE) {
            if (getPlayer() == null) {
                return;
            }
            Log.d(TAG, "Subtitle track changed, %s", track);
            // Post subtitle change immediately when user select subtitle track.
            postSubtitleChange(track.getFormatId(), track.getLanguage());
        }
    }

    @Override
    public void onEngineReleased() {
        Utils.removeCallbacks(mSaveResume);
        // The player may already be detached when the release event arrives.
        reportPaused();
    }

    @Override
    public void onFinish() {
        mCastSession = new Object();
        if (mConnected && getVideo()!=null && getVideo().isRemote) traceCast("finish","");
        Utils.removeCallbacks(mRetryForeground);
        reportPaused();
        // User action detected. Hide remote playlist.
        mConnected = false;
        mSenderQueue.replace(null, -1);
        mLoading.clear();
    }

    private void postStartPlaying(@Nullable Video item, int state) {
        if (isRemoteDisabled()) {
            return;
        }

        String videoId = null;
        long positionMs = -1;
        long durationMs = -1;

        if (item != null && getPlayer() != null) {
            videoId = item.videoId;
            positionMs = getPlayer().getPositionMs();
            durationMs = getPlayer().getDurationMs();
        }

        postStartPlaying(videoId, positionMs, durationMs, state);
    }

    private void postStartPlaying(String videoId, long positionMs, long durationMs, int state) {
        if (isRemoteDisabled()) {
            return;
        }

        // Keep only the latest snapshot and any state changes that follow it.
        Video current = getVideo();
        int occurrence = current != null && current.isRemote && videoId != null && videoId.equals(current.videoId)
                ? getCastQueueIndex(videoId, current.playlistIndex) : -1;
        mNextStart = mRemoteControlService.postStartPlayingObserve(videoId, positionMs, durationMs, state, occurrence);
        mNextState = null;
        drainPlayback();
    }

    private void postState(long positionMs, long durationMs, int state) {
        if (isRemoteDisabled()) {
            return;
        }

        mNextState = mRemoteControlService.postStateChangeObserve(positionMs, durationMs, state);
        drainPlayback();
    }

    // RxHelper returns completions on the main thread. Do not race nowPlaying
    // against pause or allow slow network calls to create an unbounded backlog.
    private void drainPlayback() {
        if (mPlaybackPost != null) return;
        if (mDisconnecting) {
            sendFinalPause();
            return;
        }
        Observable<Void> request = mNextStart != null ? mNextStart : mNextState;
        if (request == null) return;
        boolean fullSnapshot = mNextStart != null;
        if (fullSnapshot) mNextStart = null;
        else mNextState = null;
        int generation = mGeneration;
        mPlaybackPost = request.subscribe(ignored -> {}, error -> {
            if (generation == mGeneration && fullSnapshot) retryNeedsIdentity = true;
            if (generation == mGeneration && !retryingStatus && !mDisconnecting) {
                retryingStatus = true;
                Utils.postDelayed(retryStatus, 1000);
            }
            finishPost(generation);
        }, () -> {
            // A state-only acknowledgement says nothing about the sender's video ID.
            if (generation == mGeneration && (fullSnapshot || !retryNeedsIdentity)) {
                retryNeedsIdentity = false;
                retryingStatus = false;
                Utils.removeCallbacks(retryStatus);
            }
            finishPost(generation);
        });
    }

    private void finishPost(int generation) {
        if (generation != mGeneration) return;
        mPlaybackPost = null;
        drainPlayback();
    }

    private void postVolumeChange(int volume) {
        if (isRemoteDisabled()) {
            return;
        }

        mLastReportedVolume = volume;
        RxHelper.disposeActions(mPostVolumeAction);

        mPostVolumeAction = RxHelper.execute(
                mRemoteControlService.postVolumeChangeObserve(volume)
        );
    }

    private void postSubtitleChange(String vssId, String languageCode) {
        if (isRemoteDisabled()) {
            return;
        }

        RxHelper.disposeActions(mSubtitlePost);
        mSubtitlePost = RxHelper.execute(
                mRemoteControlService.postSubtitleChangeObserve(vssId, languageCode)
        );
    }

    private void postPlayState(int state) {
        // VideoStateController restores playback before our onVideoLoaded.
        // Send the final snapshot after applying any deferred sender controls.
        if (getPlayer() == null || mLoading.matches(getVideo())) {
            return;
        }

        postState(getPlayer().getPositionMs(), getPlayer().getDurationMs(), state);
    }

    private void postSeek(long positionMs) {
        postState(positionMs, getPlayer().getDurationMs(), playbackState(getPlayer()));
    }

    private void clearResume() {
        Utils.removeCallbacks(mSaveResume, mConfirmPause);
        fallbackOrder = null;
        fallbackVideo = null;
        if (mResume.contains("id")) mResume.edit().clear().apply();
    }

    private String fallbackOrder;
    private Video fallbackVideo;

    void rememberMetadata(Video video, java.util.List<Video> tail) {
        if (!mConnected || video != getVideo() || !video.isRemote || tail.size() >= 10000) return;
        String[] ids = new String[tail.size()+1];
        ids[0] = video.videoId;
        for (int i=0; i<tail.size(); i++) ids[i+1] = tail.get(i).videoId;
        SenderQueue copy = new SenderQueue();
        copy.replace(ids, 0);
        fallbackOrder = copy.snapshot(video.videoId, 0);
        fallbackVideo = video;
        saveResume();
    }

    String[] fallbackIds(Video video) {
        if (!mConnected || video != fallbackVideo || fallbackOrder == null) return null;
        return fallbackOrder.split(",");
    }

    private void saveResume() {
        Utils.removeCallbacks(mSaveResume);
        Video video = getVideo();
        if (!mConnected || getPlayer() == null || video == null || mLoading.matches(video) || !video.isRemote ||
                video.isLive || video.videoId == null || isRemoteDisabled()) return;
        long duration = getPlayer().getDurationMs();
        long position = getPlayer().getPositionMs();
        if (duration > 0 && position >= 0 && position < duration) {
            mResume.edit().putString("fallback", fallbackVideo == video ? fallbackOrder : null)
                    .putString("order", mSenderQueue.snapshot(video.videoId, video.playlistIndex))
                    .putString("id", video.videoId).putString("list", video.remotePlaylistId)
                    .putInt("index", video.playlistIndex).putLong("position", position)
                    .putLong("duration", duration).apply();
        }
        if (playbackState(getPlayer()) == RemoteControlService.STATE_PLAYING) Utils.postDelayed(mSaveResume, 10_000);
    }

    @Override
    public void onSeekPositionChanged(long positionMs) {
        if (mConnected) {
            Utils.removeCallbacks(mSaveResume);
            Utils.postDelayed(mSaveResume, 500);
        }
    }

    private Video savedCast() {
        Video last = mRemoteControlData.getLastVideo();
        if (last == null || last.videoId == null || !mRemoteControlData.isConnectedBefore() ||
                !last.videoId.equals(mResume.getString("id", null))) return null;
        long position = mResume.getLong("position", -1);
        return position >= 0 && position < mResume.getLong("duration", 0) ? last : null;
    }

    public boolean clearInactiveCastQueue() {
        if (mConnected || mSenderPresent || mDisconnecting) return false;
        mSenderQueue.replace(null, -1);
        clearResume();
        return true;
    }

    // The sender may edit the list while a restarted receiver is still on Home.
    // Never open the player or start playback for a passive edit.
    private boolean updateSavedQueue(Command command) {
        Video last = savedCast();
        if (last == null) return false;
        String list = command.getPlaylistId();
        String savedList = mResume.getString("list", null);
        if (!android.text.TextUtils.isEmpty(list) && !list.equals(savedList)) return false;
        SenderQueue pending = new SenderQueue();
        int index = mResume.getInt("index", -1);
        String[] order = command.getVideoIds();
        if (order != null) {
            index = pending.updatePosition(last.videoId, index, false, order,
                    command.getPlaylistIndex(), command.getVideoId());
            if (index < 0) return false;
        } else if (command.getPlaylistIndex() >= 0) {
            if (!pending.restore(mResume.getString("order", null), last.videoId, index) ||
                    !pending.selectOccurrence(last.videoId, command.getPlaylistIndex(), command.getVideoId()))
                return false;
            index = command.getPlaylistIndex();
        } else {
            return false;
        }
        mResume.edit().remove("fallback").putString("order", pending.snapshot(last.videoId, index)).putInt("index", index).apply();
        return true;
    }

    private void reportPaused() {
        if (mLoading.matches(getVideo())) {
            // A retained engine can still have the preceding item's duration while loading.
            postStartPlaying(getVideo().videoId, mLoading.position, -1, RemoteControlService.STATE_PAUSED);
            return;
        }
        if (getPlayer() != null && getVideo() != null && getPlayer().getDurationMs() > 0) {
            postPlayState(RemoteControlService.STATE_PAUSED);
            return;
        }
        Video last = savedCast();
        if (last != null) {
            postStartPlaying(last.videoId, mResume.getLong("position", 0),
                    mResume.getLong("duration", 0), RemoteControlService.STATE_PAUSED);
            // A sender already displaying this ID can ignore the state in nowPlaying.
            Utils.removeCallbacks(mConfirmPause);
            Utils.postDelayed(mConfirmPause, 750);
        } else {
            postStartPlaying(null, RemoteControlService.STATE_PAUSED);
        }
    }

    private void confirmPause() {
        if (getPlayer() == null && savedCast() != null) {
            postState(mResume.getLong("position", 0), mResume.getLong("duration", 0),
                    RemoteControlService.STATE_PAUSED);
        }
    }

    static int playbackState(PlayerEngine player) {
        // ExoPlayer keeps playWhenReady true at end of media and in idle after an error.
        boolean active = player != null && player.isEngineInitialized() &&
                (player.isPlaying() || (player.isBuffering() && player.getPlayWhenReady()));
        return active ? RemoteControlService.STATE_PLAYING : RemoteControlService.STATE_PAUSED;
    }

    private void reportPlayback() {
        if (mLoading.matches(getVideo())) {
            postStartPlaying(getVideo().videoId, mLoading.position, -1, RemoteControlService.STATE_PAUSED);
        } else if (getPlayer() == null || getVideo() == null || getVideo().videoId == null) {
            reportPaused();
        } else {
            postStartPlaying(getVideo(), playbackState(getPlayer()));
        }
    }

    private void tryListening() {
        if (mRemoteControlData.isRemoteListeningEnabled()) {
            startListening();
        } else {
            stopListening();
        }
    }

    private void startListening() {
        if (mRetryAt > 0) return;
        if (mListeningAction != null && !mListeningAction.isDisposed()) {
            return;
        }

        Utils.postDelayed(mStartListeningInt, APP_INIT_DELAY_MS);
    }

    private void startListeningInt() {
        startListeningInt(false);
    }

    private void startListeningInt(boolean restoring) {
        if (mListeningAction != null && !mListeningAction.isDisposed()) {
            return;
        }

        if (!mRemoteControlData.isRemoteListeningEnabled()) return;
        mBinding = true;
        mRetryAt = mBoundAt = 0;
        final int generation = mGeneration;
        Observable<Command> commands = restoring
                ? mRemoteControlService.getCommandObserve(mResume.getLong("position", -1), mResume.getLong("duration", -1))
                : mRemoteControlService.getCommandObserve();
        mListeningAction = commands.subscribe(
                command -> {
                    if (generation == mGeneration) processCommand(command);
                },
                error -> {
                    if (generation != mGeneration) return;
                    Log.e(TAG, "Receiver interrupted: %s", error.getClass().getSimpleName());
                    retryReceiver(false);
                },
                () -> {
                    if (generation == mGeneration) retryReceiver(true);
                });
    }

    private void invalidateTransport() {
        mCastSession = new Object();
        ++mGeneration;
        Utils.removeCallbacks(retryStatus);
        retryingStatus = false;
        retryNeedsIdentity = false;
        RxHelper.disposeActions(mDisconnectPost);
        mDisconnectPost = null;
        mDisconnecting = false;
        // Rebinding a stream does not change the sender's queue. Keep the
        // occurrence index until an actual stop, disconnect or replacement.
        mNextStart = mNextState = null;
        RxHelper.disposeActions(mListeningAction, mPlaybackPost, mSubtitlePost, mPostVolumeAction, mActionDown, mActionUp);
        mListeningAction = mPlaybackPost = null;
        mBinding = false;
        mRetryAt = mBoundAt = 0;
        Utils.removeCallbacks(mStartListeningInt, mConfirmPause);
    }

    private void stopListening() {
        stopListening(true);
    }

    private void stopListening(boolean updateConnection) {
        mSenderPresent = false;
        Utils.removeCallbacks(mRetryForeground);
        mConnected = false;
        Utils.removeCallbacks(mSaveResume, mConfirmPause);
        // setConnectedBefore(false) synchronously notifies the preferences
        // listener, which may stop the transport during a pending load. Stopping
        // that listener must not unpause an already accepted load-specific pause.
        if (!pausePending(getVideo())) mLoading.clear();
        mSenderQueue.replace(null, -1);
        invalidateTransport();
        unregisterVolumeObserver();
        if (updateConnection && !mResume.contains("id") && mRemoteControlData.isConnectedBefore()) mRemoteControlData.setConnectedBefore(false);
    }

    private void traceCast(String event,String detail) {
        Video v=getVideo();
        CastJournal.event(event,v!=null && v.isRemote ? v : null,
                v!=null && v.isRemote && getPlayer()!=null ? getPlayer().getPositionMs() : -1,
                "rev="+castQueueRevision()+" "+detail);
    }

    private void processCommand(Command command) {
        int type=command.getType();
        if ((type==Command.TYPE_OPEN_VIDEO || type==Command.TYPE_NEXT || type==Command.TYPE_PREVIOUS ||
                type==Command.TYPE_STOP || type==Command.TYPE_SEEK || type==Command.TYPE_PLAY || type==Command.TYPE_PAUSE)
                && getMainController() instanceof com.liskovsoft.smartyoutubetv2.common.app.presenters.PlaybackPresenter)
            ((com.liskovsoft.smartyoutubetv2.common.app.presenters.PlaybackPresenter)getMainController()).interruptSegmentEditor();
        if (CastJournal.recording() && (type==Command.TYPE_OPEN_VIDEO || type==Command.TYPE_UPDATE_PLAYLIST)) {
            traceCast(type==Command.TYPE_OPEN_VIDEO ? "receive_open" : "receive_queue",
                    "target="+CastJournal.id(command.getVideoId())+" targetIndex="+command.getPlaylistIndex()+
                    " hasList="+(command.getPlaylistId()!=null)+" order="+CastJournal.order(command.getVideoIds())+
                    " connected="+isConnectedBefore()+" disconnecting="+mDisconnecting);
        } else if (type==Command.TYPE_SESSION_READY || type==Command.TYPE_CONNECTED || type==Command.TYPE_DISCONNECTED ||
                type==Command.TYPE_STOP || type==Command.TYPE_SEEK || type==Command.TYPE_PAUSE || type==Command.TYPE_PLAY ||
                type==Command.TYPE_NEXT || type==Command.TYPE_PREVIOUS) {
            traceCast("receiver","command="+type+(type==Command.TYPE_SEEK ? " targetMs="+command.getCurrentTimeMs() : ""));
        } else if (type==Command.TYPE_IDLE && mConnected) {
            traceCast("heartbeat","");
        }
        if (mDisconnecting) return;
        // A late command for the released player cannot claim the queue again.
        if ((type == Command.TYPE_PAUSE || type == Command.TYPE_SEEK ||
                type == Command.TYPE_NEXT || type == Command.TYPE_PREVIOUS) &&
                !hasPlaybackTarget() && !mLoading.matches(getVideo())) {
            if (type == Command.TYPE_PAUSE || type == Command.TYPE_SEEK) reportPaused();
            return;
        }
        // A stray Play after a profile switch must not claim an empty queue.
        if (type == Command.TYPE_PLAY && !hasPlaybackTarget() && !mLoading.matches(getVideo()) &&
                savedCast() == null) {
            reportPaused();
            return;
        }
        if (type == Command.TYPE_CONNECTED || type == Command.TYPE_DISCONNECTED || type == Command.TYPE_STOP ||
                type == Command.TYPE_OPEN_VIDEO) mCastSession = new Object();
        if (command.getType() == Command.TYPE_CONNECTED) senderRejoinedAt = SystemClock.elapsedRealtime();
        if (command.getType() == Command.TYPE_SEEK || command.getType() == Command.TYPE_PLAY ||
                command.getType() == Command.TYPE_STOP || command.getType() == Command.TYPE_DISCONNECTED)
            senderRejoinedAt = -1;
        if (command.getType() == Command.TYPE_SUBTITLES && mLoading.item != null &&
                command.getVideoId() != null && command.getVideoId().equals(mLoading.item.videoId)) {
            String code = command.getSubLanguageCode();
            mLoading.caption = code == null ? "" : code;
            return;
        }
        if (command.getType() == Command.TYPE_SUBTITLES &&
                (getPlayer() == null || getVideo() == null || getVideo().videoId == null ||
                 !getVideo().videoId.equals(command.getVideoId()))) return;
        if (command.getType() == Command.TYPE_OPEN_VIDEO &&
                android.text.TextUtils.isEmpty(command.getVideoId())) return;
        lastCommand = android.os.SystemClock.elapsedRealtime();
        if (command.getType() == Command.TYPE_UPDATE_PLAYLIST) {
            queueChanges++;
            String[] incoming = command.getVideoIds();
            if (incoming != null && (incoming.length == 0 ||
                    (incoming.length == 1 && "".equals(incoming[0])))) {
                clearResume();
                mSenderQueue.replace(null, -1);
                Video current = getVideo();
                if (current != null && current.isRemote) {
                    current.remotePlaylistId = null;
                    current.playlistIndex = -1;
                    current.playlistInfo = null;
                    current.nextMediaItem = null;
                    com.liskovsoft.smartyoutubetv2.common.app.models.data.Playlist.instance().removeAllAfterCurrent();
                    getController(SuggestionsController.class).refreshPlaybackQueue();
                }
                return;
            }
            if (!isConnectedBefore() || getVideo()==null || !getVideo().isRemote || getVideo().videoId==null ||
                    (!hasPlaybackTarget() && !mLoading.matches(getVideo()))) {
                if (!updateSavedQueue(command)) traceCast("ignored_queue","reason=no_active_remote_target");
                return;
            }
        }
        switch (command.getType()) {
            case Command.TYPE_SESSION_READY:
            case Command.TYPE_GET_STATE:
            case Command.TYPE_IDLE:
            case Command.TYPE_SUBTITLES:
            case Command.TYPE_UNDEFINED:
            // Navigation, volume and voice commands do not claim a stopped queue.
            case Command.TYPE_VOLUME:
            case Command.TYPE_VOICE:
            case Command.TYPE_DPAD:
            case Command.TYPE_UPDATE_PLAYLIST:
                break;
            case Command.TYPE_STOP:
            case Command.TYPE_DISCONNECTED:
                if (command.getType() == Command.TYPE_DISCONNECTED) mSenderPresent = false;
                Utils.removeCallbacks(mRetryForeground);
                // Sender departure does not cancel the loader. Keep accepted controls
                // tied to this item until load, replacement, explicit Stop or finish.
                if (type == Command.TYPE_STOP) mLoading.clear();
                mNextStart = mNextState = null;
                // stopVideo releases the player. A reconnect snapshot only reports presence.
                // Neither means the sender deliberately discarded its queue.
                mSenderQueue.replace(null, -1);
                if (type == Command.TYPE_DISCONNECTED && !mBinding) clearResume();
                else Utils.removeCallbacks(mSaveResume, mConfirmPause);
                mConnected = false;
                break;
            default:
                if (command.getType() == Command.TYPE_CONNECTED || command.getType() == Command.TYPE_OPEN_VIDEO)
                    mSenderPresent = true;
                mConnected = true;
        }

        if (mLoading.defer(getVideo(), command.getType(),
                command.getType() == Command.TYPE_SEEK ? command.getCurrentTimeMs() : -1)) {
            if (command.getType() == Command.TYPE_PAUSE) {
                postStartPlaying(getVideo().videoId, mLoading.position, -1, RemoteControlService.STATE_PAUSED);
            }
            return;
        }

        Log.d(TAG, "Is remote connected: %s, command type: %s", mConnected, command.getType());

        switch (command.getType()) {
            case Command.TYPE_OPEN_VIDEO:
                if (!mRemoteControlData.isConnectedBefore()) mRemoteControlData.setConnectedBefore(true);
                if (getPlayer() != null) {
                    getPlayer().showOverlay(false);
                }
                movePlayerToForeground();
                Video newVideo = Video.from(command.getVideoId());
                newVideo.remotePlaylistId = command.getPlaylistId();
                newVideo.playlistIndex = command.getPlaylistIndex();
                newVideo.isRemote = true;
                // Re-selecting the same occurrence without an order is common after a reconnect.
                String[] orderOnOpen = command.getVideoIds();
                boolean sameQueue = orderOnOpen == null && newVideo.videoId.equals(mResume.getString("id", null))
                        && android.text.TextUtils.equals(newVideo.remotePlaylistId, mResume.getString("list", null))
                        && (newVideo.playlistIndex < 0 || newVideo.playlistIndex == mResume.getInt("index", -1));
                if (!sameQueue || !mSenderQueue.restore(mResume.getString("order", null), newVideo.videoId,
                        mResume.getInt("index", -1))) {
                    if (!sameQueue) clearResume();
                    mSenderQueue.replace(orderOnOpen, newVideo.playlistIndex);
                }
                int senderIndex = mSenderQueue.indexOf(newVideo.videoId);
                if (senderIndex >= 0) newVideo.playlistIndex = senderIndex;
                long requested = command.getCurrentTimeMs();
                if (hasPlaybackTarget() && getVideo().isRemote && newVideo.videoId.equals(getVideo().videoId)
                        && !getPlayer().getPlayWhenReady() && !getVideo().isLive
                        && (getVideo().playlistIndex < 0 || newVideo.playlistIndex < 0 || newVideo.playlistIndex == getVideo().playlistIndex)) {
                    requested = reconnectPosition(requested, getPlayer().getPositionMs(), senderRejoinedAt,
                            SystemClock.elapsedRealtime());
                }
                senderRejoinedAt = -1;
                openNewVideo(newVideo, requested, null);
                break;
            case Command.TYPE_SUBTITLES:
                selectCaption(command.getSubLanguageCode());
                break;
            case Command.TYPE_UPDATE_PLAYLIST:
                // setPlaylist can be followed by updatePlaylist in the same frame,
                // before the playback view has attached.
                if (isConnectedBefore()) {
                    Video video = getVideo();
                    // Ensure that remote playlist already playing
                    if (video != null && video.isRemote && video.videoId != null) {
                        String list = command.getPlaylistId();
                        String[] order = command.getVideoIds();
                        boolean positionOnly = android.text.TextUtils.isEmpty(list) &&
                                android.text.TextUtils.isEmpty(video.remotePlaylistId) && order == null;
                        if (positionOnly && !mSenderQueue.selectOccurrence(video.videoId,
                                command.getPlaylistIndex(), command.getVideoId())) {
                            traceCast("ignored_queue","reason=unresolved_occurrence");
                            break;
                        }
                        mConnected = true;
                        boolean changed = !android.text.TextUtils.isEmpty(list) && !list.equals(video.remotePlaylistId);
                        fallbackOrder = null;
                        fallbackVideo = null;
                        if (changed) video.remotePlaylistId = list;
                        video.playlistId = null;
                        video.playlistInfo = null;
                        video.playlistIndex = positionOnly ? command.getPlaylistIndex() :
                                mSenderQueue.updatePosition(video.videoId, video.playlistIndex, changed,
                                        order, command.getPlaylistIndex(), command.getVideoId());
                        if (discardOldTail(video, changed, getCastQueueIds(video.videoId, video.playlistIndex))
                                && getPlayer() != null && getPlayer().isEngineInitialized()) {
                            getController(SuggestionsController.class).refreshPlaybackQueue();
                        }
                        saveResume();
                        traceCast("accepted_queue","changedList="+changed+" engineReady="+
                                (getPlayer()!=null && getPlayer().isEngineInitialized()));
                        Log.d(TAG, "Cast queue refresh requested");
                        video.playlistParams = null;
                        if (getPlayer() != null && getPlayer().isEngineInitialized()) {
                            getController(SuggestionsController.class).loadSuggestions(video);
                        }
                    }
                }
                break;
            case Command.TYPE_SEEK:
                if (hasPlaybackTarget()) {
                    getPlayer().showOverlay(false);
                    movePlayerToForeground();
                    if (command.getCurrentTimeMs() < 0) break;
                    getPlayer().setPositionMs(command.getCurrentTimeMs());
                    onSeekPositionChanged(command.getCurrentTimeMs());
                    postSeek(command.getCurrentTimeMs());
                } else {
                    reportPaused();
                }
                break;
            case Command.TYPE_PLAY:
                if (hasPlaybackTarget()) {
                    movePlayerToForeground();
                    getPlayer().setPlayWhenReady(true);
                    postPlayState(playbackState(getPlayer()));
                } else {
                    Video last = savedCast();
                    if (last != null) {
                        last.remotePlaylistId = mResume.getString("list", null);
                        last.playlistIndex = mResume.getInt("index", -1);
                        if (mSenderQueue.restore(mResume.getString("order", null), last.videoId, last.playlistIndex))
                            traceCast("restore_queue", "source=local");
                        else {
                            String saved = mResume.getString("fallback", null);
                            if (new SenderQueue().restore(saved, last.videoId, 0)) {
                                fallbackOrder = saved;
                                fallbackVideo = last;
                                traceCast("restore_queue", "source=local_metadata");
                            }
                        }
                        movePlayerToForeground();
                        openNewVideo(last, mResume.getLong("position", 0), true);
                    } else {
                        reportPaused();
                    }
                }
                break;
            case Command.TYPE_PAUSE:
                if (getPlayer() != null) {
                    getPlayer().setPlayWhenReady(false);
                }
                reportPaused();
                break;
            case Command.TYPE_NEXT:
                if (getMainController() != null && hasPlaybackTarget()) {
                    movePlayerToForeground();
                    getController(VideoLoaderController.class).loadNext();
                }
                break;
            case Command.TYPE_PREVIOUS:
                if (getMainController() != null && hasPlaybackTarget()) {
                    movePlayerToForeground();
                    // Switch immediately. Skip position reset logic.
                    getController(VideoLoaderController.class).loadPrevious();
                }
                break;
            case Command.TYPE_SESSION_READY:
                mBinding = false;
                mBoundAt = SystemClock.elapsedRealtime();
                // Do not foreground playback or replay a stale sender command on bind.
                if (isConnectedBefore()) {
                    reportPlayback();
                    refreshCastQueue();
                }
                break;
            case Command.TYPE_GET_STATE:
                // Passive queries must never bring playback into the foreground.
                reportPlayback();
                break;
            case Command.TYPE_VOLUME:
                int volume = command.getVolume();

                if (command.hasDelta()) { // using phone volume sliders
                    volume = Math.max(0, Math.min(100, Utils.getVolume(getContext(), getPlayer()) + command.getDelta()));
                }

                Utils.setVolume(getContext(), getPlayer(), volume, command.hasDelta() ? command.getDelta() : 0);


                postVolumeChange(Utils.getVolume(getContext(), getPlayer()));
                break;
            case Command.TYPE_STOP:
                if (getVideo() == null || getVideo().isRemote) {
                    reportPaused();
                    getPlaybackPresenter().stopRemoteVideo();
                }
                break;
            case Command.TYPE_CONNECTED:
                //movePlayerToForeground();
                // NOTE: there are possible false calls when mobile client unloaded from the memory.
                //if (getActivity() != null && mRemoteControlData.isFinishOnDisconnectEnabled()) {
                //    // NOTE: It's not a good idea to remember connection state (mConnected) at this point.
                //    Utils.moveAppToForeground(getActivity());
                //    MessageHelpers.showLongMessage(getActivity(), getActivity().getString(R.string.device_connected, command.getDeviceName()));
                //}
                //if (mRemoteControlData.isConnectMessagesEnabled()) {
                //    MessageHelpers.showLongMessage(getActivity(), getActivity().getString(R.string.device_connected, command.getDeviceName()));
                //}
                registerVolumeObserver();
                mRemoteControlData.setConnectedBefore(true);
                break;
            case Command.TYPE_DISCONNECTED:
                // NOTE: there are possible false calls when mobile client unloaded from the memory.
                if (!mBinding && getContext() != null && mRemoteControlData.isFinishOnDisconnectEnabled()) {
                    // NOTE: It's not a good idea to remember connection state (mConnected) at this point.
                    MessageHelpers.showLongMessage(getContext(), getContext().getString(R.string.device_disconnected, command.getDeviceName()));
                    Utils.properlyFinishTheApp(getContext());
                }
                //if (mRemoteControlData.isConnectMessagesEnabled()) {
                //    MessageHelpers.showLongMessage(getContext(), getContext().getString(R.string.device_disconnected, command.getDeviceName()));
                //}
                unregisterVolumeObserver();
                mRemoteControlData.setConnectedBefore(false);
                break;
            case Command.TYPE_IDLE:
                // Already connected
                if (isConnectedBefore()) {
                    registerVolumeObserver();
                }
                break;
            case Command.TYPE_DPAD:
                int key = KeyEvent.KEYCODE_UNKNOWN;
                boolean isLongAction = false;
                switch (command.getKey()) {
                    case Command.KEY_UP:
                        key = KeyEvent.KEYCODE_DPAD_UP;
                        break;
                    case Command.KEY_DOWN:
                        key = KeyEvent.KEYCODE_DPAD_DOWN;
                        break;
                    case Command.KEY_LEFT:
                        key = KeyEvent.KEYCODE_DPAD_LEFT;
                        isLongAction = true; // enable fast seeking
                        break;
                    case Command.KEY_RIGHT:
                        key = KeyEvent.KEYCODE_DPAD_RIGHT;
                        isLongAction = true; // enable fast seeking
                        break;
                    case Command.KEY_ENTER:
                        key = KeyEvent.KEYCODE_DPAD_CENTER;
                        break;
                    case Command.KEY_BACK:
                        key = KeyEvent.KEYCODE_BACK;
                        break;
                }
                if (key != KeyEvent.KEYCODE_UNKNOWN) {
                    RxHelper.disposeActions(mActionDown, mActionUp);

                    if (key==KeyEvent.KEYCODE_BACK &&
                            com.liskovsoft.smartyoutubetv2.common.utils.YourTubeDialog.remoteBack()) break;

                    final int resultKey = key;

                    if (isLongAction) {
                        mActionDown = RxHelper.runAsync(() ->
                                Utils.sendKey(new KeyEvent(KeyEvent.ACTION_DOWN, resultKey)));
                        mActionUp = RxHelper.runAsync(() ->
                                Utils.sendKey(new KeyEvent(KeyEvent.ACTION_UP, resultKey)), 500);
                    } else {
                        mActionDown = RxHelper.runAsync(() -> Utils.sendKey(resultKey));
                    }
                }
                break;
            case Command.TYPE_VOICE:
                if (command.isVoiceStarted()) {
                    getSearchPresenter().startVoice();
                } else {
                    getSearchPresenter().endRemoteVoice();
                }
                break;
        }
    }

    static long reconnectPosition(long incoming, long paused, long connected, long now) {
        // A fresh sender sometimes extrapolates its own running clock while the
        // receiver remained paused. Explicit seekTo takes a separate path.
        return connected >= 0 && now >= connected && now - connected <= 5000 &&
                paused >= 0 && incoming > paused + 2000 ? paused : incoming;
    }

    static int captionScore(String code, String track) {
        if (track == null || code == null || code.trim().isEmpty()) return 0;
        String tag = code.trim().replace('_', '-');
        String label = track.trim().replace('_', '-');
        if (label.equalsIgnoreCase(tag)) return 4;
        Locale language = new Locale(tag.split("-", 2)[0]);
        String base = language.getLanguage();
        if (base.isEmpty()) return 0;
        if (base.equalsIgnoreCase(label.split("-", 2)[0])) return 3;
        for (Locale locale : new Locale[]{Locale.getDefault(), Locale.ENGLISH}) {
            String name = language.getDisplayLanguage(locale);
            if (label.equalsIgnoreCase(language.getDisplayName(locale))) return 2;
            if (label.equalsIgnoreCase(name) || label.toLowerCase(locale).startsWith(name.toLowerCase(locale) + " ")) return 1;
        }
        return 0;
    }

    private void selectCaption(String code) {
        pendingCaption = pendingCaptionVideo = null;
        if (getPlayer() == null) return;
        boolean enabled = code != null && !code.trim().isEmpty();
        if (enabled) {
            FormatItem best = null;
            int highest = 0;
            List<FormatItem> tracks = getPlayer().getSubtitleFormats();
            if (tracks != null) for (FormatItem track : tracks) {
                int score = track == null ? 0 : captionScore(code, track.getLanguage());
                if (score > highest) {
                    highest = score;
                    best = track;
                }
            }
            if (best == null) {
                pendingCaption = code;
                pendingCaptionVideo = getVideo() != null ? getVideo().videoId : null;
                return;
            }
            getPlayer().setFormat(best);
        }
        getPlayer().showSubtitles(enabled);
        getPlayer().setButtonState(R.id.lb_control_closed_captioning, enabled ? PlayerUI.BUTTON_ON : PlayerUI.BUTTON_OFF);
    }

    private boolean hasPlaybackTarget() {
        return getVideo() != null && getPlayer() != null && getPlayer().isEngineInitialized();
    }

    // Never advance into a previous list while the sender's new list metadata is pending.
    static boolean discardOldTail(Video current, boolean changed, String[] senderOrder) {
        if (!changed || senderOrder != null) return false;
        current.nextMediaItem = null;
        Playlist queue = Playlist.instance();
        if (queue.getCurrent() == current) queue.removeAllAfterCurrent();
        return true;
    }

    private void openNewVideo(Video newVideo, long start, Boolean play) {
        Utils.removeCallbacks(mConfirmPause);
        if (newVideo != null && newVideo.videoId != null && getVideo() != null && newVideo.videoId.equals(getVideo().videoId) &&
                getViewManager().isPlayerInForeground() && getPlayer() != null &&
                getPlayer().isEngineInitialized() && getPlayer().containsMedia() &&
                !mLoading.matches(getVideo())) { // same video already playing
            // A new setPlaylist may target the video already on screen.
            if (newVideo != getVideo()) {
                Video current = getVideo();
                current.playlistId = null;
                current.playlistInfo = null;
                boolean changed = !android.text.TextUtils.equals(current.remotePlaylistId, newVideo.remotePlaylistId);
                current.remotePlaylistId = newVideo.remotePlaylistId;
                current.playlistIndex = newVideo.playlistIndex;
                current.playlistParams = null;
                current.isRemote = true;
                if (discardOldTail(current, changed || current.remotePlaylistId == null,
                        getCastQueueIds(current.videoId, current.playlistIndex))) {
                    getController(SuggestionsController.class).refreshPlaybackQueue();
                }
                getController(SuggestionsController.class).loadSuggestions(current);
            }
            if (start >= 0 && !getVideo().isLive) getPlayer().setPositionMs(start);
            if (play != null) getPlayer().setPlayWhenReady(play);
            // Adopting a local engine does not trigger another onVideoLoaded.
            if (mConnected && getVideo().isRemote) mRemoteControlData.setLastVideo(getVideo());
            saveResume();
            postStartPlaying(getVideo(), playbackState(getPlayer()));
        } else if (newVideo != null) {
            newVideo.isRemote = true;
            mLoading.begin(newVideo, start);
            mLoading.play = play;
            getPlaybackPresenter().openVideo(newVideo);
        }
    }

    private void movePlayerToForeground() {
        Utils.removeCallbacks(mRetryForeground);
        getViewManager().movePlayerToForeground();
        // Device wake fix when player isn't started yet or been closed
        if (getPlayer() == null || !Utils.checkActivity(getActivity())) {
            Utils.postDelayed(mRetryForeground, 5_000);
        }
    }

    private void registerVolumeObserver() {
        if (mVolumeObserver != null) {
            return;
        }

        mVolumeObserver = new ContentObserver(Utils.sHandler) {
            @Override
            public void onChange(boolean selfChange) {
                if (this != mVolumeObserver) return;
                int volume = Utils.getVolume(getContext(), getPlayer());
                if (volume != mLastReportedVolume) postVolumeChange(volume);
            }
        };
        Utils.registerAudioObserver(getContext(), mVolumeObserver);

        postVolumeChange(Utils.getVolume(getContext(), getPlayer()));
    }

    private void unregisterVolumeObserver() {
        if (mVolumeObserver != null) {
            Utils.unregisterAudioObserver(getContext(), mVolumeObserver);
            mVolumeObserver = null;
        }
    }

    private boolean isConnectedBefore() {
        return mConnected || mRemoteControlData.isConnectedBefore();
    }

    private boolean isRemoteDisabled() {
        return mDisconnecting || !mRemoteControlData.isRemoteListeningEnabled() || !isConnectedBefore() || isEmbedPlayer();
    }
}
