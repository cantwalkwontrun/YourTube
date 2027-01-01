package com.liskovsoft.youtubeapi.block.data;

import com.liskovsoft.googlecommon.common.converters.jsonpath.JsonPath;

/** Describes the time range and category of one reported segment. */
public class Segment {
    @JsonPath("$.category")
    private String mCategory;

    @JsonPath("$.actionType")
    private String mActionType;

    @JsonPath("$.segment")
    private com.google.gson.JsonArray mTimes;

    private double time(int index) {
        if (mTimes==null || mTimes.size()!=2) return Double.NaN;
        com.google.gson.JsonElement value=mTimes.get(index);
        return value.isJsonPrimitive() && value.getAsJsonPrimitive().isNumber()
                ? value.getAsDouble() : Double.NaN;
    }

    @JsonPath("$.UUID")
    private String mUuid;

    @JsonPath("$.videoDuration")
    private double mDuration;
    @JsonPath("$.description")
    private String mDescription;
    @JsonPath("$.locked")
    private int mLocked;
    @JsonPath("$.votes")
    private int mVotes;

    public double getDuration() { return mDuration; }
    public String getDescription() { return mDescription; }
    public int getVotes() { return mVotes; }
    public boolean isLocked() { return mLocked != 0; }

    public String getCategory() {
        return mCategory;
    }

    public double getStart() {
        return time(0);
    }

    public double getEnd() {
        return time(1);
    }

    public String getUuid() {
        return mUuid;
    }

    public String getActionType() {
        return mActionType;
    }
}
