package com.liskovsoft.smartyoutubetv2.common.misc;

import com.liskovsoft.mediaserviceinterfaces.MediaItemService;
import com.liskovsoft.mediaserviceinterfaces.data.PlaylistInfo;
import java.lang.reflect.Proxy;
import java.util.Collections;
import java.util.concurrent.TimeUnit;
import io.reactivex.Observable;
import io.reactivex.observers.TestObserver;
import io.reactivex.schedulers.TestScheduler;
import org.junit.Test;
import static org.junit.Assert.*;

public class WatchLaterTest {
    private final TestScheduler time = new TestScheduler();
    private int writes, reads, directReads;
    private boolean foundInList;
    private boolean active = true;

    private TestObserver<PlaylistInfo> save(boolean lostReply, String... responses) {
        return change(true, lostReply, responses);
    }

    private TestObserver<PlaylistInfo> change(boolean selected, boolean lostReply, String... responses) {
        MediaItemService api = (MediaItemService) Proxy.newProxyInstance(MediaItemService.class.getClassLoader(),
                new Class<?>[]{MediaItemService.class}, (proxy, method, args) -> {
                    if ("watchLaterEntryObserve".equals(method.getName())) {
                        assertEquals("video", args[0]);
                        directReads++;
                        return foundInList ? Observable.just(com.liskovsoft.youtubeapi.playlist.impl.YouTubePlaylistInfo.watchLaterEntry())
                                : Observable.empty();
                    }
                    assertEquals("getPlaylistsInfoObserve", method.getName());
                    assertEquals("video", args[0]);
                    return Observable.defer(() -> {
                        String state = responses[reads++];
                        if ("error".equals(state)) return Observable.error(new IllegalStateException());
                        if ("missing".equals(state)) return Observable.just(Collections.emptyList());
                        return Observable.just(Collections.singletonList(new PlaylistInfo() {
                            public String getTitle() { return "Watch later"; }
                            public String getPlaylistId() { return "other".equals(state) ? "PL" : "WL"; }
                            public boolean isSelected() { return "selected".equals(state); }
                            public Boolean getMembership() {
                                return "unknown".equals(state) ? null : PlaylistInfo.super.getMembership();
                            }
                            public int getSize() { return 0; }
                            public int getCurrentIndex() { return 0; }
                        }));
                    });
                });
        Observable<Boolean> edit = Observable.defer(() -> {
            writes++;
            return lostReply ? Observable.error(new IllegalStateException()) : Observable.empty();
        });
        TestObserver<PlaylistInfo> observer = WatchLater.change(api, "video", edit, () -> active, selected, time).test();
        time.triggerActions();
        return observer;
    }

    @Test public void receiptNeedsNoReadbackEvenWhenBothSourcesAreStale() {
        TestObserver<PlaylistInfo> result = WatchLater.change(null, "video", Observable.just(true),
                () -> true, true, time).test();
        time.advanceTimeBy(1, TimeUnit.DAYS);
        result.assertValue(item -> "WL".equals(item.getPlaylistId()) && item.isSelected()).assertComplete();
    }

    @Test public void accountSwitchBeforeReceiptCannotReportSuccess() {
        io.reactivex.subjects.PublishSubject<Boolean> reply = io.reactivex.subjects.PublishSubject.create();
        TestObserver<PlaylistInfo> result = WatchLater.change(null, "video", reply, () -> active, true, time).test();
        time.triggerActions();
        reply.onNext(true);
        active = false;
        time.triggerActions();
        result.assertNoValues().assertError(IllegalStateException.class);
    }

    @Test public void removalRequiresAnExplicitUncheckedWatchLaterRow() {
        TestObserver<PlaylistInfo> result = change(false, true, "unknown", "selected", "unchecked");
        time.advanceTimeBy(1, TimeUnit.SECONDS);
        result.assertValue(item -> !item.isSelected()).assertComplete();
        assertEquals(1, writes);
        assertEquals(3, reads);
    }

    @Test public void realEntryConfirmsSaveWhenThePickerStaysStale() {
        foundInList = true;
        TestObserver<PlaylistInfo> result = save(false, "stale", "missing", "unknown", "error", "stale");
        time.advanceTimeBy(4999, TimeUnit.MILLISECONDS);
        assertEquals(0, directReads);
        time.advanceTimeBy(1, TimeUnit.MILLISECONDS);
        result.assertValue(item -> "WL".equals(item.getPlaylistId()) && item.isSelected()).assertComplete();
        assertEquals(1, directReads);
        assertEquals(1, writes);
    }

