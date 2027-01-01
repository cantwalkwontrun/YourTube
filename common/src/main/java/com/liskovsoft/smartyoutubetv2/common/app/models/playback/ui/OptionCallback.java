package com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui;

/** Called after an option is selected or deselected. */
public interface OptionCallback {
    void onSelect(OptionItem optionItem);
}
