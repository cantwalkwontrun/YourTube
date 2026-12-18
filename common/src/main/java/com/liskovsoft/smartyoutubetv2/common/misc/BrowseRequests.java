package com.liskovsoft.smartyoutubetv2.common.misc;

import io.reactivex.Observable;
import io.reactivex.disposables.CompositeDisposable;
import io.reactivex.disposables.SerialDisposable;
import io.reactivex.functions.Consumer;

/** A feed can have several rows loading at once. Reuse the tracker after navigation. */
final class BrowseRequests {
    private final CompositeDisposable active = new CompositeDisposable();

    <T> void subscribe(Observable<T> source, Consumer<T> next, Consumer<Throwable> error) {
        SerialDisposable request = new SerialDisposable();
        active.add(request);
        request.set(source.doFinally(() -> active.delete(request)).subscribe(next, error));
    }

    void clear() {
        active.clear();
    }
}
