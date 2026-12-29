package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Activity;
import android.app.Application;
import android.app.Dialog;
import android.graphics.Rect;
import android.os.Looper;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import com.liskovsoft.smartyoutubetv2.common.utils.YourTubeDialog;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowValueAnimator;
import org.robolectric.util.ReflectionHelpers;

import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28,application=Application.class,qualifiers="w360dp-h740dp-port-mdpi")
public class PlaylistSheetTest {
    private Activity host;
    private YourTubeDialog dialog;
    private LinearLayout sheet,rows;
    private int saves,cancels;
    private long time;

    @Before public void setup() {
        host=Robolectric.buildActivity(Activity.class).setup().get();
        ShadowValueAnimator.setDurationScale(0f);
    }

    @After public void close() {
        if(dialog!=null) dialog.dismiss();
    }

    private void picker(int count) {
        rows=new LinearLayout(host);
        rows.setOrientation(LinearLayout.VERTICAL);
        for(int i=0;i<count;i++) {
            CheckBox row=new CheckBox(host);
            row.setText("Playlist "+i);
            rows.addView(row,-1,52);
        }
        dialog=new YourTubeDialog.Builder(host).setPlaylistSheet().setTitle("Save to playlist")
                .setView(rows).setNeutralButton("New playlist",null)
                .setPositiveButton("Done",(d,which)->saves++).setBackAction(()->cancels++).show();
        layout(360,340);
    }

