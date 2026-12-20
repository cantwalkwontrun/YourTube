package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Application;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;
import com.liskovsoft.smartyoutubetv2.tv.ui.signin.SignInActivity;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28, application=Application.class)
public class OfflineSignInTest {
    private static <T extends View> T bind(SignInActivity activity, String name, T view) throws Exception {
        java.lang.reflect.Field field=SignInActivity.class.getDeclaredField(name);
        field.setAccessible(true);
        field.set(activity,view);
        return view;
    }

    @Test public void offlineMessageReplacesCodeAndClearsOnRetrySuccess() throws Exception {
        // Supply the view controls without launching a real account request.
        SignInActivity activity=Robolectric.buildActivity(SignInActivity.class).get();
        ImageView hippo=bind(activity,"hippo",new ImageView(activity));
        TextView code=bind(activity,"code",new TextView(activity));
        TextView next=bind(activity,"next",new TextView(activity));
        TextView open=bind(activity,"open",new TextView(activity));
        bind(activity,"connecting",new View(activity));
        activity.showFailure(new RuntimeException(new java.net.UnknownHostException("private.example")));
        assertEquals(View.VISIBLE,hippo.getVisibility());
        assertTrue(code.getText().toString().startsWith("My tummy is buffering."));
        assertFalse(code.getText().toString().contains("private.example"));
        assertEquals("Try again",next.getText());
        assertEquals(View.GONE,open.getVisibility());
        activity.showCode("1234","https://example.org");
        assertEquals(View.GONE,hippo.getVisibility());
        assertEquals("1234",code.getText().toString());
        assertEquals(View.VISIBLE,open.getVisibility());
        activity.showFailure(new IllegalStateException("private"));
        assertEquals(View.GONE,hippo.getVisibility());
        assertFalse(code.getText().toString().contains("private"));
    }
}
