package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.net.ConnectivityManager;
import android.net.LinkAddress;
import android.net.LinkProperties;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import androidx.lifecycle.Lifecycle;
import androidx.lifecycle.LifecycleEventObserver;
import androidx.lifecycle.LifecycleOwner;
import com.liskovsoft.smartyoutubetv2.common.utils.YourTubeDialog;
import com.liskovsoft.youtubeapi.lounge.CastName;
import java.io.IOException;
import java.util.List;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.TimeUnit;

/** One foreground pairing attempt. Neither side replaces its saved link until approval. */
final class RemoteWifiSetup implements LifecycleEventObserver {
    private final Activity host;
    private final RemoteSetup setup;
    private final long revision=NearbyLink.forgetRevision();
    private final RemoteWifi pairing=new RemoteWifi();
    private final Handler main=new Handler(Looper.getMainLooper());
    private final ArrayBlockingQueue<Boolean> decision=new ArrayBlockingQueue<>(1);
    private Dialog dialog;
    private boolean finished,committing;
    private final Runnable decisionTimeout=()->timeout(Failure.APPROVAL);
    private final Runnable showFinishing=this::showFinishing;
    private void showFinishing(){
        if(!committing || !active())return;
        dialog=new YourTubeDialog.Builder(host).setTitle("Link over Wi-Fi").setMessage("Finishing link…").create();
        dialog.setCancelable(false);
        dialog.show();
    }
    private long expires;
    private Failure failure=Failure.CONNECT;

    enum Failure {
        NETWORK("Connect this TV to the same home network as your phone using Wi-Fi or Ethernet."),
        IDENTITY("This TV couldn’t open its secure pairing key. Restart YourTube and try again."),
        LISTEN("The TV couldn’t start pairing. Close any other pairing screen and try again."),
        DISPLAY("The TV couldn’t display the invitation. Try creating a new code."),
        EXPIRED("The TV code expired. Create a new code and keep it on screen while linking."),
        APPROVAL("Linking stopped. Open a new code and confirm the matching number on both devices."),
        TV_APPROVAL("The TV didn’t finish approving this link. Open a new code, scan or enter it, then choose Allow on the TV."),
        CONNECT("Use the same home network. If the TV code has closed, show a new code on the TV, then scan or enter it again.");
        final String message;
        Failure(String message){this.message=message;}
    }

    RemoteWifiSetup(Activity host,RemoteSetup setup){
        this.host=host;
        this.setup=setup;
    }

    private boolean active(){
        return !finished && setup.valid(host) && !NearbyLink.casting() &&
                (!(host instanceof LifecycleOwner) ||
                 ((LifecycleOwner)host).getLifecycle().getCurrentState().isAtLeast(Lifecycle.State.STARTED));
    }

    @Override public void onStateChanged(LifecycleOwner owner,Lifecycle.Event event){
        if(event!=Lifecycle.Event.ON_STOP && event!=Lifecycle.Event.ON_DESTROY)return;
        if(committing)dismiss();
        else cancel();
    }

    private void cancel(){
        if(finished || committing)return;
        dismiss();
        new Thread(pairing::close,"YourTube close pairing").start();
    }

    private void dismiss(){
        finished=true;
        main.removeCallbacks(showFinishing);
        main.removeCallbacks(decisionTimeout);
        if(host instanceof LifecycleOwner)((LifecycleOwner)host).getLifecycle().removeObserver(this);
        decision.offer(false);
        if(dialog!=null)dialog.dismiss();
    }

    private void progress(String message){
        if(dialog!=null)dialog.dismiss();
        dialog=new YourTubeDialog.Builder(host).setTitle("Link over Wi-Fi").setMessage(message)
                .setNegativeButton("Cancel",(d,i)->cancel()).show();
        dialog.setOnCancelListener(d->cancel());
    }

    // Once both sides have approved, cancellation cannot undo the TV's commit.
    private boolean beginCommit(){
        if(!active())return false;
        committing=true;
        dialog.dismiss();
        main.postDelayed(showFinishing,RemoteSetup.CAST_PROMPT_DELAY_MS);
        return true;
    }

