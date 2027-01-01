package com.liskovsoft.youtubeapi.innertube.models

import com.liskovsoft.youtubeapi.common.models.gen.ResponseContext

/** Maps the configuration returned by the client configuration request. */
internal data class InnertubeConfigResult(
    val responseContext: ResponseContext?,
    val configData: String?
)
