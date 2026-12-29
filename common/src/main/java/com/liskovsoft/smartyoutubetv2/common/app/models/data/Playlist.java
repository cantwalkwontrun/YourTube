package com.liskovsoft.smartyoutubetv2.common.app.models.data;

import com.liskovsoft.smartyoutubetv2.common.utils.Utils;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;

/**
 * Manages a playlist of videos.
 */
public class Playlist {
    private static final int LOW_RAM_PLAYLIST_MAX_SIZE = 50;
    private static final int HIGH_RAM_PLAYLIST_MAX_SIZE = 300;
    private final int mPlaylistMaxSize;
    private final List<Video> mPlaylist;
    private final List<Video> mSyncedItems;
    private int mCurrentIndex;
    private boolean loopQueue;
    // A stopped queue can be intentionally emptied. A new profile has no such edit.
    private boolean mExplicitQueueClear;

    public boolean wasQueueCleared() { return mExplicitQueueClear; }

    public boolean isLoopingQueue() { return loopQueue && mPlaylist.size() > 1; }

    public boolean queueControl(long expected, String action) {
        if (expected != mOrderRevision || mPlaylist.size() < 2) return false;
        if ("shuffleQueue".equals(action)) {
            // Shuffle the remaining run, preserving every occurrence and the playing object.
            int from = mCurrentIndex + 1;
            if (mPlaylist.size() - from < 2) return false;
            List<Video> tail = mPlaylist.subList(from, mPlaylist.size());
            Video first = tail.get(0);
            Collections.shuffle(tail);
            if (tail.get(0) == first) Collections.rotate(tail, 1);
        } else if ("loopQueue".equals(action)) {
            loopQueue = !loopQueue;
        } else return false;
        changed();
        return true;
    }
    private static Playlist sInstance;

    private Playlist() {
        mPlaylist = new ArrayList<>();
        mSyncedItems = new ArrayList<>();
        mCurrentIndex = -1;
        mPlaylistMaxSize = Utils.isEnoughRam() ? HIGH_RAM_PLAYLIST_MAX_SIZE : LOW_RAM_PLAYLIST_MAX_SIZE;
    }

    public static Playlist instance() {
        if (sInstance == null) {
            sInstance = new Playlist();
        }

        return sInstance;
    }

    private long mRevision;
    // Playback progress changes are not structural queue changes.
    private long mOrderRevision;
    public long orderRevision() { return mOrderRevision; }

    /** Resolve a selection against the same snapshot the user saw. */
    public Video selectQueueRow(long revision, int index, String videoId) {
        if (revision != mOrderRevision || index < 0 || index >= mPlaylist.size()) return null;
        Video item = mPlaylist.get(index);
        if (item == null || videoId == null || !videoId.equals(item.videoId)) return null;
        // A retained browse card can have been queued again. In that case
        // give the selected occurrence its own identity through player dispatch.
        for (int i = 0; i < mPlaylist.size(); i++) {
            if (i != index && mPlaylist.get(i) == item) {
                item = Video.from(item);
                mPlaylist.set(index, item);
                mUpcoming = null;
                break;
            }
        }
        item.fromQueue = true;
        return item;
    }

    /** Absolute row edits keep playback on the exact occurrence, even with repeated IDs. */
    public boolean editQueueRow(long revision, int index, String videoId, int delta) {
        if (revision != mOrderRevision || index < 0 || index >= mPlaylist.size() ||
                delta < -index || delta >= mPlaylist.size() - index) return false;
        Video item = mPlaylist.get(index);
        if (item == null || videoId == null || !videoId.equals(item.videoId)) return false;
        if (index == mCurrentIndex && delta == 0) return false;
        int target = index + delta;
        mPlaylist.remove(index);
        if (delta != 0) mPlaylist.add(target, item);
        if (index == mCurrentIndex) mCurrentIndex = target;
        else {
            if (index < mCurrentIndex) mCurrentIndex--;
            if (delta != 0 && target <= mCurrentIndex) mCurrentIndex++;
        }
        if (!inDownloads() && mPlaylist.isEmpty()) mExplicitQueueClear = true;
        changed();
        return true;
    }

