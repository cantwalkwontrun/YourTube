package com.liskovsoft.smartyoutubetv2.common.app.views;

import android.content.Intent;

/** Supplies the launch intent for startup routing. */
public interface SplashView {
    Intent getNewIntent();
    void finishView();
}
