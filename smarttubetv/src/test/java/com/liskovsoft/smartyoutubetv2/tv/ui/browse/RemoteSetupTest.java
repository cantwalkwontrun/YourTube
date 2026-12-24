package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Activity;
import android.app.Application;
import android.app.Dialog;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.content.Context;
import android.provider.Settings;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import com.liskovsoft.smartyoutubetv2.common.prefs.AppPrefs;
import com.liskovsoft.smartyoutubetv2.common.utils.YourTubeDialog;
import java.lang.reflect.Constructor;
import java.util.Collections;
import java.util.Queue;
import java.util.concurrent.TimeUnit;
import org.json.JSONObject;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowDialog;
import org.robolectric.shadows.ShadowLooper;
import org.robolectric.util.ReflectionHelpers;
import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28,application=Application.class)
public class RemoteSetupTest {
    private Activity host;
    private BluetoothAdapter adapter;
    private BluetoothDevice device;
    private NearbyLink previous;
    private static final String ADDRESS="02:00:00:00:01:23";

    @Before public void setup(){
        host=Robolectric.buildActivity(Activity.class).setup().get();
        previous=NearbyLink.current();
        ReflectionHelpers.setStaticField(NearbyLink.class,"link",null);
        NearbyLink.prefs(host).edit().clear().apply();
        adapter=BluetoothAdapter.getDefaultAdapter();
        shadowOf(adapter).setEnabled(true);
        device=adapter.getRemoteDevice(ADDRESS);
        shadowOf(device).setName(mobile()?"Family TV":"Family phone");
        shadowOf(device).setBondState(BluetoothDevice.BOND_BONDED);
        shadowOf(adapter).setBondedDevices(Collections.singleton(device));
    }

    private boolean mobile(){return "app.yourtube.mobile".equals(host.getPackageName());}

    @After public void clean(){
        Dialog dialog=ShadowDialog.getLatestDialog();
        if(dialog!=null && dialog.isShowing())dialog.dismiss();
        NearbyLink.prefs(host).edit().clear().apply();
        ReflectionHelpers.setStaticField(NearbyLink.class,"link",previous);
        host.finish();
    }

    private static TextView find(View view,String label){
        if(view instanceof TextView && label.contentEquals(((TextView)view).getText()))return (TextView)view;
        if(view instanceof ViewGroup){
            ViewGroup parent=(ViewGroup)view;
            for(int i=0;i<parent.getChildCount();i++){
                TextView child=find(parent.getChildAt(i),label);
                if(child!=null)return child;
            }
        }
        return null;
    }

    private static View dialog(){
        Dialog sheet=ShadowDialog.getLatestDialog();
        assertTrue(sheet instanceof YourTubeDialog && sheet.isShowing());
        return sheet.getWindow().getDecorView();
    }

    @Test public void devicePickerShowsNamesAndNoSyncPrompt(){
        RemoteSetup.manage(host);
        View sheet=dialog();
        TextView choice=find(sheet,device.getName());
        assertNotNull(choice);
        assertTrue(choice.isFocusable());
        assertNotNull(find(sheet,"Bluetooth settings"));
        assertNull(find(sheet,"Enable link"));
        assertNull(find(sheet,"Sync Home filters"));
        assertFalse(NearbyLink.hasPeer(host));
    }

    @Test public void bluetoothOffHasAnActionableShortcut(){
        shadowOf(adapter).setEnabled(false);
        RemoteSetup.manage(host);
        find(dialog(),"Bluetooth settings").performClick();
        assertEquals(Settings.ACTION_BLUETOOTH_SETTINGS,shadowOf(host).getNextStartedActivityForResult().intent.getAction());
    }

    // Install a passive transport to replay a TV handshake without a Bluetooth worker.
    private NearbyLink saved() throws Exception {
        NearbyLink.prefs(host).edit().putString("scope",AppPrefs.instance(host).activeScope())
                .putString("peer",ADDRESS).putBoolean("sync",false).apply();
        Constructor<NearbyLink> ctor=NearbyLink.class.getDeclaredConstructor(Context.class);
        ctor.setAccessible(true);
        NearbyLink link=ctor.newInstance(host);
        ReflectionHelpers.setStaticField(NearbyLink.class,"link",link);
        return link;
    }

    private static Queue<JSONObject> commands(NearbyLink link){
        return ReflectionHelpers.getField(link,"commands");
    }

    private static void handshake(NearbyLink link,boolean compatible,boolean available) throws Exception {
        ReflectionHelpers.setField(link,"compatible",compatible);
        ReflectionHelpers.setField(link,"state",new JSONObject().put("available",available));
        ReflectionHelpers.setField(link,"online",true);
        ShadowLooper.shadowMainLooper().idleFor(600,TimeUnit.MILLISECONDS);
    }

    private void waitForSavedPeer(){
        if(mobile())RemoteSetup.connect(host);
        else{
            RemoteSetup.manage(host);
            find(dialog(),"Retry").performClick();
        }
        assertNotNull(find(dialog(),"Connecting to "+device.getName()));
    }

