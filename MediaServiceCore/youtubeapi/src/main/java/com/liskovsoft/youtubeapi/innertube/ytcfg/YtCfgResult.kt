package com.liskovsoft.youtubeapi.innertube.ytcfg

import com.liskovsoft.googlecommon.common.converters.regexp.RegExp

/** Exposes configuration fields read from the page. */
internal class YtCfgResult {
    @RegExp("ytcfg\\.set\\(\\s*(\\{[\\s\\S]*?\\})\\s*\\);")
    var ytCfg: String? = null
}