    public boolean editOccurrence(long revision, int index, String videoId, int delta) {
        if (revision != mOrderRevision || index < 0 || index >= mPlaylist.size() - mCurrentIndex - 1) return false;
        Video item = mPlaylist.get(mCurrentIndex + index + 1);
        if (item == null || videoId == null || !videoId.equals(item.videoId)) return false;
        return editAt(mCurrentIndex + index + 1, delta);
    }

    /** For a synchronous restore. Portable rows omit local metadata and repeat mode. */
    public Runnable captureTailRollback() {
        List<Video> tail = new ArrayList<>(mPlaylist.subList(mCurrentIndex + 1, mPlaylist.size()));
        boolean looping = loopQueue, cleared = mExplicitQueueClear;
        long revision = mOrderRevision;
        return () -> {
            if (revision == mOrderRevision || !restoreTail(tail)) return;
            loopQueue = looping;
            mExplicitQueueClear = cleared;
        };
    }

    /** Restore a recorded tail exactly, even with repeats or no current item. */
    public boolean restoreTail(List<Video> items) {
        return restoreTail(items, true);
    }

    public boolean restoreTail(List<Video> items, boolean retainPosition) {
        if (items == null) return false;
        List<Video> copy = new ArrayList<>(items);
        for (Video item : copy) if (Video.isEmpty(item) || item.videoId.isEmpty()) return false;
        if (!retainPosition) mCurrentIndex = -1;
        mPlaylist.subList(mCurrentIndex + 1, mPlaylist.size()).clear();
        mPlaylist.addAll(copy);
        changed();
        return true;
    }
    private List<Video> mUpcoming;

    public long revision() {
        return mRevision;
    }

    private void changed() {
        // The open file can finish playing. Once we leave it, Previous and repeat
        // must not reopen the deleted file or discard a fresh copy with the same ID.
        if (deletedPlaying != null && deletedPlaying != getCurrent()) {
            pruneDownloads(row -> row == deletedPlaying, false);
            deletedPlaying = null;
        }
        if (!inDownloads() && !mPlaylist.isEmpty()) mExplicitQueueClear = false;
        if (mPlaylist.size() < 2) loopQueue = false;
        mOrderRevision++;
        mRevision++;
        mUpcoming = null;
    }

    private void advanced() {
        // Moving a row above the cursor is not a playback advance.
        // Only prune previous rows on forward playback transitions.
        int excess = Math.min(mCurrentIndex, mPlaylist.size() - mPlaylistMaxSize);
        // Entries behind the cursor are still upcoming when repeat wraps.
        if (excess > 0 && !isLoopingQueue()) {
            mPlaylist.subList(0, excess).clear();
            mCurrentIndex -= excess;
        }
        changed();
    }

    // A Downloads session has its own order. Retain the streaming queue until
    // the user switches back, without persisting account-specific video objects.
    private List<Video> streaming;
    private int streamingPosition;
    private boolean streamingLoop;

    private Video deletedPlaying;

    public void finishDeletedDownload() {
        if (deletedPlaying != null && deletedPlaying == getCurrent()) {
            // No row is playing once the open file is closed. changed() retires it.
            clearPosition();
        }
    }

    public interface DownloadUpdate { void apply(Video row); }

    /** Refresh metadata for every copy of a download, including the parked stream queue. */
    public void forEachDownload(String owner, String id, DownloadUpdate update) {
        if (owner == null || id == null || update == null) return;
        updateDownloads(mPlaylist, owner, id, update);
        if (streaming != null) updateDownloads(streaming, owner, id, update);
    }

    private static void updateDownloads(List<Video> rows, String owner, String id, DownloadUpdate update) {
        for (Video row : rows) {
            if (row.playDownload && owner.equals(row.downloadOwner) && id.equals(row.videoId)) update.apply(row);
        }
    }

    private interface DeletedRow { boolean matches(Video row); }

    /** Apply the file worker's result on the main thread, including a parked queue. */
    public boolean removeDeletedDownloads(String owner, Set<String> ids, boolean keepPlaying) {
        int before = mPlaylist.size();
        pruneDownloads(row -> row.playDownload && owner.equals(row.downloadOwner) && ids.contains(row.videoId), keepPlaying);
        if (mPlaylist.size() == before) return false;
        changed();
        return true;
    }

