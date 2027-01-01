package com.liskovsoft.googleapi.service

import com.liskovsoft.googleapi.youtubedata3.YouTubeDataServiceInt
import com.liskovsoft.googleapi.youtubedata3.impl.ItemMetadata
import com.liskovsoft.sharedutils.rx.RxHelper
import io.reactivex.Observable

/** Retrieves public channel and comment author information for profile previews. */
object YouTubeDataService {
    @JvmStatic
    fun getCommentAuthor(id: String): Observable<String> =
        Observable.fromCallable { YouTubeDataServiceInt.getCommentAuthor(id) ?: throw NoSuchElementException("Author unavailable") }

    @JvmStatic
    fun getChannelProfile(id: String): Observable<ItemMetadata> =
        Observable.fromCallable { YouTubeDataServiceInt.getChannelProfile(id) ?: throw NoSuchElementException("Channel unavailable") }

    @JvmStatic fun commentTotal(id: String) = YouTubeDataServiceInt.commentTotal(id)

    @JvmStatic
    fun getVideoMetadata(vararg videoIds: String): Observable<List<ItemMetadata>?> {
        return RxHelper.fromCallable { YouTubeDataServiceInt.getVideoMetadata(*videoIds) }
    }

    @JvmStatic
    fun getChannelMetadata(vararg channelIds: String): Observable<List<ItemMetadata>?> {
        return RxHelper.fromCallable { YouTubeDataServiceInt.getChannelMetadata(*channelIds) }
    }

    @JvmStatic
    fun getPlaylistMetadata(vararg playlistIds: String): Observable<List<ItemMetadata>?> {
        return RxHelper.fromCallable { YouTubeDataServiceInt.getPlaylistMetadata(*playlistIds) }
    }
}
