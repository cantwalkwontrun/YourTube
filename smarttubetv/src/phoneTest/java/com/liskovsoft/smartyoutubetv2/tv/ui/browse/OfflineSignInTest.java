package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Application;
import android.view.View;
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
    private static View control(SignInActivity activity,String name) throws Exception {
        java.lang.reflect.Field field=SignInActivity.class.getDeclaredField(name);
        field.setAccessible(true);
        return (View)field.get(activity);
    }

    @Test public void youtubeIdentitySurvivesLoadingLinkedQrAndFailure() throws Exception {
        SignInActivity activity=Robolectric.buildActivity(SignInActivity.class).get();
        java.lang.reflect.Method layout=SignInActivity.class.getDeclaredMethod("layout", android.content.res.Configuration.class);
        layout.setAccessible(true);
        layout.invoke(activity,activity.getResources().getConfiguration());
        TextView heading=(TextView)control(activity,"heading");
        assertEquals("Sign in to YouTube",heading.getText().toString());
        activity.showCode("ABCD","https://example.org/device");
        assertTrue(((TextView)control(activity,"help")).getText().toString().contains("enter this code"));
        activity.showCode("ABCD","https://example.org/device","https://example.org/device/ABCD");
        assertEquals("Sign in to YouTube",heading.getText().toString());
        activity.showFailure(new IllegalStateException());
        assertEquals("Sign in to YouTube",heading.getText().toString());
        assertEquals(View.GONE,control(activity,"qr").getVisibility());
    }

    @Test public void activationSurvivesResizeAndKeepsThePairedCode() throws Exception {
        SignInActivity activity=Robolectric.buildActivity(SignInActivity.class).get();
        java.lang.reflect.Method layout=SignInActivity.class.getDeclaredMethod("layout", android.content.res.Configuration.class);
        layout.setAccessible(true);
        java.lang.reflect.Field television=SignInActivity.class.getDeclaredField("tv");
        television.setAccessible(true);
        java.lang.reflect.Field image=SignInActivity.class.getDeclaredField("qr");
        image.setAccessible(true);
        String link="https://youtube.com/qr/activate/TEST-CODE";
        for(int[] dims:new int[][]{{360,720},{800,1100},{960,540}}){
            android.content.res.Configuration config=new android.content.res.Configuration(activity.getResources().getConfiguration());
            config.screenWidthDp=dims[0];
            config.screenHeightDp=dims[1];
            config.smallestScreenWidthDp=Math.min(dims[0],dims[1]);
            television.set(activity,dims[0]==960);
            layout.invoke(activity,config);
            if(dims[0]==360)activity.showCode("TEST CODE","https://yt.be/activate",link);
            android.widget.ImageView qr=(android.widget.ImageView)image.get(activity);
            assertEquals(View.VISIBLE,qr.getVisibility());
            android.graphics.Bitmap bitmap=((android.graphics.drawable.BitmapDrawable)qr.getDrawable()).getBitmap();
            int w=bitmap.getWidth();
            int[] pixels=new int[w*w];
            bitmap.getPixels(pixels,0,w,0,0,w,w);
            com.google.zxing.BinaryBitmap frame=new com.google.zxing.BinaryBitmap(
                new com.google.zxing.common.HybridBinarizer(new com.google.zxing.RGBLuminanceSource(w,w,pixels)));
            assertEquals(link,new com.google.zxing.qrcode.QRCodeReader().decode(frame).getText());
            View content=activity.findViewById(android.R.id.content);
            content.measure(View.MeasureSpec.makeMeasureSpec(dims[0],View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(dims[1],View.MeasureSpec.EXACTLY));
            content.layout(0,0,dims[0],dims[1]);
            assertTrue(qr.getWidth()>0 && qr.getWidth()==qr.getHeight());
        }
    }

    @Test public void offlineMessageReplacesCodeAndClearsOnRetrySuccess() throws Exception {
        // Supply the view controls without launching a real account request.
        SignInActivity activity=Robolectric.buildActivity(SignInActivity.class).get();
        java.lang.reflect.Method layout=SignInActivity.class.getDeclaredMethod("layout", android.content.res.Configuration.class);
        layout.setAccessible(true);
        layout.invoke(activity,activity.getResources().getConfiguration());
        TextView code=(TextView)control(activity,"code");
        TextView next=(TextView)control(activity,"next");
        TextView open=(TextView)control(activity,"open");
        android.widget.ImageView qr=(android.widget.ImageView)control(activity,"qr");
        activity.showFailure(new RuntimeException(new java.net.UnknownHostException("private.example")));
        assertTrue(code.getText().toString().startsWith("Offline"));
        assertFalse(code.getText().toString().contains("private.example"));
        assertEquals("Try again",next.getText());
        assertEquals(View.GONE,open.getVisibility());
        activity.showCode("1234","https://example.org");
        assertEquals("Sign in to YouTube",((TextView)control(activity,"heading")).getText().toString());
        assertEquals("1234",code.getText().toString());
        assertEquals(View.VISIBLE,open.getVisibility());
        assertNotNull(qr.getDrawable());
        activity.showFailure(new IllegalStateException("private"));
        assertFalse(code.getText().toString().contains("private"));
        assertNull(qr.getDrawable());
    }
}
