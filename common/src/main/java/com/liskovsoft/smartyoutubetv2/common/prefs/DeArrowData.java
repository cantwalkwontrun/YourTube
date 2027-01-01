package com.liskovsoft.smartyoutubetv2.common.prefs;

import android.content.Context;

import com.liskovsoft.smartyoutubetv2.common.prefs.common.DataSaverBase;

/** Stores preferences for replacement titles and thumbnails. */
public class DeArrowData extends DataSaverBase {
    private static DeArrowData sInstance;
    private final Context app;

    private DeArrowData(Context context) {
        super(context, true);
        app = context.getApplicationContext();
    }

    public static DeArrowData instance(Context context) {
        if (sInstance == null) {
            sInstance = new DeArrowData(context);
        }

        return sInstance;
    }

    public boolean isDeArrowEnabled() {
        return getBoolean(3, true) && (isReplaceTitlesEnabled() || isReplaceThumbnailsEnabled());
    }

    public void setDeArrowEnabled(boolean enable) {
        if (enable && !getBoolean(1) && !getBoolean(2)) {
            setBoolean(1,true);
            setBoolean(2,true);
        }
        if (enable && isReplaceTitlesEnabled()) clearOriginalLanguage();
        setBoolean(3, enable);
    }

    private void clearOriginalLanguage() {
        MainUIData main = MainUIData.instance(app);
        if (main.isUnlocalizedTitlesEnabled()) main.setUnlocalizedTitlesEnabled(false);
    }

    public boolean isReplaceTitlesEnabled() {
        return getBoolean(1);
    }

    public void setReplaceTitlesEnabled(boolean enable) {
        if (enable) {
            clearOriginalLanguage();
            setBoolean(3,true);
        }
        setBoolean(1, enable);
    }

    public boolean isReplaceThumbnailsEnabled() {
        return getBoolean(2);
    }

    public void setReplaceThumbnailsEnabled(boolean replace) {
        if (replace) {
            if (isReplaceTitlesEnabled()) clearOriginalLanguage();
            setBoolean(3,true);
        }
        setBoolean(2, replace);
    }
}
