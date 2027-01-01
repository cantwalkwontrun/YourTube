package com.liskovsoft.mediaserviceinterfaces;

import com.liskovsoft.mediaserviceinterfaces.data.Command;
import io.reactivex.Observable;

/** Pairs devices, receives commands and reports playback state. */
public interface RemoteControlService {
    int STATE_PLAYING = 1;
    int STATE_PAUSED = 2;
    int STATE_IDLE = 3;

    String getPairingCode();

    /**
     * Pairs a sender that generated its own pairing code (DIAL launch) with this screen.
     */
    boolean registerPairingCode(String pairingCode);

    // RxJava interfaces
    Observable<String> getPairingCodeObserve();
    Observable<Command> getCommandObserve();
    default Observable<Command> getCommandObserve(long pausedPositionMs, long durationMs) {
        return getCommandObserve();
    }
    Observable<Void> postStartPlayingObserve(String videoId, long positionMs, long durationMs, int state);
    default Observable<Void> postStartPlayingObserve(String videoId, long positionMs, long durationMs, int state, int occurrence) {
        return postStartPlayingObserve(videoId, positionMs, durationMs, state);
    }
    Observable<Void> postStateChangeObserve(long positionMs, long durationMs, int state);

    /** End just this TV session. Do not revoke pairing or start local playback. */
    Observable<Void> pauseAndDisconnectObserve(long positionMs, long durationMs);
    Observable<Void> postVolumeChangeObserve(int volume);
    Observable<Void> postSubtitleChangeObserve(String vssId, String languageCodee);
    Observable<Void> resetDataObserve();
}
