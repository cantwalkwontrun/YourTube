package com.liskovsoft.smartyoutubetv2.tv.ui.playback;

import com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.SeekBarSegment;
import java.util.Collections;
import org.junit.Test;
import static org.junit.Assert.*;

public class PlaybackTimelineTest {
    @Test public void snapshotsSurviveReplacementsAndResetClearsBothKinds() {
        PlaybackTimeline timeline = new PlaybackTimeline();
        SeekBarSegment chapter = new SeekBarSegment();
        SeekBarSegment sponsor = new SeekBarSegment();
        timeline.setSeekBarSegments(Collections.singletonList(chapter));
        java.util.List<SeekBarSegment> previous = timeline.timelineMarks();
        long revision = timeline.timelineRevision();
        timeline.setSponsorMarkers(Collections.singletonList(sponsor));
        assertTrue(timeline.timelineRevision() > revision);
        assertEquals(Collections.singletonList(chapter), previous);
        assertEquals(java.util.Arrays.asList(sponsor, chapter), timeline.timelineMarks());
        timeline.setSponsorMarkers(null);
        assertEquals(previous, timeline.timelineMarks());
        timeline.setSponsorMarkers(Collections.singletonList(sponsor));
        timeline.setSeekBarSegments(null);
        assertTrue(timeline.timelineMarks().isEmpty());
        assertTrue(new PlaybackTimeline().timelineRevision() > timeline.timelineRevision());
    }
}