    private void pruneDownloads(DeletedRow deleted, boolean keepPlaying) {
        mCurrentIndex = pruneRows(mPlaylist, mCurrentIndex, deleted, keepPlaying);
        if (streaming != null) {
            streamingPosition = pruneRows(streaming, streamingPosition, deleted, false);
            if (streaming.size() < 2) streamingLoop = false;
        }
    }

    private int pruneRows(List<Video> rows, int cursor, DeletedRow deleted, boolean keepPlaying) {
        for (int i = rows.size() - 1; i >= 0; i--) {
            Video row = rows.get(i);
            if (!deleted.matches(row)) continue;
            if (keepPlaying && i == cursor) {
                deletedPlaying = row;
                continue;
            }
            rows.remove(i);
            if (i <= cursor) cursor--;
        }
        return cursor;
    }

    public void openDownloads(List<Video> saved, Video selected) {
        if (selected == null || !selected.playDownload || selected.downloadOwner == null) return;
        if (streaming == null) {
            streaming = new ArrayList<>(mPlaylist);
            streamingPosition = mCurrentIndex;
            streamingLoop = loopQueue;
        }
        mPlaylist.clear();
        mCurrentIndex = -1;
        loopQueue = false;
        for (Video item : saved) {
            if (!item.playDownload || item.offlineSegments == null ||
                    !selected.downloadOwner.equals(item.downloadOwner)) continue;
            if (item == selected) mCurrentIndex = mPlaylist.size();
            mPlaylist.add(item);
        }
        if (mCurrentIndex < 0) {
            mCurrentIndex = mPlaylist.size();
            mPlaylist.add(selected);
        }
        selected.fromQueue = true;
        changed();
    }

    public boolean inDownloads() { return streaming != null; }

    public void beforePlayback(Video video) {
        if (streaming == null || video == null || video.playDownload) return;
        if (video.fromQueue) {
            for (Video row : mPlaylist) if (row == video) return;
        }
        resumeStreamingQueue();
    }

    public void resumeStreamingQueue() {
        if (streaming == null) return;
        mPlaylist.clear();
        mPlaylist.addAll(streaming);
        streaming = null;
        mCurrentIndex = streamingPosition;
        loopQueue = streamingLoop;
        changed();
    }

    public void clear() {
        mExplicitQueueClear = false;
        streaming = null;
        mPlaylist.clear();
        mCurrentIndex = -1;
        changed();
    }

    public void clearPosition() {
        mCurrentIndex = -1;
        changed();
    }

    /** Replace only the tail, never match the playing item by a repeated video ID in history. */
    public void replaceUpcoming(Video current, List<Video> upcoming) {
        if (Video.isEmpty(current) || upcoming == null) return;
        if (!sameId(current, getCurrent())) setCurrent(current);
        mPlaylist.subList(mCurrentIndex + 1, mPlaylist.size()).clear();
        mPlaylist.set(mCurrentIndex, current);
        for (Video item : upcoming) {
            if (!Video.isEmpty(item)) mPlaylist.add(item);
        }
        changed();
    }

    private static boolean sameId(Video a, Video b) {
        return !Video.isEmpty(a) && !Video.isEmpty(b) && a.videoId.equals(b.videoId);
    }

    /** A fresh sender object can point into our queue. Only items actually played
     * belong in history, even if the sender jumped over several entries. */
    public void selectRemote(Video video) {
        if (Video.isEmpty(video)) return;
        Video current = getCurrent();
        if (current == video) return;
        boolean sameList = current != null && java.util.Objects.equals(current.remotePlaylistId, video.remotePlaylistId);
        int selected = -1;
        if (sameList) {
            for (int i = mCurrentIndex; i < mPlaylist.size(); i++) {
                Video candidate = mPlaylist.get(i);
                if (sameId(candidate, video) && (video.playlistIndex < 0 ||
                        candidate.playlistIndex == video.playlistIndex)) {
                    selected = i;
                    break;
                }
            }
        }
        if (selected == mCurrentIndex && selected >= 0) {
            mPlaylist.set(mCurrentIndex, video);
        } else {
            // Keep the suffix after an identified occurrence until reprojection.
            mPlaylist.subList(mCurrentIndex + 1, selected < 0 ? mPlaylist.size() : selected + 1).clear();
            mPlaylist.add(++mCurrentIndex, video);
        }
        advanced();
        stripPrevItem();
    }

