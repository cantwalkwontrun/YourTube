package com.liskovsoft.smartyoutubetv2.tv.ui.playback;

import com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.SeekBarSegment;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

/** Publishes sponsor markers first and keeps revisions unique across player replacements. */
final class PlaybackTimeline {
    // A replacement fragment can serve a controller still holding the previous timeline.
    private static final AtomicLong TIMELINE_REVISIONS = new AtomicLong();
    private long marksRevision = TIMELINE_REVISIONS.incrementAndGet();
    private List<SeekBarSegment> marks = Collections.emptyList();
    private final List<SeekBarSegment> chapterMarks = new ArrayList<>();
    private final List<SeekBarSegment> sponsorMarks = new ArrayList<>();

    void setSeekBarSegments(List<SeekBarSegment> segments) {
        chapterMarks.clear();
        if (segments == null) sponsorMarks.clear();
        else chapterMarks.addAll(segments);
        refreshMarks();
    }

    void setSponsorMarkers(List<SeekBarSegment> segments) {
        sponsorMarks.clear();
        if (segments != null) sponsorMarks.addAll(segments);
        refreshMarks();
    }

    List<SeekBarSegment> timelineMarks() {
        return marks;
    }

    long timelineRevision() {
        return marksRevision;
    }

    private void refreshMarks() {
        List<SeekBarSegment> combined = new ArrayList<>(sponsorMarks.size() + chapterMarks.size());
        combined.addAll(sponsorMarks);
        combined.addAll(chapterMarks);
        marks = combined.isEmpty() ? Collections.emptyList() : Collections.unmodifiableList(combined);
        marksRevision = TIMELINE_REVISIONS.incrementAndGet();
    }
}
