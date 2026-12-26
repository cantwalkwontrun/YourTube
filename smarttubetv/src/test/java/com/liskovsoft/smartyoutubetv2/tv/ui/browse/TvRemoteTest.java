package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Activity;
import android.app.Application;
import android.view.KeyEvent;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import com.liskovsoft.smartyoutubetv2.common.utils.YourTubeDialog;
import java.util.ArrayDeque;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28,application=Application.class)
public class TvRemoteTest {
    @org.junit.Before public void clearPreviousFocus(){
        // Other Robolectric tests may leave a window focused in the same sandbox.
        org.robolectric.util.ReflectionHelpers.setStaticField(
                com.liskovsoft.smartyoutubetv2.common.misc.MotherActivity.class,
                "focusedWindow",new java.lang.ref.WeakReference<>(null));
        org.robolectric.util.ReflectionHelpers.setStaticField(YourTubeDialog.class,
                "focusedDialog",new java.lang.ref.WeakReference<>(null));
    }

    @Test public void reconnectDropsRemoteActionsButPreservesQueueEdits() throws Exception {
        ArrayDeque<JSONObject> pending=new ArrayDeque<>();
        for(String key:new String[]{"select","back","volume","search"})
            pending.add(new JSONObject().put("action","remote").put("id",key));
        pending.add(new JSONObject().put("action","add"));
        NearbyQueue.expirePlayback(pending);
        assertEquals(1,pending.size());
        assertEquals("add",pending.remove().getString("action"));
        assertEquals(KeyEvent.KEYCODE_UNKNOWN,TvRemote.keyCode("home"));
        assertEquals(KeyEvent.KEYCODE_UNKNOWN,TvRemote.keyCode("power"));
        assertFalse(TvRemote.dispatch("select",""));
    }

    @Test public void remoteBackCanDismissTheFocusedUpdateOfferWithoutInstalling(){
        Activity host=Robolectric.buildActivity(Activity.class).setup().get();
        android.app.Dialog offer=UpdateOffer.show(host,"1.2","1.3","",()->fail("Unexpected install"));
        try {
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
            // Robolectric does not grant focus to a Dialog when its callback is invoked.
            View decor=offer.getWindow().getDecorView();
            Object info=org.robolectric.util.ReflectionHelpers.getField(decor,"mAttachInfo");
            org.robolectric.util.ReflectionHelpers.setField(info,"mHasWindowFocus",true);
            offer.onWindowFocusChanged(true);
            assertSame(offer,YourTubeDialog.focusedWindow());
            org.robolectric.util.ReflectionHelpers.setField(info,"mHasWindowFocus",false);
            assertFalse(TvRemote.dispatch("back",""));
            offer.onWindowFocusChanged(false);
            org.robolectric.util.ReflectionHelpers.setField(info,"mHasWindowFocus",true);
            assertNull(YourTubeDialog.focusedWindow());
            assertTrue(offer.isShowing());
            offer.onWindowFocusChanged(true);
            assertTrue(TvRemote.dispatch("back",""));
            assertFalse(offer.isShowing());
            assertNull(YourTubeDialog.focusedWindow());
        } finally {
            offer.dismiss();
            host.finish();
        }
    }

    @Test public void staleGridFocusDoesNotAbortDispatchOrLoseKeyUp(){
        Activity host=Robolectric.buildActivity(Activity.class).setup().get();
        int[] events={0,0};
        Button row=new Button(host){
            @Override public View focusSearch(int direction){
                events[0]++;
                throw new IllegalArgumentException("View is not a direct child of HorizontalGridView");
            }
            @Override public boolean dispatchKeyEvent(KeyEvent event){
                if(event.getAction()==KeyEvent.ACTION_UP)events[1]++;
                return false;
            }
        };
        host.setContentView(row);
        row.measure(View.MeasureSpec.makeMeasureSpec(160,View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(90,View.MeasureSpec.EXACTLY));
        row.layout(0,0,160,90);
        assertTrue(row.requestFocusFromTouch());
        assertTrue(TvRemote.press(host,host.getWindow(),TvRemote.keyCode("right")));
        assertArrayEquals(new int[]{1,1},events);
        host.finish();
    }

    @Test public void directionsMoveFocusAndSelectClicksOnce(){
        Activity host=Robolectric.buildActivity(Activity.class).setup().get();
        LinearLayout row=new LinearLayout(host);
        Button first=new Button(host),second=new Button(host);
        int[] taps={0};
        second.setOnClickListener(v->taps[0]++);
        row.addView(first,140,90);row.addView(second,140,90);
        host.setContentView(row);
        row.measure(View.MeasureSpec.makeMeasureSpec(320,View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(100,View.MeasureSpec.EXACTLY));
        row.layout(0,0,320,100);
        assertTrue(first.requestFocusFromTouch());
        TvRemote.press(host,host.getWindow(),TvRemote.keyCode("right"));
        assertTrue(second.isFocused());
        TvRemote.press(host,host.getWindow(),TvRemote.keyCode("select"));
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
        assertEquals(1,taps[0]);
        TvRemote.press(host,host.getWindow(),TvRemote.keyCode("left"));
        assertTrue(first.isFocused());
    }
}
