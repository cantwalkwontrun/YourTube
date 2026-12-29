package com.liskovsoft.youtubeapi.browse.v2

import com.liskovsoft.mediaserviceinterfaces.data.MediaGroup
import com.liskovsoft.mediaserviceinterfaces.data.MediaItem
import com.liskovsoft.youtubeapi.channelgroups.ChannelGroupServiceImpl
import com.liskovsoft.youtubeapi.channelgroups.models.ItemGroupImpl
import com.liskovsoft.youtubeapi.playlistgroups.PlaylistGroupServiceImpl
import com.liskovsoft.youtubeapi.rss.RssService
import com.liskovsoft.youtubeapi.service.data.YouTubeMediaGroup
import com.liskovsoft.youtubeapi.service.data.YouTubeMediaItem
import com.liskovsoft.youtubeapi.service.internal.MediaServicePrefs

internal object BrowseService2Wrapper: BrowseService2() {
    override fun getSubscriptions(): MediaGroup? {
        val subscriptions = super.getSubscriptions()

        if (subscriptions == null || subscriptions.isEmpty) {
            val channelIds = ChannelGroupServiceImpl.getSubscribedChannelIds()

            return channelIds?.let { RssService.getFeed(*it, type = MediaGroup.TYPE_SUBSCRIPTIONS) }
        }

        return subscriptions
    }

    override fun getSubscribedChannels(): MediaGroup? {
        // Backup channels ones
        // Add each channel on subscribe
        return getCachedChannels(super.getSubscribedChannels())
    }

    override fun getSubscribedChannelsByName(): MediaGroup? {
        // Backup channels ones
        // Add each channel on subscribe
        return getCachedChannels(super.getSubscribedChannelsByName())
    }

    override fun getSubscribedChannelsByNewContent(): MediaGroup? {
        // Backup channels ones
        // Add each channel on subscribe
        return getCachedChannels(super.getSubscribedChannelsByNewContent())
    }

    private fun getCachedChannels(subscribedChannels: MediaGroup?): MediaGroup? {
        if (subscribedChannels == null) {
            val channelGroup = ChannelGroupServiceImpl.getSubscribedChannelGroup()

            return if (channelGroup.isEmpty) null else channelGroup.let {
                YouTubeMediaGroup(MediaGroup.TYPE_CHANNEL_UPLOADS).apply {
                    mediaItems = it.items?.map {
                        YouTubeMediaItem().apply {
                            title = it.title
                            secondTitle = it.subtitle
                            channelId = it.channelId
                            cardImageUrl = it.iconUrl
                            badgeText = it.badge
                        }
                    }
                }
            }
        }

        // NOTE: Can't backup. ReloadPageKey cannot be used without an account.
        // The channels contain reloadPageKey instead of channelId field.

        return subscribedChannels
    }

    override fun getMyPlaylists(): MediaGroup? {
        val owner = MediaServicePrefs.generation
        val page = super.getMyPlaylists()
        return synchronized(MediaServicePrefs) {
            if (owner == MediaServicePrefs.generation) getCachedPlaylists(page) else null
        }
    }

    private fun MediaItem.libraryId() = playlistId?.takeIf(String::isNotBlank)
        ?: channelId?.takeIf { it.startsWith("VL") && it.length > 2 }?.removePrefix("VL")

