package com.liskovsoft.youtubeapi.app.potokennp2.visitor.data

/** Maps visitor identity fields from the response. */
internal data class VisitorResult(val responseContext: ResponseContext?) {
    data class ResponseContext(val visitorData: String?)
}
