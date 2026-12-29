package com.liskovsoft.youtubeapi.comments.impl

import com.google.gson.Gson
import com.liskovsoft.youtubeapi.comments.gen.CommentItemWrapper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CommentItemImplTest {
    @Test fun readsOnlyTheAuthorEndpointAndNeverAChannelLinkedInTheMessage() {
        fun author(fields: String): String? {
            val json = """{"commentThreadRenderer":{"comment":{"commentRenderer":{$fields}}}}"""
            return CommentItemImpl(Gson().fromJson(json, CommentItemWrapper::class.java)).getAuthorChannelId()
        }
        val link = """{"browseEndpoint":{"browseId":"UCauthor"}}"""
        val runs = """{"runs":[{"text":"@who","navigationEndpoint":$link}]}"""
        assertEquals("UCauthor", author(""""authorEndpoint":$link"""))
        assertEquals("UCauthor", author(""""authorText":$runs"""))
        assertNull(author(""""contentText":$runs"""))
        assertNull(author(""""authorEndpoint":{"browseEndpoint":{"browseId":"VLplaylist"}}"""))
    }

    private fun comment(count: String, cursor: String = "thread"): CommentItemImpl {
        val section = """{"itemSectionRenderer":{"continuations":[{"nextContinuationData":{"continuation":"$cursor"}}]}}"""
        val endpoint = """{"showEngagementPanelEndpoint":{"engagementPanel":{"engagementPanelSectionListRenderer":{
            "content":{"sectionListRenderer":{"contents":[$section]}}
        }}}}"""
        val json = """{"commentThreadRenderer":{"comment":{"commentRenderer":{
            "repliesCount":$count, "detailViewEndpoint":$endpoint
        }}}}"""
        return CommentItemImpl(Gson().fromJson(json, CommentItemWrapper::class.java))
    }

    @Test fun plainCountKeepsRepliesAccessibleWithoutAnAccessibilityLabel() {
        val item = comment("""{"simpleText":"3"}""")
        assertEquals("thread", item.getNestedCommentsKey())
        assertFalse(item.isEmpty())
        assertEquals("3", item.getReplyCount())
        val runs = comment("""{"accessibility":{"accessibilityData":{"label":" "}},"runs":[{"text":"2 replies"}]}""")
        assertEquals("2\u00a0replies", runs.getReplyCount())
    }

    @Test fun prefersTheAccessibilityLabelAndAllowsAnUnlabelledThread() {
        val labelled = comment("""{"simpleText":"5","accessibility":{"accessibilityData":{"label":"5 replies"}}}""")
        assertEquals("5\u00a0replies", labelled.getReplyCount())
        val unlabelled = comment("{}")
        assertFalse(unlabelled.isEmpty())
        assertNull(unlabelled.getReplyCount())
    }

    @Test fun voteOnlyEndpointsAndMissingCursorsDoNotOfferReplies() {
        assertTrue(comment("null").isEmpty())
        assertTrue(comment("""{"simpleText":"0"}""").isEmpty())
        assertTrue(comment("""{"simpleText":"3"}""", "").isEmpty())
    }
}
