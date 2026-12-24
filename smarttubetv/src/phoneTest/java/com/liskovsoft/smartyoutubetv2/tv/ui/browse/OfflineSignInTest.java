package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Application;
import android.content.ComponentName;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ActivityInfo;
import android.content.res.Configuration;
import android.net.Uri;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;
import com.liskovsoft.smartyoutubetv2.tv.ui.signin.SignInActivity;
import java.util.ArrayList;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.SignInPresenter;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.YTSignInPresenter;
import com.liskovsoft.smartyoutubetv2.common.app.views.SignInView;
import com.liskovsoft.smartyoutubetv2.common.app.views.ViewManager;
import io.reactivex.disposables.Disposable;
import io.reactivex.disposables.Disposables;
import org.robolectric.util.ReflectionHelpers;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowDialog;
import org.robolectric.shadows.ShadowPackageManager;
import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28, application=Application.class)
public class OfflineSignInTest {
    private static View control(SignInActivity activity,String name) throws Exception {
        java.lang.reflect.Field field=SignInActivity.class.getDeclaredField(name);
        field.setAccessible(true);
        return (View)field.get(activity);
    }

    private static final String ADDRESS = "https://yt.be/activate";
    private static final String LINK = "https://youtube.com/qr/activate/TEST-CODE";

    // Inflate the real controls without starting a live account request.
    private static SignInActivity screen() throws Exception {
        SignInActivity activity=Robolectric.buildActivity(SignInActivity.class).get();
        java.lang.reflect.Method layout=SignInActivity.class.getDeclaredMethod("layout", android.content.res.Configuration.class);
        layout.setAccessible(true);
        layout.invoke(activity,activity.getResources().getConfiguration());
        return activity;
    }

    private static IntentFilter installHandler(SignInActivity activity, String pkg, String host) throws Exception {
        ShadowPackageManager pm = shadowOf(activity.getPackageManager());
        ComponentName component = new ComponentName(pkg, pkg + ".Open");
        ActivityInfo info = pm.addActivityIfNotPresent(component);
        info.exported = true;
        info.nonLocalizedLabel = pkg;
        pm.addOrUpdateActivity(info);
        IntentFilter filter = new IntentFilter(Intent.ACTION_VIEW);
        filter.addCategory(Intent.CATEGORY_DEFAULT);
        filter.addCategory(Intent.CATEGORY_BROWSABLE);
        filter.addDataScheme("https");
        if (host != null) filter.addDataAuthority(host, null);
        pm.addIntentFilterForActivity(component, filter);
        return filter;
    }

    @Test public void activationOpensPairedLinkInBrowserEvenWithYouTubeInstalled() throws Exception {
        SignInActivity activity = screen();
        installHandler(activity, "app.youtube", "youtube.com");
        installHandler(activity, "app.browser", null);
        Intent web = new Intent(Intent.ACTION_VIEW, Uri.parse(LINK)).addCategory(Intent.CATEGORY_BROWSABLE);
        assertEquals(2, activity.getPackageManager().queryIntentActivities(web, 0).size());
        activity.showCode("TEST CODE", ADDRESS, LINK);
        control(activity, "open").performClick();
        Intent launch = shadowOf(activity).getNextStartedActivity();
        assertNotNull(launch);
        assertEquals("app.browser", launch.getPackage());
        assertEquals(LINK, launch.getDataString());
        assertNull(shadowOf(activity).getNextStartedActivity());
    }

    @SuppressWarnings("deprecation") // Robolectric uses this API to simulate a user-selected browser.
    @Test public void respectsPreferredBrowserWithMultipleChoices() throws Exception {
        SignInActivity activity = screen();
        installHandler(activity, "app.first", null);
        IntentFilter web = installHandler(activity, "app.second", null);
        ComponentName second = new ComponentName("app.second", "app.second.Open");
        activity.getPackageManager().addPreferredActivity(web, IntentFilter.MATCH_CATEGORY_SCHEME,
                new ComponentName[]{new ComponentName("app.first", "app.first.Open"), second}, second);
        activity.showCode("TEST CODE", ADDRESS);
        control(activity, "open").performClick();
        Intent launch = shadowOf(activity).getNextStartedActivity();
        assertNotNull(launch);
        assertEquals("app.second", launch.getPackage());
        assertEquals(ADDRESS, launch.getDataString());
    }

