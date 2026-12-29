package com.liskovsoft.smartyoutubetv2.common.app.models.playback.controllers;

import android.text.TextUtils;
import android.util.Pair;

import androidx.core.content.ContextCompat;

import com.liskovsoft.mediaserviceinterfaces.ContentService;
import com.liskovsoft.mediaserviceinterfaces.MediaItemService;
import com.liskovsoft.mediaserviceinterfaces.data.ChapterItem;
import com.liskovsoft.mediaserviceinterfaces.data.DislikeData;
import com.liskovsoft.mediaserviceinterfaces.data.MediaGroup;
import com.liskovsoft.mediaserviceinterfaces.data.MediaItemMetadata;
import com.liskovsoft.mediaserviceinterfaces.data.MediaItem;
import com.liskovsoft.sharedutils.helpers.Helpers;
import com.liskovsoft.sharedutils.helpers.MessageHelpers;
import com.liskovsoft.sharedutils.mylogger.Log;
import com.liskovsoft.sharedutils.rx.RxHelper;
import com.liskovsoft.smartyoutubetv2.common.R;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Playlist;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.SimpleMediaItem;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.VideoGroup;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.BasePlayerController;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.manager.PlayerConstants;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.OptionItem;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.SeekBarSegment;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.UiOptionItem;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.AppDialogPresenter;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.PlaybackPresenter;
import com.liskovsoft.smartyoutubetv2.common.misc.BrowseProcessorManager;
import com.liskovsoft.smartyoutubetv2.common.misc.MediaServiceManager;
import com.liskovsoft.smartyoutubetv2.common.prefs.GeneralData;
import com.liskovsoft.smartyoutubetv2.common.prefs.BlockedChannelData;
import com.liskovsoft.smartyoutubetv2.common.utils.Utils;
import com.liskovsoft.youtubeapi.service.YouTubeServiceManager;
import io.reactivex.Observable;
import io.reactivex.disposables.Disposable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class SuggestionsController extends BasePlayerController {
    private static final String TAG = SuggestionsController.class.getSimpleName();
    private final List<Disposable> mActions = new ArrayList<>();
    private MediaItemService mMediaItemService;
    private ContentService mContentService;
    private BrowseProcessorManager mBrowseProcessor;
    private Video mNextSectionVideo;
    private Disposable mShuffleAction;
    private long mShuffleRevision;
    private MediaItem mShuffledNext;
    private VideoGroup mQueueRow;
    private MediaItem mShortNext;
    private MediaItem mNonShortNext;
    private long mGeneration;
    private Runnable mQueueRetry;
    private long mQueueDeadlineMs;
    private int mFocusCount;
    private int mNextRetryCount;
    private List<ChapterItem> mChapters, sourceChapters, sponsorEntries;
    private Video mChapterOwner;
    private VideoGroup chapterRow;
    private static final int CHAPTER_ROW_ID = -1937214;
    private final Runnable mChapterHandler = this::startChapterNotificationServiceIfNeededInt;
    private static final int MAX_PLAYLIST_CONTINUATIONS = 20;
    private static final int CHAPTER_NOTIFICATION_Id = 565;

    private interface OnVideoGroup {
        void onVideoGroup(VideoGroup group);
    }

    private interface OnMetadata {
        void onMetadata(MediaItemMetadata metadata);
    }

    @Override
    public void onInit() {
        mBrowseProcessor = new BrowseProcessorManager(getContext(), PlaybackPresenter.instance(getContext())::syncItem);
        mMediaItemService = YouTubeServiceManager.instance().getMediaItemService();
        mContentService = YouTubeServiceManager.instance().getContentService();
    }

    @Override
    public void onNewVideo(Video video) {
        sourceChapters = sponsorEntries = null;
        chapterRow = null;
        // Remote control fix. Slow network fix. Suggestions may still be loading.
        // This could lead to changing current video info (title, id etc) to wrong one.
        disposeActions();
        //mCurrentGroup = video.getGroup(); // disable garbage collected
        //appendNextSectionVideoIfNeeded(video); // ConcurrentModificationException error
    }

    /**
     * Improve video load time by running a fetch after load event
     */
    @Override
    public void onVideoLoaded(Video item) {
        loadSuggestions(item);
    }

    // Could make negative impact on the video load time.
    //@Override
    //public void onSourceChanged(Video item) {
    //    loadSuggestions(item);
    //}

    @Override
    public void onEngineReleased() {
        sourceChapters = sponsorEntries = null;
        chapterRow = null;
        disposeActions();
    }

    @Override
    public void onFinish() {
        sourceChapters = sponsorEntries = null;
        chapterRow = null;
        disposeActions();
    }

    @Override
    public void onScrollEnd(Video item) {
        if (item == null) {
            Log.e(TAG, "Can't scroll. Video is null.");
            return;
        }

        VideoGroup group = item.getGroup();
        if (group != null && !group.isQueue && group.getMediaGroup() != null) continueGroup(group);
    }

    @Override
    public void onSuggestionItemClicked(Video item) {
        markAsQueueIfNeeded(item);
    }

    @Override
    public void onControlsShown(boolean shown) {
        if (shown) {
            focusCurrentChapter();
        } else {
            startChapterNotificationServiceIfNeeded();
        }
    }

    @Override
    public void onSeekEnd() {
        if (getPlayer() == null) {
            return;
        }

        if (getPlayer().isControlsShown()) {
            focusCurrentChapter();
        } else {
            startChapterNotificationServiceIfNeeded();
        }
    }

    @Override
    public void onSeekPositionChanged(long positionMs) {
        if (getPlayer() != null && getPlayer().isControlsShown()) {
            updateSeekPreviewTitle(positionMs);
        }
    }

    public void onNextChapter() {
        if (getPlayer() == null) {
            return;
        }

        ChapterItem nextChapter = getNextChapter();
        getPlayer().setPositionMs(nextChapter != null ? nextChapter.getStartTimeMs() : getPlayer().getDurationMs());
        if (nextChapter != null) {
            MessageHelpers.showMessage(getContext(), nextChapter.getTitle());
        }
    }

    @Override
    public void onTickle() {
        updateLiveDescription();
    }

    private void updateLiveDescription() {
        if (getPlayer() == null || !getPlayer().isPlaying()) {
            return;
        }

        Video video = getVideo();

        if (video == null || !video.isLive || RxHelper.isAnyActionRunning(mActions)) {
            return;
        }

        // A description refresh does not rebuild the section, shuffle or chapter rows.
        // Keep their state available even while the new request is pending.
        disposeMetadataRequests();
        loadMetadata(video, metadata -> {
            syncCurrentVideo(metadata, video);
            if (video.isRemote) mergePlaybackAndRemoteQueueIfNeeded(video, metadata);
        });
    }

    private void continueGroup(VideoGroup group) {
        continueGroup(group, null, true);
    }

    private void continueGroup(VideoGroup group, boolean showLoading) {
        continueGroup(group, null, showLoading);
    }

    private void continueGroup(VideoGroup group, OnVideoGroup callback, boolean showLoading) {
        if (getPlayer() == null || group == null) {
            Log.e(TAG, "Can't continue group. The group is null.");
            return;
        }

        Log.d(TAG, "continueGroup: start continue group: " + group.getTitle());

        if (showLoading) {
            getPlayer().showProgressBar(true);
        }

        MediaGroup mediaGroup = group.getMediaGroup();

        long generation = mGeneration;
        Disposable continueAction = mContentService.continueGroupObserve(mediaGroup)
                .subscribe(
                        continueMediaGroup -> {
                            if (generation != mGeneration || getPlayer() == null) return;
                            if (showLoading) getPlayer().showProgressBar(false);

                            VideoGroup videoGroup = VideoGroup.from(group, continueMediaGroup);
                            getPlayer().updateSuggestions(videoGroup);
                            mBrowseProcessor.process(videoGroup);


                            if (callback != null) {
                                callback.onVideoGroup(videoGroup);
                            } else {
                                continueGroupIfNeeded(videoGroup);
                            }
                        },
                        error -> {
                            Log.e(TAG, "continueGroup error: %s", error.getMessage());
                            if (generation == mGeneration && showLoading && getPlayer() != null) {
                                getPlayer().showProgressBar(false);
                            }
                        },
                        () -> {
                            if (generation == mGeneration && showLoading && getPlayer() != null) {
                                getPlayer().showProgressBar(false);
                            }
                        }
                );

        mActions.add(continueAction);
    }

    private void syncCurrentVideo(MediaItemMetadata mediaItemMetadata, Video video) {
        if (getPlayer() == null) {
            return;
        }

        video.sync(mediaItemMetadata);
        boolean matches = TextUtils.isEmpty(mediaItemMetadata.getVideoId()) ||
                TextUtils.equals(video.videoId, mediaItemMetadata.getVideoId());
        prepareNext(video, matches ? mediaItemMetadata.getSuggestions() : null);
        getPlayer().setVideo(video);

        getPlayer().setNextTitle(getNext());

        appendDislikes(video);
    }

    // Keep both choices so changing Skip Shorts during playback takes effect on Next.
    void prepareNext(Video video, List<MediaGroup> groups) {
        mShortNext = mNonShortNext = null;
        if (video.nextMediaItem == null) video.nextMediaItem = recommendation(video, groups, false);
        if (!video.isRemote && !video.hasNextPlaylist() && video.nextMediaItem != null &&
                shortSuggestion(video.nextMediaItem, groups)) {
            mShortNext = video.nextMediaItem;
            mNonShortNext = recommendation(video, groups, true);
        }
    }

    // The compact Next card sometimes omits the Shorts flag present on the same video in a shelf.
    static boolean shortSuggestion(MediaItem next, List<MediaGroup> groups) {
        if (next.isShorts()) return true;
        String id = next.getVideoId();
        if (TextUtils.isEmpty(id) || groups == null) return false;
        for (MediaGroup group : groups) {
            List<MediaItem> items = group == null ? null : group.getMediaItems();
            if (items == null) continue;
            for (MediaItem item : items) {
                if (item != null && id.equals(item.getVideoId()) && item.isShorts()) return true;
            }
        }
        return false;
    }

    // A standalone video can have only one related row. Never use a playlist or
    // the sender's queue as a source of recommendations after its last item.
    MediaItem recommendation(Video current, List<MediaGroup> groups) {
        return recommendation(current, groups, getPlayerData().isSkipShortsEnabled());
    }

    private MediaItem recommendation(Video current, List<MediaGroup> groups, boolean skipShorts) {
        if (groups == null || current.playDownload || Playlist.instance().inDownloads() ||
                getGeneralData().isChildModeEnabled()) return null;
        BlockedChannelData blocked = BlockedChannelData.instance(getContext());
        int start = current.playlistInfo != null || !TextUtils.isEmpty(current.remotePlaylistId) ? 1 : 0;
        for (int i = start; i < groups.size(); i++) {
            MediaGroup group = groups.get(i);
            if (group == null || (group.getType() != MediaGroup.TYPE_SUGGESTIONS &&
                    group.getType() != MediaGroup.TYPE_RECOMMENDED)) continue;
            List<MediaItem> items = group.getMediaItems();
            if (items == null) continue;
            for (MediaItem item : items) {
                if (item == null || TextUtils.isEmpty(item.getVideoId()) || item.isUpcoming() ||
                        !TextUtils.isEmpty(item.getPlaylistId()) || item.getVideoId().equals(current.videoId) ||
                        (item.getType() != MediaItem.TYPE_VIDEO && item.getType() != MediaItem.TYPE_MUSIC) ||
                        (skipShorts && (item.isShorts() || mShortNext != null && item.getVideoId().equals(mShortNext.getVideoId()))) ||
                        blocked.containsChannel(item.getChannelId(), item.getAuthor())) continue;
                if (!Playlist.instance().contains(Video.from(item.getVideoId()))) return item;
            }
        }
        return null;
    }

    public void loadSuggestions(Video video) {
        // A late load event must not cancel the active video's metadata subscription.
        if (video == null || video != getVideo() || isEmbedPlayer()) {
            return;
        }

        clearSuggestionsIfNeeded(video);
        disposeActions();
        if (video.playDownload) return;
        loadMetadata(video, metadata -> updateSuggestions(metadata, video));
    }

    private void loadMetadata(Video video, OnMetadata callback) {
        if (video == null) {
            Log.e(TAG, "loadSuggestions: video is null");
            return;
        }

        // Use the sender position before asking Watch Next. In the list-ID-only case,
        // briefly defer end-of-playback while a phone edit is in flight.
        if (video.isRemote && video == getVideo() && !applySenderQueue(video, null)
                && !TextUtils.isEmpty(video.remotePlaylistId)) {
            RemoteController remote = getController(RemoteController.class);
            String[] saved = remote != null ? remote.fallbackIds(video) : null;
            if (saved != null) {
                Playlist.instance().replaceUpcoming(video, CastQueueProjection.project(video, saved, null,
                        Playlist.instance().getAllAfterCurrent()));
                refreshPlaybackQueue();
            }
            mQueueDeadlineMs = android.os.SystemClock.elapsedRealtime() + 2_000;
        }

        Observable<MediaItemMetadata> observable;

        // NOTE: Load suggestions from mediaItem isn't robust. Because playlistId may be initialized from RemoteControlManager.
        // Video might be loaded from Channels section (has playlistParams)
        observable = mMediaItemService.getMetadataObserve(video.videoId, video.getPlaylistId(), video.playlistIndex, video.playlistParams);

        long generation = mGeneration;
        long revision = queueRevision();
        String listId = video.getPlaylistId();
        if (video.isRemote) CastJournal.event("request",video,-1,"gen="+generation+" rev="+revision+" hasList="+(listId!=null));
        Disposable metadataAction = observable
                .subscribe(
                        metadata -> {
                            if (matchesRequest(video, generation, revision, listId)) callback.onMetadata(metadata);
                            else if (video.isRemote) CastJournal.event("stale_response",video,-1,"gen="+generation+" rev="+revision);
                        },
                        error -> {
                            if (!matchesRequest(video, generation, revision, listId)) return;
                            if (video.isRemote) CastJournal.event("request_failed",video,-1,"gen="+generation+" rev="+revision);
                            if (video.isRemote && listId != null) retryQueue(video, generation, revision, listId);
                            // Usual errors here is something with title parsing
                            String message = error.getMessage();
                            Log.e(TAG, "loadSuggestions error: %s", message);
                            if (!Helpers.containsAny(message, "fromNullable result is null")) {
                                MessageHelpers.showLongMessage(getContext(), "loadSuggestions error: %s", message);
                            }
                            error.printStackTrace();
                        }
                );

        mActions.add(metadataAction);
    }

    @Override
    public void onMetadata(MediaItemMetadata metadata) {
        refreshShuffle();
    }

    public void refreshShuffle() {
        boolean hadShuffle = mShuffledNext != null;
        clearShuffle();
        Video current = getVideo();
        if (current == null || current.isRemote || getPlayer() == null) return;
        if (hadShuffle) getPlayer().setNextTitle(getNext());

        // Keep the normal successor intact, including when mode changes mid-request.
        if (current.playlistInfo == null || TextUtils.isEmpty(current.playlistId) ||
                current.playlistInfo.getSize() < 2 ||
                getPlayerData().getPlaybackMode() != PlayerConstants.PLAYBACK_MODE_SHUFFLE) return;

        int size = current.playlistInfo.getSize();
        if (size <= 30 && current.shuffleMediaItem != null &&
                !TextUtils.isEmpty(current.shuffleMediaItem.getVideoId()) &&
                !current.shuffleMediaItem.getVideoId().equals(current.videoId) && !current.shuffleMediaItem.isUpcoming()) {
            mShuffledNext = current.shuffleMediaItem;
            getPlayer().setNextTitle(getNext());
            return;
        }
        int playing = current.playlistInfo.getCurrentIndex();
        int random = Utils.getRandomIndex(playing, size);
        int index = random == playing ? (playing + 1) % size : random;
        long revision = mShuffleRevision;
        mShuffleAction = mMediaItemService.getMetadataObserve(null, current.playlistId, index, null)
                .subscribe(metadata -> {
                    if (revision != mShuffleRevision || getVideo() != current || current.isRemote || getPlayer() == null ||
                            getPlayerData().getPlaybackMode() != PlayerConstants.PLAYBACK_MODE_SHUFFLE ||
                            TextUtils.isEmpty(metadata.getVideoId()) || metadata.getVideoId().equals(current.videoId) ||
                            metadata.isUpcoming()) return;
                    mShuffledNext = SimpleMediaItem.from(metadata, index);
                    getPlayer().setNextTitle(getNext());
                }, error -> Log.e(TAG, "Unable to select shuffled video: %s", error.getMessage()));
    }

    private void clearShuffle() {
        mShuffleRevision++;
        RxHelper.disposeActions(mShuffleAction);
        mShuffleAction = null;
        mShuffledNext = null;
    }

    // Offline playback must never fall through to a recommendation or a streaming copy.
    static Video offlineNeighbor(Video current, Video candidate) {
        if (candidate == null || !candidate.playDownload || current.downloadOwner == null ||
                !current.downloadOwner.equals(candidate.downloadOwner)) return null;
        candidate.fromQueue = true;
        return candidate;
    }

    private Video downloadsNeighbor(Video candidate) {
        // Only explicitly queued streams can interrupt offline playback.
        if (candidate != null && ((Playlist.instance().inDownloads() && (!candidate.playDownload || !getVideo().playDownload))
                || (getVideo().insertedDownload && !candidate.playDownload))) {
            candidate.fromQueue = true;
            return candidate;
        }
        return offlineNeighbor(getVideo(), candidate);
    }

    public Video getNext() {
        if (getPlayer() == null || getVideo() == null) {
            return null;
        }

        Video result = null;
        Video next = Playlist.instance().getNext();
        if (getVideo().playDownload || Playlist.instance().inDownloads()) return downloadsNeighbor(next);

        if (next != null) {
            next.fromQueue = true;
            result = next;
        } else if (getGeneralData().isChildModeEnabled()) {
            // Never substitute a recommendation, shuffled item or section for the playlist.
            if (getVideo().hasNextPlaylist()) result = Video.from(getVideo().nextMediaItem);
        } else if (mShuffledNext != null && !getVideo().isRemote &&
                getPlayerData().getPlaybackMode() == PlayerConstants.PLAYBACK_MODE_SHUFFLE) {
            result = Video.from(mShuffledNext);
        } else if (Helpers.startsWith(getVideo().getPlaylistId(), "RD") &&
                getVideo().hasNextPlaylist()) {
            result = Video.from(getVideo().nextMediaItem);
        } else if (mNextSectionVideo != null && !(mNextSectionVideo.isShorts && getPlayerData().isSkipShortsEnabled())) {
            result = mNextSectionVideo;
        } else if (getVideo().nextMediaItem != null) {
            MediaItem candidate = getVideo().nextMediaItem;
            if (!getVideo().isRemote && !getVideo().hasNextPlaylist() && getPlayerData().isSkipShortsEnabled()) {
                if (candidate == mShortNext) candidate = mNonShortNext;
                else if (candidate.isShorts()) return null;
            }
            if (candidate != null) result = Video.from(candidate);
        }

        return result;
    }

    public Video getPrevious() {
        if (getPlayer() == null || getVideo() == null) {
            return null;
        }

        if (getVideo().playDownload || Playlist.instance().inDownloads()) return downloadsNeighbor(Playlist.instance().getPrevious());
        Video result = getPreviousFromGroup(getVideo());

        if (result == null) {
            Video previous = Playlist.instance().getPrevious();

            if (previous != null) {
                previous.fromQueue = true;
                result = previous;
            }
        }

        return result;
    }

    Video getPreviousFromGroup(Video current) {
        Video result = null;

        if (current != null) {
            VideoGroup group = current.getGroup();

            // A queue group is a snapshot and can still contain removed or reordered items.
            if (group != null && !group.isQueue && !group.isEmpty()) {
                List<Video> videos = group.getVideos();
                for (int i = groupPosition(videos, current) - 1; i >= 0; i--) {
                    Video item = videos.get(i);
                    if (item.hasVideo() && !item.isUpcoming) return item;
                }
            }
        }

        return result;
    }

    private int groupPosition(List<Video> items, Video video) {
        int fallback = -1;
        for (int i = 0; i < items.size(); i++) {
            Video item = items.get(i);
            if (item == video) return i;
            if (video.videoId != null && video.videoId.equals(item.videoId)) {
                if (video.playlistIndex >= 0 && video.playlistIndex == item.playlistIndex) fallback = i;
                else if (fallback < 0) fallback = i;
            }
        }
        return fallback;
    }

    private void clearSuggestionsIfNeeded(Video video) {
        if (video == null || getPlayer() == null) {
            return;
        }

        // Frees a lot of memory
        if (video.isRemote || !getPlayer().isSuggestionsShown()) {
            getPlayer().clearSuggestions();
        }
    }

    private void updateSuggestions(MediaItemMetadata mediaItemMetadata, Video video) {
        if (video == null || video != getVideo()) return;
        syncCurrentVideo(mediaItemMetadata, video);

        appendSuggestions(video, mediaItemMetadata);

        // After video suggestions
        callListener(mediaItemMetadata);
    }

    private void appendSuggestions(Video video, MediaItemMetadata mediaItemMetadata) {
        if (video == null || getPlayer() == null) {
            return;
        }

        if (!video.isRemote && getPlayer().isSuggestionsShown()) {
            Log.d(TAG, "Suggestions is opened. Seems that user want to stay here.");
            return;
        }

        getPlayer().clearSuggestions(); // clear previous videos

        appendChaptersIfNeeded(mediaItemMetadata);

        boolean queueRow = mergePlaybackAndRemoteQueueIfNeeded(video, mediaItemMetadata);

        appendSectionPlaylistIfNeeded(video);

        List<MediaGroup> suggestions = mediaItemMetadata.getSuggestions();

        if (suggestions == null) {
            String msg = "loadSuggestions: Can't obtain suggestions for video: " + video.getTitle();
            Log.e(TAG, msg);
            return;
        }

        int groupIndex = -1;
        int suggestRows = -1;

        if (GeneralData.instance(getContext()).isChildModeEnabled() || getPlayerTweaksData().isSuggestionsDisabled()) {
            // A missing playlist shelf can leave an unrelated recommendation in position zero.
            MediaGroup first = suggestions.isEmpty() ? null : suggestions.get(0);
            List<MediaItem> entries = first != null ? first.getMediaItems() : null;
            String listId = video.getPlaylistId();
            if (queueRow || entries == null || entries.isEmpty() || TextUtils.isEmpty(listId)) return;
            for (MediaItem item : entries) {
                if (item == null || !listId.equals(item.getPlaylistId())) return;
            }
            suggestRows = 1;
        }

        for (MediaGroup group : suggestions) {
            if (queueRow && group == suggestions.get(0)) continue;
            groupIndex++;

            if (groupIndex == suggestRows) {
                break;
            }

            // Remove duplicated playlist
            if (groupIndex == 0 && video.isSectionPlaylistEnabled(getContext()) && video.belongsToSamePlaylistGroup()) {
                continue;
            }

            if (group != null && !group.isEmpty()) {
                VideoGroup videoGroup = VideoGroup.from(group);

                if (TextUtils.isEmpty(videoGroup.getTitle())) {
                    videoGroup.setTitle(getContext().getString(R.string.suggestions));
                    if (getPlayerTweaksData().isSuggestionsHorizontallyScrolled()) {
                        videoGroup.setId(videoGroup.getTitle().hashCode()); // merge by the id
                    }
                }

                getPlayer().updateSuggestions(videoGroup);
                mBrowseProcessor.process(videoGroup);

                if (groupIndex == 0) {
                    focusAndContinueIfNeeded(videoGroup);
                } else {
                    continueGroupIfNeeded(videoGroup);
                }
            }
        }
    }

    boolean awaitingPhoneQueue() {
        RemoteController remote = getController(RemoteController.class);
        return mQueueDeadlineMs > android.os.SystemClock.elapsedRealtime() &&
                remote != null && remote.ownsCastQueue();
    }

    private long queueRevision() {
        RemoteController remote = getController(RemoteController.class);
        return remote == null ? 0 : remote.castQueueRevision();
    }

    private boolean matchesRequest(Video video, long generation, long revision, String listId) {
        return generation == mGeneration && getPlayer() != null && getVideo() == video &&
                (!video.isRemote || (revision == queueRevision() && TextUtils.equals(listId, video.getPlaylistId())));
    }

    private boolean mergePlaybackAndRemoteQueueIfNeeded(Video video, MediaItemMetadata metadata) {
        if (!video.isRemote) {
            appendPlaybackQueueIfNeeded();
            return false;
        }
        if (TextUtils.isEmpty(video.remotePlaylistId)) {
            RemoteController remote = getController(RemoteController.class);
            if (remote == null || remote.getCastQueueIds(video.videoId, video.playlistIndex) == null) {
                appendPlaybackQueueIfNeeded();
                return false;
            }
            // Explicit sender IDs are also valid without a list ID. Recommendations may
            // supply missing artwork but must never determine the order in this case.
            List<Video> known = new ArrayList<>();
            if (metadata.getSuggestions() != null) {
                for (MediaGroup group : metadata.getSuggestions()) collectVideos(group, known);
            }
            if (!applySenderQueue(video, known)) appendPlaybackQueueIfNeeded();
            return false;
        }

        MediaGroup row = firstRow(video, metadata);
        boolean matched = reconcileQueue(video, row, metadata);
        if (!matched) retryQueue(video, mGeneration, queueRevision(), video.remotePlaylistId);
        return matched;
    }

    private MediaGroup firstRow(Video video, MediaItemMetadata metadata) {
        if (metadata.getPlaylistInfo() != null) {
            String playlistId = metadata.getPlaylistInfo().getPlaylistId();
            if (!TextUtils.isEmpty(playlistId) && !playlistId.equals(video.remotePlaylistId)) return null;
        }
        List<MediaGroup> groups = metadata.getSuggestions();
        return groups != null && !groups.isEmpty() ? groups.get(0) : null;
    }

    // A single delayed re-read covers a lagging Watch Next response without replaying metadata
    // callbacks, resetting the player, or overwriting a newer sender event.
    private void retryQueue(Video video, long generation, long revision, String listId) {
        if (mQueueRetry != null) return;
        CastJournal.event("retry_scheduled",video,-1,"gen="+generation+" rev="+revision);
        mQueueRetry = () -> {
            if (!matchesRequest(video, generation, revision, listId)) return;
            mActions.add(mMediaItemService.getMetadataObserve(video.videoId, listId, -1, null)
                    .subscribe(metadata -> {
                        if (matchesRequest(video, generation, revision, listId)) {
                            reconcileQueue(video, firstRow(video, metadata), metadata);
                        }
                    }, e -> CastJournal.event("retry_failed",video,-1,"gen="+generation+" rev="+revision)));
        };
        Utils.postDelayed(mQueueRetry, 850);
    }

    /** Called after any local edit. Rebuild from a snapshot, since the adapter retains a group. */
    public void refreshPlaybackQueue() {
        if (getPlayer() == null || !getPlayer().isEngineInitialized() || getVideo() == null) return;
        getPlayer().setNextTitle(getNext());
        appendPlaybackQueueIfNeeded();
    }

    private void appendPlaybackQueueIfNeeded() {
        List<Video> next = Playlist.instance().getAllAfterCurrent();
        if (next == null || next.isEmpty()) {
            if (mQueueRow != null) {
                // removeSuggestions can mutate its own adapter group. Pass a separate removal list.
                getPlayer().removeSuggestions(queueRow(new ArrayList<>(mQueueRow.getVideos())));
                mQueueRow = null;
            }
            return;
        }
        mQueueRow = queueRow(new ArrayList<>(next));
        getPlayer().updateSuggestions(mQueueRow);
    }

    private VideoGroup queueRow(List<Video> items) {
        VideoGroup group = VideoGroup.from(items);
        group.setTitle(getContext().getString(R.string.action_playback_queue));
        group.setId(group.getTitle().hashCode());
        group.setType(MediaGroup.TYPE_PLAYBACK_QUEUE);
        group.setPosition(-1);
        group.isQueue = true;
        group.setAction(VideoGroup.ACTION_REPLACE);
        return group;
    }

    private boolean applySenderQueue(Video video, List<Video> metadata) {
        RemoteController remote = getController(RemoteController.class);
        String[] ids = remote != null ? remote.getCastQueueIds(video.videoId, video.playlistIndex) : null;
        if (ids == null || ids.length == 0 || !video.videoId.equals(ids[0])) return false;
        video.playlistIndex = remote.getCastQueueIndex(video.videoId, video.playlistIndex);
        // At the last A in A, B, A, cached Watch Next data can still point to B.
        // Keep unrelated recommendations available for normal autoplay.
        if (ids.length == 1 && video.hasNextPlaylist()) video.nextMediaItem = null;
        mQueueDeadlineMs = 0;
        List<Video> next = CastQueueProjection.project(video, ids, metadata, Playlist.instance().getAllAfterCurrent());
        Playlist.instance().replaceUpcoming(video, next);
        CastJournal.event("applied",video,-1,"source=sender rev="+queueRevision()+" upcoming="+CastJournal.videos(Playlist.instance().getAllAfterCurrent()));
        refreshPlaybackQueue();
        return true;
    }

    private boolean reconcileQueue(Video video, MediaGroup row, MediaItemMetadata metadata) {
        // A retry bypasses syncCurrentVideo. Use the response that actually produced this page.
        com.liskovsoft.mediaserviceinterfaces.data.PlaylistInfo info = metadata.getPlaylistInfo();
        return reconcilePage(video, row, new ArrayList<>(), 0, -1, -1,
                info == null ? -1 : info.getCurrentIndex(), info == null ? -1 : info.getSize());
    }

    private void collectVideos(MediaGroup row, List<Video> items) {
        if (row != null && row.getMediaItems() != null) {
            // A suggestions VideoGroup filters watched entries and deduplicates videos. Neither
            // rule applies to an explicit phone queue. Preserve every queued occurrence here.
            for (MediaItem item : row.getMediaItems()) {
                Video entry = Video.from(item);
                if (!Video.isEmpty(entry)) items.add(entry);
            }
        }
    }

    private boolean reconcilePage(Video video, MediaGroup row, List<Video> items, int page, int anchor, int remaining,
                                  int metadataIndex, int size) {
        int previousCount = items.size();
        collectVideos(row, items);
        boolean replayed = CastQueueProjection.replayedPage(items, previousCount, size);
        if (replayed) items.subList(previousCount, items.size()).clear();
        boolean hasContinuation = row != null && !TextUtils.isEmpty(row.getNextPageKey());
        int position = CastQueueProjection.position(video, items, metadataIndex, page > 0 || hasContinuation);
        int window = page == 0 && hasContinuation ?
                CastQueueProjection.windowPosition(video, items, metadataIndex, size) : anchor;
        int left = remaining;
        if (window >= 0) {
            position = window;
            if (page == 0) left = size - metadataIndex - 1;
            int start = page == 0 ? window + 1 : previousCount;
            int span = CastQueueProjection.pageSpan(items, page == 0 ? 0 : previousCount);
            if (page == 0) span -= window + 1;
            if (span > left || replayed) {
                // A continuation after the end can wrap to playlist history.
                int keep = page == 0 && !replayed ? Math.min(left, items.size() - start) : 0;
                items.subList(start + keep, items.size()).clear();
                left = 0;
            } else left -= span;
        }
        final int nextRemaining = left;
        if (position >= 0) {
            Video current = items.get(position);
            if (TextUtils.isEmpty(video.getTitle())) video.title = current.getTitle();
            if (TextUtils.isEmpty(video.getCardImageUrl())) video.cardImageUrl = current.getCardImageUrl();
        }
        boolean senderOrder = applySenderQueue(video, items);
        boolean atEnd = CastQueueProjection.atEnd(position, items.size(), metadataIndex, video.playlistIndex, size);
        boolean more = !atEnd && !replayed && hasContinuation && page < MAX_PLAYLIST_CONTINUATIONS &&
                (window >= 0 ? left > 0 : size <= 0 || items.size() < size);
        // Never let an earlier repeat's successor escape via the recommendation fallback.
        if (!senderOrder && position < 0 && video.hasNextPlaylist()) video.nextMediaItem = null;
        CastJournal.event("page",video,-1,"gen="+mGeneration+" rev="+queueRevision()+" page="+page+
                " matched="+position+" serverIndex="+metadataIndex+" total="+size+" sender="+senderOrder+
                " more="+more+" replay="+replayed+" rows="+CastJournal.videos(items));
        Log.d(TAG, "Cast page=%s rows=%s matched=%s index=%s metadata=%s total=%s sender=%s more=%s replay=%s",
                page, items.size(), position, video.playlistIndex, metadataIndex, size, senderOrder, more, replayed);
        // A continuation can contain the current item, or the item immediately after it.
        // Do not publish an empty tail just because the first page ended on the current video.
        if (!senderOrder && more && (window >= 0 || position < 0 || position == items.size() - 1)) {
            long generation = mGeneration;
            long revision = queueRevision();
            String listId = video.remotePlaylistId;
            String previousKey = row.getNextPageKey();
            mActions.add(mContentService.continueGroupObserve(row).subscribe(nextPage -> {
                if (!matchesRequest(video, generation, revision, listId)) return;
                int pages = TextUtils.equals(previousKey, nextPage.getNextPageKey()) ?
                        MAX_PLAYLIST_CONTINUATIONS : page + 1;
                if (!reconcilePage(video, nextPage, items, pages, window, nextRemaining, metadataIndex, size)) retryQueue(video, generation, revision, listId);
            }, e -> {
                if (matchesRequest(video, generation, revision, listId)) retryQueue(video, generation, revision, listId);
            }));
            return true;
        }
        if (!senderOrder && position >= 0) {
            List<Video> tail = new ArrayList<>(items.subList(position + 1, items.size()));
            if ((atEnd || replayed) && tail.isEmpty() && video.hasNextPlaylist()) video.nextMediaItem = null;
            int index = video.playlistIndex;
            if (metadataIndex >= 0) {
                // Cached Watch Next rows use the first matching ID, even on a later repeat.
                // Ignore that stale successor when both occurrences are visible in the full row.
                if (index >= 0 && metadataIndex != index &&
                        (items.get(position).playlistIndex == index || position == index)) {
                    video.nextMediaItem = null;
                } else {
                    index = metadataIndex;
                }
                video.playlistIndex = index;
                if (tail.isEmpty() && size > index + 1) return false;
            }
            for (Video entry : tail) {
                CastQueueProjection.attach(video, entry);
                if (index >= 0) entry.playlistIndex = ++index;
            }
            mQueueDeadlineMs = 0;
            Playlist.instance().replaceUpcoming(video, tail);
            RemoteController remote = getController(RemoteController.class);
            if (remote != null) remote.rememberMetadata(video, tail);
            CastJournal.event("applied",video,-1,"source=metadata rev="+queueRevision()+" upcoming="+CastJournal.videos(Playlist.instance().getAllAfterCurrent()));
            refreshPlaybackQueue();
        }
        return position >= 0;
    }

    private void addChapterMarkersIfNeeded() {
        if (getPlayer() == null || mChapters == null) {
            return;
        }

        getPlayer().setSeekBarSegments(toSeekBarSegments(mChapters));
    }

    private void appendChapterSuggestionsIfNeeded() {
        if (getPlayer() == null) return;
        if (mChapters == null || mChapters.isEmpty()) {
            if (chapterRow != null) getPlayer().removeSuggestions(chapterRow);
            chapterRow = null;
            return;
        }
        chapterRow = VideoGroup.fromChapters(mChapters, getContext().getString(R.string.chapters));
        chapterRow.setPosition(0);
        chapterRow.setId(CHAPTER_ROW_ID);
        chapterRow.setAction(VideoGroup.ACTION_REPLACE);
        getPlayer().updateSuggestions(chapterRow);
    }

    private void startChapterNotificationServiceIfNeeded() {
        if (hasChapterNotifications()) {
            Utils.postDelayed(mChapterHandler, 1_000); // small delay to give a chance to complete dialog transitions
        } else {
            Utils.removeCallbacks(mChapterHandler);
        }
    }

    private boolean hasChapterNotifications() {
        return mChapters != null && !mChapters.isEmpty() && getPlayerTweaksData().isChapterNotificationEnabled();
    }

    private void startChapterNotificationServiceIfNeededInt() {
        if (getPlayer() == null || !hasChapterNotifications()) {
            return;
        }

        Utils.removeCallbacks(mChapterHandler);

        Pair<ChapterItem, Integer> currentChapter = getCurrentChapter();
        showChapterDialog(currentChapter != null ? currentChapter.first : null);

        if (mChapters == null) {
            return;
        }

        long positionMs = getPlayer().getPositionMs();

        ChapterItem chapter = getNextChapter();

        if (chapter != null) {
            Utils.postDelayed(mChapterHandler, (long) ((chapter.getStartTimeMs() - positionMs) / Math.max(.25f, getPlayer().getSpeed())));
        }
    }

    private void appendChaptersIfNeeded(MediaItemMetadata mediaItemMetadata) {
        sourceChapters = mediaItemMetadata.getChapters();
        chapterRow = null; // clearSuggestions() already removed the old adapter.
        rebuildChapters(true);
    }

    public void sponsorChapters(List<ChapterItem> chapters) {
        if (sponsorEntries == null && (chapters == null || chapters.isEmpty()) && sourceChapters == null) return;
        sponsorEntries = chapters == null || chapters.isEmpty() ? null : new ArrayList<>(chapters);
        rebuildChapters(false);
    }

    /** Filtered chapters for this exact playback occurrence, in timeline order. */
    public List<ChapterItem> chaptersFor(Video item) {
        return item != null && item == getVideo() && item == mChapterOwner && mChapters != null
                ? mChapters : Collections.emptyList();
    }

    static List<ChapterItem> mergeChapters(List<ChapterItem> youtube, List<ChapterItem> community) {
        java.util.TreeMap<Long, ChapterItem> ordered = new java.util.TreeMap<>();
        if (community != null) for (ChapterItem item : community)
            if (item != null && item.getStartTimeMs() >= 0) ordered.put(item.getStartTimeMs(), item);
        // The creator's title and preview image take priority at coincident boundaries.
        if (youtube != null) for (ChapterItem item : youtube)
            if (item != null && item.getStartTimeMs() >= 0) ordered.put(item.getStartTimeMs(), item);
        return new ArrayList<>(ordered.values());
    }

    private void rebuildChapters(boolean metadataLoaded) {
        if (getPlayer() == null) return;
        List<ChapterItem> visible = new ArrayList<>();
        if (sourceChapters != null) {
            com.liskovsoft.smartyoutubetv2.common.prefs.SponsorOptions options =
                    new com.liskovsoft.smartyoutubetv2.common.prefs.SponsorOptions(getContext());
            for (ChapterItem chapter : sourceChapters)
                if (chapter != null && options.on(chapter.isAutomatic() ? "auto" : "creator")) visible.add(chapter);
        }
        List<ChapterItem> merged = mergeChapters(visible, sponsorEntries);
        Video owner = getVideo();
        if (owner == mChapterOwner && merged.equals(mChapters)) {
            if (!metadataLoaded) return;
        } else {
            mChapterOwner = owner;
            mChapters = merged.isEmpty() ? Collections.emptyList() : Collections.unmodifiableList(merged);
        }
        Utils.removeCallbacks(mChapterHandler);
        addChapterMarkersIfNeeded();
        appendChapterSuggestionsIfNeeded();
        startChapterNotificationServiceIfNeeded();
        if (metadataLoaded) focusCurrentChapter();
    }

    private void appendSectionPlaylistIfNeeded(Video video) {
        if (getPlayer() == null) {
            return;
        }

        if (!video.isSectionPlaylistEnabled(getContext())) {
            // Important fix. Gives priority to playlist or suggestion.
            mNextSectionVideo = null;
            return;
        }

        VideoGroup group = video.getGroup();

        if (group != null) {
            // Make the index consistent with the other sections.
            group.setPosition(-1);
            getPlayer().updateSuggestions(group);
            focusAndContinueIfNeeded(group, () -> findNextSectionVideo(video));
        }
    }

    private void markAsQueueIfNeeded(Video item) {
        if (item != null) item.fromQueue = Playlist.instance().containsAfterCurrent(item);
    }

    private void focusCurrentChapter() {
        if (getPlayer() == null || !getPlayer().isControlsShown()) {
            return;
        }

        VideoGroup group = getPlayer().getSuggestionsByIndex(0);

        if (group == null || group.isEmpty() || !group.getVideos().get(0).isChapter) {
            return;
        }

        Pair<ChapterItem, Integer> currentChapter = getCurrentChapter();

        if (currentChapter != null) {
            getPlayer().focusSuggestedItem(currentChapter.second);
            getPlayer().setSeekPreviewTitle(currentChapter.first.getTitle());
        }
    }

    private void updateSeekPreviewTitle(long positionMs) {
        if (getPlayer() == null || !getPlayer().isControlsShown()) {
            return;
        }

        Pair<ChapterItem, Integer> currentChapter = getCurrentChapter(positionMs);

        if (currentChapter != null) {
            getPlayer().setSeekPreviewTitle(currentChapter.first.getTitle());
        }
    }

    private List<SeekBarSegment> toSeekBarSegments(List<ChapterItem> chapters) {
        if (chapters == null) {
            return null;
        }

        List<SeekBarSegment> result = new ArrayList<>();
        if (getPlayer().getDurationMs() <= 0) return result;
        long markLengthMs = getPlayer().getDurationMs() / 10000;

        for (ChapterItem chapter : chapters) {
            if (chapter.getStartTimeMs() == 0) {
                continue;
            }

            SeekBarSegment seekBarSegment = new SeekBarSegment();
            float startRatio = (float) chapter.getStartTimeMs() / getPlayer().getDurationMs(); // Range: [0, 1]
            float endRatio = (float) (chapter.getStartTimeMs() + markLengthMs) / getPlayer().getDurationMs(); // Range: [0, 1]
            seekBarSegment.startProgress = startRatio;
            seekBarSegment.endProgress = endRatio;
            seekBarSegment.color = ContextCompat.getColor(getContext(), R.color.black);
            result.add(seekBarSegment);
        }

        return result;
    }

    /**
     * Most tiny ui has 8 cards in a row or 24 in grid.
     */
    private void continueGroupIfNeeded(VideoGroup group) {
        if (getPlayer() == null) {
            return;
        }

        if (MediaServiceManager.instance().shouldContinueRowGroup(getContext(), group)) {
            continueGroup(group, getPlayer().isSuggestionsShown());
        }
    }

    private void focusAndContinueIfNeeded(VideoGroup group) {
       focusAndContinueIfNeeded(group, () -> {});
    }

    private void focusAndContinueIfNeeded(VideoGroup group, Runnable onDone) {
        if (getPlayer() == null) {
            return;
        }

        Video video = getVideo();

        if (group == null || group.isEmpty() || video == null || !video.hasVideo()) {
            return;
        }

        int index = groupPosition(group.getVideos(), video);

        if (index >= 0) { // continuation group starts with zero index
            Log.d(TAG, "Found current video index: %s", index);
            Video found = group.getVideos().get(index);
            if (!found.isMix() || video.isSectionPlaylistEnabled(getContext())) {
                getPlayer().focusSuggestedItem(found);
            }
            mFocusCount = 0; // Stop the continuation loop
            onDone.run();
        } else if (mFocusCount >= MAX_PLAYLIST_CONTINUATIONS || !video.hasPlaylist() || group.getMediaGroup() == null) {
            // Stop the continuation loop. Maybe the video isn't there.
            mFocusCount = 0;
            onDone.run();
        } else {
            // load more and repeat
            mFocusCount++;
            continueGroup(group, newGroup -> focusAndContinueIfNeeded(newGroup, onDone), getPlayer().isSuggestionsShown());
        }
    }

    private void findNextSectionVideo(Video video) {
        if (getPlayer() == null) {
            return;
        }

        mNextSectionVideo = null;

        VideoGroup group = video.getGroup();

        if (group == null || group.isEmpty()) {
            return;
        }

        List<Video> videos = group.getVideos();
        int position = groupPosition(videos, video);
        for (int i = position + 1; position >= 0 && i < videos.size(); i++) {
            Video current = videos.get(i);
            if (current.hasVideo() && !current.isUpcoming && !(current.isShorts && getPlayerData().isSkipShortsEnabled())) {
                mNextRetryCount = 0;
                mNextSectionVideo = current;
                getPlayer().setNextTitle(getNext());
                return;
            }
        }

        if (mNextRetryCount > 0 || group.getMediaGroup() == null) {
            mNextRetryCount = 0;
        } else {
            mNextRetryCount++;
            continueGroup(group, continuation -> findNextSectionVideo(video), getPlayer().isSuggestionsShown());
        }
    }

    private void showChapterDialog(ChapterItem chapter) {
        AppDialogPresenter dialogPresenter = AppDialogPresenter.instance(getContext());

        if (dialogPresenter.isDialogShown() && dialogPresenter.getId() != CHAPTER_NOTIFICATION_Id) {
            // Another dialog is opened. Don't distract a user.
            return;
        }

        if (dialogPresenter.isDialogShown() && getPlayer() != null && !getPlayer().isPlaying()) {
            return;
        }

        dialogPresenter.closeDialog(); // remove previous dialog

        if (chapter == null || getPlayer() == null || getPlayer().isOverlayShown() || getPlayer().isInPIPMode() ||
                Utils.isScreenOff(getContext())) {
            return;
        }

        long generation = mGeneration;
        OptionItem acceptOption = UiOptionItem.from(
                chapter.getTitle(),
                option -> {
                    // A button from a previous video must never seek the new one.
                    if (generation != mGeneration || !hasChapterNotifications()) return;
                    dialogPresenter.closeDialog();
                    onNextChapter();
                }
        );

        dialogPresenter.appendSingleButton(acceptOption);

        dialogPresenter.enableTransparent(true);
        dialogPresenter.enableOverlay(true);
        dialogPresenter.enableExpandable(false);
        dialogPresenter.setId(CHAPTER_NOTIFICATION_Id);
        dialogPresenter.showDialog();
    }

    private ChapterItem getNextChapter() {
        if (getPlayer() == null || mChapters == null) {
            return null;
        }

        long positionMs = getPlayer().getPositionMs();
        for (ChapterItem chapter : mChapters) {
            if (chapter.getStartTimeMs() > (positionMs + 3_000)) {
                return chapter;
            }
        }

        return null;
    }

    private Pair<ChapterItem, Integer> getCurrentChapter() {
        if (getPlayer() == null || mChapters == null) {
            return null;
        }

        return getCurrentChapter(getPlayer().getPositionMs());
    }

    private Pair<ChapterItem, Integer> getCurrentChapter(long positionMs) {
        if (mChapters == null) {
            return null;
        }

        ChapterItem currentChapter = null;
        int idx = -1;

        for (ChapterItem chapter : mChapters) {
            if (chapter.getStartTimeMs() > (positionMs + 3_000)) {
                break;
            }
            currentChapter = chapter;
            idx++;
        }

        return currentChapter != null ? new Pair<>(currentChapter, idx) : null;
    }

    private void callListener(MediaItemMetadata mediaItemMetadata) {
        if (mediaItemMetadata != null) {
            getMainController().onMetadata(mediaItemMetadata);
        }
    }

    private void disposeMetadataRequests() {
        mGeneration++;
        mQueueDeadlineMs = 0;
        Utils.removeCallbacks(mQueueRetry);
        mQueueRetry = null;
        RxHelper.disposeActions(mActions);
    }

    private void disposeActions() {
        disposeMetadataRequests();
        clearShuffle();
        Utils.removeCallbacks(mChapterHandler);
        mQueueRow = null;
        mShortNext = mNonShortNext = null;
        mChapters = null;
        mChapterOwner = null;
        mNextSectionVideo = null;
        mFocusCount = 0;
        mNextRetryCount = 0;
        if (mBrowseProcessor != null) {
            mBrowseProcessor.dispose();
        }
    }

    private void appendDislikes(Video video) {
        if (video == null) {
            return;
        }

        if (!getPlayerTweaksData().isLikesCounterEnabled()) {
            video.likeCount = null;
            video.dislikeCount = null;
            getPlayer().setVideo(video);
            return;
        }

        Observable<DislikeData> dislikeDataObserve = mMediaItemService.getDislikeDataObserve(video.videoId);

        Disposable dislikeAction = dislikeDataObserve.subscribe(
                dislikeData -> {
                    video.sync(dislikeData);
                    getPlayer().setVideo(video);
                },
                error -> Log.e(TAG, "Dislike not working...")
        );

        mActions.add(dislikeAction);
    }
}
