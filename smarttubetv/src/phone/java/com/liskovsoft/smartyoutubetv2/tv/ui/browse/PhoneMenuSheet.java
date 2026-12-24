package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.content.Context;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.widget.ScrollView;

/** Let the list scroll to the top before handing a downward drag to the sheet. */
@android.annotation.SuppressLint("ViewConstructor")
final class PhoneMenuSheet extends ScrollView {
    private final Runnable dismiss;
    private final int slop, threshold;
    private float originX, originY, downY, offset;
    private boolean dragging, ignore, closing;

    PhoneMenuSheet(Context context, Runnable dismiss) {
        super(context);
        this.dismiss = dismiss;
        slop = ViewConfiguration.get(context).getScaledTouchSlop();
        threshold = Math.round(48 * getResources().getDisplayMetrics().density);
        setOverScrollMode(OVER_SCROLL_NEVER);
    }

    @Override public boolean onInterceptTouchEvent(MotionEvent event) {
        // Cancel a pending row click if the swipe first crosses slop on release.
        // Once ScrollView owns a drag, UP goes straight to its fling handler.
        return super.onInterceptTouchEvent(event) || (event.getActionMasked() == MotionEvent.ACTION_UP
                && !ignore && Math.abs(event.getRawY() - downY) > slop);
    }

    @Override public boolean dispatchTouchEvent(MotionEvent event) {
        if (closing) return true;
        View content = getChildAt(0);
        if (content == null) return super.dispatchTouchEvent(event);
        float x = event.getRawX(), y = event.getRawY();
        int action = event.getActionMasked();
        float dy = y - originY;
        // A fast swipe can cross touch slop only on UP. Cancel the row before it clicks.
        if ((action == MotionEvent.ACTION_MOVE || action == MotionEvent.ACTION_UP)
                && !ignore && !dragging && !canScrollVertically(-1)
                && dy > slop && dy > Math.abs(x - originX)) {
            MotionEvent cancel = MotionEvent.obtain(event);
            cancel.setAction(MotionEvent.ACTION_CANCEL);
            super.dispatchTouchEvent(cancel);
            cancel.recycle();
            offset = PhoneMotion.grab(content);
            dragging = true;
        }
        switch (action) {
            case MotionEvent.ACTION_DOWN:
                originX = x;
                downY = originY = y;
                dragging = ignore = false;
                break;
            case MotionEvent.ACTION_POINTER_DOWN:
                ignore = true;
                if (dragging) PhoneMotion.settle(content, 0, 140, null);
                break;
            case MotionEvent.ACTION_MOVE:
                if (ignore) break;
                if (dragging) {
                    content.setTranslationY(Math.max(0, offset + dy - slop));
                    return true;
                }
                boolean scrolled = canScrollVertically(-1);
                super.dispatchTouchEvent(event);
                if (scrolled || y < originY) {
                    originX = x;
                    originY = y;
                }
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                if (dragging) {
                    dragging = false;
                    if (!ignore) {
                        closing = event.getActionMasked() == MotionEvent.ACTION_UP && y - originY >= threshold;
                        PhoneMotion.settle(content, closing ? getHeight() : 0, 150, closing ? dismiss : null);
                    }
                    return true;
                }
                break;
        }
        // Keep receiving moves even if the gesture starts in the padding of a short menu.
        super.dispatchTouchEvent(event);
        return true;
    }
}
