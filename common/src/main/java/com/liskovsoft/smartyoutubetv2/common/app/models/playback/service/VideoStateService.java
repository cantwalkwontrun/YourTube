package com.liskovsoft.smartyoutubetv2.common.app.models.playback.service;

import android.annotation.SuppressLint;
import android.content.Context;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.liskovsoft.sharedutils.helpers.Helpers;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.prefs.AppPrefs;
import com.liskovsoft.smartyoutubetv2.common.prefs.AppPrefs.ProfileChangeListener;
import com.liskovsoft.smartyoutubetv2.common.utils.Utils;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class VideoStateService implements ProfileChangeListener {
    @SuppressLint("StaticFieldLeak")
    private static VideoStateService sInstance;
    private static final int LOW_RAM_STATE_MAX_SIZE = 50;
    private static final int HIGH_RAM_STATE_MAX_SIZE = 300;
    private static final long PERSIST_DELAY_MS = 10_000;
    // Don't store state inside Video object.
    // As one video might correspond to multiple Video objects.
    //private final Map<String, State> mStates = Helpers.createLRUMap(MAX_PERSISTENT_STATE_SIZE);
    private final List<State> mStates;
    private final int mStateLimit;
    private final AppPrefs mPrefs;
    private static final String DELIM = "&si;";
    private boolean mIsHistoryBroken;
    private boolean mPersistPending;
    private final Runnable mPersistStateInt = () -> {
        if (!mPersistPending) return;
        mPersistPending = false;
        try {
            persistStateInt();
        } catch (OutOfMemoryError e) {
            // NOP
        }
    };
    private long mSessionStartTimeMs;

    private VideoStateService(Context context) {
        mPrefs = AppPrefs.instance(context);
        mPrefs.addListener(this);
        mStateLimit = Utils.isEnoughRam() ? HIGH_RAM_STATE_MAX_SIZE : LOW_RAM_STATE_MAX_SIZE;
        mStates = Helpers.createSafeLRUList(mStateLimit);
        restoreState();
    }

    public static VideoStateService instance(Context context) {
        if (sInstance == null && context != null) {
            sInstance = new VideoStateService(context.getApplicationContext());
        }

        return sInstance;
    }

    public List<State> getStates() {
        return mStates;
    }

    public @Nullable State getLastState() {
        if (isEmpty()) {
            return null;
        }

        return mStates.get(mStates.size() - 1);
    }

    public State getByVideoId(String videoId) {
        // A link and a feed card can have different item types for one ID.
        // Use the last matching entry in the same list snapshot, as mergeProgress does.
        State latest = null;
        for (State state : mStates) {
            if (Helpers.equals(videoId, state.video.videoId)) {
                latest = state;
            }
        }
        return latest;
    }

    public void removeByVideoId(String videoId) {
        Helpers.removeIf(mStates, state -> Helpers.equals(state.video.videoId, videoId));
        persistState();
    }

    public boolean isEmpty() {
        return mStates.isEmpty();
    }

    public void save(State state) {
        State previous = getByVideoId(state.video.videoId);
        if (previous != null && state.watchedAt == 0) {
            state.watchedAt = previous.watchedAt;
            state.watchedBy = previous.watchedBy;
        }
        mStates.add(state);
        persistState();
    }

    public void forgetVideo(String videoId) {
        Helpers.removeIf(mStates, state -> Helpers.equals(state.video.videoId, videoId));
        flushDeletion();
    }

    public void clear() {
        mStates.clear();
        flushDeletion();
    }

    // Explicit deletions must survive a reload before the next progress checkpoint.
    private void flushDeletion() {
        Utils.removeCallbacks(mPersistStateInt);
        mPersistPending = true;
        mPersistStateInt.run();
    }

    /** Merge without treating a restore as local playback or reordering newer local resume points. */
    public void mergeProgress(List<State> incoming, String activeId) {
        Map<String, State> byId = new LinkedHashMap<>();
        for (State state : mStates) byId.put(state.video.videoId, state);
        Map<State, State> repairs = new IdentityHashMap<>();
        boolean progressChanged = false;
        for (State remote : incoming) {
            String id = remote.video.videoId;
            State local = byId.get(id);
            if (id.equals(activeId) || (local != null && local.updatedAtMs > remote.updatedAtMs)) continue;
            if (local != null && local.updatedAtMs == remote.updatedAtMs) {
                // Earlier sync versions kept the completed playhead but dropped its measurement.
                if (local.updatedAtMs <= 0 || local.positionMs != remote.positionMs || local.durationMs != remote.durationMs
                        || local.measuredPositionMs != local.positionMs || remote.measuredPositionMs == remote.positionMs) continue;
                State enriched = new State(local.video, local.positionMs, local.durationMs,
                        local.speed, local.updatedAtMs, remote.measuredPositionMs, local.timestamp);
                enriched.markWatched(local.watchedBy, local.watchedAt);
                byId.put(id, enriched);
                repairs.put(local, enriched);
                continue;
            }
            if (local != null) {
                // Keep device-specific speed, metadata and account attribution local.
                remote = new State(Video.from(local.video), remote.positionMs, remote.durationMs,
                        local.speed, remote.updatedAtMs, remote.measuredPositionMs);
                remote.markWatched(local.watchedBy, local.watchedAt);
            }
            remote.video.sync(remote);
            byId.put(id, remote);
            progressChanged = true;
        }
        if (!progressChanged) {
            if (repairs.isEmpty()) return;
            // Only replace the exact last matching state. Preserve other card types and local history order.
            for (int i = 0; i < mStates.size(); i++) {
                State replacement = repairs.get(mStates.get(i));
                if (replacement != null) mStates.set(i, replacement);
            }
            persistNow();
            return;
        }
        List<State> ordered = new ArrayList<>(byId.values());
        Collections.sort(ordered, (a, b) -> Long.compare(a.updatedAtMs, b.updatedAtMs));
        // Crash recovery reads the last item. Never displace the active session.
        State active = activeId == null ? null : byId.get(activeId);
        if (active != null && ordered.remove(active)) ordered.add(active);
        mStates.clear();
        mStates.addAll(ordered.subList(Math.max(0, ordered.size() - mStateLimit), ordered.size()));
        persistNow();
    }

    public void setHistoryBroken(boolean isBroken) {
        mIsHistoryBroken = isBroken;
    }

    public boolean isHistoryBroken() {
        return mIsHistoryBroken;
    }

    public long getSessionStartTimeMs() {
        return mSessionStartTimeMs;
    }

    private void restoreState() {
        mStates.clear();
        String data = mPrefs.getStateUpdaterData();

        String[] split = Helpers.splitData(data);

        setStateData(Helpers.parseStr(split, 0));
        mIsHistoryBroken = Helpers.parseBoolean(split, 1);
        mSessionStartTimeMs = System.currentTimeMillis();
    }

    private void persistStateInt() {
        if (mIsHistoryBroken) {
            mPrefs.setStateUpdaterData(Helpers.mergeData(getStateData(), mIsHistoryBroken));
        } else {
            // Eliminate additional string creation with the merge
            mPrefs.setStateUpdaterData(getStateData());
        }
    }

    public void persistNow() {
        schedulePersist(0);
    }

    private void persistState() {
        schedulePersist(PERSIST_DELAY_MS);
    }

    private void schedulePersist(long delayMs) {
        mPersistPending = true;
        Utils.postDelayed(mPersistStateInt, delayMs);
    }

    public static class State {
        private static final String DELIM = "&sf;";
        public final Video video;
        public final long positionMs;
        // Resume treats the final second as completed. Home needs the measured position.
        public final long measuredPositionMs;

        public static State completed(Video video, long positionMs, long durationMs, float speed) {
            return new State(video, durationMs, durationMs, speed, System.currentTimeMillis(),
                    video.isLive ? durationMs : positionMs);
        }

        public State withSpeed(float newSpeed) {
            State result = new State(video, positionMs, durationMs, newSpeed, updatedAtMs, measuredPositionMs);
            result.markWatched(watchedBy, watchedAt);
            return result;
        }
        public final long durationMs;
        public final float speed;
        public final long timestamp;
        // Persisted resume-point revision. Legacy records have unknown recency (zero).
        public final long updatedAtMs;
        // Unlike timestamp, these survive restoration. Never infer a watch date from a resume point.
        private long watchedAt;
        private String watchedBy;

        public void markWatched(String account, long time) {
            watchedBy = account;
            watchedAt = time;
        }

        public long watchTime(String account) {
            return account != null && account.equals(watchedBy) ? watchedAt : 0;
        }

        public State(Video video, long positionMs) {
            this(video, positionMs, -1);
        }

        public State(Video video, long positionMs, long durationMs) {
            this(video, positionMs, durationMs, 1.0f);
        }

        public State(Video video, long positionMs, long durationMs, float speed) {
            this(video, positionMs, durationMs, speed, System.currentTimeMillis());
        }

        public State(Video video, long positionMs, long durationMs, float speed, long updatedAtMs) {
            this(video, positionMs, durationMs, speed, updatedAtMs, positionMs);
        }

        public static boolean isCompletionMeasurement(long positionMs, long durationMs, long measured) {
            return positionMs == durationMs && measured >= 0 && measured < durationMs && durationMs - measured <= 1_000;
        }

        public State(Video video, long positionMs, long durationMs, float speed, long updatedAtMs, long measured) {
            this(video, positionMs, durationMs, speed, updatedAtMs, measured, System.currentTimeMillis());
        }

        private State(Video video, long positionMs, long durationMs, float speed, long updatedAtMs, long measured, long timestamp) {
            this.video = video;
            this.positionMs = positionMs;
            this.measuredPositionMs = isCompletionMeasurement(positionMs, durationMs, measured) ? measured : positionMs;
            this.durationMs = durationMs;
            this.speed = speed;
            this.updatedAtMs = updatedAtMs;
            this.timestamp = timestamp;
        }

        public static State from(String spec) {
            if (spec == null) {
                return null;
            }

            String[] split = Helpers.split(spec, DELIM);

            String videoId = Helpers.parseStr(split, 0);
            long positionMs = Helpers.parseLong(split, 1);
            long durationMs = Helpers.parseLong(split, 2);
            float speed = Helpers.parseFloat(split, 3);

            Video video = Video.fromString(videoId);

            // backward compatibility
            if (video == null) {
                video = new Video();
                video.videoId = videoId;
            }

            if (durationMs == -1) {
                durationMs = video.getDurationMs();
            }

            if (durationMs > 0) {
                video.percentWatched = (positionMs * 100f) / durationMs;
            }

            long measured = split != null && split.length > 7 ? Helpers.parseLong(split, 7) : positionMs;
            State state = new State(video, positionMs, durationMs, speed, Helpers.parseLong(split, 6), measured);
            if (split != null && split.length >= 6) state.markWatched(Helpers.parseStr(split, 5), Helpers.parseLong(split, 4));
            return state;
        }

        @NonNull
        @Override
        public String toString() {
            String data = Helpers.merge(DELIM, video, positionMs, durationMs, speed, watchedAt, watchedBy, updatedAtMs);
            return measuredPositionMs == positionMs ? data : data + DELIM + measuredPositionMs;
        }

        @Override
        public boolean equals(@Nullable Object obj) {
            if (obj instanceof State) {
                return Helpers.equals(video, ((State) obj).video);
            }

            return false;
        }
    }

    @Override
    public void beforeProfileChange() {
        // Both the history file and the in-memory list change with the profile.
        // Finish any pending save while they still belong to the outgoing account.
        Utils.removeCallbacks(mPersistStateInt);
        mPersistStateInt.run();
    }

    @Override
    public void onProfileChanged() {
        restoreState();
    }

    private void setStateData(String data) {
        if (data != null) {
            String[] split = Helpers.split(data, DELIM);

            for (String spec : split) {
                State state = State.from(spec);

                if (state != null) {
                    mStates.add(state);
                }
            }
        }
    }

    private String getStateData() {
        StringBuilder sb = new StringBuilder();

        for (State state : mStates) {
            if (sb.length() != 0) {
                sb.append(DELIM);
            }

            sb.append(state);
        }

        return sb.toString();
    }
}
