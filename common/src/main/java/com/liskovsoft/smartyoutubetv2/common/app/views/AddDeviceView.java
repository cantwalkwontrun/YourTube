package com.liskovsoft.smartyoutubetv2.common.app.views;

/** Displays a device code and exposes a command for closing the screen. */
public interface AddDeviceView {
    void showCode(String userCode);
    void close();
}
