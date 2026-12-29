package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Application;
import android.content.Context;
import android.content.SharedPreferences;
import java.util.Calendar;
import java.util.TimeZone;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28, application=Application.class)
public class WatchTimeTest {
    private static final long MINUTE = 60_000L;
    private TimeZone originalZone;
    private SharedPreferences store;
    private WatchTime watch;
    private long elapsed;
    private long wall;

    @Before public void setUp() {
        originalZone = TimeZone.getDefault();
        TimeZone.setDefault(TimeZone.getTimeZone("Europe/London"));
        store = RuntimeEnvironment.getApplication().getSharedPreferences("watch_time_test", Context.MODE_PRIVATE);
        store.edit().clear().commit();
        watch = new WatchTime(store);
        wall = local(2024, Calendar.JUNE, 10, 12, 0).getTimeInMillis();
    }

    @After public void tearDown() {
        try {
            if (store != null) store.edit().clear().commit();
        } finally {
            TimeZone.setDefault(originalZone);
        }
    }

    private static Calendar local(int year, int month, int day, int hour, int minute) {
        Calendar date = Calendar.getInstance();
        date.clear();
        date.set(year, month, day, hour, minute);
        return date;
    }

    private Calendar now() {
        Calendar date = Calendar.getInstance();
        date.setTimeInMillis(wall);
        return date;
    }

    private void tick(long ms) {
        elapsed += ms;
        wall += ms;
        watch.sample(elapsed, wall);
    }

    private void playSeconds(int seconds) {
        tick(0);
        for (int i = 0; i < seconds; i++) tick(1000);
    }

    @Test public void duplicateSamplesLongGapsAndStopsDoNotCountAsPlayback() {
        tick(0);
        tick(3000);
        tick(0);
        tick(3001);
        tick(750);
        watch.stop();
        tick(500);
        tick(250);
        assertEquals(4000L, watch.totals(now())[13]);
    }

    @Test public void pendingTimeIsVisibleOnceAndStopFlushesTheRemainder() {
        playSeconds(14);
        assertEquals(14000L, watch.totals(now())[13]);
        assertEquals(0L, new WatchTime(store).totals(now())[13]);
        tick(1000);
        assertEquals(15000L, new WatchTime(store).totals(now())[13]);
        tick(650);
        assertEquals(15650L, watch.totals(now())[13]);
        watch.stop();
        watch.stop();
        watch = new WatchTime(store);
        playSeconds(2);
        watch.stop();
        assertEquals(17650L, new WatchTime(store).totals(now())[13]);
    }

    @Test public void switchingAccountsFlushesOnlyTheOutgoingAccount() {
        Context app = RuntimeEnvironment.getApplication();
        WatchTime first = WatchTime.forAccount(app, "fixture_a");
        first.clear();
        try {
            first.sample(1000, wall);
            assertSame(first, WatchTime.forAccount(app, "fixture_a"));
            first.sample(1750, wall + 750);
            WatchTime second = WatchTime.forAccount(app, "fixture_b");
            second.clear();
            try {
                assertArrayEquals(new long[14], second.totals(now()));
                second.sample(2000, wall + 1000);
                second.sample(3500, wall + 2500);
                WatchTime restored = WatchTime.forAccount(app, "fixture_a");
                assertEquals(750L, restored.totals(now())[13]);
                assertEquals(1500L, second.totals(now())[13]);
            } finally {
                second.clear();
            }
        } finally {
            first.clear();
        }
    }

    @Test public void briefProfileSwitchPreservesOnlyThatProfilesBreakProgress() {
        Context app = RuntimeEnvironment.getApplication();
        watch = WatchTime.forAccount(app, "timer_a");
        try {
            watch.clear();
            watch.setInterval(15);
            playSeconds(14 * 60);
            watch = WatchTime.forAccount(app, "timer_b");
            watch.clear();
            watch.setInterval(15);
            playSeconds(60);
            assertNull(watch.reminder(wall));

            watch = WatchTime.forAccount(app, "timer_a");
            playSeconds(59);
            assertNull(watch.reminder(wall));
            tick(1000);
            assertEquals("Time to take a break", watch.reminder(wall));
            assertEquals(15 * MINUTE, watch.totals(now())[13]);

            watch = WatchTime.forAccount(app, "timer_b");
            playSeconds(14 * 60);
            assertEquals("Time to take a break", watch.reminder(wall));

            playSeconds(14 * 60);
            WatchTime.forAccount(app, "timer_a");
            elapsed += 30 * MINUTE;
            wall += 30 * MINUTE;
            watch = WatchTime.forAccount(app, "timer_b");
            playSeconds(60);
            assertNull(watch.reminder(wall));

            watch.clear();
            WatchTime.forAccount(app, "timer_a");
            watch = WatchTime.forAccount(app, "timer_b");
            playSeconds(14 * 60);
            assertNull(watch.reminder(wall));
        } finally {
            for (String key : new String[]{"timer_a", "timer_b"}) {
                WatchTime timer = WatchTime.forAccount(app, key);
                timer.setInterval(0);
                timer.clear();
            }
        }
    }

