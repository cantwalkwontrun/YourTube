package com.liskovsoft.smartyoutubetv2.common.app.models.playback.controllers;

import com.liskovsoft.mediaserviceinterfaces.data.SponsorSegment;
import java.util.List;
import java.util.Iterator;
import java.util.Set;

/** Times are on the media timeline. Elapsed timers alone must never trigger a skip. */
public final class SegmentClock {
    private SegmentClock() {}

    public static boolean contains(SponsorSegment segment, long position) {
        return segment != null && segment.getStartMs() <= position && position < segment.getEndMs();
    }

    static SponsorSegment firstUnconfirmed(List<SponsorSegment> sorted, long position, Set<SponsorSegment> approved) {
        for (SponsorSegment s : sorted) {
            if (s.getStartMs() > position) break;
            if (contains(s, position) && !approved.contains(s)) return s;
        }
        return null;
    }

    static void expireApprovals(Set<SponsorSegment> approved, long position) {
        for (Iterator<SponsorSegment> i = approved.iterator(); i.hasNext();) {
            if (!contains(i.next(), position)) i.remove();
        }
    }

    public static long wallTime(long mediaMs, float speed) {
        return (long)Math.ceil(Math.max(0, mediaMs) / (double)(speed > 0 ? speed : 1f));
    }

    public static long delay(long distanceMs, float speed) {
        // A reschedule always re-reads the media clock, including after stalls.
        long ms = wallTime(distanceMs, speed);
        if (ms > 40) return Math.min(500, ms - 25);
        return Math.max(2, Math.min(8, ms));
    }

    public static boolean valid(SponsorSegment segment, long durationMs) {
        if (segment == null) return false;
        long length = segment.getVideoDurationMs();
        if (length > 0 && durationMs > 0 && Math.abs(length - durationMs) > 1000L) return false;
        long limit = durationMs > 0 ? durationMs : length;
        return segment.getStartMs() >= 0 && segment.getEndMs() >= segment.getStartMs()
            && (limit <= 0 || (segment.getStartMs() < limit && segment.getEndMs() - limit <= 1000L));
    }

    /** Input sorted by start, including only enabled, automatic skips. Never bridge a gap. */
    public static long endOfRun(List<SponsorSegment> sorted, long position, long durationMs) {
        long end = position;
        for (SponsorSegment s : sorted) {
            if (s.getStartMs() > end) break;
            if (durationMs > 0 && s.getEndMs() - durationMs > 1000L) continue;
            end = Math.max(end, s.getEndMs());
        }
        return durationMs > 0 ? Math.min(end, durationMs) : end;
    }

    /** One notification per merged skip, from the first eligible category actually skipped. */
    static SponsorSegment firstNotice(List<SponsorSegment> sorted, Set<SponsorSegment> notices,
                                      long position, long target) {
        if (notices.isEmpty() || target <= position) return null;
        for (SponsorSegment s : sorted) {
            if (s.getStartMs() >= target) break;
            if (s.getEndMs() > position && notices.contains(s)) return s;
        }
        return null;
    }
}
