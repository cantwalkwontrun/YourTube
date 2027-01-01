package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothClass;
import android.bluetooth.BluetoothDevice;
import android.content.ActivityNotFoundException;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.Context;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.PlaybackPresenter;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelUuid;
import android.os.SystemClock;
import android.provider.Settings;
import android.widget.Toast;
import androidx.lifecycle.Lifecycle;
import androidx.lifecycle.LifecycleEventObserver;
import androidx.lifecycle.LifecycleOwner;
import com.liskovsoft.smartyoutubetv2.common.misc.MotherActivity;
import com.liskovsoft.smartyoutubetv2.common.prefs.AccountsData;
import com.liskovsoft.smartyoutubetv2.common.prefs.AppPrefs;
import com.liskovsoft.smartyoutubetv2.common.prefs.GeneralData;
import com.liskovsoft.smartyoutubetv2.common.utils.YourTubeDialog;
import com.liskovsoft.smartyoutubetv2.tv.R;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/** One user-initiated setup. Opening Settings never starts playback on another screen. */
@SuppressLint("MissingPermission")
public final class RemoteSetup {
    private static final int ACCESS=827, SETTINGS=828;
    static final String SHOW_CODE="Show QR and TV code";
    static final String SCAN="Scan TV QR code";
    static final String TV_CODE="Link with TV code";
    private static final String TV_BLUETOOTH="On the TV, open Settings → Queue and casting → YourTube remote → Bluetooth. Select this device.";
    private static final String PHONE_BLUETOOTH="On your phone or tablet, open YourTube → Settings → Watch on TV → Pairing options → Bluetooth. Choose this TV.";
    private static final Handler MAIN=new Handler(Looper.getMainLooper());
    private static RemoteSetup scanning;
    static final long CAST_PROMPT_DELAY_MS=600;
    private static RemoteSetup pendingCast;
    private final WeakReference<Activity> host;
    private final String scope, account;
    private final boolean phone, cast;
    private String peer;
    private boolean bluetoothSelected;
    private String scanId;

    private NearbyLink pendingPeer;
    static boolean connecting(Activity a){
        return pendingCast!=null && pendingCast.host.get()==a && pendingCast.valid(a)
                && pendingCast.pendingPeer==NearbyLink.current();
    }
    static void connect(Activity a){
        if(!connecting(a))new RemoteSetup(a,true).open(false);
    }
    static void showCode(Activity a){
        RemoteSetup setup=new RemoteSetup(a,false);
        if(!setup.phone)setup.directWifi(a);
    }

    static void scanForSettings(Activity a){
        RemoteSetup setup=new RemoteSetup(a,false);
        if(setup.phone)setup.directWifi(a);
    }

    static void scanCode(Activity a){
        RemoteSetup setup=new RemoteSetup(a,true);
        if(setup.phone)setup.directWifi(a);
    }

    private void directWifi(Activity a){
        if(peer!=null && !NearbyLink.enabled(a))open(false);
        else wifi(a);
    }

    static void connectCode(Activity a){
        connectCode(a,true);
    }

    static void connectCode(Activity a,boolean fromCast){
        RemoteSetup setup=new RemoteSetup(a,fromCast);
        if(setup.peer!=null && !NearbyLink.enabled(a))setup.open(false);
        else setup.enterCode(a);
    }
    static void manage(Activity a){new RemoteSetup(a,false).open(false);}

    private RemoteSetup(Activity a,boolean fromCast){
        host=new WeakReference<>(a);
        phone="app.yourtube.mobile".equals(a.getPackageName());
        cast=phone && fromCast;
        AppPrefs profile=AppPrefs.instance(a);
        scope=profile.activeScope();
        account=profile.castScope();
        peer=NearbyLink.prefs(a).getString("peer",null);
    }

    boolean valid(Activity a){
        return a!=null && !a.isFinishing() && !a.isDestroyed() && eligible(a);
    }

    boolean eligible(Context a){
        return !GeneralData.instance(a).isChildModeEnabled() && AccountsData.instance(a).isPasswordAccepted()
                && scope.equals(AppPrefs.instance(a).activeScope()) && account.equals(AppPrefs.instance(a).castScope())
                && Objects.equals(peer,NearbyLink.prefs(a).getString("peer",null));
    }

