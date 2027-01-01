package com.liskovsoft.youtubeapi.next.v2

import com.liskovsoft.mediaserviceinterfaces.data.DislikeData
import com.liskovsoft.mediaserviceinterfaces.data.MediaGroup
import com.liskovsoft.mediaserviceinterfaces.data.MediaItem
import com.liskovsoft.mediaserviceinterfaces.data.MediaItemMetadata
import com.liskovsoft.youtubeapi.app.AppService
import com.liskovsoft.youtubeapi.browse.v1.BrowseApiHelper
import com.liskovsoft.youtubeapi.browse.v2.BrowseService2Wrapper
import com.liskovsoft.youtubeapi.next.v2.impl.avatarUrls
import com.liskovsoft.youtubeapi.channelgroups.ChannelGroupServiceImpl
import com.liskovsoft.youtubeapi.channelgroups.models.ItemImpl
import com.liskovsoft.googlecommon.common.helpers.RetrofitHelper
import com.liskovsoft.googlecommon.common.helpers.YouTubeHelper
import com.liskovsoft.youtubeapi.common.models.impl.mediagroup.MediaGroupOptions
import com.liskovsoft.youtubeapi.common.models.impl.mediagroup.SuggestionsGroup
import com.liskovsoft.youtubeapi.next.v2.gen.DislikesResult
import com.liskovsoft.youtubeapi.next.v2.gen.UnlocalizedTitleResult
import com.liskovsoft.youtubeapi.next.v2.gen.WatchNextResult
import com.liskovsoft.youtubeapi.next.v2.gen.WatchNextResultContinuation
import com.liskovsoft.youtubeapi.next.v2.gen.getDislikeCount
import com.liskovsoft.youtubeapi.next.v2.gen.getLikeCount
import com.liskovsoft.youtubeapi.next.v2.gen.isEmpty
import com.liskovsoft.youtubeapi.next.v2.impl.MediaItemMetadataImpl
import com.liskovsoft.youtubeapi.service.YouTubeSignInService
import com.liskovsoft.youtubeapi.service.AvatarCandidates

private val channelPattern = Regex("UC[a-zA-Z0-9_-]{22}")
/** Only accept canonical channel IDs before caching an association with a video. */
internal fun validCardChannel(id: String?): String? = id?.trim()?.takeIf { channelPattern.matches(it) }

/** Public video/creator identities only. No account or filter decisions are cached. */
object CardChannels {
    private val ids = android.util.LruCache<String, String>(512)
    @JvmStatic fun cached(video: String?): String? = video?.let { ids.get(it) }
    @JvmStatic fun remember(video: String, reported: String?, channel: String?): String? {
        if (reported != video || channel == null || !channelPattern.matches(channel)) return null
        ids.put(video, channel)
        return channel
    }
}

// Validate identity before reconciling any local subscription state.
internal fun WatchNextResult.metadataFor(requested: String?): MediaItemMetadataImpl? =
    MediaItemMetadataImpl(this).takeIf {
        val received = it.getVideoId()
        requested.isNullOrBlank() || received.isNullOrBlank() || received == requested
    }

internal open class WatchNextService {
    fun resolveCardChannel(videoId: String): String? {
        CardChannels.cached(videoId)?.let { return it }
        val info = getWatchNext(videoId, null, 0, null)?.let { MediaItemMetadataImpl(it) } ?: return null
        return CardChannels.remember(videoId, info.getVideoId(), info.getChannelId())
    }

    private var mWatchNextApi = RetrofitHelper.create(WatchNextApi::class.java)
    private val mAppService = AppService.instance()

    // Reading an avatar must never run the playback subscription reconciliation.
    // Background card enrichment must never reconcile subscriptions.
    fun getCardMetadata(videoId: String): MediaItemMetadata? =
        getWatchNext(videoId, null, 0, null)?.let { MediaItemMetadataImpl(it) }
            ?.takeIf { it.getVideoId().isNullOrEmpty() || it.getVideoId() == videoId }

    fun getCardAvatar(videoId: String, channelId: String?): String? {
        val known = validCardChannel(channelId) ?: CardChannels.cached(videoId)
        if (known != null) {
            runCatching { ChannelGroupServiceImpl.subscribedAvatar(known) }
                .getOrNull()?.takeIf { AvatarCandidates.usable(it) }?.let { return it }
        }
        val info = runCatching { getWatchNext(videoId, null, 0, null)?.let { MediaItemMetadataImpl(it) } }.getOrNull()
        val owner = validCardChannel(info?.getChannelId())
        if (info != null && (info.getVideoId().isNullOrEmpty() || info.getVideoId() == videoId) &&
            (known == null || owner == null || known == owner)) {
            CardChannels.remember(videoId, info.getVideoId(), owner)
            info.getAuthorImageUrl()?.takeIf { AvatarCandidates.usable(it) }?.let { return it }
            return channelAvatar(known ?: owner)
        }
        return channelAvatar(known)
    }

