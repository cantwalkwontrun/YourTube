package com.liskovsoft.smartyoutubetv2.tv.presenter;

import androidx.leanback.widget.ListRowPresenter;
import com.liskovsoft.smartyoutubetv2.tv.util.ViewUtil;

/** Configures focus zoom, dimming and selection effects for Leanback rows. */
public class CustomListRowPresenter extends ListRowPresenter {
    public CustomListRowPresenter(android.content.Context context) {
        super(ViewUtil.focusZoomFactor(context), ViewUtil.FOCUS_DIMMER_ENABLED);
        setSelectEffectEnabled(ViewUtil.ROW_SELECT_EFFECT_ENABLED);
    }
}
