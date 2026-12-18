package com.liskovsoft.youtubeapi.dearrow

import com.liskovsoft.youtubeapi.dearrow.data.BrandingList
import org.junit.Assert.*
import org.junit.Test

class DeArrowBrandingTest {
    private fun name(text: String?, original: Boolean = false) =
        BrandingList.Title(text, original, null, null, null)
    private fun image(time: Float?, original: Boolean = false) =
        BrandingList.Thumbnail(time, original, null, null, null)

    @Test fun skipMalformedAlternatives() {
        val result = BrandingList(
            listOf(null, name("original", true), name(null), name(" > "), name(" >New title ")),
            listOf(null, image(null), image(-1f), image(1f,true), image(Float.NaN),
                image(Float.POSITIVE_INFINITY), image(60f), image(12.25f)), null,60f
        ).forVideo("test")
        assertEquals("New title",result.title)
        assertEquals("test",result.videoId)
        assertTrue(result.thumbnailUrl!!.endsWith("?videoID=test&time=12.25"))
    }

    @Test fun invalidMetadataLeavesOriginalArtworkAndTitle() {
        val result = BrandingList(listOf(null,name(" > ")),listOf(image(null),image(-1f)),null,null).forVideo("test")
        assertNull(result.thumbnailUrl)
        assertNull(result.title)
    }

    @Test fun firstFrameRemainsValidWithoutDuration() {
        val result = BrandingList(null,listOf(image(0f)),null,null).forVideo("test")
        assertTrue(result.thumbnailUrl!!.endsWith("&time=0.0"))
    }

    @Test fun preserveComparisonsInCommunityTitles() {
        val result = BrandingList(listOf(name(" > Why 3 > 2 ")), null, null, null).forVideo("test")
        assertEquals("Why 3 > 2", result.title)
    }
}