    @Test public void midnightSplitsAcrossLeapYearEndAndExactMidnightCountsForYesterday() {
        wall = local(2025, Calendar.JANUARY, 1, 0, 0).getTimeInMillis() - 750;
        tick(0);
        tick(2000);
        watch.stop();
        long[] days = new WatchTime(store).totals(now());
        assertEquals(750L, days[12]);
        assertEquals(1250L, days[13]);

        wall = local(2025, Calendar.JANUARY, 2, 0, 0).getTimeInMillis() - 1000;
        tick(0);
        tick(1000);
        days = watch.totals(now());
        assertEquals(750L, days[11]);
        assertEquals(2250L, days[12]);
        assertEquals(0L, days[13]);
    }

    @Test public void clockChangesCountElapsedTimeAndKeepLocalDateBuckets() {
        checkClockChange(Calendar.MARCH, 31, 23);
        checkClockChange(Calendar.OCTOBER, 27, 25);
    }

    @Test public void midnightClockJumpSplitsAtTheFirstInstantOfTheNewDate() {
        TimeZone.setDefault(TimeZone.getTimeZone("America/Sao_Paulo"));
        // At 03:00 UTC the local clock skipped from Nov 3 23:59:59 to Nov 4 01:00.
        Calendar transition = Calendar.getInstance(TimeZone.getTimeZone("UTC"));
        transition.clear();
        transition.set(2018, Calendar.NOVEMBER, 4, 3, 0);
        wall = transition.getTimeInMillis() - 500;
        assertEquals(3, now().get(Calendar.DAY_OF_MONTH));
        tick(0);
        tick(1000);
        assertEquals(4, now().get(Calendar.DAY_OF_MONTH));
        assertEquals(1, now().get(Calendar.HOUR_OF_DAY));
        watch.stop();
        long[] days = new WatchTime(store).totals(now());
        assertEquals(500L, days[12]);
        assertEquals(500L, days[13]);
    }

    private void checkClockChange(int month, int day, int hours) {
        watch.clear();
        Calendar midnight = local(2024, month, day, 0, 0);
        Calendar next = (Calendar) midnight.clone();
        next.add(Calendar.DATE, 1);
        assertEquals(hours * 60 * MINUTE, next.getTimeInMillis() - midnight.getTimeInMillis());
        // In London the transition occurs at 01:00 UTC for both clock changes.
        Calendar transition = Calendar.getInstance(TimeZone.getTimeZone("UTC"));
        transition.clear();
        transition.set(2024, month, day, 1, 0);
        wall = transition.getTimeInMillis() - 1000;
        tick(0);
        tick(2000);
        watch.stop();
        wall = next.getTimeInMillis() - 500;
        tick(0);
        tick(1500);
        long[] days = watch.totals(next);
        assertEquals(2500L, days[12]);
        assertEquals(1000L, days[13]);
    }

    @Test public void twoWeeksRollOverInOrderAndDaysWithoutPlaybackStayEmpty() {
        Calendar date = local(2024, Calendar.DECEMBER, 22, 12, 0);
        for (int i = 1; i <= 17; i++) {
            wall = date.getTimeInMillis();
            tick(0);
            tick(i * 100);
            watch.stop();
            date.add(Calendar.DATE, 1);
        }
        watch = new WatchTime(store);
        long[] expected = new long[14];
        for (int i = 0; i < 13; i++) expected[i] = (i + 5) * 100L;
        assertArrayEquals(expected, watch.totals(date));
        date.add(Calendar.DATE, -1);
        assertEquals(1700L, watch.totals(date)[13]);
        date.add(Calendar.DATE, -14);
        assertArrayEquals(new long[14], watch.totals(date));
    }

