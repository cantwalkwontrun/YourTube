package com.liskovsoft.smartyoutubetv2.common.app.views;

/** Receives browser navigation requests from the presenter. */
public interface WebBrowserView {
    void loadUrl(String url);
}
