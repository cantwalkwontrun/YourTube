package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import com.liskovsoft.mediaserviceinterfaces.data.MediaItemMetadata;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Playlist;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.Objects;

/** The fields that require rebuilding the player controls or queue, excluding progress. */
final class PhonePlaybackState {
    private boolean bound, remote, compact, downloadQueue, autoplayAvailable, hasVideo, verified, download;
    private int page, hiddenRevision;
    private String videoId, title, author, channelId, avatar;
    private MediaItemMetadata metadata;

    void invalidate() {
        bound = false;
        metadata = null;
    }

    // Keep values rather than the Video reference. Metadata may update that object in place.
    boolean bind(Video video, int page, boolean remote, boolean compact, boolean multipleVideos,
                 MediaItemMetadata metadata, int hiddenRevision, boolean autoplayAvailable) {
        boolean present = video != null;
        String id = present ? video.videoId : null;
        String title = present ? video.getTitle() : null;
        String author = present ? video.getAuthor() : null;
        String channel = present ? video.channelId : null;
        String avatar = present ? video.authorImageUrl : null;
        boolean verified = present && video.isAuthorVerified;
        boolean download = present && video.playDownload;
        boolean downloadQueue = download && multipleVideos;
        if (bound && this.page == page && this.remote == remote && this.compact == compact &&
                this.downloadQueue == downloadQueue && this.metadata == metadata &&
                this.hiddenRevision == hiddenRevision && this.autoplayAvailable == autoplayAvailable &&
                hasVideo == present && this.verified == verified && this.download == download &&
                Objects.equals(videoId, id) && Objects.equals(this.title, title) &&
                Objects.equals(this.author, author) && Objects.equals(channelId, channel) &&
                Objects.equals(this.avatar, avatar)) return false;

        bound = true;
        this.page = page;
        this.remote = remote;
        this.compact = compact;
        this.downloadQueue = downloadQueue;
        this.metadata = metadata;
        this.hiddenRevision = hiddenRevision;
        this.autoplayAvailable = autoplayAvailable;
        hasVideo = present;
        this.verified = verified;
        this.download = download;
        videoId = id;
        this.title = title;
        this.author = author;
        channelId = channel;
        this.avatar = avatar;
        return true;
    }

    /** Read a single receiver reply when rendering. Transport commands still check the live revision. */
    static final class Queue {
        final boolean remote, active, full, looping;
        final String receiver;
        final long revision;
        final int position;
        final JSONArray entries;
        private final int count;
        private final String videoId, title;

        Queue(JSONObject receiverState, Playlist local, boolean localActive, Video current) {
            remote = receiverState != null;
            active = remote || localActive;
            full = !remote || receiverState.optBoolean("fullQueue");
            receiver = remote ? receiverState.optString("receiver") : "";
            revision = remote ? receiverState.optLong("revision", -1) : local.orderRevision();
            position = remote ? receiverState.optInt("queuePosition") : active ? local.currentPosition() : 0;
            looping = remote ? receiverState.optBoolean("loopQueue") : local.isLoopingQueue();
            entries = remote ? receiverState.optJSONArray("queue") : null;
            count = remote ? (entries == null ? 0 : entries.length()) : local.queueSize();
            videoId = current == null ? null : current.videoId;
            title = current == null ? null : current.getTitle();
        }

        boolean sameSource(Queue other) {
            return other != null && remote == other.remote && receiver.equals(other.receiver);
        }

        boolean matches(Queue other) {
            return sameSource(other) && revision == other.revision && position == other.position &&
                    active == other.active && full == other.full && count == other.count &&
                    looping == other.looping && Objects.equals(videoId, other.videoId) &&
                    Objects.equals(title, other.title);
        }
    }
}
