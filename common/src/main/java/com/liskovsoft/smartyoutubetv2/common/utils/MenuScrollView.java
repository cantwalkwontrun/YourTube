package com.liskovsoft.smartyoutubetv2.common.utils;

import android.content.Context;
import android.widget.ScrollView;

/** Show the row press immediately. ScrollView still cancels it when a drag takes over. */
@android.annotation.SuppressLint("ViewConstructor")
public class MenuScrollView extends ScrollView {
    public MenuScrollView(Context context) {
        super(context);
    }

    @Override public boolean shouldDelayChildPressedState() {
        return false;
    }
}
