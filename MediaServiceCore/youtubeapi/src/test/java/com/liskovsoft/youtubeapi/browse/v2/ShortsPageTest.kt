package com.liskovsoft.youtubeapi.browse.v2

import com.google.gson.Gson
import com.liskovsoft.youtubeapi.browse.v2.gen.ReelResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], manifest = Config.NONE)
class ShortsPageTest {
    private fun reel(id: String, token: String = ""): ReelResult = Gson().fromJson(
        """{"replacementEndpoint":{"reelWatchEndpoint":{"videoId":"$id"}},"sequenceContinuation":"$token"}""",
        ReelResult::class.java)

    @Test fun standaloneReelDoesNotNeedAContinuation() {
        val page = firstShortsPage(reel("first")) { throw AssertionError("Unexpected continuation") }!!
        assertEquals("first", page.mediaItems.orEmpty().single().videoId)
        assertNull(page.nextPageKey)
    }

    @Test fun failedPrefetchKeepsPlayableReelAndRetryCursor() {
        for (throws in listOf(false, true)) {
            val page = firstShortsPage(reel("first", "retry")) {
                if (throws) throw IllegalStateException("offline")
                null
            }!!
            assertEquals("first", page.mediaItems.orEmpty().single().videoId)
            assertEquals("retry", page.nextPageKey)
        }
    }

    @Test fun successfulPrefetchKeepsOrderAndConsumesTerminalCursor() {
        val page = firstShortsPage(reel("first", "next")) {
            assertEquals("next", it)
            firstShortsPage(reel("second")) { throw AssertionError("Unexpected continuation") }
        }!!
        assertEquals(listOf("first", "second"), page.mediaItems.orEmpty().map { it.videoId })
        assertNull(page.nextPageKey)
    }
}
