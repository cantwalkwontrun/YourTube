package com.liskovsoft.smartyoutubetv2.common.misc;

import java.util.LinkedHashMap;
import io.reactivex.Observable;
import io.reactivex.disposables.SerialDisposable;

/** The UI submits cold writes. Keep one active request and the latest pending update per video. */
final class HistoryWrites {
    private final LinkedHashMap<String, Observable<Void>> pending = new LinkedHashMap<>();
    private SerialDisposable active;

    synchronized void enqueue(String videoId, Observable<Void> write) {
        pending.put(videoId, write);
        drain();
    }

    synchronized void clear() {
        pending.clear();
        SerialDisposable previous = active;
        active = null;
        if (previous != null) previous.dispose();
    }

    private void drain() {
        if (active != null || pending.isEmpty()) return;
        String next = pending.keySet().iterator().next();
        Observable<Void> write = pending.remove(next);
        SerialDisposable current = new SerialDisposable();
        active = current;
        current.set(write.subscribe(ignored -> {}, error -> finish(current), () -> finish(current)));
    }

    private synchronized void finish(SerialDisposable current) {
        if (active != current) return;
        active = null;
        drain();
    }
}
