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
import androidx.fragment.app.FragmentActivity;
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
import org.robolectric.android.controller.ActivityController;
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
        find(dialog(),"Bluetooth").performClick();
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
        find(dialog(),"Bluetooth").performClick();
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

    private View waiting(Activity screen){
        return mobile()?screen.findViewById(android.R.id.content):dialog();
    }
    private boolean waitingVisible(Activity screen){
        if(mobile())return find(waiting(screen),"Connecting to "+device.getName())!=null;
        return ShadowDialog.getLatestDialog()!=null && ShadowDialog.getLatestDialog().isShowing();
    }
    private void waitForSavedPeer(){waitForSavedPeer(host);}

    private void waitForSavedPeer(Activity screen){
        if(mobile()){
            RemoteSetup.connect(screen);
            ShadowLooper.shadowMainLooper().idleFor(650,TimeUnit.MILLISECONDS);
        }
        else{
            RemoteSetup.manage(screen);
            find(dialog(),"Retry").performClick();
        }
        assertTrue(waitingVisible(screen));
    }

    @Test public void quickSavedConnectionNeverFlashesRecoverySheet() throws Exception {
        if(!mobile())return;
        NearbyLink link=saved();
        Dialog before=ShadowDialog.getLatestDialog();
        RemoteSetup.connect(host);
        RemoteSetup.connect(host);
        ShadowLooper.shadowMainLooper().idleFor(250,TimeUnit.MILLISECONDS);
        assertSame(before,ShadowDialog.getLatestDialog());
        handshake(link,true,true);
        assertSame(before,ShadowDialog.getLatestDialog());
        assertEquals(1,commands(link).size());
        assertFalse(RemoteSetup.connecting(host));
        assertTrue(NearbyLink.startingCast());
        assertEquals("connect",commands(link).remove().getString("action"));
        assertFalse(NearbyLink.startingCast());
    }

    @Test public void slowHandshakeDoesNotOpenAWindowOrDuplicateCastCommands() throws Exception {
        if(!mobile())return;
        NearbyLink link=saved();
        Dialog before=ShadowDialog.getLatestDialog();
        waitForSavedPeer();
        RemoteSetup.connect(host);
        ShadowLooper.shadowMainLooper().idleFor(3,TimeUnit.SECONDS);
        assertSame(before,ShadowDialog.getLatestDialog());
        assertTrue(RemoteSetup.connecting(host));
        handshake(link,true,true);
        assertFalse(waitingVisible(host));
        assertFalse(RemoteSetup.connecting(host));
        assertSame(before,ShadowDialog.getLatestDialog());
        assertEquals(1,commands(link).size());
    }

    @Test public void optionsWhileConnectingStopThePendingCastAndKeepPairingAvailable() throws Exception {
        if(!mobile())return;
        NearbyLink link=saved();
        waitForSavedPeer();
        find(waiting(host),"Options").performClick();
        assertFalse(waitingVisible(host));
        assertNotNull(find(dialog(),"Link with TV code"));
        assertNotNull(find(dialog(),"Scan TV QR code"));
        handshake(link,true,true);
        assertTrue(commands(link).isEmpty());
    }

    @Test public void pausedScreenCannotStartPendingCast() throws Exception {
        if(!mobile())return;
        NearbyLink link=saved();
        ActivityController<FragmentActivity> screen=Robolectric.buildActivity(FragmentActivity.class).setup();
        try{
            screen.pause();
            RemoteSetup.connect(screen.get());
            assertFalse(RemoteSetup.connecting(screen.get()));
            handshake(link,true,true);
            assertTrue(commands(link).isEmpty());
        }finally{screen.stop().destroy();}
    }

    @Test public void pausingBeforePromptCancelsSavedCast() throws Exception {
        if(!mobile())return;
        NearbyLink link=saved();
        ActivityController<FragmentActivity> screen=Robolectric.buildActivity(FragmentActivity.class).setup();
        try{
            RemoteSetup.connect(screen.get());
            assertTrue(RemoteSetup.connecting(screen.get()));
            screen.pause();
            assertFalse(RemoteSetup.connecting(screen.get()));
            handshake(link,true,true);
            assertTrue(commands(link).isEmpty());
        }finally{screen.stop().destroy();}
    }

    @Test public void stopBeforePromptCancelsSavedCast() throws Exception {
        if(!mobile())return;
        NearbyLink link=saved();
        ActivityController<FragmentActivity> screen=Robolectric.buildActivity(FragmentActivity.class).setup();
        try{
            Dialog before=ShadowDialog.getLatestDialog();
            RemoteSetup.connect(screen.get());
            screen.pause().stop().restart().start().resume();
            handshake(link,true,true);
            assertSame(before,ShadowDialog.getLatestDialog());
            assertTrue(commands(link).isEmpty());
        }finally{screen.pause().stop().destroy();}
    }

    @Test public void castWaitsForTheSelectedPeerAndRequestsControlOnce() throws Exception {
        NearbyLink link=saved();
        waitForSavedPeer();
        assertTrue(commands(link).isEmpty());
        handshake(link,true,true);
        assertFalse(waitingVisible(host));
        if(mobile()){
            JSONObject connect=commands(link).remove();
            assertEquals("connect",connect.getString("action"));
            assertTrue(connect.getBoolean("showTv"));
        }
        assertTrue(commands(link).isEmpty());
    }

    @Test public void stoppedHostCannotLaunchTvWhenHandshakeArrives() throws Exception {
        NearbyLink link=saved();
        ActivityController<FragmentActivity> screen=Robolectric.buildActivity(FragmentActivity.class).setup();
        try{
            waitForSavedPeer(screen.get());
            screen.pause().stop();
            handshake(link,true,true);
            assertFalse(waitingVisible(screen.get()));
            assertTrue(commands(link).isEmpty());
            assertEquals(ADDRESS,NearbyLink.prefs(host).getString("peer",null));
        }finally{screen.destroy();}
    }

    @Test public void rapidStopAndResumeDoesNotRestorePendingCast() throws Exception {
        NearbyLink link=saved();
        ActivityController<FragmentActivity> screen=Robolectric.buildActivity(FragmentActivity.class).setup();
        try{
            waitForSavedPeer(screen.get());
            ShadowLooper.shadowMainLooper().idle();
            assertTrue(waitingVisible(screen.get()));
            // Stop and return before the next scheduled connection check.
            screen.pause().stop().restart().start().resume();
            handshake(link,true,true);
            assertFalse(waitingVisible(screen.get()));
            assertTrue(commands(link).isEmpty());
            assertEquals(ADDRESS,NearbyLink.prefs(host).getString("peer",null));
        }finally{screen.pause().stop().destroy();}
    }

    @Test public void stoppedPhoneCannotLaunchAlreadyOnlineTv() throws Exception {
        if(!mobile())return;
        NearbyLink link=saved();
        handshake(link,true,true);
        ActivityController<FragmentActivity> screen=Robolectric.buildActivity(FragmentActivity.class).setup();
        try{
            screen.pause().stop();
            RemoteSetup.connect(screen.get());
            ShadowLooper.shadowMainLooper().idle();
            assertTrue(commands(link).isEmpty());
            assertEquals(ADDRESS,NearbyLink.prefs(host).getString("peer",null));
        }finally{screen.destroy();}
    }

    @Test public void cancellingBeforeHandshakeCannotLaunchTv() throws Exception {
        NearbyLink link=saved();
        waitForSavedPeer();
        find(waiting(host),"Cancel").performClick();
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
        if(!mobile())assertNotNull(find(dialog(),"Disconnect device"));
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

    @Test public void castIconKeepsGooglePairingOutOfYourTubeLinks() throws Exception {
        saved();
        new CastIcon(host).showOptions();
        View sheet=dialog();
        assertNotNull(find(sheet,"Show QR and TV code").getCompoundDrawablesRelative()[0]);
        assertNull(find(sheet,"YouTube app only"));
        assertNotNull(find(sheet,"Manage remote"));
        assertNotEquals(SettingsIcons.preference(host,"Show QR and TV code"),SettingsIcons.preference(host,"YouTube app only"));
        assertNull(find(sheet,"Nearby link"));
    }

    @Test public void choosingAndCancellingANewLinkNeverEnablesSync(){
        try{
            RemoteSetup.manage(host);
            find(dialog(),"Bluetooth").performClick();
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

    @Test public void wifiSetupIsAvailableWithBluetoothOff(){
        shadowOf(adapter).setEnabled(false);
        RemoteSetup.connect(host);
        TextView wifi=find(dialog(),mobile()?"Scan TV QR code":"Show QR and TV code");
        assertNotNull(wifi);
        assertTrue(wifi.isFocusable());
        if(mobile()){
            wifi.performClick();
            org.robolectric.shadows.ShadowActivity.IntentForResult scan=shadowOf(host).getNextStartedActivityForResult();
            assertEquals(PairScanner.REMOTE_REQUEST,scan.requestCode);
            assertTrue(scan.intent.getBooleanExtra(PairScanner.REMOTE,false));
            assertNotEquals(PairScanner.REQUEST,scan.requestCode);
            RemoteSetup.connect(host);
        }
        assertNotNull(find(dialog(),"Bluetooth"));
        find(dialog(),"Cancel").performClick();
        assertFalse(NearbyLink.hasPeer(host));
        assertNull(shadowOf(host).getNextStartedActivityForResult());
    }

    @Test public void revokedBluetoothPermissionDoesNotHideForgetLink() throws Exception {
        saved();
        RemoteSetup setup=ReflectionHelpers.callConstructor(RemoteSetup.class,
                ReflectionHelpers.ClassParameter.from(Activity.class,host),
                ReflectionHelpers.ClassParameter.from(boolean.class,false));
        setup.openBluetooth(host,false,false);
        assertNotNull(find(dialog(),mobile()?"Scan TV QR code":"Show QR and TV code"));
        find(dialog(),"Forget link").performClick();
        assertTrue(NearbyLink.hasPeer(host));
        find(dialog(),"Forget link").performClick();
        assertFalse(NearbyLink.hasPeer(host));
    }

    @Test public void castStartingDuringTvInvitationWithdrawsTheCode() throws Exception {
        if(mobile())return;
        NearbyLink link=saved();
        boolean[] cancelled={false};
        Dialog pairing=PairScanner.show(host,RemoteWifi.invite("192.168.0.1",NearbyPair.random()),
                "00001012345",180000,()->cancelled[0]=true,()->fail("An active cast is not an expired code"));
        try{
            assertTrue(pairing.isShowing());
            ReflectionHelpers.setField(link,"casting",true);
            shadowOf(android.os.Looper.getMainLooper()).idleFor(1100,java.util.concurrent.TimeUnit.MILLISECONDS);
            assertFalse(pairing.isShowing());
            assertTrue(cancelled[0]);
        }finally{pairing.dismiss();}
    }

    @Test public void filterSyncCannotLoseUnsentActions() throws Exception {
        NearbyLink link=saved();
        ReflectionHelpers.setField(link,"paused",true);
        commands(link).offer(new JSONObject().put("action","disconnect"));
        NearbyLink.changeSync(host,true);
        assertSame(link,NearbyLink.current());
        assertFalse(NearbyLink.prefs(host).getBoolean("sync",false));
        assertEquals("disconnect",commands(link).element().getString("action"));
    }

    @Test public void castStartingDuringNumberEntryExplainsWhyLinkCannotChange() throws Exception {
        if(!mobile())return;
        NearbyLink link=saved();
        RemoteSetup.connectCode(host);
        android.widget.EditText input=(android.widget.EditText)find(dialog(),"");
        input.setText("00001 012 345");
        ReflectionHelpers.setField(link,"casting",true);
        find(dialog(),"Link").performClick();
        assertEquals("Disconnect casting before changing the remote link.",
                org.robolectric.shadows.ShadowToast.getTextOfLatestToast());
        assertSame(link,NearbyLink.current());
        assertTrue(commands(link).isEmpty());
    }

    @Test public void savedBluetoothLinkCanSwitchWithoutEnablingBluetooth() throws Exception {
        NearbyLink bt=saved();
        shadowOf(adapter).setEnabled(false);
        RemoteSetup.manage(host);
        assertNotNull(find(dialog(),mobile()?"Scan TV QR code":"Show QR and TV code"));
        find(dialog(),"Cancel").performClick();
        assertSame(bt,NearbyLink.current());
        assertEquals(ADDRESS,NearbyLink.prefs(host).getString("peer",null));
    }

    @Test public void forgettingWhileSavingCannotResurrectEitherWifiLink() throws Exception {
        AppPrefs profile=AppPrefs.instance(host);
        android.content.SharedPreferences prefs=NearbyLink.wifiPrefs(host);
        RemoteWifi.Peer old=new RemoteWifi.Peer("192.168.1.3",NearbyPair.random(),NearbyPair.random(),"Original");
        RemoteWifi.Peer next=new RemoteWifi.Peer("192.168.1.4",NearbyPair.random(),NearbyPair.random(),"Replacement");
        old.save(prefs,profile.activeScope(),profile.castScope());
        long revision=NearbyLink.forgetRevision();
        java.util.Map<String,?> previous=prefs.getAll();
        NearbyLink.forget(host);
        next.save(prefs,profile.activeScope(),profile.castScope());
        RemoteWifiSetup.rollback(next,prefs,previous,revision);
        assertFalse(NearbyLink.wifi(host));
    }

    @Test public void wifiAndBluetoothKeepIndependentPermissionsAndFilterSettings() throws Exception {
        saved();
        NearbyLink.prefs(host).edit().putBoolean("sync",true).putString("base","kept").apply();
        AppPrefs profile=AppPrefs.instance(host);
        RemoteWifi.Peer peer=new RemoteWifi.Peer("192.168.1.3",NearbyPair.random(),NearbyPair.random(),"Family TV");
        peer.save(NearbyLink.wifiPrefs(host),profile.activeScope(),profile.castScope());
        shadowOf(adapter).setEnabled(false);
        assertTrue(NearbyLink.enabled(host));
        assertTrue(NearbyLink.permitted(host));
        assertFalse(NearbyLink.prefs(host).getBoolean("sync",true));
        assertEquals(peer.id(),RemoteWifi.Peer.load(NearbyLink.prefs(host)).id());
        RemoteSetup.manage(host);
        assertNotNull(find(dialog(),mobile()?"Scan TV QR code":"Show QR and TV code"));
        assertNull(find(dialog(),"Bluetooth settings"));
        NearbyLink.prefs(host).edit().putString("viewer","other").apply();
        assertFalse(NearbyLink.enabled(host));
        NearbyLink.forget(host);
        assertFalse(NearbyLink.wifi(host));
        assertEquals(ADDRESS,NearbyLink.prefs(host).getString("peer",null));
        assertTrue(NearbyLink.prefs(host).getBoolean("sync",false));
        assertEquals("kept",NearbyLink.prefs(host).getString("base",null));
    }

    @Test public void wifiIsIndependentOfTheBluetoothRuntimePermission() throws Exception {
        saved();
        AppPrefs profile=AppPrefs.instance(host);
        RemoteWifi.Peer wifi=new RemoteWifi.Peer("10.1.2.3",NearbyPair.random(),NearbyPair.random(),"TV");
        int sdk=android.os.Build.VERSION.SDK_INT;
        try{
            ReflectionHelpers.setStaticField(android.os.Build.VERSION.class,"SDK_INT",31);
            shadowOf(host.getApplication()).denyPermissions(NearbyLink.CONNECT);
            assertFalse(NearbyLink.permitted(host));
            wifi.save(NearbyLink.wifiPrefs(host),profile.activeScope(),profile.castScope());
            assertTrue(NearbyLink.permitted(host));
        }finally{
            ReflectionHelpers.setStaticField(android.os.Build.VERSION.class,"SDK_INT",sdk);
            NearbyLink.wifiPrefs(host).edit().clear().apply();
        }
    }

    @Test public void savedWifiLinkDoesNotNeedAnAdapterToCast() throws Exception {
        shadowOf(adapter).setEnabled(false);
        AppPrefs profile=AppPrefs.instance(host);
        new RemoteWifi.Peer("10.1.2.3",NearbyPair.random(),NearbyPair.random(),"Family TV")
                .save(NearbyLink.wifiPrefs(host),profile.activeScope(),profile.castScope());
        Constructor<NearbyLink> ctor=NearbyLink.class.getDeclaredConstructor(Context.class);
        ctor.setAccessible(true);
        NearbyLink link=ctor.newInstance(host);
        ReflectionHelpers.setStaticField(NearbyLink.class,"link",link);
        if(mobile()){
            RemoteSetup.connect(host);
            ShadowLooper.shadowMainLooper().idleFor(650,TimeUnit.MILLISECONDS);
        }
        else{
            RemoteSetup.manage(host);
            find(dialog(),"Retry").performClick();
        }
        assertNotNull(find(waiting(host),"Connecting to Family TV"));
        if(mobile())assertNotNull(find(waiting(host),"Options"));
        assertTrue(commands(link).isEmpty());
        handshake(link,true,true);
        if(mobile())assertTrue(commands(link).remove().getBoolean("showTv"));
        assertTrue(commands(link).isEmpty());
    }

    @Test public void tvCodeEntryIsAvailableWithoutBluetoothOrCamera(){
        if(!mobile())return;
        shadowOf(adapter).setEnabled(false);
        RemoteSetup.connect(host);
        TextView choice=find(dialog(),"Link with TV code");
        assertNotNull(choice);
        choice.performClick();
        assertNotNull(find(dialog(),"Link with TV code"));
        android.widget.EditText input=(android.widget.EditText)find(dialog(),"");
        assertNotNull(input);
        input.setText("123 456 789 012");
        find(dialog(),"Link").performClick();
        assertTrue(input.getError().toString().contains("Show QR and TV code"));
        assertNull(shadowOf(host).getNextStartedActivityForResult());
        find(dialog(),"Cancel").performClick();
        assertFalse(NearbyLink.hasPeer(host));
    }

    @Test public void scannerFallbackReturnsTheSameNumberWhenTheCameraIsUnavailable(){
        android.content.Intent intent=new android.content.Intent(host,PairScannerActivity.class)
                .putExtra(PairScanner.REMOTE,true);
        PairScannerActivity scanner=Robolectric.buildActivity(PairScannerActivity.class,intent).setup().get();
        try{
            find(scanner.getWindow().getDecorView(),"Link with TV code").performClick();
            android.widget.EditText field=(android.widget.EditText)find(dialog(),"");
            field.setText("00001 012 345");
            find(dialog(),"Link").performClick();
            assertEquals(Activity.RESULT_OK,shadowOf(scanner).getResultCode());
            assertEquals("00001012345",shadowOf(scanner).getResultIntent().getStringExtra(PairScanner.TOKEN));
        }finally{scanner.finish();}
    }

    @Test @Config(qualifiers="w960dp-h540dp-land-mdpi")
    public void tvShowsTheNumberBesideTheQrAndCancelsTheInvitation() throws Exception {
        String code="00001012345";
        String invite=RemoteWifi.invite("192.168.0.1",NearbyPair.random());
        boolean[] cancelled={false};
        Dialog pairing=PairScanner.show(host,invite,code,180000,()->cancelled[0]=true);
        try{
            View sheet=dialog();
            TextView digits=find(sheet,"00001 012 345");
            assertNotNull(digits);
            assertTrue(digits.isShown());
            assertEquals(invite,readTvQr(pairing));
            assertEquals("192.168.0.1",RemoteTvCode.address(RemoteTvCode.normalize(digits.getText().toString())));
            assertNull(find(sheet,invite));
            assertNull(find(sheet,"Show pairing text"));
            find(sheet,"Cancel").performClick();
            assertTrue(cancelled[0]);
        }finally{pairing.dismiss();}
    }

    @Test public void cancellingReplacementKeepsPendingActionsAndOriginalLink()throws Exception{
        NearbyLink link=saved();
        commands(link).offer(new JSONObject().put("action","add"));
        RemoteSetup.manage(host);
        find(dialog(),mobile()?"Scan TV QR code":"Show QR and TV code").performClick();
        assertNotNull(find(dialog(),"Replace the remote link?"));
        find(dialog(),"Cancel").performClick();
        assertEquals(ADDRESS,NearbyLink.prefs(host).getString("peer",null));
        assertEquals("add",commands(link).element().getString("action"));
        assertNull(shadowOf(host).getNextStartedActivityForResult());
    }

    @Test public void firstLinkOpensOnlyThePrivateScanner(){
        if(!mobile())return;
        RemoteSetup.scanCode(host);
        android.content.Intent scan=shadowOf(host).getNextStartedActivityForResult().intent;
        assertEquals(PairScannerActivity.class.getName(),scan.getComponent().getClassName());
        assertEquals(host.getPackageName(),scan.getComponent().getPackageName());
        assertTrue(scan.getBooleanExtra(PairScanner.REMOTE,false));
        assertNull(scan.getData());
        assertNull(scan.getAction());
        RemoteSetup.scanResult(host,PairScanner.REMOTE_REQUEST,Activity.RESULT_OK,
                scan.putExtra(PairScanner.TOKEN,"https://www.youtube.com/activate"));
        shadowOf(android.os.Looper.getMainLooper()).idle();
        assertFalse(NearbyLink.hasPeer(host));
        assertNull(shadowOf(host).getNextStartedActivityForResult());
    }

    @Test public void aLateScannerResultCannotConsumeANewerRequest(){
        if(!mobile())return;
        RemoteSetup.manage(host);
        find(dialog(),mobile()?"Scan TV QR code":"Show QR and TV code").performClick();
        android.content.Intent first=shadowOf(host).getNextStartedActivityForResult().intent;
        RemoteSetup.connect(host);
        find(dialog(),mobile()?"Scan TV QR code":"Show QR and TV code").performClick();
        android.content.Intent next=shadowOf(host).getNextStartedActivityForResult().intent;
        assertNotEquals(first.getStringExtra(PairScanner.SCAN_ID),next.getStringExtra(PairScanner.SCAN_ID));
        RemoteSetup.scanResult(host,PairScanner.REMOTE_REQUEST,Activity.RESULT_CANCELED,first);
        assertNotNull(ReflectionHelpers.getStaticField(RemoteSetup.class,"scanning"));
        RemoteSetup.scanResult(host,PairScanner.REMOTE_REQUEST,Activity.RESULT_CANCELED,next);
        assertNull(ReflectionHelpers.getStaticField(RemoteSetup.class,"scanning"));
    }

    @Test public void manualEntrySurvivesRecreationWithoutSavingDigits(){
        android.content.Intent intent=new android.content.Intent(host,PairScannerActivity.class)
                .putExtra(PairScanner.REMOTE,true).putExtra(PairScanner.SCAN_ID,"rotation");
        org.robolectric.android.controller.ActivityController<PairScannerActivity> scanner=
                Robolectric.buildActivity(PairScannerActivity.class,intent).setup();
        try{
            find(scanner.get().getWindow().getDecorView(),"Link with TV code").performClick();
            ((android.widget.EditText)find(dialog(),"")).setText("00001");
            scanner.recreate();
            android.widget.EditText field=(android.widget.EditText)find(dialog(),"");
            assertNotNull(field);
            field.setText("٠٠٠٠١ ٠١٢ ٣٤٥");
            find(dialog(),"Link").performClick();
            android.content.Intent result=shadowOf(scanner.get()).getResultIntent();
            assertEquals("rotation",result.getStringExtra(PairScanner.SCAN_ID));
            assertEquals("00001012345",result.getStringExtra(PairScanner.TOKEN));
        }finally{scanner.pause().stop().destroy();}
    }

    @Test public void aNewViewerCannotInheritThePreviousCast()throws Exception{
        NearbyLink link=saved();
        ReflectionHelpers.setField(link,"receiver","old");
        ReflectionHelpers.setField(link,"casting",true);
        JSONObject reply=new JSONObject().put("receiver","new").put("available",true).put("protocol",2)
                .put("casting",false).put("requiresConnect",true);
        ReflectionHelpers.callInstanceMethod(link,"accept",
                ReflectionHelpers.ClassParameter.from(JSONObject.class,reply),
                ReflectionHelpers.ClassParameter.from(JSONObject.class,null));
        assertFalse(NearbyLink.casting());
        assertTrue(commands(link).isEmpty());
    }

    @Test public void fastPairingDoesNotFlashFinishingDialog(){
        if(!mobile())return;
        RemoteSetup setup=ReflectionHelpers.callConstructor(RemoteSetup.class,
                ReflectionHelpers.ClassParameter.from(Activity.class,host),
                ReflectionHelpers.ClassParameter.from(boolean.class,true));
        RemoteWifiSetup wifi=new RemoteWifiSetup(host,setup);
        Dialog progress=new YourTubeDialog.Builder(host).setTitle("Link over Wi-Fi").show();
        ReflectionHelpers.setField(wifi,"dialog",progress);
        boolean accepted=ReflectionHelpers.callInstanceMethod(wifi,"beginCommit");
        assertTrue(accepted);
        assertFalse(progress.isShowing());
        ShadowLooper.shadowMainLooper().idleFor(200,TimeUnit.MILLISECONDS);
        ReflectionHelpers.callInstanceMethod(wifi,"dismiss");
        ShadowLooper.shadowMainLooper().idleFor(600,TimeUnit.MILLISECONDS);
        assertSame(progress,ShadowDialog.getLatestDialog());
    }

    @Test public void stoppingAfterApprovalKeepsTheQueuedCompletion(){
        RemoteSetup setup=ReflectionHelpers.callConstructor(RemoteSetup.class,
                ReflectionHelpers.ClassParameter.from(Activity.class,host),
                ReflectionHelpers.ClassParameter.from(boolean.class,true));
        RemoteWifiSetup wifi=new RemoteWifiSetup(host,setup);
        ReflectionHelpers.setField(wifi,"committing",true);
        android.os.Handler main=ReflectionHelpers.getField(wifi,"main");
        boolean[] completed={false};
        main.post(()->completed[0]=true);
        wifi.onStateChanged(null,androidx.lifecycle.Lifecycle.Event.ON_STOP);
        ShadowLooper.shadowMainLooper().idle();
        assertTrue(completed[0]);
    }

    @Test public void savedTvCastRequiresConfirmationBeforeDiscardingPendingActions() throws Exception {
        if(mobile())return;
        NearbyLink link=saved();
        commands(link).offer(new JSONObject().put("action","add"));
        CastIcon icon=new CastIcon(host);
        host.setContentView(icon);
        assertTrue(icon.isAttachedToWindow());
        assertTrue(icon.performClick());
        View options=dialog();
        assertNotNull(find(options,"Manage remote"));
        assertNull(find(options,"Bluetooth"));
        assertNull(find(options,"YouTube app only"));
        find(options,"Show QR and TV code").performClick();
        assertNotNull(find(dialog(),"Replace the remote link?"));
        find(dialog(),"Cancel").performClick();
        assertEquals(ADDRESS,NearbyLink.prefs(host).getString("peer",null));
        assertEquals("add",commands(link).element().getString("action"));
    }

    private String readTvQr(Dialog pairing){
        View decor=pairing.getWindow().getDecorView();
        int width=pairing.getWindow().getAttributes().width;
        decor.measure(View.MeasureSpec.makeMeasureSpec(width>0?width:960,View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(540,View.MeasureSpec.AT_MOST));
        decor.layout(0,0,decor.getMeasuredWidth(),decor.getMeasuredHeight());
        java.util.ArrayList<View> images=new java.util.ArrayList<>();
        decor.findViewsWithText(images,"Private pairing QR code",View.FIND_VIEWS_WITH_CONTENT_DESCRIPTION);
        assertEquals(1,images.size());
        android.widget.ImageView qr=(android.widget.ImageView)images.get(0);
        assertTrue(qr.isShown());
        assertEquals(qr.getWidth(),qr.getHeight());
        // Check each clipping ancestor inside the dialog. The JVM has no window compositor.
        android.graphics.Rect bounds=new android.graphics.Rect(0,0,qr.getWidth(),qr.getHeight());
        for(View v=qr;v.getParent() instanceof View;v=(View)v.getParent()){
            View parent=(View)v.getParent();
            bounds.offset(v.getLeft()-parent.getScrollX(),v.getTop()-parent.getScrollY());
            assertTrue(bounds.left>=0 && bounds.top>=0);
            assertTrue(bounds.right<=parent.getWidth() && bounds.bottom<=parent.getHeight());
        }
        android.graphics.Bitmap bitmap=((android.graphics.drawable.BitmapDrawable)qr.getDrawable()).getBitmap();
        int size=bitmap.getWidth();
        assertEquals(size,qr.getWidth());
        int[] pixels=new int[size*size];
        bitmap.getPixels(pixels,0,size,0,0,size,size);
        byte[] frame=new byte[pixels.length];
        for(int i=0;i<pixels.length;i++)frame[i]=(byte)pixels[i];
        return PairScannerActivity.decode(frame,size,size);
    }

    @Test @Config(qualifiers="w960dp-h540dp-land-mdpi")
    public void longerTvCodeAndScanUseTheSameNetworkAddress() throws Exception {
        String address="172.31.255.254";
        String code=RemoteTvCode.create(address);
        String invite=RemoteWifi.invite(address,NearbyPair.random());
        Dialog pairing=PairScanner.show(host,invite,code,180000,()->{});
        try{
            TextView digits=find(dialog(),RemoteTvCode.display(code));
            assertEquals(invite,readTvQr(pairing));
            assertEquals(address,RemoteTvCode.address(RemoteTvCode.normalize(digits.getText().toString())));
            assertEquals(1,digits.getLineCount());
        }finally{pairing.dismiss();}
    }

    @Test public void activeWiredOrWirelessTvAddressIsPreferredOverOtherInterfaces() throws Exception {
        android.net.LinkProperties links=new android.net.LinkProperties();
        for(String ip:new String[]{"2001:db8::1","192.168.1.51"}){
            java.net.InetAddress address=java.net.InetAddress.getByName(ip);
            android.net.LinkAddress entry=ReflectionHelpers.callConstructor(android.net.LinkAddress.class,
                ReflectionHelpers.ClassParameter.from(java.net.InetAddress.class,address),
                ReflectionHelpers.ClassParameter.from(int.class,address instanceof java.net.Inet4Address?24:64));
            ReflectionHelpers.callInstanceMethod(links,"addLinkAddress",ReflectionHelpers.ClassParameter.from(android.net.LinkAddress.class,entry));
        }
        android.net.NetworkCapabilities caps=new android.net.NetworkCapabilities();
        assertNull(RemoteWifiSetup.activeAddress(caps,links));
        for(int transport:new int[]{android.net.NetworkCapabilities.TRANSPORT_ETHERNET,
                android.net.NetworkCapabilities.TRANSPORT_WIFI,android.net.NetworkCapabilities.TRANSPORT_VPN}){
            ReflectionHelpers.callInstanceMethod(caps,"addTransportType",ReflectionHelpers.ClassParameter.from(int.class,transport));
            assertEquals(transport==android.net.NetworkCapabilities.TRANSPORT_VPN?null:"192.168.1.51",
                    RemoteWifiSetup.activeAddress(caps,links));
        }
    }

    @Test public void approvalTimeoutOffersAFreshCodeWithoutReplacingTheLink()throws Exception{
        saved();
        RemoteSetup setup=ReflectionHelpers.callConstructor(RemoteSetup.class,
                ReflectionHelpers.ClassParameter.from(Activity.class,host),
                ReflectionHelpers.ClassParameter.from(boolean.class,true));
        RemoteWifiSetup wifi=new RemoteWifiSetup(host,setup);
        Runnable timeout=ReflectionHelpers.getField(wifi,"decisionTimeout");
        timeout.run();
        assertNotNull(find(dialog(),RemoteWifiSetup.Failure.APPROVAL.message));
        assertEquals(ADDRESS,NearbyLink.prefs(host).getString("peer",null));
        assertNotNull(find(dialog(),mobile()?"Link with TV code":"Try again"));
    }

    @Test public void failureKeepsAnActionablePathBackToTheRightCode(){
        RemoteSetup setup=ReflectionHelpers.callConstructor(RemoteSetup.class,
                ReflectionHelpers.ClassParameter.from(Activity.class,host),
                ReflectionHelpers.ClassParameter.from(boolean.class,true));
        RemoteWifiSetup wifi=new RemoteWifiSetup(host,setup);
        for(RemoteWifiSetup.Failure failure:RemoteWifiSetup.Failure.values()){
            wifi.showFailure(failure);
            assertNotNull(find(dialog(),failure.message));
            if(mobile()){
                assertNotNull(find(dialog(),"Scan TV QR code"));
                find(dialog(),"Link with TV code").performClick();
                assertNotNull(find(dialog(),"Link"));
                find(dialog(),"Cancel").performClick();
            }else{
                assertNotNull(find(dialog(),"Try again"));
                find(dialog(),"Close").performClick();
            }
            assertFalse(NearbyLink.hasPeer(host));
        }
    }

    @org.robolectric.annotation.Implements(value=RemoteWifiSetup.class,isInAndroidSdk=false)
    public static class FakeAddress {
        @org.robolectric.annotation.Implementation protected static String address(Context context){return "192.168.0.42";}
    }

    @org.robolectric.annotation.Implements(value=NearbyPairTls.class,isInAndroidSdk=false)
    public static class FakeIdentity {
        @org.robolectric.annotation.Implementation protected static NearbyPairTls load(Context context)throws Exception{
            RemoteWifiTest.ephemeralIdentity();
            return ReflectionHelpers.getStaticField(RemoteWifiTest.class,"tv");
        }
    }

    @org.robolectric.annotation.Implements(value=RemoteWifi.class,isInAndroidSdk=false)
    public static class FakeListener {
        static volatile String invitation,digits;
        static final java.util.concurrent.CountDownLatch closed=new java.util.concurrent.CountDownLatch(1);
        @org.robolectric.annotation.Implementation protected void listen(NearbyPairTls identity,boolean pairing) {}
        @org.robolectric.annotation.Implementation protected void receive(NearbyPairTls identity,String invite,String number,
                String tv,RemoteWifi.Allow allow,RemoteWifi.PeerAction commit)throws Exception {
            digits=number;
            invitation=invite;
            closed.await(6,TimeUnit.SECONDS);
        }
        @org.robolectric.annotation.Implementation protected void close(){closed.countDown();}
    }

    @Test @Config(qualifiers="w960dp-h540dp-land-mdpi",shadows={FakeAddress.class,FakeIdentity.class,FakeListener.class})
    public void castClickReachesTheListeningTvInvitationWithBluetoothOff()throws Exception{
        if(mobile())return;
        shadowOf(adapter).setEnabled(false);
        CastIcon icon=new CastIcon(host);
        host.setContentView(icon);
        assertTrue(icon.isAttachedToWindow());
        assertFalse(NearbyLink.hasPeer(host));
        // First-time TV pairing goes straight to the invitation on a single click.
        assertTrue(icon.performClick());
        long end=System.nanoTime()+TimeUnit.SECONDS.toNanos(5);
        try{
            while(FakeListener.invitation==null && System.nanoTime()<end){
                ShadowLooper.shadowMainLooper().idle();
                Thread.sleep(10);
            }
            assertNotNull(FakeListener.invitation);
            assertEquals(FakeListener.invitation,readTvQr(ShadowDialog.getLatestDialog()));
            assertNotNull(find(dialog(),RemoteTvCode.display(FakeListener.digits)));
            assertEquals("192.168.0.42",RemoteTvCode.address(FakeListener.digits));
            find(dialog(),"Cancel").performClick();
            assertTrue(FakeListener.closed.await(2,TimeUnit.SECONDS));
            assertFalse(NearbyLink.hasPeer(host));
        }finally{FakeListener.closed.countDown();}
    }

    @Test public void inputWakesIdleSenderWithoutSpendingTheReceipt()throws Exception{
        NearbyLink link=saved();
        handshake(link,true,true);
        ReflectionHelpers.setField(link,"state",new JSONObject().put("receiver","test")
                .put("current",new JSONObject().put("id","test-video")).put("queuePosition",1).put("revision",1));
        java.util.concurrent.FutureTask<Void> wait=new java.util.concurrent.FutureTask<>(()->{
            ReflectionHelpers.callInstanceMethod(link,"waitForInput");
            return null;
        });
        Thread sender=new Thread(wait,"Test remote idle");
        sender.start();
        try{
            long deadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(2);
            while(sender.getState()!=Thread.State.TIMED_WAITING && !wait.isDone() && System.nanoTime()<deadline)
                Thread.sleep(2);
            assertFalse(wait.isDone());
            NearbyLink.command("pause",null,0);
            wait.get(500,TimeUnit.MILLISECONDS);
            assertEquals("pause",commands(link).element().getString("action"));
        }finally{wait.cancel(true);}
    }
}
