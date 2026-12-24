package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Activity;
import android.app.Dialog;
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
    private final RemoteWifi pairing=new RemoteWifi();
    private final Handler main=new Handler(Looper.getMainLooper());
    private final ArrayBlockingQueue<Boolean> decision=new ArrayBlockingQueue<>(1);
    private Dialog dialog;
    private boolean finished,committing;
    private final Runnable decisionTimeout=this::cancel;
    private long expires;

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
        dialog.dismiss();
        dialog=new YourTubeDialog.Builder(host).setTitle("Link over Wi-Fi").setMessage("Finishing link…").show();
        dialog.setCancelable(false);
        committing=true;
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
                    main.post(()->finish(peer));
                }
            }catch(Exception unavailable){
                main.post(()->finish(null));
            }
        },"YourTube Wi-Fi pairing").start();
    }

    private void offer(String name)throws Exception{
        List<String> addresses=NearbyPair.addresses();
        if(addresses.isEmpty())throw new IOException("No local network");
        NearbyPairTls identity=NearbyPairTls.load(host.getApplicationContext());
        pairing.listen(identity,true);
        String invitation=RemoteWifi.invite(addresses.get(0),identity.pin);
        String digits=RemoteTvCode.create(addresses.get(0));
        DeviceSync.main(()->{
            if(!active())throw new IOException("Cancelled");
            dialog.dismiss();
            expires=SystemClock.elapsedRealtime()+180000;
            dialog=PairScanner.show(host,invitation,digits,180000,this::cancel);
            return null;
        });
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
        },peer->DeviceSync.main(()->{
            if(!active())throw new IOException("Cancelled");
            // Save the new TV link before acknowledging it to the phone.
            finish(peer);
            return null;
        }));
    }

    private boolean confirmNumber(String check)throws Exception{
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

    private void finish(RemoteWifi.Peer peer){
        boolean show=active();
        if(!finished)dismiss();
        if(!show){
            // A rotated or backgrounded phone can finish saving, but must never
            // open playback, show dialogs or change a different profile's link.
            if(committing && peer!=null && setup.eligible(host.getApplicationContext()) && !NearbyLink.casting())
                NearbyLink.pairWifi(host.getApplicationContext(),peer);
            return;
        }
        if(peer!=null)setup.paired(host,peer);
        else new YourTubeDialog.Builder(host).setTitle("Couldn’t link over Wi-Fi")
                .setMessage("Use the latest YourTube on both devices. Check they can reach each other on your network, then try a new TV code.")
                .setPositiveButton("Close",null).show();
    }
}