    private void layout(int width,int height) {
        sheet=ReflectionHelpers.getField(dialog,"sheet");
        sheet.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(height,View.MeasureSpec.AT_MOST));
        sheet.layout(0,0,width,sheet.getMeasuredHeight());
    }

    private Rect bounds(View view) {
        Rect rect=new Rect();
        view.getDrawingRect(rect);
        sheet.offsetDescendantRectToMyCoords(view,rect);
        return rect;
    }

    private void send(int action,int x,int y) {
        MotionEvent event=MotionEvent.obtain(0,time+=20,action,x,y,0);
        try {sheet.dispatchTouchEvent(event);}
        finally {event.recycle();}
    }

    private void idle() {Shadows.shadowOf(Looper.getMainLooper()).idle();}

    @Test public void compactPickerKeepsTheRealButtonsAndAdaptsItsHeader() {
        picker(2);
        Button add=dialog.getButton(Dialog.BUTTON_NEUTRAL),done=dialog.getButton(Dialog.BUTTON_POSITIVE);
        LinearLayout header=(LinearLayout)add.getParent();
        TextView title=(TextView)header.getChildAt(0);
        assertEquals("Save to playlist",title.getText().toString());
        assertNull(title.getCompoundDrawables()[0]);
        assertEquals("+ New playlist",add.getText().toString());
        assertSame(add,dialog.findViewById(android.R.id.button3));
        assertSame(done,dialog.findViewById(android.R.id.button1));
        assertEquals(LinearLayout.HORIZONTAL,header.getOrientation());
        assertTrue(add.getHeight()>=48 && done.getHeight()>=48);
        assertEquals(sheet.getWidth()-sheet.getPaddingLeft()-sheet.getPaddingRight(),done.getWidth());
        assertTrue(sheet.getHeight()<340);
        layout(168,440);
        assertEquals(LinearLayout.VERTICAL,header.getOrientation());
        assertTrue(bounds(title).bottom<=bounds(add).top);
        layout(360,340);
        assertEquals(LinearLayout.HORIZONTAL,header.getOrientation());
        CheckBox row=(CheckBox)rows.getChildAt(0);
        add.setOnClickListener(v->row.setChecked(true));
        add.performClick();
        assertTrue(dialog.isShowing());
        assertTrue(row.isChecked());
        done.performClick();
        done.performClick();
        assertFalse(dialog.isShowing());
        assertEquals(1,saves);
    }

    @Test public void unrequestedDialogWithSameTitleKeepsItsBrandAndButtons() {
        dialog=new YourTubeDialog.Builder(host).setTitle("Save to playlist")
                .setNeutralButton("New playlist",null).show();
        layout(360,640);
        assertEquals("YourTube",((TextView)sheet.getChildAt(0)).getText().toString());
        assertEquals("New playlist",dialog.getButton(Dialog.BUTTON_NEUTRAL).getText().toString());
    }

    @Test public void editorSurvivesImeResizeAndProtectsTextSelectionAtLargeFont() {
        float scale=host.getResources().getConfiguration().fontScale;
        try {
            host.getResources().getConfiguration().fontScale=2f;
            EditText name=new EditText(host);
            name.setSingleLine();
            name.setText("My playlist");
            dialog=new YourTubeDialog.Builder(host).setPlaylistSheet().setTitle("New private playlist")
                    .setView(name).setNegativeButton("Cancel",null).setPositiveButton("Create",null).show();
            layout(320,680);
            assertEquals(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE,
                    dialog.getWindow().getAttributes().softInputMode & WindowManager.LayoutParams.SOFT_INPUT_MASK_ADJUST);
            Button cancel=dialog.getButton(Dialog.BUTTON_NEGATIVE),create=dialog.getButton(Dialog.BUTTON_POSITIVE);
            assertEquals(LinearLayout.VERTICAL,((LinearLayout)cancel.getParent()).getOrientation());
            Rect hit=bounds(name);
            send(MotionEvent.ACTION_DOWN,hit.centerX(),hit.centerY());
            send(MotionEvent.ACTION_MOVE,hit.centerX(),hit.centerY()+100);
            send(MotionEvent.ACTION_UP,hit.centerX(),hit.centerY()+100);
            assertTrue(dialog.isShowing());
            ViewGroup body=(ViewGroup)name.getParent();
            ScrollView scroll=(ScrollView)body.getParent();
            layout(260,162);
            assertSame(body,name.getParent());
            assertEquals("My playlist",name.getText().toString());
            assertTrue(scroll.canScrollVertically(1));
            scroll.scrollTo(0,10000);
            assertTrue(bounds(create).bottom<=scroll.getBottom());
            assertTrue(bounds(create).top>=scroll.getTop());
            layout(320,680);
            assertSame(cancel,dialog.getButton(Dialog.BUTTON_NEGATIVE));
            create.setOnClickListener(v->name.setError("Enter a playlist name"));
            create.performClick();
            assertTrue(dialog.isShowing());
            cancel.performClick();
            assertFalse(dialog.isShowing());
        } finally {
            host.getResources().getConfiguration().fontScale=scale;
        }
    }

    @Test public void dragDismissesFromGripHeadingCheckboxOrFooterWithoutClicking() {
        for(int index=0;index<4;index++) {
            picker(3);
            CheckBox row=(CheckBox)rows.getChildAt(0);
            Button add=dialog.getButton(Dialog.BUTTON_NEUTRAL),done=dialog.getButton(Dialog.BUTTON_POSITIVE);
            View[] surfaces={sheet.getChildAt(0),add,row,done};
            Rect target=bounds(surfaces[index]);
            int x=target.centerX(),y=target.centerY();
            send(MotionEvent.ACTION_DOWN,x,y);
            if(index!=2) send(MotionEvent.ACTION_MOVE,x,y+32);
            send(MotionEvent.ACTION_UP,x,y+80);
            idle();
            assertFalse(dialog.isShowing());
            assertFalse(row.isChecked());
            assertEquals(index+1,cancels);
            assertEquals(0,saves);
        }
    }

    @Test public void cancelledShortOrSidewaysDragsNeverToggleTheRowAndTheNextTapWorks() {
        picker(4);
        CheckBox row=(CheckBox)rows.getChildAt(0);
        int y=bounds(row).centerY();
        send(MotionEvent.ACTION_DOWN,60,y);
        send(MotionEvent.ACTION_MOVE,60,y+90);
        send(MotionEvent.ACTION_CANCEL,60,y+90);
        send(MotionEvent.ACTION_DOWN,60,y);
        send(MotionEvent.ACTION_UP,60,y+22);
        send(MotionEvent.ACTION_DOWN,60,y);
        send(MotionEvent.ACTION_MOVE,220,y);
        send(MotionEvent.ACTION_UP,60,y);
        idle();
        assertTrue(dialog.isShowing());
        assertFalse(row.isChecked());
        assertEquals(0f,sheet.getTranslationY(),0f);
        y=bounds(row).centerY();
        send(MotionEvent.ACTION_DOWN,60,y);
        send(MotionEvent.ACTION_UP,60,y);
        idle();
        assertTrue(row.isChecked());
    }

    @Test public void pendingRenameBlocksCancelEvenIfTheDragStartedWhileIdle() {
        dialog=new YourTubeDialog.Builder(host).setPlaylistSheet().setTitle("Rename playlist")
                .setView(new EditText(host)).setNegativeButton("Cancel",null)
                .setPositiveButton("Rename",null).setBackAction(()->cancels++).show();
        layout(360,340);
        Button cancel=dialog.getButton(Dialog.BUTTON_NEGATIVE);
        send(MotionEvent.ACTION_DOWN,160,12);
        send(MotionEvent.ACTION_MOVE,160,48);
        dialog.setCancelable(false);
        send(MotionEvent.ACTION_UP,160,106);
        assertFalse(cancel.performClick());
        send(MotionEvent.ACTION_DOWN,160,12);
        send(MotionEvent.ACTION_MOVE,160,102);
        send(MotionEvent.ACTION_UP,160,102);
        dialog.onBackPressed();
        idle();
        assertTrue(dialog.isShowing());
        assertEquals(0,cancels);
        assertEquals(0f,sheet.getTranslationY(),0f);
        dialog.setCancelable(true);
        send(MotionEvent.ACTION_DOWN,160,12);
        send(MotionEvent.ACTION_UP,160,100);
        idle();
        assertFalse(dialog.isShowing());
        assertEquals(1,cancels);
    }

    @Test public void scrollReturnsToTheTopBeforeTheRemainingDragDismisses() {
        picker(24);
        ScrollView scroll=(ScrollView)rows.getParent().getParent();
        scroll.scrollTo(0,120);
        int y=scroll.getTop()+16;
        send(MotionEvent.ACTION_DOWN,100,y);
        send(MotionEvent.ACTION_MOVE,100,y+28);
        send(MotionEvent.ACTION_MOVE,100,y+80);
        assertTrue(scroll.getScrollY()>0 && scroll.getScrollY()<120);
        assertEquals(0f,sheet.getTranslationY(),0f);
        send(MotionEvent.ACTION_MOVE,100,y+190);
        assertEquals(0,scroll.getScrollY());
        send(MotionEvent.ACTION_UP,100,y+260);
        idle();
        assertFalse(dialog.isShowing());
        assertEquals(0,saves);
        assertEquals(1,cancels);
    }
}
