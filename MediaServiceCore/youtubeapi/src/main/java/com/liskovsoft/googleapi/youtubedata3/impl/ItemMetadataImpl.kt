package com.liskovsoft.googleapi.youtubedata3.impl

import com.liskovsoft.googleapi.youtubedata3.data.*

/** Adapts a data service result to the item metadata contract. */
internal class ItemMetadataImpl(private val snippetWrapper: SnippetWrapper): ItemMetadata {
     override val title: String? by lazy { snippetWrapper.getTitle() }
     override val cardImageUrl: String? by lazy { snippetWrapper.getThumbnailUrl() }
     override val channelId: String? by lazy { snippetWrapper.getChannelId() }
     override val videoId: String? by lazy { snippetWrapper.getVideoId() }
     override val playlistId: String? by lazy { snippetWrapper.getPlaylistId() }
     override val channelHandle: String? by lazy { snippetWrapper.getChannelUrl()?.takeIf { it.startsWith("@") } }
     override val channelTitle: String? by lazy { snippetWrapper.getChannelTitle() }
     override val publishedAt: String? by lazy { snippetWrapper.getPublishedAt() }
     override val durationIso: String? by lazy { snippetWrapper.getDurationIso() }
     override val bannerUrl: String? get() = snippetWrapper.brandingSettings?.image?.bannerExternalUrl
     override val description: String? get() = snippetWrapper.snippet?.localized?.description
         ?.takeIf { it.isNotBlank() } ?: snippetWrapper.getDescription()
     override val subscriberCount: Long? get() = snippetWrapper.statistics
         ?.takeIf { it.hiddenSubscriberCount == false }?.subscriberCount?.toLongOrNull()
     override val videoCount: Long? get() = snippetWrapper.statistics?.videoCount?.toLongOrNull()
     override val itemCount: Int? by lazy { snippetWrapper.getItemCount() }
}