    @Test public void revisitingYesterdayAndTodayPreservesAllFourteenDates() {
        for (int day = 1; day <= 14; day++) {
            wall = local(2025, Calendar.JANUARY, day, 0, 30).getTimeInMillis();
            playSeconds(1);
            watch.stop();
        }
        // At 00:30 UTC on Jan 14, travelling west and back revisits both dates.
        TimeZone.setDefault(TimeZone.getTimeZone("America/New_York"));
        assertEquals(13, now().get(Calendar.DAY_OF_MONTH));
        playSeconds(1);
        watch.stop();
        TimeZone.setDefault(TimeZone.getTimeZone("Europe/London"));
        playSeconds(1);
        watch.stop();

        long[] days = new WatchTime(store).totals(now());
        for (int i = 0; i < 12; i++) assertEquals("Day " + (i + 1), 1000L, days[i]);
        assertEquals(2000L, days[12]);
        assertEquals(2000L, days[13]);
    }

    @Test public void breakCountsPlayingTimeAcrossShortPausesAndResetsAfterHalfAnHour() {
        watch.setInterval(1);
        playSeconds(59);
        assertNull(watch.reminder(wall));
        watch.stop();
        tick(30 * MINUTE - 1);
        tick(1000);
        assertEquals("Time to take a break", watch.reminder(wall));
        assertNull(watch.reminder(wall));
        playSeconds(59);
        watch.stop();
        tick(30 * MINUTE);
        tick(1000);
        assertNull(watch.reminder(wall));
        playSeconds(59);
        assertEquals("Time to take a break", watch.reminder(wall));
    }

    @Test public void bedtimeTakesPriorityAndPersistsOncePerNightAcrossNewYear() {
        watch.setBedtime(23 * 60);
        watch.setInterval(1);
        wall = local(2024, Calendar.DECEMBER, 31, 22, 59).getTimeInMillis();
        assertNull(watch.reminder(wall));
        playSeconds(60);
        assertEquals("It\u2019s bedtime", watch.reminder(wall));
        assertNull(watch.reminder(wall));
        watch.stop();
        watch = new WatchTime(store);
        assertEquals(1, watch.interval());
        assertEquals(23 * 60, watch.bedtime());
        assertNull(watch.reminder(local(2025, Calendar.JANUARY, 1, 1, 0).getTimeInMillis()));
        assertEquals("It\u2019s bedtime", watch.reminder(local(2025, Calendar.JANUARY, 1, 23, 0).getTimeInMillis()));
        assertNull(watch.reminder(local(2025, Calendar.JANUARY, 3, 5, 0).getTimeInMillis()));
    }

    @Test public void firstSampleAfterMidnightUsesPreviousNightAndRemindersCanBeDisabled() {
        watch.setBedtime(22 * 60);
        assertEquals("It\u2019s bedtime", watch.reminder(local(2025, Calendar.JANUARY, 1, 1, 0).getTimeInMillis()));
        assertNull(watch.reminder(local(2025, Calendar.JANUARY, 1, 3, 59).getTimeInMillis()));
        assertEquals("It\u2019s bedtime", watch.reminder(local(2025, Calendar.JANUARY, 1, 22, 0).getTimeInMillis()));
        watch.setInterval(1);
        watch.setBedtime(-1);
        watch.setInterval(0);
        watch = new WatchTime(store);
        playSeconds(60);
        assertNull(watch.reminder(local(2025, Calendar.JANUARY, 2, 22, 0).getTimeInMillis()));
    }

    @Test public void clearErasesStoredAndPendingTotalsAndResetsBreakProgress() {
        watch.setInterval(1);
        watch.setBedtime(22 * 60);
        playSeconds(59);
        assertEquals(45000L, new WatchTime(store).totals(now())[13]);
        for (Object value : store.getAll().values()) assertTrue(value instanceof Number);
        watch.clear();
        for (String key : store.getAll().keySet()) {
            assertFalse(key, key.startsWith("day") || key.startsWith("ms"));
        }
        assertArrayEquals(new long[14], watch.totals(now()));
        watch.stop();
        WatchTime restored = new WatchTime(store);
        assertArrayEquals(new long[14], restored.totals(now()));
        assertEquals(1, restored.interval());
        assertEquals(22 * 60, restored.bedtime());
        tick(1000);
        tick(1000);
        assertNull(watch.reminder(wall));
        assertEquals(1000L, watch.totals(now())[13]);
    }
}
