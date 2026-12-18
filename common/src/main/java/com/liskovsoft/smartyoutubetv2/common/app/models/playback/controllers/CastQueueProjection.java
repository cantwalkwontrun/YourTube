package com.liskovsoft.smartyoutubetv2.common.app.models.playback.controllers;

import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Sender order wins even if metadata is missing, delayed or returned in an older order. */
final class CastQueueProjection {
    private CastQueueProjection() {}

    static int position(Video current, List<Video> row) {
        return position(current, row, -1);
    }

    static int position(Video current, List<Video> row, int metadataIndex) {
        return position(current, row, metadataIndex, false);
    }

    static int position(Video current, List<Video> row, int metadataIndex, boolean paginated) {
        int target = current.playlistIndex >= 0 ? current.playlistIndex : metadataIndex;
        int position = -1;
        boolean indexed = false;
        for (int i = 0; i < row.size(); i++) {
            Video entry = row.get(i);
            if (entry.playlistIndex > 0) indexed = true;
            if (!current.videoId.equals(entry.videoId)) continue;
            if (target >= 0 && target == entry.playlistIndex) return i;
            // Cached rows may omit item indices or leave every index at zero.
            // Prefer the requested occurrence, but keep looking for an explicit match.
            if (position < 0 || (i == target && entry.playlistIndex <= 0)) position = i;
        }
        // An earlier repeat cannot substitute for an occurrence on a later page.
        if (target >= 0 && position >= 0 && (indexed || paginated) &&
                (position != target || (indexed && row.get(position).playlistIndex >= 0))) return -1;
        return position;
    }

    // Watch Next can start partway through a playlist. In that case the row indices
    // start at zero on each page, while currentIndex is absolute.
    static int windowPosition(Video video, List<Video> first, int server, int size) {
        if (server < 0 || server >= size || (video.playlistIndex >= 0 && video.playlistIndex != server))
            return -1;
        int match = -1;
        for (int i = 0; i < first.size(); i++) {
            if (!video.videoId.equals(first.get(i).videoId)) continue;
            if (match >= 0) return -1;
            match = i;
        }
        return match <= server ? match : -1;
    }

    static int pageSpan(List<Video> items, int start) {
        int n = items.size() - start;
        if (n <= 0) return 0;
        int last = items.get(items.size() - 1).playlistIndex;
        return items.get(start).playlistIndex == 0 && last >= n && last < 10000 ? last + 1 : n;
    }

    // Watch Next may offer another page even after the last playlist entry.
    // Only trust the declared end when the selected occurrence agrees with it.
    static boolean atEnd(int position, int count, int metadataIndex, int senderIndex, int size) {
        return size > 0 && position >= 0 && position == count - 1 && metadataIndex == size - 1
                && (senderIndex < 0 || senderIndex == metadataIndex);
    }

    static boolean replayedPage(List<Video> items, int previousCount, int size) {
        if (previousCount <= 0 || size > previousCount || items.size() != 2 * previousCount) return false;
        boolean indexed = false;
        for (int i = 0; i < previousCount; i++) {
            Video left = items.get(i);
            Video right = items.get(previousCount+i);
            if (left.videoId == null || !left.videoId.equals(right.videoId) ||
                    left.playlistIndex != right.playlistIndex) return false;
            if (left.playlistIndex > 0) indexed = true;
        }
        return indexed || size == previousCount;
    }

    static void attach(Video current, Video entry) {
        entry.playlistId = null;
        entry.remotePlaylistId = current.remotePlaylistId;
        entry.playlistParams = null;
    }

    static List<Video> project(Video current, String[] ids, List<Video> metadata, List<Video> existing) {
        Map<String, Video> byId = new HashMap<>();
        if (existing != null) {
            for (Video entry : existing) {
                if (entry != current && current.remotePlaylistId != null &&
                        current.remotePlaylistId.equals(entry.remotePlaylistId)) byId.put(entry.videoId, entry);
            }
        }
        if (metadata != null) {
            for (Video entry : metadata) byId.put(entry.videoId, entry);
        }
        List<Video> result = new ArrayList<>();
        for (int i = 1; i < ids.length; i++) {
            String id = ids[i];
            if (id == null || id.isEmpty()) continue;
            Video entry = byId.remove(id);
            if (entry == null || entry == current) entry = Video.from(id);
            attach(current, entry);
            entry.playlistIndex = current.playlistIndex >= 0 ? current.playlistIndex + i : -1;
            result.add(entry);
        }
        return result;
    }
}
