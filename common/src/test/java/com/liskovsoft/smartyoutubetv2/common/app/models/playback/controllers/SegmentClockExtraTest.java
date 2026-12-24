package com.liskovsoft.smartyoutubetv2.common.app.models.playback.controllers;

import com.liskovsoft.mediaserviceinterfaces.data.SponsorSegment;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import org.junit.Test;
import static org.junit.Assert.*;

public class SegmentClockExtraTest {
    private static SponsorSegment segment(long start, long end, long duration) {
        return new SponsorSegment() {
            public long getStartMs() { return start; }
            public long getEndMs() { return end; }
            public String getCategory() { return CATEGORY_SPONSOR; }
            public String getAction() { return ACTION_SKIP; }
            public long getVideoDurationMs() { return duration; }
        };
    }

    @Test public void excludesEndAndZeroLengthPoints() {
        SponsorSegment span = segment(100, 101, 1000);
        assertFalse(SegmentClock.contains(span, 99));
        assertTrue(SegmentClock.contains(span, 100));
        assertFalse(SegmentClock.contains(span, 101));
        assertFalse(SegmentClock.contains(segment(100, 100, 1000), 100));
    }

    @Test public void overlappingPromptsDoNotShareApproval() {
        SponsorSegment outer = segment(100, 500, 1000);
        SponsorSegment inner = segment(200, 300, 1000);
        List<SponsorSegment> prompts = Arrays.asList(outer, inner);
        java.util.Set<SponsorSegment> approved = new java.util.HashSet<>();
        assertSame(outer, SegmentClock.firstUnconfirmed(prompts, 150, approved));
        approved.add(outer);
        assertNull(SegmentClock.firstUnconfirmed(prompts, 199, approved));
        assertSame(inner, SegmentClock.firstUnconfirmed(prompts, 200, approved));
        approved.add(inner);
        assertNull(SegmentClock.firstUnconfirmed(prompts, 250, approved));
        SegmentClock.expireApprovals(approved, 300);
        assertEquals(java.util.Collections.singleton(outer), approved);
        assertSame(inner, SegmentClock.firstUnconfirmed(prompts, 299, approved));
        SegmentClock.expireApprovals(approved, 99);
        assertTrue(approved.isEmpty());
    }

    @Test public void durationToleranceIsSymmetric() {
        SponsorSegment span = segment(100, 200, 5000);
        for (long duration : new long[]{4000, 5000, 6000})
            assertTrue(SegmentClock.valid(span, duration));
        for (long duration : new long[]{3999, 6001})
            assertFalse(SegmentClock.valid(span, duration));
        assertFalse(SegmentClock.valid(segment(5000, 5001, 5000), 5000));
        assertFalse(SegmentClock.valid(segment(-1, 1, 5000), 5000));
        assertFalse(SegmentClock.valid(segment(3, 2, 5000), 5000));
    }

    @Test public void malformedEndCannotTurnASkipIntoTheRestOfTheVideo() {
        SponsorSegment tooLong = segment(5_000, 9_000_000, 60_000);
        assertFalse(SegmentClock.valid(tooLong, 60_000));
        assertFalse(SegmentClock.valid(tooLong, 0));
        assertTrue(SegmentClock.valid(segment(5_000, 61_000, 0), 60_000));
        assertFalse(SegmentClock.valid(segment(5_000, 61_001, 0), 60_000));
        assertEquals(7_000, SegmentClock.endOfRun(
                Arrays.asList(segment(5_000, 7_000, 60_000), tooLong), 5_000, 60_000));
    }

    @Test public void nestedAndAdjacentSegmentsStopAtFirstMillisecondGap() {
        List<SponsorSegment> spans = Arrays.asList(segment(1, 40, 100), segment(3, 8, 100),
                segment(39, 45, 100), segment(45, 51, 100), segment(52, 101, 100));
        assertEquals(0, SegmentClock.endOfRun(spans, 0, 100));
        assertEquals(51, SegmentClock.endOfRun(spans, 7, 100));
        assertEquals(51, SegmentClock.endOfRun(spans, 51, 100));
        assertEquals(100, SegmentClock.endOfRun(spans, 52, 100));
    }

    @Test public void runMatchesIndependentMillisecondOccupancyMap() {
        Random random = new Random(314159);
        for (int trial = 0; trial < 200; trial++) {
            boolean[] occupied = new boolean[200];
            SponsorSegment[] spans = new SponsorSegment[20];
            for (int i = 0; i < spans.length; i++) {
                int start = random.nextInt(occupied.length);
                int end = Math.min(occupied.length, start + 1 + random.nextInt(30));
                Arrays.fill(occupied, start, end, true);
                spans[i] = segment(start, end, occupied.length);
            }
            Arrays.sort(spans, (a, b) -> Long.compare(a.getStartMs(), b.getStartMs()));
            for (int pos = 0; pos < occupied.length; pos++) {
                int next = pos;
                while (next < occupied.length && occupied[next]) next++;
                assertEquals(next, SegmentClock.endOfRun(Arrays.asList(spans), pos, occupied.length));
            }
        }
    }

    @Test public void delayRespondsToSpeedWithoutOverflowOrSpinning() {
        for (float speed : new float[]{0.25f, 0.75f, 1f, 1.25f, 2f, 4f}) {
            for (int distance = 1; distance < 2000; distance++) {
                long delay = SegmentClock.delay(distance, speed);
                assertTrue(delay > 0 && delay <= 500);
                assertTrue(delay <= Math.max(2, Math.ceil(distance / (double)speed)));
            }
            assertEquals(500, SegmentClock.delay(Long.MAX_VALUE, speed));
        }
        assertEquals(101, SegmentClock.wallTime(101, 0f));
        assertEquals(51, SegmentClock.wallTime(101, 2f));
    }

    @Test public void mergedRunHonorsLaterNotificationAndStopsAtGap() {
        SponsorSegment past = segment(0, 100, 1000);
        SponsorSegment silent = segment(100, 200, 1000);
        SponsorSegment adjacent = segment(200, 300, 1000);
        SponsorSegment later = segment(301, 400, 1000);
        List<SponsorSegment> run = Arrays.asList(past, silent, adjacent, later);
        long end = SegmentClock.endOfRun(run, 100, 1000);
        assertEquals(300, end);
        java.util.Set<SponsorSegment> notices = new java.util.HashSet<>(Arrays.asList(past, later));
        assertNull(SegmentClock.firstNotice(run, notices, 100, end));
        notices.add(adjacent);
        assertSame(adjacent, SegmentClock.firstNotice(run, notices, 100, end));
        notices.add(silent);
        assertSame(silent, SegmentClock.firstNotice(run, notices, 100, end));
    }

    @Test public void mergedNoticeExcludesConsumedSegmentsInsideAnActiveSkip() {
        SponsorSegment outer = segment(100, 400, 1000);
        SponsorSegment consumed = segment(150, 200, 1000);
        SponsorSegment active = segment(200, 300, 1000);
        List<SponsorSegment> run = Arrays.asList(outer, active);
        java.util.Set<SponsorSegment> notices = new java.util.HashSet<>(Arrays.asList(consumed, active));
        assertSame(active, SegmentClock.firstNotice(run, notices, 100, 400));
        assertNull(SegmentClock.firstNotice(run, notices, 300, 400));
    }
}
