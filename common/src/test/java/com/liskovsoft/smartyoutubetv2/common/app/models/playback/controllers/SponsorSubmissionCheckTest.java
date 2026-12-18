package com.liskovsoft.smartyoutubetv2.common.app.models.playback.controllers;

import com.liskovsoft.mediaserviceinterfaces.MediaItemService;
import com.liskovsoft.mediaserviceinterfaces.data.SponsorSegment;
import io.reactivex.Observable;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.util.Collections;
import java.util.NoSuchElementException;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, manifest = Config.NONE)
public class SponsorSubmissionCheckTest {
    @Test public void looksUpDraftCategoryEvenWithoutPlaybackFiltersAndDistinguishesLookupFailure() throws Exception {
        SponsorBlockController controller = new SponsorBlockController();
        SponsorSegment prior = new SponsorSegment() {
            public long getStartMs() { return 1_000; }
            public long getEndMs() { return 4_000; }
            public String getCategory() { return "hook"; }
            public String getAction() { return ACTION_MUTE; }
            public long getVideoDurationMs() { return 60_000; }
        };
        AtomicInteger calls = new AtomicInteger();
        Field service = SponsorBlockController.class.getDeclaredField("mMediaItemService");
        service.setAccessible(true);
        service.set(controller, Proxy.newProxyInstance(MediaItemService.class.getClassLoader(),
                new Class<?>[]{MediaItemService.class}, (proxy, method, args) -> {
                    assertEquals("getSponsorSegmentsObserve", method.getName());
                    assertEquals("video", args[0]);
                    assertEquals(Collections.singleton("hook"), args[1]);
                    switch (calls.incrementAndGet()) {
                        case 1: return Observable.just(Collections.singletonList(prior));
                        case 2: return Observable.just(Collections.emptyList());
                        default: return Observable.empty();
                    }
                }));
        assertTrue(controller.getSegments().isEmpty());
        assertSame(prior, controller.submissionSegments("video", "hook").blockingGet().get(0));
        assertTrue(controller.submissionSegments("video", "hook").blockingGet().isEmpty());
        controller.submissionSegments("video", "hook").test().assertError(NoSuchElementException.class);
        assertEquals(3, calls.get());
        assertTrue(controller.getSegments().isEmpty());
    }
}