    /** A video opened outside the queue becomes the newest selection. */
    public void add(Video video) {
        if (Video.isEmpty(video)) return;
        if (sameId(video, getCurrent())) {
            mPlaylist.set(mCurrentIndex, video);
        } else {
            removeUpcoming(video);
            mPlaylist.add(video);
        }
        changed();
    }

    /** Edit the TV's upcoming items without moving the playing item or its history. */
    public boolean schedule(Video video, boolean first) {
        if (Video.isEmpty(video)) return false;
        Video playing=getCurrent();
        if (playing!=null && video.videoId.equals(playing.videoId)) return false;
        int start = mCurrentIndex + 1;
        int occurrence = upcomingIndex(video);
        if (occurrence >= 0) {
            mPlaylist.remove(start + occurrence);
        } else {
            // Move only the first match for a fresh browse card so later repeats stay queued.
            for (int i = start; i < mPlaylist.size(); i++) {
                if (sameId(video, mPlaylist.get(i))) {
                    mPlaylist.remove(i);
                    break;
                }
            }
        }
        // A browse card may still be referenced in history. Keep the newly queued
        // occurrence distinct so that repeat can wrap back to the earlier row.
        for (int i=0; i<mCurrentIndex; i++) {
            if (mPlaylist.get(i)==video) mPlaylist.set(i,Video.from(video));
        }
        video.insertedDownload=video.playDownload && !inDownloads();
        mPlaylist.add(first ? start : mPlaylist.size(), video);
        changed();
        return true;
    }

    /** Repeated video IDs are distinct queue entries. */
    public int upcomingIndex(Video item) {
        for (int i=mCurrentIndex+1;i<mPlaylist.size();i++)
            if (item==mPlaylist.get(i)) return i-mCurrentIndex-1;
        return -1;
    }

    public int queueSize() { return mPlaylist.size(); }

    /** Retain the actual occurrence, not a copy of the row rendered by the phone. */
    public final class Removal {
        private final Video item;
        private final int index;
        private final boolean looping;
        public final long revision;

        private Removal(Video item, int index, boolean looping) {
            this.item = item;
            this.index = index;
            this.looping = looping;
            revision = mOrderRevision;
        }

        public boolean undo() {
            return restoreQueueRow(revision, item, index, looping);
        }
    }

    public Removal removeQueueRow(long revision, int index, String videoId) {
        if (index < 0 || index >= mPlaylist.size()) return null;
        Video item = mPlaylist.get(index);
        boolean looping = isLoopingQueue();
        return editQueueRow(revision, index, videoId, 0) ? new Removal(item, index, looping) : null;
    }

    /** Undo a single removal, restoring the cursor even for a previous occurrence. */
    public boolean restoreQueueRow(long revision, Video removed, int index) {
        return restoreQueueRow(revision, removed, index, loopQueue);
    }

    public boolean restoreQueueRow(long revision, Video removed, int index, boolean wasLooping) {
        if (revision != mOrderRevision || Video.isEmpty(removed) || index < 0 || index > mPlaylist.size()) return false;
        mPlaylist.add(index, removed);
        loopQueue = wasLooping;
        if (index <= mCurrentIndex) mCurrentIndex++;
        changed();
        return true;
    }

    public boolean restoreUpcoming(Video playing, Video removed, int index) {
        if (getCurrent()!=playing || Video.isEmpty(removed) || index<0 || playing==removed ||
                upcomingIndex(removed)>=0) return false;
        mPlaylist.add(mCurrentIndex + 1 + Math.min(mPlaylist.size() - mCurrentIndex - 1, index), removed);
        changed();
        return true;
    }

    public boolean editUpcoming(Video video, int delta) {
        for (int i=mCurrentIndex+1; i<mPlaylist.size(); i++) {
            if (mPlaylist.get(i)!=video) continue;
            return editAt(i, delta);
        }
        return false;
    }

    private boolean editAt(int i, int delta) {
        // Validate before addition. Move the occurrence, preserving every intervening item.
        if (delta <= mCurrentIndex - i || delta >= mPlaylist.size() - i) return false;
        Video moved = mPlaylist.remove(i);
        if (delta != 0) mPlaylist.add(i + delta, moved);
        if (!inDownloads() && mPlaylist.isEmpty()) mExplicitQueueClear = true;
        changed();
        return true;
    }