    void start(String invitation){
        if(!active())return;
        if(host instanceof LifecycleOwner)((LifecycleOwner)host).getLifecycle().addObserver(this);
        progress(invitation==null?"Preparing TV code…":RemoteWifi.validCode(invitation)?
                "Check that "+RemoteWifi.checkCode(invitation)+" matches the code on the TV, then choose Allow there.":
                "Connecting to your TV…");
        String name=invitation==null?CastName.get(host,null):Build.MODEL;
        new Thread(()->{
            try(RemoteWifi session=pairing){
                if(invitation==null)offer(name);
                else{
                    RemoteWifi.Peer peer=session.join(invitation,name,()->DeviceSync.main(this::beginCommit),this::confirmNumber);
                    commitPeer(peer);
                }
            }catch(RemoteWifi.ApprovalStopped stopped){
                main.post(()->{failure=Failure.TV_APPROVAL;finish(null);});
            }catch(Exception unavailable){
                main.post(()->finish(null));
            }
        },"YourTube Wi-Fi pairing").start();
    }

    // Android's active LAN takes priority over stale, VPN and virtual interfaces.
    static String activeAddress(NetworkCapabilities caps,LinkProperties links){
        if(caps==null || links==null || caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) ||
                !(caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                  caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)))return null;
        for(LinkAddress link:links.getLinkAddresses()){
            String ip=link.getAddress().getHostAddress();
            if(NearbyPair.local(ip))return ip;
        }
        return null;
    }

    static String address(Context context)throws Exception{
        if(Build.VERSION.SDK_INT>=23){
            try{
                ConnectivityManager manager=(ConnectivityManager)context.getSystemService(Context.CONNECTIVITY_SERVICE);
                Network network=manager==null?null:manager.getActiveNetwork();
                if(network!=null){
                    String ip=activeAddress(manager.getNetworkCapabilities(network),manager.getLinkProperties(network));
                    if(ip!=null)return ip;
                }
            }catch(RuntimeException unavailable){
                // Some TV builds restrict access to active network details.
            }
        }
        List<String> addresses=NearbyPair.addresses();
        if(addresses.isEmpty())throw new IOException("No local network");
        return addresses.get(0);
    }

    private void offer(String name)throws Exception{
        failure=Failure.NETWORK;
        String ip=address(host.getApplicationContext());
        failure=Failure.IDENTITY;
        NearbyPairTls identity=NearbyPairTls.load(host.getApplicationContext());
        failure=Failure.LISTEN;
        try{
            pairing.listen(identity,true);
        }catch(java.net.BindException busy){
            // Cancellation closes the preceding invitation on a worker thread.
            Thread.sleep(250);
            pairing.listen(identity,true);
        }
        failure=Failure.DISPLAY;
        String invitation=RemoteWifi.invite(ip,identity.pin);
        String digits=RemoteTvCode.create(ip);
        DeviceSync.main(()->{
            if(!active())throw new IOException("Cancelled");
            dialog.dismiss();
            expires=SystemClock.elapsedRealtime()+180000;
            dialog=PairScanner.show(host,invitation,digits,180000,this::cancel,()->timeout(Failure.EXPIRED));
            return null;
        });
        failure=Failure.APPROVAL;
        pairing.receive(identity,invitation,digits,NearbyTargets.label(name,"TV"),(phone,check)->{
            DeviceSync.main(()->{
                if(!active() || SystemClock.elapsedRealtime()>=expires)throw new IOException("Expired");
                dialog.dismiss();
                dialog=new YourTubeDialog.Builder(host).setTitle("Link with "+phone+"?")
                        .setMessage("Check that "+check+" matches the code on your device. "+
                                "Allow this device to cast and control playback, volume and the queue?")
                        .setPositiveButton("Allow",(d,i)->{
                            if(!active()){cancel();return;}
                            main.removeCallbacks(decisionTimeout);
                            progress("Linking "+phone+"…  "+check);
                            decision.offer(true);
                        })
                        .setNegativeButton("Cancel",(d,i)->cancel()).show();
                dialog.setOnCancelListener(d->cancel());
                main.postDelayed(decisionTimeout,50000);
                return null;
            });
            return Boolean.TRUE.equals(decision.poll(55,TimeUnit.SECONDS));
        },this::commitPeer);
    }

    // Both peers use the same persistence boundary. Only pairing workers acquire this lock.
    private static final Object SAVE_LOCK=new Object();
    private void commitPeer(RemoteWifi.Peer peer)throws Exception{
        synchronized(SAVE_LOCK){
            Context app=host.getApplicationContext();
            DeviceSync.main(()->{
                if(revision!=NearbyLink.forgetRevision())throw new IOException("Link forgotten");
                if(committing){
                    if(!setup.eligible(app) || NearbyLink.casting())throw new IOException("Link changed");
                }else if(!beginCommit())throw new IOException("Cancelled");
                return null;
            });
            android.content.SharedPreferences prefs=NearbyLink.wifiPrefs(app);
            java.util.Map<String,?> previous=prefs.getAll();
            try{
                setup.savePeer(app,peer);
                DeviceSync.main(()->{
                    if(revision!=NearbyLink.forgetRevision() || !setup.acceptSavedPeer(app,peer))throw new IOException("Link changed");
                    finish(peer);
                    return null;
                });
            }catch(Exception failure){
                // Serialize the conditional restore with Forget on the main thread.
                DeviceSync.main(()->{
                    rollback(peer,prefs,previous,revision);
                    return null;
                });
                throw failure;
            }
        }
    }

    static void rollback(RemoteWifi.Peer peer,android.content.SharedPreferences prefs,
                         java.util.Map<String,?> previous,long revision){
        // A pending write can land after Forget. Never resurrect the forgotten snapshot.
        peer.restoreIfCurrent(prefs,revision==NearbyLink.forgetRevision()?previous:java.util.Collections.emptyMap());
    }

    private boolean confirmNumber(String check)throws Exception{
        failure=Failure.APPROVAL;
        DeviceSync.main(()->{
            if(!active())throw new IOException("Cancelled");
            dialog.dismiss();
            dialog=new YourTubeDialog.Builder(host).setTitle("Check your TV")
                    .setMessage("If the TV also shows "+check+", select Allow there and Link here.")
                    .setPositiveButton("Link",(d,i)->{
                        if(!active()){cancel();return;}
                        main.removeCallbacks(decisionTimeout);
                        progress("Choose Allow on your TV · "+check);
                        decision.offer(true);
                    }).setNegativeButton("Cancel",(d,i)->cancel()).show();
            dialog.setOnCancelListener(d->cancel());
            main.postDelayed(decisionTimeout,50000);
            return null;
        });
        return Boolean.TRUE.equals(decision.poll(55,TimeUnit.SECONDS));
    }

    private void timeout(Failure reason){
        if(!active()){cancel();return;}
        cancel();
        showFailure(reason);
    }

    void showFailure(Failure reason){
        boolean phone="app.yourtube.mobile".equals(host.getPackageName());
        YourTubeDialog.Builder prompt=new YourTubeDialog.Builder(host)
                .setTitle(reason==Failure.EXPIRED?"TV code expired":"Couldn’t link over Wi-Fi")
                .setMessage(reason.message).setNegativeButton("Close",null);
        if(phone)prompt.setItemIcon(SettingsIcons::attach).setItems(new String[]{RemoteSetup.SCAN,RemoteSetup.TV_CODE},
                (d,i)->setup.retryWifi(host,i==1));
        else prompt.setPositiveButton("Try again",(d,i)->setup.retryWifi(host,false));
        prompt.show();
    }

    private void finish(RemoteWifi.Peer peer){
        boolean show=active();
        if(!finished)dismiss();
        if(!show){
            // A rotated or backgrounded phone can finish saving, but must never
            // open playback, show dialogs or change a different profile's link.
            if(committing && peer!=null && setup.eligible(host.getApplicationContext()) && !NearbyLink.casting())
                NearbyLink.activateSavedWifi(host.getApplicationContext());
            return;
        }
        if(peer!=null)setup.paired(host,peer);
        else showFailure(failure);
    }
}
