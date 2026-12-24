package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothClass;
import android.bluetooth.BluetoothDevice;
import android.content.ActivityNotFoundException;
import android.content.DialogInterface;
import android.content.Intent;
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
final class RemoteSetup {
    private static final int ACCESS=827, SETTINGS=828;
    private static final Handler MAIN=new Handler(Looper.getMainLooper());
    private final WeakReference<Activity> host;
    private final String scope, account;
    private final boolean phone, cast;
    private String peer;

    static void connect(Activity a){new RemoteSetup(a,true).open(false);}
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

    private boolean valid(Activity a){
        return a!=null && !a.isFinishing() && !a.isDestroyed()
                && !GeneralData.instance(a).isChildModeEnabled() && AccountsData.instance(a).isPasswordAccepted()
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
        if(!NearbyLink.permitted(a)){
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
                recovery(a,"Bluetooth unavailable","YourTube remote needs Bluetooth on both devices.").show();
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
            String name=label(saved);
            if((cast && !NearbyLink.retryPaused()) || returned){
                NearbyLink.retry(a);
                waitForLink(a,name,false);
            }else manageSaved(a,name);
        }catch(SecurityException | IllegalArgumentException unavailable){
            bluetooth(a,"Check that Bluetooth is on and your devices are paired.");
        }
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
            Toast.makeText(a,"Open Android settings, then return to YourTube and select Cast.",Toast.LENGTH_LONG).show();
        }
    }

    private YourTubeDialog.Builder recovery(Activity a,String title,String message){
        YourTubeDialog.Builder dialog=new YourTubeDialog.Builder(a).setTitle(title)
                .setMessage(message).setNegativeButton("Cancel",null);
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
            if(phone && !NearbyTargets.television(kind,name,false,advertised(device)) &&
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
                .setMessage(devices.isEmpty()?"No TV found. On your TV, choose Cast and then YourTube remote. Select this device and check again.":
                        phone?"On the TV, choose Cast and then YourTube remote. Select this device there.":"On your phone or tablet, open YourTube and tap Cast. Choose this TV.")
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
        options.add(sync?"Stop syncing filters":"Sync Home filters");
        options.add("Forget link");
        String detail=ready?(NearbyLink.casting()?"Connected":phone?"Ready to cast":"Ready. Tap Cast on your phone or tablet."):
                phone?"On the TV, choose Cast and then YourTube remote. Select this device and tap Retry here.":
                        "Tap Cast in YourTube on your phone or tablet and select this TV.";
        new YourTubeDialog.Builder(a).setTitle(name).setMessage(detail)
                .setItemIcon(SettingsIcons::attach)
                .setItems(options.toArray(new String[0]),(d,i)->{
                    if(!valid(a) || !NearbyLink.enabled(a))return;
                    String choice=options.get(i);
                    if("Retry".equals(choice)){
                        NearbyLink.retry(a);
                        waitForLink(a,name,false);
                    }else if(choice.startsWith("Cast to "))connect(a);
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
                .setMessage("This disconnects YourTube on this device. Your Bluetooth pairing and Home filters stay in place.")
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
        if(selected==null || !valid(a))return;
        if(NearbyLink.online()){linked(a,name,selected);return;}
        String help=phone?"On the TV, choose Cast and then YourTube remote. Select this device.":
                "In YourTube on "+name+", tap Cast and choose this TV.";
        YourTubeDialog waiting=new YourTubeDialog.Builder(a).setTitle("Connecting to "+name)
                .setMessage(help).setNegativeButton("Cancel",null).show();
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
                        a instanceof LifecycleOwner && !((LifecycleOwner)a).getLifecycle().getCurrentState().isAtLeast(Lifecycle.State.STARTED)){
                    waiting.cancel();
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
        waiting.setOnDismissListener(d->MAIN.removeCallbacks(check));
        MAIN.post(check);
    }
}
