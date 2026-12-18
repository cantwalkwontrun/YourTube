package com.liskovsoft.youtubeapi.common.models.impl.mediagroup

import com.liskovsoft.mediaserviceinterfaces.data.MediaGroup
import com.liskovsoft.youtubeapi.common.helpers.AppClient
import com.liskovsoft.youtubeapi.service.internal.MediaServiceData

internal class MediaGroupOptions private constructor(val removeShorts: Boolean = false,
                                      val removeLive: Boolean = false,
                                      val removeUpcoming: Boolean = false,
                                      val removeMixes: Boolean = false,
                                      val groupType: Int,
                                      val enableLegacyUI: Boolean = false) {
    val clientTV by lazy { if (enableLegacyUI) AppClient.TV_LEGACY else AppClient.TV }

    companion object {
        fun create(groupType: Int, channelId: String? = null): MediaGroupOptions {
            val data = MediaServiceData.instance()
            // Older profiles can carry per-section hide flags. Only Home consumes feed exclusions.
            val home = groupType == MediaGroup.TYPE_HOME
            val removeShorts = home && data.isContentHidden(MediaServiceData.CONTENT_SHORTS_HOME)
            val removeLive = false
            val removeUpcoming = home && data.isContentHidden(MediaServiceData.CONTENT_UPCOMING_HOME)
            val removeMixes = home && data.isContentHidden(MediaServiceData.CONTENT_MIXES)
            // NOTE: The modern grid ui contains shorts on a separate row
            // NOTE: The legacy ui subscriptions is out of order and cannot be fixed
            val isBrowseSection = groupType != MediaGroup.TYPE_SUGGESTIONS // legacy suggestions ui doesn't have chapters
            val enableLegacyUI = data.isLegacyUIEnabled && isBrowseSection

            return MediaGroupOptions(
                removeShorts,
                removeLive,
                removeUpcoming,
                removeMixes,
                groupType,
                enableLegacyUI
            )
        }
    }
}