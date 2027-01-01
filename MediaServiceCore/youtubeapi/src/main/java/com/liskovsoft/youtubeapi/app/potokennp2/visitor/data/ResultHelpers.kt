package com.liskovsoft.youtubeapi.app.potokennp2.visitor.data

/** Reads visitor data from the service result. */
internal fun VisitorResult.getVisitorData(): String? = responseContext?.visitorData