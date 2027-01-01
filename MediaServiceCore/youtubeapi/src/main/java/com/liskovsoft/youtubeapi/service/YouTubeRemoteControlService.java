package com.liskovsoft.youtubeapi.service;

import androidx.annotation.NonNull;

import com.liskovsoft.mediaserviceinterfaces.RemoteControlService;
import com.liskovsoft.mediaserviceinterfaces.data.Command;
import com.liskovsoft.sharedutils.rx.RxHelper;
import com.liskovsoft.youtubeapi.lounge.LoungeService;
import com.liskovsoft.youtubeapi.service.data.YouTubeCommand;
import io.reactivex.Observable;
import io.reactivex.android.schedulers.AndroidSchedulers;
import io.reactivex.schedulers.Schedulers;

/** Each command subscription owns a cancellable Lounge stream. */
class YouTubeRemoteControlService implements RemoteControlService {
    private static final String TAG = YouTubeRemoteControlService.class.getSimpleName();
    private static YouTubeRemoteControlService sInstance;
    private LoungeService mLoungeService;

    private YouTubeRemoteControlService() {
    }

    public static YouTubeRemoteControlService instance() {
        if (sInstance == null) {
            sInstance = new YouTubeRemoteControlService();
        }

        return sInstance;
    }

    @Override
    public String getPairingCode() {
        return getLoungeService().getPairingCode();
    }

    @Override
    public boolean registerPairingCode(String pairingCode) {
        return getLoungeService().registerPairingCode(pairingCode);
    }

    @Override
    public Observable<String> getPairingCodeObserve() {
        return RxHelper.fromCallable(this::getPairingCode);
    }

    @Override
    public Observable<Command> getCommandObserve() {
        return getCommandObserve(-1, -1);
    }

    @Override
    public Observable<Command> getCommandObserve(long pausedPositionMs, long durationMs) {
        // Deliver already accepted commands before a reconnect error.
        return Observable.<Command>create(emitter -> {
            try {
                LoungeService.Stream stream = new LoungeService.Stream(pausedPositionMs, durationMs);
                emitter.setCancellable(stream::cancel);
                getLoungeService().startListening(stream, info -> {
                    if (emitter.isDisposed()) return;
                    Command command = YouTubeCommand.from(info);
                    if (command != null) emitter.onNext(command);
                });
                if (!emitter.isDisposed()) emitter.onComplete();
            } catch (Exception error) {
                if (!emitter.isDisposed()) throw error;
            }
        }).subscribeOn(Schedulers.newThread())
          .observeOn(AndroidSchedulers.mainThread(), true);
    }

    @Override
    public Observable<Void> postStartPlayingObserve(String videoId, long positionMs, long durationMs, int state) {
        return RxHelper.fromRunnable(() -> getLoungeService().postStartPlaying(videoId, positionMs, durationMs, state));
    }

    @Override
    public Observable<Void> postStartPlayingObserve(String videoId, long positionMs, long durationMs, int state, int occurrence) {
        return RxHelper.fromRunnable(() -> getLoungeService().postStartPlaying(videoId, positionMs, durationMs, state, occurrence));
    }

    @Override
    public Observable<Void> postStateChangeObserve(long positionMs, long durationMs, int state) {
        return RxHelper.fromRunnable(() -> getLoungeService().postStateChange(positionMs, durationMs, state));
    }

    @Override
    public Observable<Void> pauseAndDisconnectObserve(long positionMs, long durationMs) {
        Runnable[] steps = getLoungeService().prepareDisconnect(positionMs, durationMs);
        return RxHelper.fromRunnable(steps[0]).concatWith(RxHelper.fromRunnable(steps[1])
                .delaySubscription(1200, java.util.concurrent.TimeUnit.MILLISECONDS));
    }

    @Override
    public Observable<Void> postVolumeChangeObserve(int volume) {
        return RxHelper.fromRunnable(() -> getLoungeService().postVolumeChange(volume));
    }

    @Override
    public Observable<Void> postSubtitleChangeObserve(String vssId, String languageCodee) {
        return RxHelper.fromRunnable(() -> getLoungeService().postSubtitleChange(vssId, languageCodee));
    }

    @Override
    public Observable<Void> resetDataObserve() {
        return RxHelper.fromRunnable(getLoungeService()::resetData);
    }

    /**
     * Lazy init, called from a bg thread instead of at instance creation. <br/>
     * Fixes NetworkOnMainThreadException that happened inside proxy init (OkHttpCommons.java:395)
     */
    @NonNull
    private LoungeService getLoungeService() {
        if (mLoungeService == null) {
            mLoungeService = LoungeService.instance();
        }

        return mLoungeService;
    }
}