    /** Bind before asynchronous menu preparation. Only a fresh browse card may match by ID. */
    public final class QueueMenuTarget {
        private final long revision = mOrderRevision;
        private final Video video;
        private final int index;
        private final boolean browseCard;

        private QueueMenuTarget(Video video, boolean queueRow) {
            this.video = video;
            int found = -1;
            for (int i = 0; i < mPlaylist.size(); i++) {
                if (mPlaylist.get(i) != video) continue;
                // A retained object shared by two rows needs an absolute selection.
                if (found >= 0) {
                    found = -2;
                    break;
                }
                found = i;
            }
            index = found;
            browseCard = !queueRow && found == -1;
        }

        public boolean valid() {
            if (revision != mOrderRevision || Video.isEmpty(video)) return false;
            return browseCard || (index >= 0 && mPlaylist.get(index) == video);
        }

        public boolean canRemove() {
            return valid() && (browseCard ? !sameId(video, getCurrent()) && containsAfterCurrent(video)
                                          : index > mCurrentIndex);
        }

        public boolean remove() {
            return canRemove() && (browseCard ? removeUpcoming(video) : editQueueRow(revision, index, video.videoId, 0));
        }

        public boolean canSchedule() {
            // Requeueing a previous row must not silently move a different upcoming copy.
            return valid() && !sameId(video, getCurrent()) &&
                    (browseCard || index > mCurrentIndex || !containsAfterCurrent(video));
        }

        public boolean schedule(boolean first) {
            return canSchedule() && Playlist.this.schedule(video, first);
        }
    }

    public QueueMenuTarget queueMenuTarget(Video video, boolean queueRow) {
        return new QueueMenuTarget(video, queueRow);
    }

    public boolean removeUpcoming(Video video) {
        // A row selection identifies an occurrence. A browse card only identifies a video.
        if (editUpcoming(video, 0)) return true;
        for (int i = mCurrentIndex + 1; i < mPlaylist.size(); i++) {
            if (sameId(video, mPlaylist.get(i))) {
                mPlaylist.remove(i);
                if (!inDownloads() && mPlaylist.isEmpty()) mExplicitQueueClear = true;
                changed();
                return true;
            }
        }
        return false;
    }

    public boolean contains(Video video) {
        for (Video item : mPlaylist) {
            if (sameId(video, item)) return true;
        }
        return false;
    }

    public boolean containsAfterCurrent(Video video) {
        for (int i = mCurrentIndex + 1; i < mPlaylist.size(); i++) {
            if (sameId(video, mPlaylist.get(i))) return true;
        }
        return false;
    }

    /** Select a real queue occurrence before dispatch, even before metadata arrives. */
    public Video selectNextQueueRow() {
        Video next = getNext();
        return next == null ? null :
                selectQueueRow(mOrderRevision, (mCurrentIndex + 1) % mPlaylist.size(), next.videoId);
    }

    /**
     * Moves to the next video in the playlist. If already at the end of the playlist, null will
     * be returned and the position will not change.
     *
     * @return The next video in the playlist.
     */
    public Video getNext() {
        if (isLoopingQueue() && mCurrentIndex == mPlaylist.size() - 1) return mPlaylist.get(0);
        if (mCurrentIndex >= 0 && (mCurrentIndex + 1) < mPlaylist.size()) {
            return mPlaylist.get(mCurrentIndex + 1);
        }

        return null;
    }

    /**
     * Moves to the previous video in the playlist. If the playlist is already at the beginning,
     * null will be returned and the position will not change.
     *
     * @return The previous video in the playlist.
     */
    public Video getPrevious() {
        if ((mCurrentIndex - 1) >= 0) {
            return mPlaylist.get(mCurrentIndex - 1);
        }

        return null;
    }

