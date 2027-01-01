package com.liskovsoft.smartyoutubetv2.tv.ui.browse.interfaces;

/** Lets the browse host clear a section or check whether it contains rows. */
public interface Section {
    void clear();
    boolean isEmpty();
}
