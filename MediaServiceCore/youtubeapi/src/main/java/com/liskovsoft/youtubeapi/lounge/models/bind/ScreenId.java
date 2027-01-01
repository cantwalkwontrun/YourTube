package com.liskovsoft.youtubeapi.lounge.models.bind;

import com.liskovsoft.googlecommon.common.converters.regexp.RegExp;

/** Carries the receiver identity used to establish a Lounge session. */
public class ScreenId {
    @RegExp(".*")
    private String mScreenId;

    public String getScreenId() {
        return mScreenId;
    }
}
