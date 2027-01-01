package com.liskovsoft.smartyoutubetv2.common.app.presenters.interfaces;

/** Receives section focus and long presses independently of card selection. */
public interface SectionPresenter {
    void onSectionFocused(int sectionId);
    void onSectionLongPressed(int sectionId);
}
