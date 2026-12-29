package com.liskovsoft.smartyoutubetv2.common.misc;

import com.liskovsoft.mediaserviceinterfaces.MediaItemService;
import com.liskovsoft.mediaserviceinterfaces.data.MediaItemFormatInfo;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import io.reactivex.subjects.PublishSubject;
import org.junit.After;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.LooperMode;

import java.lang.reflect.Proxy;

import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, manifest = Config.NONE)
@LooperMode(LooperMode.Mode.PAUSED)
public class StreamReminderServiceTest {
    private final Video first = upcoming("first");
    private final Video other = upcoming("other");
    private final PublishSubject<MediaItemFormatInfo> firstPoll = PublishSubject.create();
    private final PublishSubject<MediaItemFormatInfo> otherPoll = PublishSubject.create();
    private final MediaItemService api = (MediaItemService) Proxy.newProxyInstance(MediaItemService.class.getClassLoader(),
            new Class<?>[]{MediaItemService.class}, (proxy, method, args) -> {
                assertEquals("getFormatInfoObserve", method.getName());
                return first.videoId.equals(args[0]) ? firstPoll : otherPoll;
            });
    private final StreamReminderService reminders = new StreamReminderService(RuntimeEnvironment.getApplication(), api);
    private int processed;

    private static Video upcoming(String id) {
        Video video = Video.from(id);
        video.isUpcoming = true;
        return video;
    }

    private MediaItemFormatInfo result(Video video, boolean playable) {
        return (MediaItemFormatInfo) Proxy.newProxyInstance(MediaItemFormatInfo.class.getClassLoader(),
                new Class<?>[]{MediaItemFormatInfo.class}, (proxy, method, args) -> {
                    switch (method.getName()) {
                        case "containsMedia": processed++; return playable;
                        case "getVideoId": return video.videoId;
                        case "isUnplayable": return !playable;
                        default: throw new AssertionError(method.getName());
                    }
                });
    }

    @After public void clearReminders() {
        if (reminders.isReminderSet(first)) reminders.toggleReminder(first);
        if (reminders.isReminderSet(other)) reminders.toggleReminder(other);
    }

    @Test public void cancellingLastReminderStopsPolling() {
        reminders.toggleReminder(first);
        assertTrue(firstPoll.hasObservers());
        reminders.toggleReminder(first);
        assertFalse(firstPoll.hasObservers());
    }

    @Test public void latePlayableResultIsIgnoredWhileOtherReminderStillRuns() {
        reminders.toggleReminder(first);
        reminders.toggleReminder(other);
        reminders.onTickle();
        assertTrue(firstPoll.hasObservers());
        reminders.toggleReminder(first);
        firstPoll.onNext(result(first, true));
        assertEquals(0, processed);
        assertTrue(otherPoll.hasObservers());
        otherPoll.onNext(result(other, false));
        assertEquals(1, processed);
        assertFalse(reminders.isReminderSet(other));
    }

    @Test public void oldResultCannotRemoveNewReminderForSameCard() {
        reminders.toggleReminder(first);
        reminders.toggleReminder(other);
        reminders.onTickle();
        reminders.toggleReminder(first);
        reminders.toggleReminder(first);
        firstPoll.onNext(result(first, false));
        assertTrue(reminders.isReminderSet(first));
        reminders.onTickle();
        firstPoll.onNext(result(first, false));
        assertFalse(reminders.isReminderSet(first));
    }
}
