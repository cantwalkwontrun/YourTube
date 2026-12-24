package com.liskovsoft.youtubeapi.next.v2.impl

import com.liskovsoft.youtubeapi.common.models.gen.ThumbnailItem
import com.liskovsoft.googleapi.youtubedata3.data.SnippetWrapper.Snippet.ThumbnailsHolder
import com.liskovsoft.googleapi.youtubedata3.data.avatarUrls as channelAvatarUrls
import com.liskovsoft.youtubeapi.next.v2.validCardChannel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import com.google.gson.Gson
import com.liskovsoft.youtubeapi.common.models.gen.ItemWrapper
import com.liskovsoft.youtubeapi.common.models.impl.mediaitem.WrapperMediaItem
import com.liskovsoft.youtubeapi.next.v2.gen.WatchNextResult
import com.liskovsoft.youtubeapi.browse.v2.gen.BrowseResult
import org.junit.Test

class AvatarUrlsTest {
    @Test fun channelProfileUsesLocalizedDescriptionAndOnlyPublicCounts() {
        val json = """{"id":"UC123","kind":"youtube#channel","snippet":{"title":"Sample","customUrl":"@example",
            "description":"Default","localized":{"description":"Localized"}},
            "brandingSettings":{"image":{"bannerExternalUrl":"https://example.com/banner"}},
            "statistics":{"hiddenSubscriberCount":false,"subscriberCount":"5000000000","videoCount":"17"}}"""
        fun read(data:String) = com.liskovsoft.googleapi.youtubedata3.impl.ItemMetadataImpl(
            Gson().fromJson(data, com.liskovsoft.googleapi.youtubedata3.data.SnippetWrapper::class.java))
        val profile=read(json)
        assertEquals("Sample",profile.title)
        assertEquals("@example",profile.channelHandle)
        assertEquals("Localized",profile.description)
        assertEquals("https://example.com/banner",profile.bannerUrl)
        assertEquals(5000000000L,profile.subscriberCount)
        assertEquals(17L,profile.videoCount)
        assertNull(read(json.replace("false","true")).subscriberCount)
        assertNull(read(json.replace("5000000000","unknown")).subscriberCount)
    }

    @Test fun onlyStructuredVerificationCanMarkAChannel() {
        fun verified(json: String) = WrapperMediaItem(Gson().fromJson(json, ItemWrapper::class.java)).isAuthorVerified()
        val badge = """{"metadataBadgeRenderer":{"style":"BADGE_STYLE_TYPE_VERIFIED"}}"""
        assertEquals(true, verified("""{"videoRenderer":{"ownerBadges":[null,$badge]}}"""))
        assertEquals(true, verified("""{"gridChannelRenderer":{"badges":[$badge]}}"""))
        assertEquals(false, verified("""{"videoRenderer":{"shortBylineText":{"simpleText":"Verified ✔"},"badges":[$badge]}}"""))
        val tile = """{"tileRenderer":{"metadata":{"tileMetadataRenderer":{"lines":[{"lineRenderer":{
            "items":[{"lineItemRenderer":{"badge":$badge}}]}}]}}}}"""
        assertEquals(true, verified(tile))
        assertEquals(false, verified(tile.replace("BADGE_STYLE_TYPE_VERIFIED", "LIVE")))
        val text = """{"attachmentRuns":[{"element":{"type":{"imageType":{"image":{
            "sources":[{"clientResource":{"imageName":"CHECK_CIRCLE_FILLED"}}]}}}}}]}"""
        val lockup = """{"lockupViewModel":{"metadata":{"lockupMetadataViewModel":{"metadata":{
            "contentMetadataViewModel":{"metadataRows":[{"metadataParts":[{"text":$text}]}]}}}}}}"""
        assertEquals(true, verified(lockup))
        assertEquals(false, verified(lockup.replace("CHECK_CIRCLE_FILLED", "CLOCK")))
    }

    @Test fun watchNextReadsTheOwnerBadge() {
        val owner = """{"badges":[{"metadataBadgeRenderer":{"style":"BADGE_STYLE_TYPE_VERIFIED_ARTIST"}}]}"""
        val item = """{"videoMetadataRenderer":{"owner":{"videoOwnerRenderer":$owner}}}"""
        val json = """{"contents":{"singleColumnWatchNextResults":{"results":{"results":{
            "contents":[{"itemSectionRenderer":{"contents":[$item]}}]}}}}}"""
        assertEquals(true, MediaItemMetadataImpl(Gson().fromJson(json, WatchNextResult::class.java)).isAuthorVerified())
    }

    @Test fun webChannelAvatarRequiresExactOwner() {
        val json = """{"metadata":{"channelMetadataRenderer":{"externalId":"UCowner",
            "avatar":{"thumbnails":[{"url":"//host/photo"}]}}}}"""
        val result = Gson().fromJson(json, BrowseResult::class.java)
        assertEquals("https://host/photo", avatarUrls(result.ownerAvatar("UCowner")).first())
        assertNull(result.ownerAvatar("UCother"))
        assertNull(result.copy(metadata = null).ownerAvatar("UCowner"))
    }

    @Test fun malformedChannelDoesNotBlockOwnerLookup() {
        val channel = "UC" + "a".repeat(22)
        assertNull(validCardChannel("@creator"))
        assertNull(validCardChannel(" "))
        assertEquals(channel, validCardChannel(" $channel "))
    }

    @Test fun channelApiKeepsOtherSizesWhenMediumFailsOrIsAbsent() {
        fun image(url: String) = ThumbnailsHolder.ThumbnailItem(url, null, null)
        val images = ThumbnailsHolder(image("//host/small"), image("https://host/medium"),
            image("https://host/large"), null, null)
        assertEquals("https://host/large", images.channelAvatarUrls().first { !it.endsWith("/medium") })
        assertEquals(listOf("https://host/large", "https://host/small"),
            images.copy(medium = null).channelAvatarUrls().toList())
    }

    @Test fun emptyOwnerAndFailedMirrorKeepOriginalAndOtherSizes() {
        val original = ThumbnailItem.Thumbnail("//yt3.ggpht.com/logo", null, null)
        val alternate = ThumbnailItem.Thumbnail("https://example.org/large", null, null)
        val urls = avatarUrls(ThumbnailItem(emptyList(), null),
            ThumbnailItem(listOf(original), listOf(original, null, alternate))).toList()
        assertEquals(listOf("https://yt4.ggpht.com/logo", "https://yt3.ggpht.com/logo",
            "https://example.org/large"), urls)
    }
}
