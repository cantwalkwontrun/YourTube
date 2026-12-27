package com.liskovsoft.youtubeapi.next.v2.impl

import com.google.gson.Gson
import com.liskovsoft.youtubeapi.next.v2.gen.WatchNextResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AutoplayMetadataTest {
    private fun target(next: String?, autoplay: String?): String? {
        fun renderer(id: String?) = if (id == null) "null" else
            """{"autoplayEndpointRenderer":{"endpoint":{"watchEndpoint":{"videoId":"$id"}}}}"""
        val json = """{"contents":{"singleColumnWatchNextResults":{"autoplay":{"autoplay":{"sets":[{
            "nextVideoRenderer":${renderer(next)},"autoplayVideoRenderer":${renderer(autoplay)}
        }]}}}}}"""
        return MediaItemMetadataImpl(Gson().fromJson(json, WatchNextResult::class.java)).nextVideo?.videoId
    }

    @Test fun explicitNextTakesPriority() = assertEquals("next", target("next", "auto"))
    @Test fun autoplayWithoutNext() = assertEquals("auto", target(null, "auto"))
    @Test fun emptyNextDoesNotMaskAutoplay() = assertEquals("auto", target(" ", "auto"))
    @Test fun missingTargetsRemainEmpty() = assertNull(target(null, ""))
}