    @Test public void castWaitsForTheSelectedPeerAndRequestsControlOnce() throws Exception {
        NearbyLink link=saved();
        waitForSavedPeer();
        assertTrue(commands(link).isEmpty());
        handshake(link,true,true);
        assertFalse(ShadowDialog.getLatestDialog().isShowing());
        if(mobile()){
            JSONObject connect=commands(link).remove();
            assertEquals("connect",connect.getString("action"));
            assertTrue(connect.getBoolean("showTv"));
        }
        assertTrue(commands(link).isEmpty());
    }

    @Test public void cancellingBeforeHandshakeCannotLaunchTv() throws Exception {
        NearbyLink link=saved();
        waitForSavedPeer();
        find(dialog(),"Cancel").performClick();
        handshake(link,true,true);
        assertTrue(commands(link).isEmpty());
        assertTrue(NearbyLink.hasPeer(host));
    }

    @Test public void managementAndBusyReceiversNeverClaimPlayback() throws Exception {
        NearbyLink link=saved();
        RemoteSetup.manage(host);
        assertNotNull(find(dialog(),"Forget link"));
        assertNotNull(find(dialog(),"Sync Home filters"));
        ShadowDialog.getLatestDialog().dismiss();
        handshake(link,true,true);
        assertTrue(commands(link).isEmpty());
        ReflectionHelpers.setField(link,"online",false);
        waitForSavedPeer();
        handshake(link,true,false);
        assertTrue(commands(link).isEmpty());
        ReflectionHelpers.setField(link,"online",false);
        waitForSavedPeer();
        handshake(link,false,true);
        assertTrue(commands(link).isEmpty());
    }

    @Test public void replacementWhileWaitingCannotClaimEitherReceiver() throws Exception {
        NearbyLink old=saved();
        waitForSavedPeer();
        NearbyLink next=saved();
        handshake(next,true,true);
        assertTrue(commands(old).isEmpty());
        assertTrue(commands(next).isEmpty());
    }

    @Test public void pausedCastNeedsAnExplicitRetryAndCanStillBeForgotten() throws Exception {
        NearbyLink link=saved();
        ReflectionHelpers.setField(link,"paused",true);
        ReflectionHelpers.setField(link,"casting",true);
        RemoteSetup.connect(host);
        assertNotNull(find(dialog(),"Retry"));
        assertTrue(NearbyLink.retryPaused());
        assertEquals(!mobile(),NearbyLink.casting());
        assertTrue(commands(link).isEmpty());
        find(dialog(),"Forget link").performClick();
        find(dialog(),"Cancel").performClick();
        assertTrue(NearbyLink.hasPeer(host));
        assertSame(link,NearbyLink.current());
    }

    @Test public void unpairedSavedDeviceCanBeForgottenWithoutChangingBluetooth() throws Exception {
        saved();
        shadowOf(adapter).setBondedDevices(Collections.emptySet());
        RemoteSetup.manage(host);
        assertNotNull(find(dialog(),"Bluetooth settings"));
        find(dialog(),"Forget link").performClick();
        assertTrue(NearbyLink.hasPeer(host));
        find(dialog(),"Forget link").performClick();
        assertFalse(NearbyLink.hasPeer(host));
        assertTrue(adapter.isEnabled());
    }

    @Test public void castIconOffersTheTwoAppsWithDistinctIcons(){
        new CastIcon(host).showOptions();
        View sheet=dialog();
        assertNotNull(find(sheet,"YourTube remote").getCompoundDrawablesRelative()[0]);
        assertNotNull(find(sheet,"YouTube TV code").getCompoundDrawablesRelative()[0]);
        assertNotEquals(SettingsIcons.preference(host,"YourTube remote"),SettingsIcons.preference(host,"YouTube TV code"));
        assertNull(find(sheet,"Nearby link"));
    }

    @Test public void choosingAndCancellingANewLinkNeverEnablesSync(){
        try{
            RemoteSetup.manage(host);
            find(dialog(),device.getName()).performClick();
            assertNotNull(find(dialog(),"Connecting to "+device.getName()));
            assertEquals(ADDRESS,NearbyLink.prefs(host).getString("peer",null));
            assertFalse(NearbyLink.prefs(host).getBoolean("sync",true));
            find(dialog(),"Cancel").performClick();
            ShadowLooper.shadowMainLooper().idle();
            assertFalse(NearbyLink.hasPeer(host));
        }finally{
            NearbyLink.stop();
        }
    }

    @Test public void twoRapidCastRequestsCannotQueueTwoLaunches() throws Exception {
        NearbyLink link=saved();
        handshake(link,true,true);
        NearbyLink.command("connect",null,0);
        NearbyLink.command("connect",null,0);
        assertEquals(1,commands(link).size());
        assertTrue(commands(link).remove().getBoolean("showTv"));
    }
}
