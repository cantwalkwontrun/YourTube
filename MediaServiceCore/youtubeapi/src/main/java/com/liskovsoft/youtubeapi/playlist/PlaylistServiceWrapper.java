package com.liskovsoft.youtubeapi.playlist;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.liskovsoft.mediaserviceinterfaces.data.ItemGroup;
import com.liskovsoft.mediaserviceinterfaces.data.MediaItem;
import com.liskovsoft.mediaserviceinterfaces.data.MediaItemMetadata;
import com.liskovsoft.mediaserviceinterfaces.data.PlaylistInfo;
import com.liskovsoft.sharedutils.helpers.Helpers;
import com.liskovsoft.youtubeapi.browse.v2.BrowseApiHelper;
import com.liskovsoft.youtubeapi.channelgroups.models.ItemGroupImpl;
import com.liskovsoft.youtubeapi.channelgroups.models.ItemImpl;
import com.liskovsoft.youtubeapi.next.v2.WatchNextService;
import com.liskovsoft.youtubeapi.next.v2.WatchNextServiceWrapper;
import com.liskovsoft.youtubeapi.playlist.impl.YouTubePlaylistInfo;
import com.liskovsoft.youtubeapi.playlistgroups.PlaylistGroupServiceImpl;

import com.liskovsoft.youtubeapi.service.internal.MediaServicePrefs;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class PlaylistServiceWrapper extends PlaylistService {
    private static PlaylistServiceWrapper sInstance;
    private @Nullable List<PlaylistInfo> mCachedPlaylistInfos;
    private long cachedOwner = -1;
    private String cachedVideoId;
    private long cachedAt;
    private static final long FRESH_NS = 15_000_000_000L;
    private static final class Edit {
        final long time = System.nanoTime();
        final boolean added;
        Edit(boolean added) { this.added = added; }
    }
    private final LinkedHashMap<String, Edit> recentEdits = new LinkedHashMap<>();
    private static final Object[] editLocks = {new Object(), new Object(), new Object(), new Object(),
            new Object(), new Object(), new Object(), new Object()};
    private static final MediaServicePrefs profiles = MediaServicePrefs.INSTANCE;

    public static synchronized PlaylistServiceWrapper instance() {
        if (sInstance == null) {
            sInstance = new PlaylistServiceWrapper();
        }

        return sInstance;
    }

    @Override
    public String createPlaylist(String playlistName, String videoId) {
        return createPlaylist(playlistName, videoId, null);
    }

    public String createPlaylist(String playlistName, String videoId, @Nullable MediaItem video) {
        long owner = profiles.getGeneration();
        String id = super.createPlaylist(playlistName, videoId);
        // Without a server ID, wait for the next refresh instead of inventing
        // a second, local-only playlist which subsequent edits cannot sync.
        if (id == null || id.isEmpty()) return id;
        synchronized (profiles) {
            if (owner != profiles.getGeneration()) return id;
            ItemGroup.Item first = null;
            if (videoId != null && !videoId.isEmpty()) {
                first = video != null && videoId.equals(video.getVideoId()) ? ItemImpl.fromMediaItem(video)
                        : new ItemImpl(null, videoId, null, videoId, null, null, -1);
            }
            ItemGroup playlist = PlaylistGroupServiceImpl.newPlaylist(id, playlistName, first);
            PlaylistGroupServiceImpl.addPlaylistGroup(playlist);
            remember(owner, id, "", true);
            if (first != null) remember(owner, id, videoId, true);
            return id;
        }
    }

    @Override
    public List<PlaylistInfo> getPlaylistsInfo(String videoId) {
        long owner = profiles.getGeneration();
        List<PlaylistInfo> remote = super.getPlaylistsInfo(videoId);
        synchronized (profiles) {
            if (owner != profiles.getGeneration()) throw new IllegalStateException("Account changed");
            return getCachedPlaylistInfo(remote, videoId);
        }
    }

    private List<PlaylistInfo> getCachedPlaylistInfo(List<PlaylistInfo> playlistsInfos, String videoId) {
        cachedOwner = profiles.getGeneration();
        cachedVideoId = videoId;
        cachedAt = System.nanoTime();
        mCachedPlaylistInfos = playlistsInfos;
        List<ItemGroup> playlistGroups = PlaylistGroupServiceImpl.getPlaylistGroups();
        if (!playlistGroups.isEmpty()) {
            List<PlaylistInfo> result = new ArrayList<>();

            if (playlistsInfos != null && !playlistsInfos.isEmpty()) {
                PlaylistInfo watchLater = Helpers.findFirst(playlistsInfos, info -> "WL".equals(info.getPlaylistId()));
                if (watchLater != null) result.add(watchLater);
            }

            int firstIdx = -1;
            int firstIdxShift = -1;

            for (ItemGroup itemGroup : playlistGroups) {
                // A local edit cannot verify Watch Later membership.
                if ("WL".equals(itemGroup.getId())) continue;
                firstIdxShift++;
                // Replace local pl with remote one
                if (playlistsInfos != null && !playlistsInfos.isEmpty()) {
                    PlaylistInfo item = findFirst(playlistsInfos, itemGroup);
                    if (item != null) {
                        if (!result.contains(item)) {
                            result.add(item);

                            if (firstIdx == -1) { // Save for later
                                firstIdx = playlistsInfos.indexOf(item);
                            }
                        }
                        continue;
                    }
                }

                // Add remained local playlists
                result.add(YouTubePlaylistInfo.from(itemGroup, itemGroup.contains(videoId)));
            }

            // Add remained remote playlists
            if (playlistsInfos != null && !playlistsInfos.isEmpty()) {
                int idx = -1;
                for (PlaylistInfo info : playlistsInfos) {
                    idx++;
                    if (!result.contains(info)) {
                        // Move newer playlists before
                        if (idx < firstIdx && result.size() > (idx + firstIdxShift)) {
                            result.add(idx + firstIdxShift, info);
                        } else {
                            result.add(info);
                        }
                    }
                }
            }

            return result;
        }

        return playlistsInfos;
    }

    @Override
    public void addToPlaylist(String playlistId, String videoId) {
        addToPlaylist(playlistId, videoId, null);
    }

    public void addToPlaylist(String playlistId, String videoId, @Nullable MediaItem video) {
        long owner = profiles.getGeneration();
        if (!isLocal(playlistId)) super.addToPlaylist(playlistId, videoId);
        if (owner == profiles.getGeneration()) addToCachedPlaylist(playlistId, videoId, owner, video);
    }

    private void addToCachedPlaylist(String playlistId, String videoId, long owner, MediaItem cachedVideo) {
        ItemGroup playlistGroup = PlaylistGroupServiceImpl.findPlaylistGroup(playlistId);

        if (playlistGroup == null) {
            String title = findCachedTitle(playlistId);

            if (title == null) {
                return;
            }

            playlistGroup = PlaylistGroupServiceImpl.createPlaylistGroup(playlistId, title, (String) null);
        }

        ItemGroup.Item entry = cachedVideo != null && videoId.equals(cachedVideo.getVideoId())
                ? ItemImpl.fromMediaItem(cachedVideo) : playlistGroup.findItem(videoId);
        if (entry != null) {
            synchronized (profiles) {
                if (profiles.getGeneration() != owner) return;
                PlaylistGroupServiceImpl.cacheAddition(playlistGroup, entry);
                PlaylistGroupServiceImpl.addPlaylistGroup(playlistGroup); // move to the top
            }
        } else { // Google api quota exceeded
            MediaItemMetadata ytMetadata;
            try {
                ytMetadata = getWatchNextService().getMetadata(videoId);
            } catch (RuntimeException unavailable) {
                // An optional lookup must not reverse a confirmed server write.
                ytMetadata = null;
            }
            String title = ytMetadata != null ? ytMetadata.getTitle() : null;
            CharSequence subtitle = ytMetadata != null ? ytMetadata.getSecondTitle() : null;
            String badgeText = ytMetadata != null ? ytMetadata.getBadgeText() : null;
            String channelId = ytMetadata != null ? ytMetadata.getChannelId() : null;
            synchronized (profiles) {
                if (profiles.getGeneration() != owner) return;
                PlaylistGroupServiceImpl.cacheAddition(playlistGroup, new ItemImpl(channelId, title, null, videoId, subtitle, badgeText, -1));
                PlaylistGroupServiceImpl.addPlaylistGroup(playlistGroup); // move to the top
            }
        }
    }

    @Override
    public void renamePlaylist(String playlistId, String newName) {
        long owner = profiles.getGeneration();
        if (!isLocal(playlistId)) super.renamePlaylist(playlistId, newName);
        synchronized (profiles) {
            if (owner == profiles.getGeneration()) renameCachedPlaylist(playlistId, newName);
        }
    }

    private static void renameCachedPlaylist(String playlistId, String newName) {
        if (Helpers.equalsAny(playlistId, BrowseApiHelper.LIKED_PLAYLIST, BrowseApiHelper.WATCH_LATER_PLAYLIST)) {
            throw new IllegalStateException("Can't rename a special playlist!");
        }

        ItemGroup playlistGroup = PlaylistGroupServiceImpl.findPlaylistGroup(playlistId);

        if (playlistGroup != null) {
            PlaylistGroupServiceImpl.renamePlaylistGroup(playlistGroup, newName);
        }
    }

    @Override
    public void removePlaylist(String playlistId) {
        long owner = profiles.getGeneration();
        if (!isLocal(playlistId)) super.removePlaylist(playlistId);
        synchronized (profiles) {
            if (owner == profiles.getGeneration()) PlaylistGroupServiceImpl.removePlaylistGroup(playlistId);
        }
    }

    // Keep an immediate second tap from trusting a stale replica. A freshly created
    // playlist can also take a few seconds to appear in the server's save picker.
    private void remember(long owner, String id, String videoId, boolean added) {
        String key = owner + "/" + id + "/" + videoId;
        recentEdits.remove(key);
        recentEdits.put(key, new Edit(added));
        if (recentEdits.size() > 256) recentEdits.remove(recentEdits.keySet().iterator().next());
    }

    public Boolean recentWatchLaterEdit(String videoId) {
        synchronized (profiles) {
            return recent(profiles.getGeneration() + "/WL/" + videoId, System.nanoTime());
        }
    }

    private Boolean recent(String key, long now) {
        Edit last = recentEdits.get(key);
        return last != null && now - last.time < FRESH_NS ? last.added : null;
    }

    private Boolean membership(long owner, String id, String videoId) {
        synchronized (profiles) {
            String prefix = owner + "/" + id + "/";
            long now = System.nanoTime();
            Boolean last = recent(prefix + videoId, now);
            if (last != null) return last;
            if (owner == cachedOwner && videoId.equals(cachedVideoId) && now - cachedAt < FRESH_NS && mCachedPlaylistInfos != null) {
                for (PlaylistInfo info : mCachedPlaylistInfos) {
                    if (id.equals(info.getPlaylistId())) return info.getMembership();
                }
            }
            Edit created = recentEdits.get(prefix);
            if (created != null && now - created.time < FRESH_NS) {
                ItemGroup group = PlaylistGroupServiceImpl.findPlaylistGroup(id);
                if (group != null) return group.contains(videoId);
            }
            return null;
        }
    }

    // Capture the viewer before dispatch. Account refresh may replace its object without changing the selection.
    private static Runnable accountGuard(com.liskovsoft.youtubeapi.service.YouTubeSignInService signIn, long owner) {
        long selection = signIn.selectionRevision();
        return () -> {
            if (selection != signIn.selectionRevision() || owner != profiles.getGeneration())
                throw new IllegalStateException("Playlist account changed");
        };
    }

    public static java.util.concurrent.Callable<PlaylistInfo> watchLaterEntry(String videoId) {
        com.liskovsoft.youtubeapi.service.YouTubeSignInService signIn =
                com.liskovsoft.youtubeapi.service.YouTubeSignInService.instance();
        long owner = profiles.getGeneration();
        Runnable checkAccount = accountGuard(signIn, owner);
        return () -> {
            checkAccount.run();
            Map<String, String> headers = signIn.headersFor(signIn.getSelectedAccount());
            if (headers == null) throw new IllegalStateException("Playlist account unavailable");
            // Bound the fallback, even when a large list is sorted oldest first.
            int[] remaining = {3};
            PlaylistEntry.requireMembership("WL", videoId, continuation -> {
                checkAccount.run();
                if (remaining[0]-- <= 0 || Thread.currentThread().isInterrupted())
                    throw new IllegalStateException("Watch Later read limit reached");
                return instance().page(headers, "WL", continuation);
            });
            checkAccount.run();
            return YouTubePlaylistInfo.watchLaterEntry();
        };
    }

    public interface PendingEdit extends Runnable {
        boolean execute();
        @Override default void run() { execute(); }
    }

    public static PendingEdit pendingEdit(String playlistId, String videoId, @Nullable MediaItem video, boolean add) {
        com.liskovsoft.youtubeapi.service.YouTubeSignInService signIn =
                com.liskovsoft.youtubeapi.service.YouTubeSignInService.instance();
        long owner = profiles.getGeneration();
        Runnable checkAccount = accountGuard(signIn, owner);
        return () -> {
            if (playlistId == null || playlistId.isEmpty() || videoId == null || videoId.isEmpty())
                throw new IllegalArgumentException("Missing playlist or video");
            // Serialize edits to one list. Never hold the profile lock across network I/O.
            synchronized (editLocks[playlistId.hashCode() & (editLocks.length - 1)]) {
                checkAccount.run();
                PlaylistServiceWrapper service = instance();
                boolean acknowledged = false;
                if (!isLocal(playlistId)) {
                    Map<String, String> headers = signIn.headersFor(signIn.getSelectedAccount());
                    checkAccount.run();
                    if (headers == null) throw new IllegalStateException("Playlist account unavailable");
                    acknowledged = service.write(headers, playlistId, videoId, add, owner, checkAccount);
                }
                checkAccount.run();
                // The caller verifies ambiguous Watch Later replies by reading server membership.
                if (add && "WL".equals(playlistId) && !acknowledged) return false;
                if (add) service.addToCachedPlaylist(playlistId, videoId, owner, video);
                else synchronized (profiles) {
                    if (owner == profiles.getGeneration()) service.removeFromCachedPlaylist(playlistId, videoId);
                }
                return acknowledged;
            }
        };
    }

    boolean write(Map<String, String> headers, String id, String videoId, boolean add, long owner, Runnable checkAccount) {
        Boolean selected = add ? membership(owner, id, videoId) : Boolean.FALSE;
        if (selected == null) {
            try {
                selected = containsForAccount(headers, id, videoId);
            } catch (RuntimeException failure) {
                throw new PlacementFailed("Could not determine playlist membership before saving", failure);
            }
        }
        checkAccount.run();
        com.liskovsoft.youtubeapi.actions.models.ActionResult result;
        if (selected) {
            result = moveForAccount(headers, id, videoId, checkAccount);
        } else {
            // Lose a previous removal before sending. Even a lost reply can later
            // be confirmed by a membership read and must then allow Undo.
            if (add && "WL".equals(id)) {
                synchronized (profiles) {
                    recentEdits.remove(owner + "/WL/" + videoId);
                }
            }
            result = editForAccount(headers, add ? PlaylistApiHelper.getAddToPlaylistQuery(id, videoId)
                    : PlaylistApiHelper.getRemoveFromPlaylistsQuery(id, videoId));
        }
        boolean acknowledged = add && result.acknowledgesSave(id, videoId);
        // A speculative WL entry would make an immediate retry move a nonexistent row.
        if (add && "WL".equals(id) && !acknowledged) return false;
        synchronized (profiles) {
            if (owner == profiles.getGeneration()) remember(owner, id, videoId, add);
        }
        return acknowledged;
    }

    private static boolean isLocal(String playlistId) {
        return playlistId != null && playlistId.length() == 12 &&
                PlaylistGroupServiceImpl.findPlaylistGroup(playlistId) != null;
    }

    @Override
    public void removeFromPlaylist(String playlistId, String videoId) {
        long owner = profiles.getGeneration();
        if (!isLocal(playlistId)) super.removeFromPlaylist(playlistId, videoId);

        synchronized (profiles) {
            if (owner == profiles.getGeneration()) removeFromCachedPlaylist(playlistId, videoId);
        }
    }

    private void removeFromCachedPlaylist(String playlistId, String videoId) {
        ItemGroup playlistGroup = PlaylistGroupServiceImpl.findPlaylistGroup(playlistId);

        if (playlistGroup != null) {
            playlistGroup.remove(videoId);
        }
    }

    @Override
    public void savePlaylist(String playlistId) {
        long owner = profiles.getGeneration();
        super.savePlaylist(playlistId);

        MediaItem cachedList = PlaylistGroupServiceImpl.cachedItem;

        if (cachedList != null && Helpers.equals(cachedList.getPlaylistId(), playlistId)) {
            synchronized (profiles) {
                if (owner == profiles.getGeneration()) PlaylistGroupServiceImpl.addPlaylistGroup(ItemGroupImpl.fromMediaItem(cachedList));
            }
        }
    }

    private PlaylistInfo findFirst(List<PlaylistInfo> playlistsInfos, ItemGroup itemGroup) {
        return Helpers.findFirst(playlistsInfos, item -> Helpers.equals(item.getPlaylistId(), itemGroup.getId()));
    }

    private String findCachedTitle(String playlistId) {
        if (cachedOwner != profiles.getGeneration() || mCachedPlaylistInfos == null) return null;
        PlaylistInfo first = Helpers.findFirst(mCachedPlaylistInfos, item -> Helpers.equals(item.getPlaylistId(), playlistId));

        return first != null ? first.getTitle() : null;
    }

    @NonNull
    private static WatchNextService getWatchNextService() {
        return WatchNextServiceWrapper.INSTANCE;
    }
}