    public void setCurrent(Video video) {
        if (Video.isEmpty(video)) {
            return;
        }

        // Next/Previous may point at a second occurrence of a video from history.
        // A direct queue selection carries the actual object. Prefer it to equals().
        int index = -1;
        if (video == getCurrent()) return;
        if (video == getNext()) index = (mCurrentIndex + 1) % mPlaylist.size();
        if (index < 0) {
            for (int i = mPlaylist.size() - 1; i >= 0; i--) {
                if (video == mPlaylist.get(i)) { index = i; break; }
            }
        }
        if (index < 0) {
            // A cloned selection should consume the first matching upcoming occurrence.
            for (int i = mCurrentIndex + 1; i < mPlaylist.size(); i++) {
                if (sameId(video, mPlaylist.get(i))) { index = i; break; }
            }
            for (int i = mCurrentIndex; index < 0 && i >= 0; i--) {
                if (sameId(video, mPlaylist.get(i))) index = i;
            }
            if (index >= 0) mPlaylist.set(index, video);
        }
        if (index < 0) {
            mPlaylist.add(video);
            index = mPlaylist.size() - 1;
        }
        boolean forward = index > mCurrentIndex;
        mCurrentIndex = index;
        if (forward) advanced();
        else changed();
        stripPrevItem();
    }

    public void selectPrevious(Video previous) {
        if (previous != null && previous == getPrevious()) {
            mCurrentIndex--;
            changed();
        }
    }

    public int currentPosition() { return getCurrent()==null?0:mCurrentIndex+1; }

    public Video getCurrent() {
        if (mCurrentIndex < mPlaylist.size() && mCurrentIndex >= 0) {
            return mPlaylist.get(mCurrentIndex);
        }

        return null;
    }

    public List<Video> getAll() {
        return Collections.unmodifiableList(new ArrayList<>(mPlaylist));
    }

    public List<Video> getAllReversed() {
        List<Video> reversed = new ArrayList<>(mPlaylist.size());
        for (int i = mPlaylist.size() - 1; i >= 0; i--) {
            reversed.add(mPlaylist.get(i));
        }

        return reversed;
    }

    public List<Video> getChangedItems() {
        return Collections.unmodifiableList(mSyncedItems);
    }

    public boolean hasNext() {
        return getNext() != null;
    }

    public List<Video> getAllAfterCurrent() {
        if (mCurrentIndex >= 0 && !hasNext()) return null;
        if (mUpcoming == null) {
            mUpcoming = Collections.unmodifiableList(new ArrayList<>(
                    mPlaylist.subList(mCurrentIndex + 1, mPlaylist.size())));
        }
        return mUpcoming;
    }

    /** Clear only the displayed queue. A downloads session may have a separate saved stream queue. */
    public boolean clearQueue(long expected, boolean keepPlaying) {
        if (expected != mOrderRevision) return false;
        Video playing = keepPlaying ? getCurrent() : null;
        if (!inDownloads() && playing == null && !mPlaylist.isEmpty()) mExplicitQueueClear = true;
        mPlaylist.clear();
        if (playing != null) mPlaylist.add(playing);
        mCurrentIndex = playing == null ? -1 : 0;
        changed();
        return true;
    }

    public void removeAllAfterCurrent() {
        if (mCurrentIndex + 1 < mPlaylist.size()) {
            mPlaylist.subList(mCurrentIndex + 1, mPlaylist.size()).clear();
            changed();
        }
    }

    /**
     * Do some cleanup to prevent possible OOM exception
     */
    private void stripPrevItem() {
        if (mCurrentIndex == -1) {
            return;
        }

        int prevPosition = mCurrentIndex - 1;

        if (prevPosition < mPlaylist.size() && prevPosition >= 0) {
            Video prevItem = mPlaylist.get(prevPosition);
            if (prevItem != null) {
                //prevItem.mediaItem = null; // Don't remove: stores feedback tokens
                prevItem.nextMediaItem = null;
                prevItem.shuffleMediaItem = null;
            }
        }
    }

    public void onNewSession() {
        mSyncedItems.clear();
    }

    /**
     * Since all items are clones (saves memory) we need to sync sometimes.
     */
    public void sync(Video origin) {
        if (Video.isEmpty(origin)) {
            return;
        }

        // Sync to maintain order. Item may be cloned.
        for (Video video : mPlaylist) {
            if (sameId(video, origin)) {
                video.sync(origin);
            }
        }

        mRevision++;
        // Video.equals compares hashes. A collision must not erase another video's progress.
        for (int i = mSyncedItems.size() - 1; i >= 0; i--) {
            if (sameId(mSyncedItems.get(i), origin)) mSyncedItems.remove(i);
        }
        mSyncedItems.add(origin);
    }
}
