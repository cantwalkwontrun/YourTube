package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.content.Context;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import com.liskovsoft.smartyoutubetv2.common.utils.MenuScrollView;

/** Let the list scroll to the top before handing a downward drag to the sheet. */
@android.annotation.SuppressLint("ViewConstructor")
final class PhoneMenuSheet extends MenuScrollView {
    private final Runnable dismiss;
    private final int slop, threshold;
    private float originX, originY, downX, downY, offset;
    private boolean dragging, ignore, closing;
    boolean allowHorizontalControls;

    PhoneMenuSheet(Context context, Runnable dismiss) {
        super(context);
        this.dismiss = dismiss;
        slop = ViewConfiguration.get(context).getScaledTouchSlop();
        threshold = Math.round(48 * getResources().getDisplayMetrics().density);
        setVerticalScrollBarEnabled(false);
        setOverScrollMode(OVER_SCROLL_NEVER);
    }

    @Override public boolean onInterceptTouchEvent(MotionEvent event) {
        // Cancel the row as soon as a swipe leaves tap slop, even if it later
        // returns to the start. Fast gestures may cross slop only on release.
        int action = event.getActionMasked();
        return super.onInterceptTouchEvent(event) || (!ignore
                && (action == MotionEvent.ACTION_MOVE || action == MotionEvent.ACTION_UP)
                && ((!allowHorizontalControls && Math.abs(event.getRawX() - downX) > slop)
                    || Math.abs(event.getRawY() - downY) > slop));
    }

    private void cancelRow(MotionEvent event) {
        MotionEvent cancel = MotionEvent.obtain(event);
        cancel.setAction(MotionEvent.ACTION_CANCEL);
        try { super.dispatchTouchEvent(cancel); }
        finally { cancel.recycle(); }
    }

    @Override public boolean dispatchTouchEvent(MotionEvent event) {
        if (closing) return true;
        View content = getChildAt(0);
        if (content == null) return super.dispatchTouchEvent(event);
        float x = event.getRawX(), y = event.getRawY();
        int action = event.getActionMasked();
        // Android can split a second pointer onto a different action. Cancel
        // the original press and consume the rest of this gesture as a unit.
        if (ignore && action != MotionEvent.ACTION_DOWN) return true;
        if (action == MotionEvent.ACTION_POINTER_DOWN) {
            ignore = true;
            if (dragging) PhoneMotion.settle(content, 0, 140, null);
            else cancelRow(event);
            dragging = false;
            return true;
        }
        float dy = y - originY;
        // A fast swipe can cross touch slop only on UP. Cancel the row before it clicks.
        if ((action == MotionEvent.ACTION_MOVE || action == MotionEvent.ACTION_UP)
                && !dragging && !canScrollVertically(-1)
                && dy > slop && dy > Math.abs(x - originX)) {
            cancelRow(event);
            offset = PhoneMotion.grab(content);
            dragging = true;
        }
        switch (action) {
            case MotionEvent.ACTION_DOWN:
                downX = originX = x;
                downY = originY = y;
                dragging = ignore = false;
                break;
            case MotionEvent.ACTION_MOVE:
                if (dragging) {
                    content.setTranslationY(Math.max(0, offset + dy - slop));
                    return true;
                }
                int remaining = getScrollY();
                super.dispatchTouchEvent(event);
                if (remaining > 0 || y < originY) {
                    // Preserve the direction of the part of the swipe past the top.
                    if (remaining > 0 && getScrollY() == 0 && dy > remaining) {
                        originX += (x - originX) * remaining / dy;
                        originY += remaining;
                    } else {
                        originX = x;
                        originY = y;
                    }
                }
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                if (dragging) {
                    dragging = false;
                    closing = action == MotionEvent.ACTION_UP && dy >= threshold;
                    PhoneMotion.settle(content, closing ? getHeight() : 0, 150, closing ? dismiss : null);
                    return true;
                }
                break;
        }
        // Keep receiving moves even if the gesture starts in the padding of a short menu.
        super.dispatchTouchEvent(event);
        return true;
    }
}