    @Test public void noBrowserKeepsManualSignInAndNeverOpensYouTube() throws Exception {
        SignInActivity activity = screen();
        installHandler(activity, "app.youtube", "youtube.com");
        activity.showCode("TEST CODE", ADDRESS, LINK);
        ImageView qr = (ImageView)control(activity, "qr");
        Object original = qr.getDrawable();
        control(activity, "open").performClick();
        assertNull(shadowOf(activity).getNextStartedActivity());
        assertSame(original, qr.getDrawable());
        assertEquals("TEST CODE", ((TextView)control(activity, "code")).getText().toString());
        assertEquals(ADDRESS, ((TextView)control(activity, "address")).getText().toString());
        assertTrue(((TextView)control(activity, "status")).getText().toString().contains("browser"));
        assertFalse(activity.isFinishing());
        Configuration landscape = new Configuration(activity.getResources().getConfiguration());
        landscape.screenWidthDp = 800;
        landscape.screenHeightDp = 480;
        activity.onConfigurationChanged(landscape);
        assertTrue(((TextView)control(activity, "status")).getText().toString().contains("browser"));

        installHandler(activity, "app.browser", null);
        control(activity, "open").performClick();
        assertEquals(LINK, shadowOf(activity).getNextStartedActivity().getDataString());
        assertTrue(((TextView)control(activity, "status")).getText().toString().contains("Waiting"));
    }

    @Test public void noDefaultOffersOnlyBrowsersAndOpensTheSelectedOne() throws Exception {
        SignInActivity activity = screen();
        installHandler(activity, "app.youtube", "youtube.com");
        installHandler(activity, "app.first", null);
        installHandler(activity, "app.second", null);
        shadowOf(activity.getPackageManager()).setShouldShowActivityChooser(true);
        activity.showCode("TEST CODE", ADDRESS, LINK);
        control(activity, "open").performClick();
        assertNull(shadowOf(activity).getNextStartedActivity());
        View picker = ShadowDialog.getLatestDialog().getWindow().getDecorView();
        ArrayList<View> rows = new ArrayList<>();
        picker.findViewsWithText(rows, "app.", View.FIND_VIEWS_WITH_TEXT);
        assertEquals(2, rows.size());
        for (View row : rows) {
            String label = ((TextView)row).getText().toString();
            assertNotEquals("app.youtube", label);
            if ("app.second".equals(label)) row.performClick();
        }
        Intent launch = shadowOf(activity).getNextStartedActivity();
        assertNotNull(launch);
        assertEquals("app.second", launch.getPackage());
        assertEquals(LINK, launch.getDataString());
    }

    @Test public void browserRemovedDuringSelectionDoesNotFallBackToYouTube() throws Exception {
        SignInActivity activity = screen();
        installHandler(activity, "app.youtube", "youtube.com");
        installHandler(activity, "app.first", null);
        installHandler(activity, "app.second", null);
        ShadowPackageManager pm = shadowOf(activity.getPackageManager());
        pm.setShouldShowActivityChooser(true);
        shadowOf(activity.getApplication()).checkActivities(true);
        activity.showCode("TEST CODE", ADDRESS, LINK);
        control(activity, "open").performClick();
        pm.removeActivity(new ComponentName("app.first", "app.first.Open"));
        View picker = ShadowDialog.getLatestDialog().getWindow().getDecorView();
        ArrayList<View> rows = new ArrayList<>();
        picker.findViewsWithText(rows, "app.first", View.FIND_VIEWS_WITH_TEXT);
        assertEquals(1, rows.size());
        assertTrue(rows.get(0).performClick());
        assertFalse(ShadowDialog.getLatestDialog().isShowing());
        assertNull(shadowOf(activity).getNextStartedActivity());
        assertEquals("TEST CODE", ((TextView)control(activity, "code")).getText().toString());
        assertTrue(((TextView)control(activity, "status")).getText().toString().contains("browser"));
    }

    @Test public void expiredCodeClosesBrowserPickerAndCannotLaunch() throws Exception {
        SignInActivity activity = screen();
        installHandler(activity, "app.first", null);
        installHandler(activity, "app.second", null);
        shadowOf(activity.getPackageManager()).setShouldShowActivityChooser(true);
        activity.showCode("TEST CODE", ADDRESS, LINK);
        control(activity, "open").performClick();
        android.app.Dialog picker = ShadowDialog.getLatestDialog();
        assertTrue(picker.isShowing());
        activity.showFailure(new IllegalStateException());
        assertFalse(picker.isShowing());
        control(activity, "open").performClick();
        assertNull(shadowOf(activity).getNextStartedActivity());
    }

