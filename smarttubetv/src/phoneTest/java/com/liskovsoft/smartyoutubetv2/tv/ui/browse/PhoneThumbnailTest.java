package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Activity;
import android.app.Application;
import android.os.Looper;
import android.widget.FrameLayout;
import android.widget.ImageView;
import com.liskovsoft.smartyoutubetv2.tv.R;
import java.lang.reflect.Field;
import java.util.concurrent.TimeUnit;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28,application=Application.class)
public class PhoneThumbnailTest {
    @Test public void slowArtworkNeverAddsChildrenOrRequestsLayout() throws Exception {
        Activity host=Robolectric.buildActivity(Activity.class).setup().get();
        FrameLayout frame=new FrameLayout(host);
        ImageView image=new ImageView(host);
        frame.addView(image,160,90);
        host.setContentView(frame);
        shadowOf(Looper.getMainLooper()).idle();
        // Robolectric 28 starts the attached window hidden.
        Object info=org.robolectric.util.ReflectionHelpers.getField(image,"mAttachInfo");
        org.robolectric.util.ReflectionHelpers.setField(info,"mWindowVisibility",android.view.View.VISIBLE);
        assertTrue(image.getLocalVisibleRect(new android.graphics.Rect()));
        Field mark=PhoneThumbnail.class.getDeclaredField("mark");
        mark.setAccessible(true);
        PhoneThumbnail loader=new PhoneThumbnail(image);
        image.setTag(R.id.mobile_thumbnail_wait,loader);
        shadowOf(Looper.getMainLooper()).idleFor(240,TimeUnit.MILLISECONDS);
        assertNotNull(mark.get(loader));
        assertEquals(1,frame.getChildCount());
        assertFalse(frame.isLayoutRequested());
        image.layout(0,0,240,136);
        android.graphics.Rect bounds=((android.graphics.drawable.Drawable)mark.get(loader)).getBounds();
        assertEquals(120,bounds.centerX());
        assertEquals(68,bounds.centerY());
        PhoneThumbnail.cancel(image);
        assertNull(mark.get(loader));
        assertNull(image.getTag(R.id.mobile_thumbnail_wait));
        assertFalse(frame.isLayoutRequested());

        image.offsetTopAndBottom(frame.getHeight()+200);
        assertFalse(image.getLocalVisibleRect(new android.graphics.Rect()));
        PhoneThumbnail clipped=new PhoneThumbnail(image);
        shadowOf(Looper.getMainLooper()).idleFor(240,TimeUnit.MILLISECONDS);
        assertNull(mark.get(clipped));
        image.offsetTopAndBottom(-frame.getHeight()-200);
        org.robolectric.util.ReflectionHelpers.callInstanceMethod(image.getViewTreeObserver(),"dispatchOnScrollChanged");
        assertNotNull(mark.get(clipped));
        clipped.finished();
        assertNull(mark.get(clipped));
        assertEquals(1,frame.getChildCount());
    }
}
