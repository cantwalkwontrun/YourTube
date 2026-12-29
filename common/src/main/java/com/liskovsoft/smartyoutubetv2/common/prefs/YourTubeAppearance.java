package com.liskovsoft.smartyoutubetv2.common.prefs;

import android.content.Context;
import android.util.DisplayMetrics;
import org.json.JSONException;
import org.json.JSONObject;

/** Only the small, immutable set of display preferences is kept for repeated view creation. */
public final class YourTubeAppearance {
    public static final int FOCUS_FILL = 0xff666666;
    public static final int PRESS_FILL = 0xff5c5c5c;
    public static final int PRESS_OVERLAY = 0x47ffffff;
    public static final int FOCUSED_PRESS_FILL = 0xff383838;
    public static final String KEY = "yourtube_home_v1";
    public static final int KEEP_PLAYING=0, PAUSE_ON_HOME=1, PAUSE_ON_SAVER=2;
    public final int layout, text, homePlayback;
    public final boolean reduceMotion, highContrast,showDate;

    YourTubeAppearance(String json) {
        JSONObject data = null;
        try {
            if (json != null) data = new JSONObject(json);
        } catch (JSONException ignored) {
            // Malformed imports use the same defaults as a clean install.
        }
        if (data == null) data = new JSONObject();
        int mode=data.optInt("homePlayback",KEEP_PLAYING);
        homePlayback=mode>=KEEP_PLAYING && mode<=PAUSE_ON_SAVER?mode:KEEP_PLAYING;
        layout = bounded(data.optInt("layout", 0), 0);
        text = bounded(data.optInt("text", 1), 1);
        showDate=data.optBoolean("showDate",true);
        reduceMotion = data.optBoolean("reduceMotion", false);
        highContrast = data.optBoolean("highContrast", false);
    }

    private static int bounded(int n, int fallback) {
        return n < 0 || n > 3 ? fallback : n;
    }

    public static YourTubeAppearance get(Context context) {
        return AppPrefs.instance(context).appearance();
    }

    public static float font(int text) {
        switch (text) {
            case 0: return .85f;
            case 2: return 1.15f;
            case 3: return 1.3f;
            default: return 1f;
        }
    }

    public static float factor(Context host, int layout) {
        DisplayMetrics m = host.getResources().getDisplayMetrics();
        float base = Math.min(m.widthPixels / 1280f, m.heightPixels / 720f);
        if (layout == 1) return base * .9f;
        if (layout == 3) return base * 1.08f;
        boolean small = m.widthPixels <= 1280 || host.getResources().getConfiguration().screenWidthDp < 960;
        return layout == 0 && small ? base * .94f : base;
    }
}