    @Test public void realEntryCanConfirmLostReplyWithoutRepeatingTheSave() {
        foundInList = true;
        TestObserver<PlaylistInfo> result = save(true, "missing", "missing", "missing", "missing", "missing");
        time.advanceTimeBy(1, TimeUnit.DAYS);
        result.assertValue(PlaylistInfo::isSelected).assertComplete();
        assertEquals(1, directReads);
        assertEquals(1, writes);
    }

    @Test public void unknownMembershipCannotConfirmFailedRemoval() {
        foundInList = true;
        TestObserver<PlaylistInfo> result = change(false, true, "unknown", "unknown", "unknown", "unknown", "unknown");
        time.advanceTimeBy(5, TimeUnit.SECONDS);
        result.assertNoValues().assertError(java.util.NoSuchElementException.class);
        assertEquals(1, writes);
        assertEquals(5, reads);
        assertEquals(0, directReads);
    }

    @Test public void membershipCannotProveThatAMoveSucceeded() {
        RuntimeException failed=new com.liskovsoft.youtubeapi.playlist.PlaylistService.MoveFailed(new IllegalStateException());
        TestObserver<PlaylistInfo> result=WatchLater.change(null,"video",Observable.error(failed),()->true,true,time).test();
        time.advanceTimeBy(1, TimeUnit.DAYS);
        result.assertError(failed).assertNoValues();
    }

    @Test public void removalDoesNotTreatMissingOrUnrelatedRowsAsSuccess() {
        TestObserver<PlaylistInfo> result = change(false, false, "selected", "other", "missing", "selected", "other");
        time.advanceTimeBy(5, TimeUnit.SECONDS);
        result.assertNoValues().assertError(java.util.NoSuchElementException.class);
        assertEquals(1, writes);
    }

    @Test public void confirmedImmediatelyNeedsNoFurtherChecks() {
        save(false, "selected").assertValue(PlaylistInfo::isSelected).assertComplete();
        time.advanceTimeBy(1, TimeUnit.DAYS);
        assertEquals(1, writes);
        assertEquals(1, reads);
    }

    @Test public void staleThenConfirmedWithoutResending() {
        TestObserver<PlaylistInfo> result = save(false, "stale", "selected");
        result.assertNoValues();
        time.advanceTimeBy(250, TimeUnit.MILLISECONDS);
        result.assertValue(PlaylistInfo::isSelected).assertComplete();
        assertEquals(1, writes);
        assertEquals(2, reads);
    }

    @Test public void acceptedWriteCanTakeSeveralSecondsToAppear() {
        TestObserver<PlaylistInfo> result = save(false, "stale", "missing", "stale", "unknown", "selected");
        time.advanceTimeBy(4999, TimeUnit.MILLISECONDS);
        result.assertNoValues().assertNotComplete();
        time.advanceTimeBy(1, TimeUnit.MILLISECONDS);
        result.assertValue(PlaylistInfo::isSelected).assertComplete();
        assertEquals(5, reads);
        assertEquals(1, writes);
    }

    @Test public void switchingAccountsDuringExtendedWaitStopsConfirmation() {
        TestObserver<PlaylistInfo> result = save(true, "error", "missing", "stale");
        time.advanceTimeBy(1, TimeUnit.SECONDS);
        active = false;
        time.advanceTimeBy(10, TimeUnit.SECONDS);
        result.assertError(IllegalStateException.class).assertNoValues();
        assertEquals(3, reads);
        assertEquals(1, writes);
    }

    @Test public void lostReplyNeedsRemoteConfirmation() {
        TestObserver<PlaylistInfo> result = save(true, "error", "missing", "selected");
        time.advanceTimeBy(1, TimeUnit.SECONDS);
        result.assertValue(PlaylistInfo::isSelected).assertComplete();
        assertEquals(1, writes);
    }

    @Test public void rejectedIsBoundedAndOtherPlaylistsDoNotCount() {
        TestObserver<PlaylistInfo> result = save(true, "other", "missing", "stale", "unknown", "stale");
        time.advanceTimeBy(1, TimeUnit.DAYS);
        result.assertNoValues().assertError(java.util.NoSuchElementException.class);
        assertEquals(5, reads);
        assertEquals(1, writes);
    }

    @Test public void profileChangeCancelsDelayedRead() {
        TestObserver<PlaylistInfo> result = save(false, "stale");
        active = false;
        time.advanceTimeBy(1, TimeUnit.DAYS);
        result.assertNoValues().assertError(IllegalStateException.class);
        assertEquals(1, reads);
    }

    @Test public void detachedViewDoesNotRecheck() {
        save(false, "error").dispose();
        time.advanceTimeBy(1, TimeUnit.DAYS);
        assertEquals(1, reads);
        assertEquals(1, writes);
    }
}
