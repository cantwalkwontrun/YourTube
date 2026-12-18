package com.liskovsoft.youtubeapi.common.models

import com.liskovsoft.youtubeapi.common.models.gen.ItemWrapper
import com.liskovsoft.mediaserviceinterfaces.data.MediaItem
import com.liskovsoft.youtubeapi.common.models.gen.LockupItem

import com.liskovsoft.youtubeapi.common.models.gen.LockupItem.ContentImage
import com.liskovsoft.youtubeapi.common.models.gen.LockupItem.ContentImage.ThumbnailViewModel
import com.liskovsoft.youtubeapi.common.models.gen.LockupItem.ContentImage.ThumbnailViewModel.Overlay
import com.liskovsoft.youtubeapi.common.models.gen.LockupItem.ContentImage.ThumbnailViewModel.Overlay.ThumbnailBadge
import com.liskovsoft.youtubeapi.common.models.impl.mediaitem.WrapperMediaItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Test

class LockupVideoDurationParserTest {
    private fun badge(text: String?, style: String? = null) = ThumbnailBadge(ThumbnailBadge.ThumbnailBadgeViewModel(text, style))

    private fun cardWithClock(status: String? = null, type: String = "LOCKUP_CONTENT_TYPE_VIDEO"): MediaItem {
        val first = Overlay.ThumbnailOverlayBadgeViewModel(listOf(badge("HD")))
        val second = Overlay.ThumbnailBottomOverlayViewModel(null, listOf(null, badge(null, status), badge("10:01")))
        val thumbnail = ThumbnailViewModel(null, listOf(Overlay(first, second)))
        val card = LockupItem(ContentImage(thumbnail, null), null, null, "video", type)
        return WrapperMediaItem(ItemWrapper(lockupViewModel = card))
    }

    @Test fun broadcastStatusCannotBeMaskedByQualityOrClock() {
        for (style in listOf("LIVE", "THUMBNAIL_OVERLAY_BADGE_STYLE_LIVE")) {
            val video = cardWithClock(style)
            assertTrue(video.isLive())
            assertFalse(video.isUpcoming())
            assertEquals(601_000L, video.getDurationMs())
        }
        for (style in listOf("UPCOMING", "THUMBNAIL_OVERLAY_BADGE_STYLE_UPCOMING")) {
            val video = cardWithClock(style)
            assertTrue(video.isUpcoming())
            assertFalse(video.isLive())
        }
    }

    @Test fun collectionWithClockRemainsAPlaylist() {
        assertEquals(MediaItem.TYPE_PLAYLIST, cardWithClock(type = "LOCKUP_CONTENT_TYPE_PLAYLIST").getType())
        val upload = cardWithClock()
        assertFalse(upload.isLive())
        assertFalse(upload.isUpcoming())
        assertFalse(upload.getType() == MediaItem.TYPE_PLAYLIST)
    }

    @Test fun clockCanFollowQualityAndEmptyOverlays() {
        val quality = Overlay.ThumbnailOverlayBadgeViewModel(listOf(badge("HD")))
        val duration = Overlay.ThumbnailBottomOverlayViewModel(null, listOf(badge("4K"), badge("10:01")))
        val thumbnail = ThumbnailViewModel(null, listOf(null, Overlay(quality, null), Overlay(null, duration)))
        val card = LockupItem(ContentImage(thumbnail, null), null, null, "video", "VIDEO")
        val video = WrapperMediaItem(ItemWrapper(lockupViewModel = card))
        assertEquals(601_000L, video.getDurationMs())
    }
}
