package com.liskovsoft.youtubeapi.dearrow

import com.liskovsoft.mediaserviceinterfaces.data.DeArrowData
import com.liskovsoft.youtubeapi.dearrow.data.BrandingList
import com.liskovsoft.googlecommon.common.helpers.RetrofitHelper

internal object DeArrowService {
    private val mDeArrowApi = RetrofitHelper.create(DeArrowApi::class.java)

    @JvmStatic
    fun getData(videoId: String?): DeArrowData? {
        if (videoId == null) {
            return null
        }

        val branding = mDeArrowApi.getBranding(videoId)

        val response = RetrofitHelper.getResponse(branding) ?: return null
        if (response.code() == 404 || response.code() == 204) {
            response.errorBody()?.close()
            return BrandingList(null, null, null, null).forVideo(videoId)
        }
        if (!response.isSuccessful) {
            response.errorBody()?.close()
            return null
        }
        return response.body()?.forVideo(videoId)
    }
}

// Ignore malformed alternatives. A null timestamp produces an unusable image request.
internal fun BrandingList.forVideo(videoId: String): DeArrowData {
    val replacementTitle = titles?.firstNotNullOfOrNull { candidate ->
        candidate?.takeUnless { it.original == true }?.title?.trim()?.trimStart('>')?.trimStart()?.takeIf { it.isNotBlank() }
    }
    val replacementTime = thumbnails?.firstNotNullOfOrNull { candidate ->
        candidate?.takeUnless { it.original == true }?.timestamp?.takeIf { time ->
            time.isFinite() && time >= 0f && (videoDuration == null || videoDuration <= 0f || time < videoDuration)
        }
    }
    return object : DeArrowData {
        override fun getVideoId() = videoId
        override fun getTitle() = replacementTitle
        override fun getThumbnailUrl() = replacementTime?.let {
            "${DeArrowApiHelper.THUMBNAIL_URL}?videoID=$videoId&time=$it"
        }
    }
}
