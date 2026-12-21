package com.liskovsoft.youtubeapi.next.v2.impl

import com.liskovsoft.youtubeapi.common.models.gen.ThumbnailItem
import com.liskovsoft.googleapi.youtubedata3.data.SnippetWrapper.Snippet.ThumbnailsHolder
import com.liskovsoft.googleapi.youtubedata3.data.avatarUrls as channelAvatarUrls
import com.liskovsoft.youtubeapi.next.v2.validCardChannel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import com.google.gson.Gson
import com.liskovsoft.youtubeapi.browse.v2.gen.BrowseResult
import org.junit.Test

class AvatarUrlsTest {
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
