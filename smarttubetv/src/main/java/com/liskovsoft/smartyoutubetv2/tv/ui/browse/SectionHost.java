package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.content.Context;
import android.graphics.Canvas;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.widget.FrameLayout;

/** Keeps Leanback section selection and adapter callbacks alive without
 * displaying its header, grid or error views, including between activities. */
public final class SectionHost extends FrameLayout {
    public SectionHost(Context context, AttributeSet attrs) { super(context,attrs); }
    @Override protected void dispatchDraw(Canvas canvas) {}
    @Override public boolean dispatchTouchEvent(MotionEvent event) { return false; }
}
