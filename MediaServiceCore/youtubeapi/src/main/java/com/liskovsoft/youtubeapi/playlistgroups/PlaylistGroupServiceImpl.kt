package com.liskovsoft.youtubeapi.playlistgroups

import com.liskovsoft.mediaserviceinterfaces.data.ItemGroup
import com.liskovsoft.mediaserviceinterfaces.data.ItemGroup.Item
import com.liskovsoft.mediaserviceinterfaces.data.MediaItem
import com.liskovsoft.sharedutils.helpers.Helpers
import com.liskovsoft.sharedutils.rx.RxHelper
import com.liskovsoft.youtubeapi.channelgroups.models.ItemGroupImpl
import com.liskovsoft.youtubeapi.service.internal.MediaServicePrefs
import io.reactivex.disposables.Disposable

/** Flushes pending edits on profile change and rejects stale delayed writes. */
internal object PlaylistGroupServiceImpl : MediaServicePrefs.ProfileChangeListener {
    private const val PLAYLIST_GROUP_DATA = "playlist_group_data"
    private const val PERSIST_DELAY_MS: Long = 5_000
    private lateinit var mPlaylists: MutableList<ItemGroup>
    private var mPersistAction: Disposable? = null
    @JvmField
    var cachedItem: MediaItem? = null

    init {
        MediaServicePrefs.addListener(this)
        restoreData()
    }

    override fun beforeProfileChange() {
        if (mPersistAction != null) {
            RxHelper.disposeActions(mPersistAction)
            persistDataReal()
        }
    }

    override fun onProfileChanged() {
        cachedItem = null
        restoreData()
    }

    @JvmStatic
    fun addPlaylistGroup(group: ItemGroup?) {
        if (group == null)
            return

        // Move to the top
        (group as ItemGroupImpl).onChange = { persistData() }
        mPlaylists.remove(group)
        mPlaylists.add(0, group)
        persistData()
    }

    @JvmStatic
    fun removePlaylistGroup(group: ItemGroup) {
        mPlaylists.remove(group)
        persistData()
    }

    @JvmStatic
    fun removePlaylistGroup(id: String?) {
        if (id == null)
            return

        val result = Helpers.removeIf(mPlaylists) { it.id == id }
        if (!result.isNullOrEmpty()) {
            persistData()
        }
    }

    @JvmStatic
    fun renamePlaylistGroup(itemGroup: ItemGroup, title: String) {
        addPlaylistGroup((itemGroup as ItemGroupImpl).copy(title = title))
    }

    @JvmStatic
    fun createPlaylistGroup(title: String, iconUrl: String?, items: List<Item>): ItemGroup {
        return ItemGroupImpl(title = title, iconUrl = iconUrl, items = items.toMutableList())
    }

    @JvmStatic
    fun createPlaylistGroup(id: String, title: String, iconUrl: String?): ItemGroup {
        return ItemGroupImpl(id = id, title = title, iconUrl = iconUrl, items = mutableListOf())
    }

    // Only a freshly created list has a known starting point. An edit to an existing
    // server playlist may have cached just one of hundreds of videos.
    @JvmStatic
    fun newPlaylist(id: String, title: String, first: Item?): ItemGroup {
        return ItemGroupImpl(id, title, first?.iconUrl, mutableListOf<Item>().apply {
            if (first != null) add(first)
        }, completePlaylist = true)
    }

    @JvmStatic
    fun cacheAddition(group: ItemGroup, item: Item) {
        val id = item.videoId ?: return
        // Some saves only have an ID. The same video can arrive later with a
        // different channel or title. Keep one copy, preserving every other row.
        group.items.removeAll { it.videoId == id }
        group.addAll(listOf(item))
    }

    // A library row can disprove completeness without telling us which videos changed.
    // Keep the cached items, but stop deriving an exact total from them.
    fun checkPlaylistSize(group: ItemGroup, remote: MediaItem) {
        if (group !is ItemGroupImpl || !group.completePlaylist) return
        val total = PlaylistCounts.count(remote).toIntOrNull() ?: return
        synchronized(MediaServicePrefs) {
            if (total < 0 || total == group.getItems().size) return
            // An addition can hold this group across an asynchronous metadata lookup.
            // Invalidate that same instance so completing the lookup cannot undo it.
            if (mPlaylists.none { it === group }) return
            group.completePlaylist = false
            persistData()
        }
    }

    @JvmStatic
    fun getPlaylistGroups(): List<ItemGroup> {
        return mPlaylists
    }

    @JvmStatic
    fun findPlaylistGroup(id: String?): ItemGroup? {
        if (id == null)
            return null

        return mPlaylists.firstOrNull { it.id == id }
    }

    @JvmStatic
    fun findPlaylistGroupByTitle(title: String?): ItemGroup? {
        if (title == null)
            return null

        return mPlaylists.firstOrNull { it.title == title }
    }

    private fun restoreData() {
        val data = MediaServicePrefs.getProfileData(PLAYLIST_GROUP_DATA)
        restoreData(data)
    }

    private fun restoreData(data: String?) {
        val split = Helpers.splitData(data)

        mPlaylists = Helpers.parseList(split, 0, ItemGroupImpl::fromString)
        mPlaylists.forEach {
            it as ItemGroupImpl
            it.onChange = { persistData() }
        }
    }

    private fun persistData() {
        RxHelper.disposeActions(mPersistAction)
        val owner = MediaServicePrefs.generation
        mPersistAction = RxHelper.runAsync({
            synchronized(MediaServicePrefs) {
                if (owner == MediaServicePrefs.generation) persistDataReal()
            }
        }, PERSIST_DELAY_MS)
    }

    private fun persistDataReal() {
        MediaServicePrefs.setProfileData(PLAYLIST_GROUP_DATA, Helpers.mergeData(mPlaylists))
        mPersistAction = null
    }
}
