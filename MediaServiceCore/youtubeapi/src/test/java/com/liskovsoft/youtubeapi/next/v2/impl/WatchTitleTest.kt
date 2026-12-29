package com.liskovsoft.youtubeapi.next.v2.impl

import com.google.gson.Gson
import com.liskovsoft.youtubeapi.next.v2.metadataFor
import com.liskovsoft.youtubeapi.next.v2.gen.WatchNextResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WatchTitleTest {
    private fun title(main: String, replay: String, id: String = "same"): String? {
        val item = """{"videoMetadataRenderer":{"videoId":"same","title":$main}}"""
        val card = """{"pivotVideoRenderer":{"videoId":"$id","title":{"simpleText":"$replay"}}}"""
        val json = """{"contents":{"singleColumnWatchNextResults":{
            "results":{"results":{"contents":[{},{"itemSectionRenderer":{"contents":[{},$item]}}]}},
            "autoplay":{"autoplay":{"replayVideoRenderer":$card}}
        }}}"""
        return MediaItemMetadataImpl(Gson().fromJson(json, WatchNextResult::class.java)).getTitle()
    }

    @Test fun mainTitleWinsOverReplayEvenAfterAnEmptySection() {
        assertEquals("A Story Of Tomorrow", title("""{"runs":[{"text":"A Story "},{"text":"Of"},{"text":" Tomorrow"}]}""", "Of"))
        assertEquals("Of", title("""{"simpleText":"Of"}""", "Some other title"))
    }

    @Test fun endpointOnlyReplayStillIdentifiesItsVideo() {
        val json = """{"contents":{"singleColumnWatchNextResults":{"autoplay":{"autoplay":{
            "replayVideoRenderer":{"pivotVideoRenderer":{"navigationEndpoint":{"watchEndpoint":{"videoId":"other"}}}}
        }}}}}"""
        val result = Gson().fromJson(json, WatchNextResult::class.java)
        assertEquals("other", result.metadataFor("other")?.getVideoId())
        assertNull(result.metadataFor("requested"))
    }

    @Test fun unrelatedReplayCannotSupplyCreatorOrLength() {
        fun metadata(identity: String): MediaItemMetadataImpl {
            val card = """{"pivotVideoRenderer":{$identity,"shortBylineText":{"runs":[{"text":"Creator",
                "navigationEndpoint":{"browseEndpoint":{"browseId":"channel"}}}]},"lengthText":{"simpleText":"2:10"}}}"""
            val json = """{"contents":{"singleColumnWatchNextResults":{
                "results":{"results":{"contents":[{"itemSectionRenderer":{"contents":[{"videoMetadataRenderer":{"videoId":"same"}}]}}]}},
                "autoplay":{"autoplay":{"replayVideoRenderer":$card}}
            }}}"""
            return MediaItemMetadataImpl(Gson().fromJson(json, WatchNextResult::class.java))
        }
        assertEquals("Creator",metadata(""""videoId":"same"""").getAuthor())
        for (identity in listOf(""""videoId":"other"""", """"navigationEndpoint":{"watchEndpoint":{"videoId":"other"}}""")) {
            val item = metadata(identity)
            assertNull(item.getChannelId())
            assertNull(item.getAuthor())
            assertNull(item.getBadgeText())
        }
    }

    @Test fun onlyMatchingReplayCanFillAnEmptyTitle() {
        assertEquals("Full title", title("""{"simpleText":" "}""", "Full title"))
        assertNull(title("null", "Another video", "other"))
    }
}
