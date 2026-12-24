package com.liskovsoft.googleapi.youtubedata3.impl

interface ItemMetadata {
    val title: String?
    val cardImageUrl: String?
    val channelId: String?
    val videoId: String?
    val playlistId: String?
    val channelHandle: String? get() = null
    val channelTitle: String?
    val publishedAt: String?
    val durationIso: String?
    val itemCount: Int?
    val bannerUrl: String? get() = null
    val description: String? get() = null
    val subscriberCount: Long? get() = null
    val videoCount: Long? get() = null
}
