package com.liskovsoft.googleapi.youtubedata3

import com.liskovsoft.googlecommon.common.helpers.RetrofitHelper
import com.liskovsoft.googleapi.youtubedata3.data.SnippetResponse
import com.liskovsoft.googleapi.youtubedata3.data.avatarUrls
import com.liskovsoft.googleapi.youtubedata3.impl.ItemMetadata
import com.liskovsoft.googleapi.youtubedata3.impl.ItemMetadataImpl
import retrofit2.Call

internal object YouTubeDataServiceInt {
    private val mYouTubeDataApi = RetrofitHelper.create(YouTubeDataApi::class.java)
    fun commentTotal(id: String) = RetrofitHelper.get(mYouTubeDataApi.commentTotal(id))?.total

    // Some TV comment renderers omit the author link. Match only the tapped comment.
    fun getCommentAuthor(id: String): String? =
        RetrofitHelper.get(mYouTubeDataApi.getCommentAuthor(id))?.items
            ?.firstOrNull { it?.id == id }?.snippet?.authorChannelId?.value?.takeIf { it.startsWith("UC") }

    fun getChannelAvatarUrls(channelId: String): Sequence<String> {
        val response = RetrofitHelper.get(mYouTubeDataApi.getChannelMetadata(channelId))
        return response?.items?.firstOrNull { it?.id == channelId }?.snippet?.thumbnails?.avatarUrls()
            ?: emptySequence()
    }

    fun getChannelProfile(id: String): ItemMetadata? {
        val result = RetrofitHelper.get(mYouTubeDataApi.getChannelProfile(id))
        return result?.items?.firstOrNull { it?.id == id }?.let { ItemMetadataImpl(it) }
    }

    private const val MAX_SIZE = 50

    @JvmStatic
    fun getVideoMetadata(vararg videoIds: String): List<ItemMetadata>? {
        return mergeResult(videoIds) { getMetadata(it) { mYouTubeDataApi.getVideoMetadata(it) } }
    }

    @JvmStatic
    fun getChannelMetadata(vararg channelIds: String): List<ItemMetadata>? {
        return mergeResult(channelIds) { getMetadata(it) { mYouTubeDataApi.getChannelMetadata(it) } }
    }

    @JvmStatic
    fun getPlaylistMetadata(vararg playlistIds: String): List<ItemMetadata>? {
        return mergeResult(playlistIds) { getMetadata(it) { mYouTubeDataApi.getPlaylistMetadata(it) } }
    }

    private fun getMetadata(ids: List<String>, callback: (String) -> Call<SnippetResponse?>): List<ItemMetadata>? {
        val mergedIds = ids.joinToString(",")
        val response = RetrofitHelper.get(callback(mergedIds))
        return response?.items?.mapNotNull { it?.let { ItemMetadataImpl(it) } }
    }

    private fun mergeResult(ids: Array<out String>, callback: (List<String>) -> List<ItemMetadata>?): List<ItemMetadata>? {
        val result = mutableListOf<ItemMetadata>()

        ids.toList().chunked(MAX_SIZE).forEach {
            callback(it)?.let { result.addAll(it) }
        }

        return result.ifEmpty { null }
    }
}
