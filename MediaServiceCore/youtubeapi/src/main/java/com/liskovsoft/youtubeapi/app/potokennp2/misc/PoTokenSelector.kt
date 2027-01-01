package com.liskovsoft.youtubeapi.app.potokennp2.misc

import com.liskovsoft.youtubeapi.app.potokennp2.core.PoTokenGenerator
import com.liskovsoft.youtubeapi.app.potokennp2.generators.PoTokenWebView4

/** Supplies the WebView factory used by the playback client. */
internal fun selectFactory(): PoTokenGenerator.Factory = PoTokenWebView4