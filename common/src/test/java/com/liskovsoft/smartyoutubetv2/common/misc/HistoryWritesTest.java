package com.liskovsoft.smartyoutubetv2.common.misc;

import org.junit.Test;
import java.util.*;
import io.reactivex.Observable;
import io.reactivex.subjects.PublishSubject;
import static org.junit.Assert.*;

public class HistoryWritesTest {
    @Test public void retainsLatestPositionAndExplicitMark() {
        HistoryWrites writes = new HistoryWrites();
        PublishSubject<Void> active = PublishSubject.create();
        List<String> sent = new ArrayList<>();
        writes.enqueue("a", active);
        writes.enqueue("a", Observable.<Void>empty().doOnSubscribe(d -> sent.add("progress")));
        writes.enqueue("a", Observable.<Void>empty().doOnSubscribe(d -> sent.add("complete")));
        writes.enqueue("b", Observable.<Void>empty().doOnSubscribe(d -> sent.add("mark")));
        assertTrue(sent.isEmpty());
        active.onComplete();
        assertEquals(Arrays.asList("complete", "mark"), sent);
    }

    @Test public void accountChangeCancelsPendingWrites() {
        HistoryWrites writes = new HistoryWrites();
        PublishSubject<Void> active = PublishSubject.create();
        PublishSubject<Void> pending = PublishSubject.create();
        writes.enqueue("a", active);
        writes.enqueue("b", pending);
        writes.clear();
        assertFalse(active.hasObservers());
        assertFalse(pending.hasObservers());
        writes.enqueue("b", pending);
        assertTrue(pending.hasObservers());
    }
}