    private void open(boolean returned){
        Activity a=host.get();
        if(!valid(a))return;
        if(peer!=null && !NearbyLink.enabled(a)){
            new YourTubeDialog.Builder(a).setTitle("Remote linked to another profile")
                    .setMessage("Switch to the profile you used to set up the remote, or forget this link.")
                    .setPositiveButton("Forget link",(d,i)->forget(a)).setNegativeButton("Close",null).show();
            return;
        }
        if(NearbyLink.wifi(a)){
            saved(a,NearbyLink.prefs(a).getString("name",phone?"TV":"Phone or tablet"),returned);
            return;
        }
        if(!phone && !bluetoothSelected && NearbyLink.casting() && NearbyLink.retryPaused()){
            manageSaved(a,"YourTube remote");
            return;
        }
        openBluetooth(a,returned,NearbyLink.permitted(a));
    }

    void openBluetooth(Activity a,boolean returned,boolean permitted){
        if(!bluetoothSelected && (peer==null || !permitted)){
            YourTubeDialog.Builder choices=new YourTubeDialog.Builder(a).setTitle(phone?"Connect to a TV":"Connect a phone")
                    .setMessage(phone?"On your TV, open YourTube and choose Cast. Use the same home network on both devices.":
                            "Scan or enter the code in YourTube on your phone or tablet. A wired TV works too.")
                    .setItemIcon(SettingsIcons::attach)
                    .setItems(phone?new String[]{SCAN,TV_CODE,"Bluetooth"}:new String[]{SHOW_CODE,"Bluetooth"},(d,i)->{
                        if(!valid(a))return;
                        if(i==0)wifi(a);
                        else if(phone && i==1)enterCode(a);
                        else{bluetoothSelected=true;open(false);}
                    }).setNegativeButton("Cancel",null);
            // Forgetting a saved Bluetooth link never needs Nearby devices permission.
            if(peer!=null)choices.setNeutralButton("Forget link",(d,i)->forget(a));
            choices.show();
            return;
        }
        if(!permitted){
            if(returned || !(a instanceof MotherActivity) || Build.VERSION.SDK_INT<31){
                recovery(a,"Allow Nearby devices","In app settings, choose Permissions and allow Nearby devices to use Bluetooth.")
                        .setPositiveButton("App settings",(d,i)->settings(true)).show();
                return;
            }
            ((MotherActivity)a).addOnPermissions((code,names,results)->{
                if(code==ACCESS)MAIN.post(()->open(true));
            });
            a.requestPermissions(new String[]{NearbyLink.CONNECT},ACCESS);
            return;
        }
        try{
            BluetoothAdapter adapter=BluetoothAdapter.getDefaultAdapter();
            if(adapter==null){
                recovery(a,"Bluetooth unavailable","Use Wi-Fi to link your devices instead.").show();
                return;
            }
            if(!adapter.isEnabled()){bluetooth(a,"Turn on Bluetooth, then return to YourTube.");return;}
            if(peer==null){devices(a,adapter);return;}
            BluetoothDevice saved=null;
            for(BluetoothDevice device:adapter.getBondedDevices()){
                if(peer.equals(device.getAddress())){saved=device;break;}
            }
            if(saved==null){
                bluetooth(a,"Pair your devices again in Bluetooth settings, then return to YourTube.");
                return;
            }
            saved(a,label(saved),returned);
        }catch(SecurityException | IllegalArgumentException unavailable){
            bluetooth(a,"Check that Bluetooth is on and your devices are paired.");
        }
    }

    private void saved(Activity a,String name,boolean returned){
        if((cast && !NearbyLink.retryPaused()) || returned){
            NearbyLink.retry(a);
            waitForLink(a,name,false);
        }else manageSaved(a,name);
    }

    private void enterCode(Activity a){
        if(!phone || !canPair(a))return;
        confirmReplacement(a,()->promptNumber(a));
    }

    private void promptNumber(Activity a){
        askCode(a,number->{
            if(canPair(a))new RemoteWifiSetup(a,this).start(number);
        });
    }

    void retryWifi(Activity a,boolean manual){
        if(!valid(a) || NearbyLink.casting())return;
        if(manual)enterCode(a);
        else wifi(a);
    }

