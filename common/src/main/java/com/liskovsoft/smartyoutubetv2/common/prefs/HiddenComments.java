package com.liskovsoft.smartyoutubetv2.common.prefs;

import android.content.Context;
import android.text.TextUtils;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.Set;

public final class HiddenComments {
    // Keep the existing per-profile setting when upgrading.
    private static final String KEY = "mobile.v1.hiddenComments";
    private HiddenComments() {}

    public static Set<String> ids(Context context) {
        String saved = AppPrefs.instance(context).getProfileData(KEY);
        return TextUtils.isEmpty(saved) ? new LinkedHashSet<>() :
                new LinkedHashSet<>(Arrays.asList(saved.split("\n")));
    }

    public static boolean hide(Context context, String id) {
        if (TextUtils.isEmpty(id) || id.contains("\n")) return false;
        Set<String> ids = ids(context);
        ids.add(id);
        while (ids.size() > 1000) ids.remove(ids.iterator().next());
        return AppPrefs.instance(context).setProfileData(KEY, TextUtils.join("\n", ids));
    }
}
