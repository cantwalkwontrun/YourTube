package com.liskovsoft.googleapi.youtubedata3.data

/** Models the optional snippet and related fields returned for each data service item. */
internal data class SnippetResponse(
    val items: List<SnippetWrapper?>?
)

internal data class SnippetWrapper(
    val kind: String?,
    val id: String?,
    val snippet: Snippet?,
    val contentDetails: ContentDetails?,
    val brandingSettings: BrandingSettings? = null,
    val statistics: Statistics? = null
) {
    data class BrandingSettings(val image: Image?) {
        data class Image(val bannerExternalUrl: String?)
    }

    data class Statistics(
        val subscriberCount: String?,
        val hiddenSubscriberCount: Boolean?,
        val videoCount: String?
    )

    data class Snippet(
        val title: String?,
        val description: String?,
        val channelId: String?,
        val customUrl: String?, // canonical channelId
        val channelTitle: String?,
        val publishedAt: String?,
        val categoryId: String?, // type of the content?
        val thumbnails: ThumbnailsHolder?,
        val localized: Localized?,
        val authorChannelId: AuthorChannel? = null
    ) {
        data class AuthorChannel(val value: String?)

        data class ThumbnailsHolder(
            val default: ThumbnailItem?,
            val medium: ThumbnailItem?,
            val high: ThumbnailItem?,
            val standard: ThumbnailItem?,
            val maxres: ThumbnailItem?,
        ) {
            data class ThumbnailItem(
                val url: String?,
                val width: Int?,
                val height: Int?
            )
        }

        data class Localized(
            val title: String?,
            val description: String?
        )
    }
    data class ContentDetails(
        val duration: String?, // PT2H4M4S
        val itemCount: Int? // for playlists
    )
}