    private void confirmReplacement(Activity a,Runnable proceed){
        boolean pending=NearbyLink.pendingChanges();
        boolean sync=NearbyLink.wifi(a) && NearbyLink.prefs(a).getBoolean("sync",true);
        if(!pending && !sync){proceed.run();return;}
        String message=(pending?"Unsent remote actions will be discarded. ":"")+
                (sync?"Home filters will stay on this device. Turn sync back on for the new link.":"");
        new YourTubeDialog.Builder(a).setTitle("Replace the remote link?").setMessage(message.trim())
                .setNegativeButton("Cancel",null).setPositiveButton("Continue",(d,i)->{
                    if(canPair(a))proceed.run();
                }).show();
    }

    interface NumberAction { void entered(String digits); }

    static YourTubeDialog askCode(Activity a,NumberAction callback){
        android.widget.EditText field=new android.widget.EditText(a);
        field.setHint(R.string.yt_remote_code);
        field.setSaveEnabled(false);
        field.setSingleLine();
        field.setTextColor(android.graphics.Color.WHITE);
        field.setHintTextColor(0xffa6a7af);
        field.setTextDirection(android.view.View.TEXT_DIRECTION_LTR);
        // Keep the numeric keyboard, but validate pasted text and localized digits as a whole.
        field.setRawInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        field.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_DONE);
        YourTubeDialog dialog=new YourTubeDialog.Builder(a).setTitle(TV_CODE)
                .setMessage("On the TV, open Cast in YourTube. Enter the number beside the QR code, including any leading zeros.")
                .setView(field).setNegativeButton("Cancel",null).setPositiveButton("Link",null).create();
        if(dialog.getWindow()!=null)dialog.getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE);
        dialog.show();
        android.view.View link=dialog.getButton(DialogInterface.BUTTON_POSITIVE);
        link.setOnClickListener(v->{
            String number=RemoteTvCode.normalize(field.getText().toString());
            if(RemoteTvCode.address(number)==null){
                field.setError(number.length()==12?"That looks like a YouTube app code. Open Cast in YourTube on the TV. For a saved link, select Show QR and TV code.":"Check the digits on your TV.");
                return;
            }
            dialog.dismiss();
            callback.entered(number);
        });
        field.setOnEditorActionListener((v,action,event)->action==android.view.inputmethod.EditorInfo.IME_ACTION_DONE && link.performClick());
        field.requestFocus();
        return dialog;
    }

    private boolean canPair(Activity a){
        return valid(a) && castIdle(a);
    }

    private static boolean castIdle(Activity a){
        if(!NearbyLink.casting())return true;
        Toast.makeText(a,"Disconnect casting before changing the remote link.",Toast.LENGTH_LONG).show();
        return false;
    }

    private void wifi(Activity a){
        if(canPair(a))confirmReplacement(a,()->startWifi(a));
    }

    private void startWifi(Activity a){
        if(!phone){
            new RemoteWifiSetup(a,this).start(null);
            return;
        }
        scanId=java.util.UUID.randomUUID().toString();
        Intent scan=new Intent(a,PairScannerActivity.class).putExtra(PairScanner.REMOTE,true)
                .putExtra(PairScanner.SCAN_ID,scanId);
        try{
            a.startActivityForResult(scan,PairScanner.REMOTE_REQUEST,new Bundle());
            scanning=this;
        }catch(ActivityNotFoundException | SecurityException unavailable){
            Toast.makeText(a,"Scanner unavailable. Enter the TV code instead.",Toast.LENGTH_LONG).show();
            promptNumber(a);
        }
    }

    // The caller may have been recreated while the camera was open.
    public static void scanResult(Activity a,int request,int result,Intent data){
        if(request!=PairScanner.REMOTE_REQUEST)return;
        RemoteSetup initial=scanning;
        if(initial==null){
            if(result==Activity.RESULT_OK && !a.isFinishing() && !a.isDestroyed())
                Toast.makeText(a,"Link interrupted. Tap Cast to scan the TV again.",Toast.LENGTH_LONG).show();
            return;
        }
        if(data==null || !initial.scanId.equals(data.getStringExtra(PairScanner.SCAN_ID)))return;
        scanning=null;
        if(result!=Activity.RESULT_OK)return;
        String code=data.getStringExtra(PairScanner.TOKEN);
        MAIN.post(()->{
            if(initial.valid(a) && (RemoteWifi.validCode(code) || RemoteTvCode.address(code)!=null)){
                if(castIdle(a))new RemoteWifiSetup(a,new RemoteSetup(a,initial.cast)).start(code);
            }else if(!a.isFinishing() && !a.isDestroyed()){
                Toast.makeText(a,"Scan the TV code again to link this profile.",Toast.LENGTH_LONG).show();
            }
        });
    }

    void savePeer(Context context,RemoteWifi.Peer selected)throws java.io.IOException{
        selected.save(NearbyLink.wifiPrefs(context),scope,account);
    }

    boolean acceptSavedPeer(Context context,RemoteWifi.Peer selected){
        String previous=peer;
        peer=selected.id();
        if(eligible(context) && !NearbyLink.casting())return true;
        peer=previous;
        return false;
    }

    void paired(Activity a,RemoteWifi.Peer selected){
        if(!valid(a) || NearbyLink.casting())return;
        NearbyLink.activateSavedWifi(a);
        waitForLink(a,selected.name,false);
    }

    private void settings(boolean permission){
        Activity a=host.get();
        if(!valid(a))return;
        Intent intent=permission ? new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package",a.getPackageName(),null)) : new Intent(Settings.ACTION_BLUETOOTH_SETTINGS);
        try{
            a.startActivityForResult(intent,SETTINGS,new Bundle());
            if(a instanceof MotherActivity)((MotherActivity)a).addOnResult((code,result,data)->{
                if(code==SETTINGS)MAIN.post(()->open(true));
            });
        }catch(ActivityNotFoundException | SecurityException unavailable){
            Toast.makeText(a,phone?"Open Android settings, then return to YourTube → Settings → Watch on TV.":
                    "Open Android settings, then return to YourTube → Settings → Queue and casting → YourTube remote.",Toast.LENGTH_LONG).show();
        }
    }

    private YourTubeDialog.Builder recovery(Activity a,String title,String message){
        YourTubeDialog.Builder dialog=new YourTubeDialog.Builder(a).setTitle(title)
                .setMessage(message).setNegativeButton("Cancel",null);
        dialog.setItemIcon(SettingsIcons::attach).setItems(phone?new String[]{SCAN,TV_CODE}:new String[]{SHOW_CODE},
                (d,i)->{if(i==0)wifi(a);else enterCode(a);});
        if(peer!=null)dialog.setNeutralButton("Forget link",(d,i)->forget(a));
        return dialog;
    }

    private void bluetooth(Activity a,String message){
        recovery(a,phone?"Connect to a TV":"Connect a phone",message)
                .setPositiveButton("Bluetooth settings",(d,i)->settings(false)).show();
    }

    private String label(BluetoothDevice device){
        String fallback=NearbyTargets.label(device.getName(),phone?"TV":"Phone or tablet");
        return NearbyTargets.label(Build.VERSION.SDK_INT>=30?device.getAlias():null,fallback);
    }

    private static boolean advertised(BluetoothDevice device){
        ParcelUuid[] services=device.getUuids();
        if(services!=null)for(ParcelUuid service:services)
            if(service!=null && NearbyLink.SERVICE.equals(service.getUuid()))return true;
        return false;
    }

    private void devices(Activity a,BluetoothAdapter adapter){
        List<BluetoothDevice> unknown=new ArrayList<>();
        List<String> labels=new ArrayList<>();
        List<BluetoothDevice> devices=new ArrayList<>();
        for(BluetoothDevice device:adapter.getBondedDevices()){
            if(device.getType()==BluetoothDevice.DEVICE_TYPE_LE)continue;
            String name=label(device);
            BluetoothClass info=device.getBluetoothClass();
            int kind=info==null?0:info.getDeviceClass();
            // Never classify a device using the placeholder “TV” from label().
            if(phone && !NearbyTargets.television(kind,Build.VERSION.SDK_INT>=30?device.getAlias():null,false,advertised(device)) &&
                    !NearbyTargets.television(kind,device.getName(),false,false)){
                if(NearbyTargets.generic(kind))unknown.add(device);
                continue;
            }
            if(!phone && !NearbyTargets.handheld(kind))continue;
            int at=Collections.binarySearch(labels,name,String.CASE_INSENSITIVE_ORDER);
            if(at<0)at=-at-1;
            labels.add(at,name);
            devices.add(at,device);
        }
        if(devices.isEmpty() && unknown.isEmpty()){
            bluetooth(a,phone?"Pair your phone or tablet with the TV in Bluetooth settings, then come back here.":
                    "Pair your phone or tablet with this TV in Bluetooth settings, then come back here.");
            return;
        }
        String[] names=NearbyTargets.distinctLabels(labels);
        YourTubeDialog.Builder dialog=new YourTubeDialog.Builder(a).setTitle(phone?"Connect to a TV":"Choose your phone or tablet")
                .setMessage(devices.isEmpty()?"No TV found. "+TV_BLUETOOTH+" Then tap Check again.":
                        phone?TV_BLUETOOTH:PHONE_BLUETOOTH)
                .setItemIcon((row,value,size,gap)->SettingsIcons.attachResource(row,phone?R.drawable.yt_pref_display:R.drawable.yt_pref_bluetooth,size,gap))
                .setItems(names,(d,index)->{
                    if(!valid(a) || NearbyLink.hasPeer(a) || !NearbyLink.permitted(a))return;
                    peer=devices.get(index).getAddress();
                    NearbyLink.pair(a,peer);
                    waitForLink(a,names[index],true);
                })
                .setPositiveButton("Bluetooth settings",(d,i)->settings(false)).setNegativeButton("Cancel",null);
        if(!unknown.isEmpty())dialog.setNeutralButton("Check again",(d,i)->checkServices(a,unknown));
        dialog.show();
    }

    // Only query already bonded, generic Android boxes on an explicit request.
    private void checkServices(Activity a,List<BluetoothDevice> unknown){
        if(!valid(a))return;
        YourTubeDialog progress=new YourTubeDialog.Builder(a).setTitle("Looking for your TV")
                .setMessage("Checking paired devices for YourTube…").setNegativeButton("Cancel",null).show();
        Runnable finish=()->{
            if(!progress.isShowing())return;
            progress.dismiss();
            open(false);
        };
        progress.setOnDismissListener(d->MAIN.removeCallbacks(finish));
        try{
            for(BluetoothDevice device:unknown)device.fetchUuidsWithSdp();
            MAIN.postDelayed(finish,6000);
        }catch(SecurityException denied){
            progress.dismiss();
            open(true);
        }
    }

    private void manageSaved(Activity a,String name){
        boolean sync=NearbyLink.prefs(a).getBoolean("sync",true);
        boolean ready=NearbyLink.online() && !NearbyLink.retryPaused();
        List<String> options=new ArrayList<>();
        if(!ready)options.add("Retry");
        else if(phone && !NearbyLink.casting())options.add("Cast to "+name);
        boolean wifi=NearbyLink.wifi(a);
        Object session=NearbyLink.castSession();
        Object video=session==null?null:PlaybackPresenter.instance(a).getVideo();
        boolean interrupted=!phone && NearbyLink.casting() && NearbyLink.retryPaused();
        if(interrupted)options.add("Disconnect device");
        if(!NearbyLink.casting()){
            options.add(phone?SCAN:SHOW_CODE);
            if(phone)options.add(TV_CODE);
        }
        options.add(sync?"Stop syncing filters":"Sync Home filters");
        options.add("Forget link");
        String detail=ready?(NearbyLink.casting()?"Connected":phone?"Ready to cast":"Ready. Tap Cast on your phone or tablet."):
                phone?"On the TV, open Settings → Queue and casting → YourTube remote → Retry.":
                        "Tap Cast in YourTube on your phone or tablet and select this TV.";
        if(wifi)detail=ready?"Wi-Fi · "+detail:"Keep YourTube open on both devices and choose Retry. If the TV still can’t be found, scan its QR code or enter a new TV code.";
        if(interrupted)detail="Retry this cast or disconnect it before changing the remote link.";
        new YourTubeDialog.Builder(a).setTitle(name).setMessage(detail)
                .setItemIcon(SettingsIcons::attach)
                .setItems(options.toArray(new String[0]),(d,i)->{
                    if(!valid(a) || !NearbyLink.enabled(a))return;
                    String choice=options.get(i);
                    if("Retry".equals(choice)){
                        if(!NearbyLink.permitted(a)){
                            bluetoothSelected=true;
                            open(false);
                            return;
                        }
                        NearbyLink.retry(a);
                        waitForLink(a,name,false);
                    }else if(choice.startsWith("Cast to "))connect(a);
                    else if("Disconnect device".equals(choice)){
                        if(session!=null && session==NearbyLink.castSession() && NearbyLink.retryPaused()
                                && video==PlaybackPresenter.instance(a).getVideo()){
                            NearbyLink.endCast();
                            open(false);
                        }
                    }else if(SCAN.equals(choice) || SHOW_CODE.equals(choice))wifi(a);
                    else if(TV_CODE.equals(choice))enterCode(a);
                    else if("Forget link".equals(choice))forget(a);
                    else if(sync)NearbyLink.changeSync(a,false);
                    else new YourTubeDialog.Builder(a).setTitle("Sync Home filters?")
                            .setMessage("Enable on both devices to merge channel rules. When rules differ, the phone’s choice applies first. Later changes sync both ways.")
                            .setPositiveButton("Allow sync",(dialog,which)->{
                                if(valid(a) && NearbyLink.enabled(a))NearbyLink.changeSync(a,true);
                            }).setNegativeButton("Cancel",null).show();
                }).setNegativeButton("Close",null).show();
    }

    private void forget(Activity a){
        if(!valid(a))return;
        new YourTubeDialog.Builder(a).setTitle("Forget this remote link?")
                .setMessage(NearbyLink.wifi(a)?"Remove this Wi-Fi link? Any saved Bluetooth link will be available again. Your Home filters stay in place.":
                        "This disconnects YourTube on this device. Your Bluetooth pairing and Home filters stay in place.")
                .setPositiveButton("Forget link",(d,i)->{if(valid(a))NearbyLink.forget(a);})
                .setNegativeButton("Cancel",null).show();
    }

    private void linked(Activity a,String name,NearbyLink selected){
        if(!selected.compatible()){
            Toast.makeText(a,"Update YourTube on both devices to use the remote.",Toast.LENGTH_LONG).show();
        }else if(cast && !NearbyLink.casting()){
            if(selected.available())NearbyLink.command("connect",null,0);
            else Toast.makeText(a,"Disconnect the other casting app on the TV first.",Toast.LENGTH_LONG).show();
        }else Toast.makeText(a,"Linked to "+name,Toast.LENGTH_SHORT).show();
        NearbyLink.refreshLinkSetting(a);
    }

    private void waitForLink(Activity a,String name,boolean fresh){
        NearbyLink selected=NearbyLink.current();
        Lifecycle lifecycle=a instanceof LifecycleOwner?((LifecycleOwner)a).getLifecycle():null;
        if(selected==null || !valid(a) || !NearbyLink.permitted(a) ||
                lifecycle!=null && !lifecycle.getCurrentState().isAtLeast(cast?Lifecycle.State.RESUMED:Lifecycle.State.STARTED))return;
        if(NearbyLink.online()){linked(a,name,selected);return;}
        if(cast){
            awaitTv(a,name,selected,lifecycle,fresh);
            return;
        }
        showWaiting(a,name,fresh,selected,lifecycle);
    }

    // Keep casting in the activity. Only an explicit choice or a failed link opens recovery.
    private void awaitTv(Activity a,String name,NearbyLink selected,Lifecycle lifecycle,boolean fresh){
        pendingCast=this;
        pendingPeer=selected;
        long start=SystemClock.elapsedRealtime();
        class Pending implements Runnable,LifecycleEventObserver {
            Runnable removeStatus;
            boolean current(){
                return pendingCast==RemoteSetup.this && selected==NearbyLink.current() && valid(a)
                        && NearbyLink.permitted(a) && NearbyLink.enabled(a)
                        && (lifecycle==null || lifecycle.getCurrentState().isAtLeast(Lifecycle.State.RESUMED));
            }
            void choose(boolean cancel){
                boolean active=current();
                finish();
                if(!active)return;
                if(!cancel)manageSaved(a,name);
                else if(fresh && !NearbyLink.online())NearbyLink.forget(a);
            }
            void finish(){
                MAIN.removeCallbacks(this);
                if(lifecycle!=null)lifecycle.removeObserver(this);
                if(removeStatus!=null){removeStatus.run();removeStatus=null;}
                if(pendingCast==RemoteSetup.this)pendingCast=null;
                pendingPeer=null;
            }
            @Override public void onStateChanged(androidx.lifecycle.LifecycleOwner owner,Lifecycle.Event event){
                if(event==Lifecycle.Event.ON_PAUSE || event==Lifecycle.Event.ON_STOP || event==Lifecycle.Event.ON_DESTROY)finish();
            }
            @Override public void run(){
                if(!current()){finish();return;}
                if(NearbyLink.online()){
                    finish();
                    linked(a,name,selected);
                    return;
                }
                long elapsed=SystemClock.elapsedRealtime()-start;
                if(NearbyLink.retryPaused() || elapsed>=90000){
                    choose(false);
                    return;
                }
                if(removeStatus==null && elapsed>=CAST_PROMPT_DELAY_MS)
                    removeStatus=PhoneNotice.connecting(a,name,()->choose(false),()->choose(true));
                MAIN.postDelayed(this,removeStatus==null?100:300);
            }
        }
        Pending check=new Pending();
        if(lifecycle!=null)lifecycle.addObserver(check);
        MAIN.post(check);
    }

    private void showWaiting(Activity a,String name,boolean fresh,NearbyLink selected,Lifecycle lifecycle){
        String help=fresh?(phone?TV_BLUETOOTH:PHONE_BLUETOOTH):
                phone?"On the TV, open Settings → Queue and casting → YourTube remote → Retry.":
                        "In YourTube on "+name+", tap Cast and choose this TV.";
        boolean wifi=NearbyLink.wifi(a);
        if(wifi)help="Keep YourTube open on both devices and check they can reach each other on your network.";
        YourTubeDialog.Builder builder=new YourTubeDialog.Builder(a).setTitle(a.getString(R.string.yt_cast_connecting,name))
                .setMessage(help).setNegativeButton("Cancel",null);
        if(!fresh && !NearbyLink.casting()){
            builder.setNeutralButton(phone?SCAN:SHOW_CODE,(d,i)->wifi(a));
            if(phone)builder.setPositiveButton(TV_CODE,(d,i)->enterCode(a));
        }
        YourTubeDialog waiting=builder.show();
        long deadline=SystemClock.elapsedRealtime()+90000;
        // A deliberate cancellation may undo an unfinished first selection only.
        Runnable cancel=()->{
            if(fresh && valid(a) && selected==NearbyLink.current() && !NearbyLink.online())NearbyLink.forget(a);
        };
        waiting.getButton(DialogInterface.BUTTON_NEGATIVE).setOnClickListener(v->waiting.cancel());
        waiting.setOnCancelListener(d->cancel.run());
        Runnable check=new Runnable(){
            @Override public void run(){
                if(!waiting.isShowing())return;
                if(!valid(a) || selected!=NearbyLink.current() || !NearbyLink.permitted(a) ||
                        lifecycle!=null && !lifecycle.getCurrentState().isAtLeast(Lifecycle.State.STARTED)){
                    waiting.dismiss();
                    return;
                }
                if(NearbyLink.online()){
                    waiting.dismiss();
                    linked(a,name,selected);
                }else if(NearbyLink.retryPaused() || SystemClock.elapsedRealtime()>=deadline){
                    waiting.dismiss();
                    manageSaved(a,name);
                }else MAIN.postDelayed(this,300);
            }
        };
        // A stop and restart can both occur between polls. End the request without forgetting the link.
        LifecycleEventObserver observer=(owner,event)->{
            if(event==Lifecycle.Event.ON_STOP || event==Lifecycle.Event.ON_DESTROY)waiting.dismiss();
        };
        waiting.setOnDismissListener(d->{
            MAIN.removeCallbacks(check);
            if(lifecycle!=null)lifecycle.removeObserver(observer);
        });
        if(lifecycle!=null)lifecycle.addObserver(observer);
        MAIN.post(check);
    }
}
