package com.liskovsoft.youtubeapi.service.data;

import com.liskovsoft.mediaserviceinterfaces.data.SponsorSegment;
import com.liskovsoft.youtubeapi.block.data.Segment;
import com.liskovsoft.youtubeapi.block.data.SegmentList;

import java.util.ArrayList;
import java.util.List;

/** Rejects malformed intervals and rounds valid seconds to the nearest millisecond. */
public class YouTubeSponsorSegment implements SponsorSegment {
    private long mStartMs;
    private long mEndMs;
    private String mCategory;
    private String mAction;
    private String mUuid, mDescription;
    private long mDurationMs;
    private int mVotes;
    private boolean mLocked;

    @Override public String getUuid() { return mUuid; }
    @Override public String getDescription() { return mDescription; }
    @Override public long getVideoDurationMs() { return mDurationMs; }
    @Override public int getVotes() { return mVotes; }
    @Override public boolean isLocked() { return mLocked; }

    private static long milliseconds(double seconds) {
        if (!(seconds>=0 && seconds<86_400_000)) return 0;
        return java.math.BigDecimal.valueOf(seconds).movePointRight(3)
                .setScale(0,java.math.RoundingMode.HALF_UP).longValue();
    }

    public static List<SponsorSegment> from(SegmentList segmentList) {
        if (segmentList == null || segmentList.getSegments() == null) {
            return null;
        }

        List<SponsorSegment> result = new ArrayList<>();

        for (Segment segment : segmentList.getSegments()) {
            // Positive comparisons also reject NaN for missing or malformed endpoints.
            if (segment == null || segment.getCategory() == null ||
                    !(segment.getStart() >= 0 && segment.getEnd() >= segment.getStart() &&
                            segment.getEnd() < 86_400_000)) continue;
            YouTubeSponsorSegment sponsorSegment = new YouTubeSponsorSegment();
            sponsorSegment.mStartMs = milliseconds(segment.getStart());
            sponsorSegment.mEndMs = milliseconds(segment.getEnd());
            sponsorSegment.mCategory = segment.getCategory();
            sponsorSegment.mAction = segment.getActionType();
            sponsorSegment.mUuid = segment.getUuid();
            sponsorSegment.mDescription = segment.getDescription();
            sponsorSegment.mDurationMs = milliseconds(segment.getDuration());
            sponsorSegment.mVotes = segment.getVotes();
            sponsorSegment.mLocked = segment.isLocked();
            result.add(sponsorSegment);
        }

        return result;
    }

    @Override
    public long getStartMs() {
        return mStartMs;
    }

    @Override
    public long getEndMs() {
        return mEndMs;
    }

    @Override
    public String getCategory() {
        return mCategory;
    }

    @Override
    public String getAction() {
        return mAction;
    }
}
