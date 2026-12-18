package com.liskovsoft.smartyoutubetv2.common.misc;

import io.reactivex.Observable;
import io.reactivex.subjects.PublishSubject;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Offline regression for overlapping feed batches, disable and reuse. */
public final class BrowseRequestsChecks {
    public static void main(String[] args) {
        BrowseRequests requests = new BrowseRequests();
        PublishSubject<String> first = PublishSubject.create();
        PublishSubject<String> second = PublishSubject.create();
        List<String> events = new ArrayList<>();
        requests.subscribe(first.doOnDispose(() -> events.add("cancel")), events::add, e -> events.add("error"));
        requests.subscribe(second.doOnDispose(() -> events.add("cancel")), events::add, e -> events.add("error"));
        first.onNext("one");
        second.onNext("two");
        requests.clear();
        if (first.hasObservers() || second.hasObservers()) throw new AssertionError("Leaked subscription");
        first.onNext("stale");
        second.onNext("stale");
        requests.subscribe(Observable.just("next").doOnDispose(() -> events.add("unexpected")),
                events::add, e -> events.add("error"));
        requests.clear();
        if (!events.equals(Arrays.asList("one", "two", "cancel", "cancel", "next"))) {
            throw new AssertionError(events);
        }
    }
}
