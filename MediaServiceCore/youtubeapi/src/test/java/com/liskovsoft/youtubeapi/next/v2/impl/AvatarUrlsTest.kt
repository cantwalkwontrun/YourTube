package com.liskovsoft.youtubeapi.next.v2.impl

import com.liskovsoft.youtubeapi.common.models.gen.ThumbnailItem
import org.junit.Assert.assertEquals
import org.junit.Test

class AvatarUrlsTest {
    @Test fun emptyOwnerAndFailedMirrorKeepOriginalAndOtherSizes() {
        val original = ThumbnailItem.Thumbnail("//yt3.ggpht.com/logo", null, null)
        val alternate = ThumbnailItem.Thumbnail("https://example.org/large", null, null)
        val urls = avatarUrls(ThumbnailItem(emptyList(), null),
            ThumbnailItem(listOf(original), listOf(original, null, alternate))).toList()
        assertEquals(listOf("https://yt4.ggpht.com/logo", "https://yt3.ggpht.com/logo",
            "https://example.org/large"), urls)
    }
}
