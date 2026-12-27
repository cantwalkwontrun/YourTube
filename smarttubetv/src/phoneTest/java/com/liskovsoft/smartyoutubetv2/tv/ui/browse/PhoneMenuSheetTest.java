package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Activity;
import android.app.Application;
import org.robolectric.shadows.ShadowValueAnimator;
import android.view.MotionEvent;
import android.view.View;
import android.widget.LinearLayout;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28,application=Application.class,qualifiers="w360dp-h740dp-port-mdpi")
public class PhoneMenuSheetTest {
    private PhoneMenuSheet sheet;
    private LinearLayout list;
    private int clicks, dismissals;
    private long time;

    private void layout(int count) {
        Activity host = Robolectric.buildActivity(Activity.class).setup().get();
        ShadowValueAnimator.setDurationScale(0f);
        sheet = new PhoneMenuSheet(host, () -> dismissals++);
        list = new LinearLayout(host);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(12, 16, 12, 16);
        for (int i = 0; i < count; i++) {
            View item = new View(host);
            item.setOnClickListener(v -> clicks++);
            list.addView(item, -1, 64);
        }
        sheet.addView(list);
        host.setContentView(sheet);
        sheet.measure(View.MeasureSpec.makeMeasureSpec(360, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(300, View.MeasureSpec.AT_MOST));
        sheet.layout(0, 0, 360, sheet.getMeasuredHeight());
    }

    private void send(int action, int y) {
        send(action, 160, y);
    }

    private void send(int action, int x, int y) {
        MotionEvent event = MotionEvent.obtain(0, time += 20, action, x, y, 0);
        sheet.dispatchTouchEvent(event);
        event.recycle();
    }

    @Test public void horizontalSwipeInsideOneRowCancelsTheActionAndLeavesSheetOpen() {
        layout(4);
        send(MotionEvent.ACTION_DOWN, 70, 40);
        send(MotionEvent.ACTION_MOVE, 180, 40);
        send(MotionEvent.ACTION_UP, 270, 40);
        send(MotionEvent.ACTION_DOWN, 270, 40);
        send(MotionEvent.ACTION_UP, 70, 40);
        send(MotionEvent.ACTION_DOWN, 70, 40);
        send(MotionEvent.ACTION_MOVE, 180, 40);
        send(MotionEvent.ACTION_UP, 70, 40);
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
        assertEquals(0, clicks);
        assertEquals(0, dismissals);
        assertEquals(0f, list.getTranslationY(), 0f);

        send(MotionEvent.ACTION_DOWN, 70, 40);
        send(MotionEvent.ACTION_UP, 72, 41);
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
        assertEquals(1, clicks);
    }

    private void secondPointer(View target, int action) {
        MotionEvent.PointerProperties[] ids = new MotionEvent.PointerProperties[2];
        MotionEvent.PointerCoords[] coords = new MotionEvent.PointerCoords[2];
        for (int i = 0; i < 2; i++) {
            ids[i] = new MotionEvent.PointerProperties();
            ids[i].id = i;
            coords[i] = new MotionEvent.PointerCoords();
            coords[i].x = 160;
            coords[i].y = 40 + i * 64;
        }
        MotionEvent event = MotionEvent.obtain(0, time += 20,
                action | (1 << MotionEvent.ACTION_POINTER_INDEX_SHIFT), 2, ids, coords,
                0, 0, 1f, 1f, 0, 0, android.view.InputDevice.SOURCE_TOUCHSCREEN, 0);
        try { target.dispatchTouchEvent(event); }
        finally { event.recycle(); }
    }

    @Test public void secondFingerCancelsBothMenuActionsUntilFreshTap() {
        layout(4);
        send(MotionEvent.ACTION_DOWN, 40);
        secondPointer(sheet, MotionEvent.ACTION_POINTER_DOWN);
        secondPointer(sheet, MotionEvent.ACTION_POINTER_UP);
        send(MotionEvent.ACTION_UP, 40);
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
        assertEquals(0, clicks);
        assertEquals(0, dismissals);
        send(MotionEvent.ACTION_DOWN, 40);
        send(MotionEvent.ACTION_UP, 40);
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
        assertEquals(1, clicks);
    }

    @Test public void dragFromActionCancelsItsClick() {
        layout(4);
        send(MotionEvent.ACTION_DOWN, 180);
        send(MotionEvent.ACTION_MOVE, 260);
        assertTrue(list.getTranslationY() > 0);
        send(MotionEvent.ACTION_UP, 260);
        assertEquals(1, dismissals);
        assertEquals(0, clicks);
    }

    @Test public void paddingAlsoDrags() {
        layout(2);
        send(MotionEvent.ACTION_DOWN, 5);
        send(MotionEvent.ACTION_MOVE, 80);
        send(MotionEvent.ACTION_UP, 80);
        assertEquals(1, dismissals);
    }

    @Test public void shortAndCancelledDragsReturnAndTapStillWorks() {
        layout(3);
        send(MotionEvent.ACTION_DOWN, 40);
        send(MotionEvent.ACTION_MOVE, 66);
        send(MotionEvent.ACTION_UP, 66);
        assertEquals(0f, list.getTranslationY(), 0f);
        send(MotionEvent.ACTION_DOWN, 40);
        send(MotionEvent.ACTION_MOVE, 140);
        send(MotionEvent.ACTION_CANCEL, 140);
        assertEquals(0f, list.getTranslationY(), 0f);
        assertEquals(0, dismissals);
        assertEquals(0, clicks);
        send(MotionEvent.ACTION_DOWN, 40);
        send(MotionEvent.ACTION_UP, 40);
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
        assertEquals(1, clicks);
    }

    @Test public void upwardScrollDoesNotDismissTheSheet(){
        layout(16);
        send(MotionEvent.ACTION_DOWN,150);
        send(MotionEvent.ACTION_MOVE,110);
        send(MotionEvent.ACTION_MOVE,20);
        send(MotionEvent.ACTION_UP,20);
        assertEquals(0,dismissals);
        assertEquals(0,clicks);
    }

    @Test public void swipePaysForRemainingScrollThenDismissesOnRelease(){
        layout(16);
        sheet.scrollTo(0,20);
        send(MotionEvent.ACTION_DOWN,30);
        send(MotionEvent.ACTION_MOVE,60);
        send(MotionEvent.ACTION_MOVE,180);
        send(MotionEvent.ACTION_UP,180);
        assertEquals(1,dismissals);
        assertEquals(0,clicks);
    }

    @Test public void longMenuScrollsBeforeDragTakesOver() {
        layout(16);
        sheet.scrollTo(0, 120);
        send(MotionEvent.ACTION_DOWN, 30);
        send(MotionEvent.ACTION_MOVE, 60);
        send(MotionEvent.ACTION_MOVE, 130);
        assertTrue(sheet.getScrollY() < 120);
        assertEquals(0f, list.getTranslationY(), 0f);
        send(MotionEvent.ACTION_MOVE, 205);
        assertEquals(0, sheet.getScrollY());
        send(MotionEvent.ACTION_MOVE, 285);
        send(MotionEvent.ACTION_UP, 285);
        assertEquals(1, dismissals);
        assertEquals(0, clicks);
    }

    @Test public void swipeCrossingSlopOnlyOnReleaseCancelsRow() {
        layout(4);
        send(MotionEvent.ACTION_DOWN, 40);
        send(MotionEvent.ACTION_MOVE, 42);
        send(MotionEvent.ACTION_UP, 130);
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
        assertEquals(0, clicks);
        assertEquals(1, dismissals);
    }

    @Test public void swipeWithoutIntermediateMoveCancelsRow() {
        layout(4);
        send(MotionEvent.ACTION_DOWN, 40);
        send(MotionEvent.ACTION_UP, 130);
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
        assertEquals(0, clicks);
        assertEquals(1, dismissals);
    }

    @Test public void upwardFlickWithoutMoveDoesNotChooseAction() {
        layout(16);
        send(MotionEvent.ACTION_DOWN, 62);
        send(MotionEvent.ACTION_UP, 30);
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
        assertEquals(0, clicks);
        assertEquals(0, dismissals);
    }

    @Test public void scrolledMenuIgnoresDownwardFlickButAcceptsTap() {
        layout(16);
        sheet.scrollTo(0, 128);
        send(MotionEvent.ACTION_DOWN, 34);
        send(MotionEvent.ACTION_UP, 66);
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
        assertEquals(0, clicks);
        assertEquals(0, dismissals);
        send(MotionEvent.ACTION_DOWN, 34);
        send(MotionEvent.ACTION_UP, 36);
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
        assertEquals(1, clicks);
    }

    @Test public void releaseBelowThresholdButAboveSlopDoesNotChooseAction() {
        layout(4);
        send(MotionEvent.ACTION_DOWN, 40);
        send(MotionEvent.ACTION_UP, 69);
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
        assertEquals(0, clicks);
        assertEquals(0, dismissals);
    }

    @Test public void touchingGripAndHeaderTogetherCancelsTheSharedDrag() {
        layout(4);
        list.setMotionEventSplittingEnabled(true);
        View.OnTouchListener drag = PhoneMotion.dragSheet(list, 48, 140, () -> dismissals++);
        list.getChildAt(0).setOnTouchListener(drag);
        list.getChildAt(1).setOnTouchListener(drag);
        MotionEvent down = MotionEvent.obtain(0, time += 20, MotionEvent.ACTION_DOWN, 160, 40, 0);
        try { list.dispatchTouchEvent(down); }
        finally { down.recycle(); }
        secondPointer(list, MotionEvent.ACTION_POINTER_DOWN);
        secondPointer(list, MotionEvent.ACTION_POINTER_UP);
        MotionEvent up = MotionEvent.obtain(0, time += 20, MotionEvent.ACTION_UP, 160, 180, 0);
        try { list.dispatchTouchEvent(up); }
        finally { up.recycle(); }
        assertEquals(0, dismissals);
        assertEquals(0, clicks);
        assertEquals(0f, list.getTranslationY(), 0f);
    }

    @Test public void switchingFingersOnHeaderDoesNotDismiss() {
        layout(4);
        View handle = list.getChildAt(0);
        handle.setOnTouchListener(PhoneMotion.dragSheet(list, 48, 140, () -> dismissals++));
        MotionEvent down = MotionEvent.obtain(0, time += 20, MotionEvent.ACTION_DOWN, 160, 40, 0);
        handle.dispatchTouchEvent(down);
        down.recycle();
        secondPointer(handle, MotionEvent.ACTION_POINTER_DOWN);
        MotionEvent up = MotionEvent.obtain(0, time += 20, MotionEvent.ACTION_UP, 160, 104, 0);
        handle.dispatchTouchEvent(up);
        up.recycle();
        assertEquals(0, dismissals);
        assertEquals(0, clicks);
        assertEquals(0f, list.getTranslationY(), 0f);
    }

    @Test public void headerDragUsesReleasePosition() {
        layout(4);
        View handle = list.getChildAt(0);
        View.OnTouchListener drag = PhoneMotion.dragSheet(list, 48, 140, () -> dismissals++);
        int[] actions = { MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE, MotionEvent.ACTION_UP };
        for (int[] trace : new int[][] { {40, 110, 65}, {40, 70, 110} }) {
            for (int i = 0; i < actions.length; i++) {
                MotionEvent e = MotionEvent.obtain(0, time += 20, actions[i], 100, trace[i], 0);
                drag.onTouch(handle, e);
                e.recycle();
            }
            assertEquals(trace[2] == 65 ? 0 : 1, dismissals);
        }
    }
}