    @Test public void youtubeIdentitySurvivesLoadingLinkedQrAndFailure() throws Exception {
        SignInActivity activity=screen();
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
        installHandler(activity, "app.youtube", "youtube.com");
        installHandler(activity, "app.browser", null);
        for(int[] dims:new int[][]{{360,720},{800,1100},{960,540}}){
            android.content.res.Configuration config=new android.content.res.Configuration(activity.getResources().getConfiguration());
            config.screenWidthDp=dims[0];
            config.screenHeightDp=dims[1];
            config.smallestScreenWidthDp=Math.min(dims[0],dims[1]);
            television.set(activity,dims[0]==960);
            layout.invoke(activity,config);
            if(dims[0]==360)activity.showCode("TEST CODE",ADDRESS,LINK);
            android.widget.ImageView qr=(android.widget.ImageView)image.get(activity);
            assertEquals(View.VISIBLE,qr.getVisibility());
            android.graphics.Bitmap bitmap=((android.graphics.drawable.BitmapDrawable)qr.getDrawable()).getBitmap();
            int w=bitmap.getWidth();
            int[] pixels=new int[w*w];
            bitmap.getPixels(pixels,0,w,0,0,w,w);
            com.google.zxing.BinaryBitmap frame=new com.google.zxing.BinaryBitmap(
                new com.google.zxing.common.HybridBinarizer(new com.google.zxing.RGBLuminanceSource(w,w,pixels)));
            assertEquals(LINK,new com.google.zxing.qrcode.QRCodeReader().decode(frame).getText());
            assertNull(shadowOf(activity).getNextStartedActivity());
            control(activity, "open").performClick();
            Intent launch = shadowOf(activity).getNextStartedActivity();
            assertEquals("app.browser", launch.getPackage());
            assertEquals(LINK, launch.getDataString());
            View content=activity.findViewById(android.R.id.content);
            content.measure(View.MeasureSpec.makeMeasureSpec(dims[0],View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(dims[1],View.MeasureSpec.EXACTLY));
            content.layout(0,0,dims[0],dims[1]);
            assertTrue(qr.getWidth()>0 && qr.getWidth()==qr.getHeight());
        }
    }

    @Test public void offlineMessageReplacesCodeAndClearsOnRetrySuccess() throws Exception {
        SignInActivity activity=screen();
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

    public static class CountingSignInActivity extends SignInActivity {
        int exits;
        @Override public void finishReally() { exits++; }
    }

    private static CountingSignInActivity signInHost() {
        CountingSignInActivity host = Robolectric.buildActivity(CountingSignInActivity.class).get();
        ViewManager.instance(host).register(SignInView.class, SignInActivity.class, android.app.Activity.class);
        return host;
    }

    private static Disposable bindPoll(SignInActivity host, SignInPresenter presenter) {
        // Bind the real delegates with an inert subscription. Never initialize a network request.
        YTSignInPresenter delegate = YTSignInPresenter.instance(host);
        presenter.setView(host);
        delegate.setView(host);
        Disposable poll = Disposables.empty();
        ReflectionHelpers.setField(host, "presenter", presenter);
        ReflectionHelpers.setField(presenter, "mPresenter", delegate);
        ReflectionHelpers.setField(delegate, "mSignInAction", poll);
        return poll;
    }

    @Test public void cancelDisposesPollingAndReturnsToParentExactlyOnce() {
        CountingSignInActivity host = signInHost();
        Disposable poll = bindPoll(host, SignInPresenter.instance(host));
        assertFalse(poll.isDisposed());
        host.finish();
        assertEquals(1, host.exits);
        assertTrue(poll.isDisposed());
    }

    @Test public void staleExitDoesNotCancelAnotherSignIn() {
        CountingSignInActivity old = signInHost();
        CountingSignInActivity current = signInHost();
        SignInPresenter presenter = SignInPresenter.instance(old);
        ReflectionHelpers.setField(old, "presenter", presenter);
        Disposable poll = bindPoll(current, presenter);
        old.finish();
        assertFalse(poll.isDisposed());
        assertSame(current, presenter.getView());
        current.finish();
        assertTrue(poll.isDisposed());
    }

    @Test public void openingExistingSingleInstanceDoesNotDropLiveApproval() {
        CountingSignInActivity host = signInHost();
        Disposable poll = bindPoll(host, SignInPresenter.instance(host));
        ViewManager.instance(host).addTop(host);
        YTSignInPresenter.instance(host).start();
        assertFalse(poll.isDisposed());
        host.finish();
        assertTrue(poll.isDisposed());
    }
}