    private fun getCachedPlaylists(myPlaylists: MediaGroup?): MediaGroup? {
        val playlistGroups = PlaylistGroupServiceImpl.getPlaylistGroups()
        if (playlistGroups.isNotEmpty()) {
            val result: MutableList<MediaItem> = mutableListOf()
            val remote = myPlaylists?.mediaItems.orEmpty()
            val byId = mutableMapOf<String, Int>()
            val used = mutableSetOf<Int>()
            remote.forEachIndexed { index, item ->
                val id = item.libraryId() ?: return@forEachIndexed
                if (id in byId) used.add(index) else byId[id] = index
            }
            // Reload-key-only rows can replace a cached row only if both are unique
            // among the rows left after all exact ID matches.
            val byTitle = remote.indices.filter { remote[it].libraryId() == null }.groupBy { remote[it].title }
            val unmatched = playlistGroups.filter { it.id.length != 12 && it.id !in byId }.groupingBy { it.title }.eachCount()

            // Watch Later can be missing, leaving Liked videos first.
            fun pin(index: Int?) {
                if (index != null && index >= 0 && used.add(index)) result.add(remote[index])
            }
            pin(byId[BrowseApiHelper.WATCH_LATER_PLAYLIST])
            pin(byId[BrowseApiHelper.LIKED_PLAYLIST]
                ?: remote.indexOfFirst { it.channelId?.startsWith(BrowseApiHelper.LIKED_CHANNEL_ID) == true })

            var firstIdx: Int = -1
            var firstIdxShift: Int = -1

            playlistGroups.forEach { group ->
                firstIdxShift++
                val exact = byId[group.id]
                val index = exact ?: if (group.id.length != 12 && unmatched[group.title] == 1)
                    byTitle[group.title]?.singleOrNull() else null
                if (index != null) {
                    if (used.add(index)) {
                        result.add(remote[index])
                        if (firstIdx == -1) firstIdx = index
                    }
                    if (exact != null) PlaylistGroupServiceImpl.checkPlaylistSize(group, remote[index])
                    return@forEach
                }

                // Add remained local playlists
                result.add(YouTubeMediaItem().apply {
                    title = group.title
                    cardImageUrl = group.items?.firstOrNull()?.iconUrl ?: group.iconUrl
                    playlistId = group.id
                    channelId = group.id
                    badgeText = when {
                        group.id.length == 12 || (group as? ItemGroupImpl)?.completePlaylist == true -> "${group.items.size} videos"
                        else -> group.badge
                    }
                })
            }

            // Add remained remote playlists
            remote.forEachIndexed { idx, item ->
                if (idx !in used) {
                    // Move newer playlists before
                    if (idx < firstIdx && result.size > (idx + firstIdxShift)) {
                        result.add(idx + firstIdxShift, item)
                    } else {
                        result.add(item)
                    }
                }
            }

            if (myPlaylists is com.liskovsoft.youtubeapi.common.models.impl.mediagroup.BaseMediaGroup) {
                myPlaylists.setMediaItems(result)
                return myPlaylists
            }
            return YouTubeMediaGroup(myPlaylists?.type ?: MediaGroup.TYPE_USER_PLAYLISTS).apply {
                mediaItems = result
            }
        }

        return myPlaylists
    }

    override fun getGroup(reloadPageKey: String, type: Int, title: String?): MediaGroup? {
        return super.getGroup(reloadPageKey, type, title) ?: getCachedGroup(reloadPageKey, type)
    }

    override fun getChannel(channelId: String?, params: String?): Pair<List<MediaGroup?>?, String?>? {
        return super.getChannel(channelId, params) ?: getCachedGroup(channelId, MediaGroup.TYPE_CHANNEL_UPLOADS)?.let { Pair(listOf(it), null) }
    }

    override fun getChannelAsGrid(channelId: String?): MediaGroup? {
        return super.getChannelAsGrid(channelId) ?: getCachedGroup(channelId, MediaGroup.TYPE_CHANNEL_UPLOADS)
    }

    private fun getCachedGroup(reloadPageKey: String?, type: Int): MediaGroup? {
        val group = PlaylistGroupServiceImpl.findPlaylistGroup(reloadPageKey)
        if (group != null && !group.isEmpty) {
            return YouTubeMediaGroup(type).apply {
                title = group.title
                mediaItems = group.items?.map {
                    YouTubeMediaItem().apply {
                        title = it.title
                        secondTitle = it.subtitle
                        cardImageUrl = it.iconUrl
                        videoId = it.videoId
                        channelId = it.channelId
                        playlistId = reloadPageKey
                        badgeText = it.badge
                    }
                }
            }
        }

        return null
    }
}
