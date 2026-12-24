package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Activity;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.NetworkInfo;
import org.robolectric.shadows.ShadowNetwork;
import org.robolectric.shadows.ShadowNetworkCapabilities;
import org.robolectric.shadows.ShadowNetworkInfo;
import android.app.Application;
import android.net.ConnectivityManager;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28,application=Application.class)
public class PhoneOfflineTest {
    @Test public void alwaysOnVpnNeedsAnInternetTransport(){
        Activity activity=Robolectric.buildActivity(Activity.class).setup().get();
        ConnectivityManager manager=activity.getSystemService(ConnectivityManager.class);
        shadowOf(manager).clearAllNetworks();
        NetworkInfo vpn=ShadowNetworkInfo.newInstance(NetworkInfo.DetailedState.CONNECTED,
                ConnectivityManager.TYPE_VPN,0,true,true);
        shadowOf(manager).setActiveNetworkInfo(vpn);
        NetworkCapabilities tunnel=ShadowNetworkCapabilities.newInstance();
        shadowOf(tunnel).addTransportType(NetworkCapabilities.TRANSPORT_VPN);
        shadowOf(tunnel).addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET);
        assertNotNull(manager.getActiveNetwork());
        shadowOf(manager).setNetworkCapabilities(manager.getActiveNetwork(),tunnel);
        assertTrue(PhoneOffline.disconnected(activity));
        assertTrue(PhoneOffline.legacyDisconnected(manager));
        Network wifi=ShadowNetwork.newInstance(42);
        shadowOf(manager).addNetwork(wifi,ShadowNetworkInfo.newInstance(NetworkInfo.DetailedState.CONNECTED,
                ConnectivityManager.TYPE_WIFI,0,true,true));
        NetworkCapabilities link=ShadowNetworkCapabilities.newInstance();
        shadowOf(link).addTransportType(NetworkCapabilities.TRANSPORT_WIFI);
        shadowOf(link).addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET);
        shadowOf(manager).setNetworkCapabilities(wifi,link);
        assertFalse(PhoneOffline.disconnected(activity));
        assertFalse(PhoneOffline.legacyDisconnected(manager));
    }

    @Test public void noDefaultNetworkShowsRetryAndLocalDownloads(){
        Activity activity=Robolectric.buildActivity(Activity.class).setup().get();
        shadowOf(activity.getSystemService(ConnectivityManager.class)).clearAllNetworks();
        assertTrue(PhoneOffline.disconnected(activity));
        int[] count={0,0};
        PhoneOffline ui=new PhoneOffline(activity,()->count[0]++);
        assertEquals(View.GONE,ui.banner.getVisibility());
        LinearLayout body=ui.empty(true,()->count[1]++);
        assertEquals(((TextView)body.getChildAt(1)).getText(),((TextView)ui.banner.getChildAt(1)).getText());
        LinearLayout actions=(LinearLayout)body.getChildAt(3);
        assertEquals(android.view.Gravity.CENTER,actions.getGravity());
        assertEquals(LinearLayout.VERTICAL,actions.getOrientation());
        int width=android.view.View.MeasureSpec.makeMeasureSpec(360,android.view.View.MeasureSpec.EXACTLY);
        body.measure(width,0);
        body.layout(0,0,360,body.getMeasuredHeight());
        View retry=actions.getChildAt(0), downloads=actions.getChildAt(1);
        assertTrue(retry.getBottom()<downloads.getTop());
        assertEquals(retry.getWidth(),downloads.getWidth());
        assertEquals(actions.getWidth(),retry.getLeft()+retry.getRight(),1);
        assertEquals(retry.getLeft(),downloads.getLeft());
        assertTrue(actions.getChildAt(0).performClick());
        assertTrue(actions.getChildAt(1).performClick());
        assertTrue(ui.banner.getChildAt(2).performClick());
        assertArrayEquals(new int[]{2,1},count);
        assertEquals(1,((LinearLayout)ui.empty(false,null).getChildAt(3)).getChildCount());
    }
}
