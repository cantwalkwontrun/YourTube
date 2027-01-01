package com.liskovsoft.youtubeapi.app.potoken

/** Configuration used by the playback token service. */
internal data class BotGuardConfig(val api: PoTokenApi, val identifier: String, val requestKey: String)