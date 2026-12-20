package com.liskovsoft.youtubeapi.lounge.models.bind;

import androidx.annotation.NonNull;
import com.liskovsoft.googlecommon.common.converters.FieldNullable;

import com.liskovsoft.googlecommon.common.converters.regexp.RegExp;
import com.liskovsoft.sharedutils.helpers.Helpers;

public class ScreenIdV2 {
    // Validate both fields together in isComplete(). Missing required fields in the
    // generic converter would otherwise dump the raw pairing response to storage.
    @FieldNullable
    @RegExp("\"screenId\"\\s*:\\s*\"([^\"]+)\"")
    private String mScreenId;

    @FieldNullable
    @RegExp("\"screenIdSecret\"\\s*:\\s*\"([^\"]+)\"")
    private String mScreenIdSecret;

    public String getScreenId() {
        return mScreenId;
    }

    public String getScreenIdSecret() {
        return mScreenIdSecret;
    }

    public static ScreenIdV2 fromString(String data) {
        if (data == null) {
            return null;
        }

        String[] split = data.split(",", -1);

        if (split.length != 2) {
            return null;
        }

        ScreenIdV2 result = new ScreenIdV2();
        result.mScreenId = Helpers.parseStr(split, 0);
        result.mScreenIdSecret = Helpers.parseStr(split, 1);

        return result.isComplete() ? result : null;
    }

    private static boolean valid(String part) {
        return part != null && !part.trim().isEmpty() && !"null".equalsIgnoreCase(part.trim())
                && part.indexOf(',') < 0 && part.indexOf('\n') < 0 && part.indexOf('\r') < 0;
    }

    public boolean isComplete() {
        return valid(mScreenId) && valid(mScreenIdSecret);
    }

    // Keep the installed preference format without disclosing credentials in logs.
    public String serialize() {
        return isComplete() ? mScreenId + "," + mScreenIdSecret : null;
    }

    @NonNull
    @Override
    public String toString() {
        return "ScreenIdV2[redacted]";
    }
}
