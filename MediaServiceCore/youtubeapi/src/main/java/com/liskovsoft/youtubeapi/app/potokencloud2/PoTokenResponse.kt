package com.liskovsoft.youtubeapi.app.potokencloud2

/** Represents the response returned by this token provider. */
internal data class PoTokenResponse(
    val contentBinding: String?,
    val poToken: String?,
    val expiresAt: String?
)
