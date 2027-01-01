package com.liskovsoft.googlecommon.common.api

import com.liskovsoft.googlecommon.common.converters.regexp.RegExp

/** Exposes the response body as file content. */
internal class FileContent {
    @RegExp("[\\w\\W]*")
    private val mContent: String? = null

    val content: String?
        get() = mContent
}
