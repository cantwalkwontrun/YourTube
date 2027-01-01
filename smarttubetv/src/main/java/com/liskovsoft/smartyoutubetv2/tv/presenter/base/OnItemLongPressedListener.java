package com.liskovsoft.smartyoutubetv2.tv.presenter.base;

import androidx.leanback.widget.Presenter;

/** Lets a card route long presses separately from normal selection. */
public interface OnItemLongPressedListener {
    void onItemLongPressed(Presenter.ViewHolder itemViewHolder, Object item);
}