    private fun channelAvatar(channelId: String?): String? {
        if (channelId == null) return null
        runCatching {
            com.liskovsoft.googleapi.youtubedata3.YouTubeDataServiceInt
                .getChannelAvatarUrls(channelId).firstOrNull { AvatarCandidates.usable(it) }
        }.getOrNull()?.let { return it }
        return runCatching {
            avatarUrls(BrowseService2Wrapper.getChannelAvatar(channelId)).firstOrNull { AvatarCandidates.usable(it) }
        }.getOrNull()
    }

    fun getMetadata(videoId: String): MediaItemMetadata? {
        return getMetadata(videoId, null, 0)
    }

    fun getMetadata(item: MediaItem): MediaItemMetadata? {
        return getMetadata(item.videoId, item.playlistId, item.playlistIndex)
    }

    open fun getMetadata(videoId: String?, playlistId: String?, playlistIndex: Int): MediaItemMetadata? {
        return getMetadata(videoId, playlistId, playlistIndex, null)
    }

    open fun getMetadata(videoId: String?, playlistId: String?, playlistIndex: Int, playlistParams: String?): MediaItemMetadata? {
        val watchNext = getWatchNext(videoId, playlistId, playlistIndex, playlistParams) ?: return null

        if (videoId == null && watchNext.isEmpty()) {
            return null
        }

        return watchNext.metadataFor(videoId)?.apply {
            channelId?.let {
                ChannelGroupServiceImpl.cachedChannel = ItemImpl(it, author, authorImageUrl)
                if (!YouTubeSignInService.instance().isSigned) {
                    isSubscribedOverrideItem = ChannelGroupServiceImpl.isSubscribed(it)
                } else if (isSubscribed != ChannelGroupServiceImpl.isSubscribed(it)) {
                    ChannelGroupServiceImpl.subscribe(isSubscribed, it, author, authorImageUrl)
                }
            }
        }
    }

    fun continueGroup(mediaGroup: MediaGroup?): MediaGroup? {
        val nextKey = YouTubeHelper.extractNextKey(mediaGroup) ?: return null

        var continuation = continueWatchNext(BrowseApiHelper.getContinuationQuery(nextKey))

        if (continuation == null || continuation.isEmpty()) {
            continuation = continueWatchNext(BrowseApiHelper.getContinuationQuery(nextKey), false)
        }

        return SuggestionsGroup.from(continuation, mediaGroup)
    }

    fun getDislikeData(videoId: String?): DislikeData? {
        return getDislikesResult(videoId)?.let {
             object : DislikeData {
                 override fun getVideoId(): String? {
                     return it.id
                 }

                 override fun getLikeCount(): String? {
                     return it.getLikeCount()
                 }

                 override fun getDislikeCount(): String? {
                     return it.getDislikeCount()
                 }

                 override fun getViewCount(): Long {
                     return it.viewCount ?: 0
                 }
             }
        }
    }

    fun getUnlocalizedTitle(videoId: String?): String? {
        return getUnlocalizedTitleResult(videoId)?.title
    }

    private fun getWatchNext(videoId: String?, playlistId: String?, playlistIndex: Int, playlistParams: String?): WatchNextResult? {
        return getWatchNext(WatchNextApiHelper.getWatchNextQuery(
            MediaGroupOptions.create(MediaGroup.TYPE_SUGGESTIONS).clientTV, videoId, playlistId, playlistIndex, playlistParams))
    }

    private fun getWatchNext(query: String): WatchNextResult? {
        val wrapper = mWatchNextApi.getWatchNextResult(query, mAppService.visitorData)

        return RetrofitHelper.get(wrapper)
    }

    private fun continueWatchNext(query: String, auth: Boolean = true): WatchNextResultContinuation? {
        val wrapper = mWatchNextApi.continueWatchNextResult(query, mAppService.visitorData)

        return RetrofitHelper.get(wrapper, auth)
    }

    private fun getDislikesResult(videoId: String?): DislikesResult? {
        if (videoId == null) {
            return null
        }

        val wrapper = mWatchNextApi.getDislikes(videoId)

        return RetrofitHelper.get(wrapper)
    }

    private fun getUnlocalizedTitleResult(videoId: String?): UnlocalizedTitleResult? {
        if (videoId == null) {
            return null
        }

        val wrapper = mWatchNextApi.getUnlocalizedTitle(WatchNextApiHelper.getUnlocalizedTitleQuery(videoId))

        return RetrofitHelper.get(wrapper)
    }

    /**
     * For testing (mocking) purposes only
     */
    fun setWatchNextApi(watchNextApi: WatchNextApi) {
        mWatchNextApi = watchNextApi
    }
}