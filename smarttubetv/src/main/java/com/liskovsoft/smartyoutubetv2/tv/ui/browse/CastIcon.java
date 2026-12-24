package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.content.Context;
import com.liskovsoft.smartyoutubetv2.common.misc.MediaServiceManager;
import android.graphics.*;
import android.view.View;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.controllers.RemoteController;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.PlaybackPresenter;
import com.liskovsoft.smartyoutubetv2.common.utils.YourTubeDialog;

/** Single receiver indicator for Home and the transport overlay. */
public final class CastIcon extends View {
    private final Paint ink=new Paint(Paint.ANTI_ALIAS_FLAG);
    // All parts share a 20 x 16 viewport, including the open corner.
    private final Path frame = new Path();
    private final Path panel = new Path();
    private boolean connected;

    public CastIcon(Context context) {
        super(context);
        ink.setColor(Color.WHITE);
        ink.setStrokeWidth(1.5f);
        frame.moveTo(.75f,6);
        frame.lineTo(.75f,1.5f);
        frame.quadTo(.75f,.75f,1.5f,.75f);
        frame.lineTo(18.5f,.75f);
        frame.quadTo(19.25f,.75f,19.25f,1.5f);
        frame.lineTo(19.25f,14.5f);
        frame.quadTo(19.25f,15.25f,18.5f,15.25f);
        frame.lineTo(10,15.25f);

        // Leave a 1.5 unit transparent gutter around the outer signal wave.
        float angle=(float)Math.toDegrees(Math.asin(.3));
        panel.moveTo(3,3);
        panel.lineTo(17,3);
        panel.lineTo(17,13);
        panel.arcTo(new RectF(-10,6,10,26),-angle,2*angle-90);
        panel.close();
        setFocusable(true);
        setOnClickListener(v -> showOptions());
        update(false);
    }

    public void update(boolean active) {
        display(active,active?"Cast connected. Disconnect device":"Cast disconnected. Connect a phone");
    }

    public void updateReceiver(RemoteController receiver) {
        setAccessibilityLiveRegion(ACCESSIBILITY_LIVE_REGION_POLITE);
        if (NearbyLink.ownsNearby(receiver)) {
            if(NearbyLink.online())update(true);
            else display(false,NearbyLink.retryPaused()?"Remote connection paused":"Waiting for phone");
            return;
        }
        if (receiver!=null && receiver.isDisconnectingDevice()) display(true,"Pausing and disconnecting device");
        else if (receiver!=null && receiver.isReconnectingDevice()) display(false,"Reconnecting to phone");
        else update(receiver!=null && receiver.isCastConnected());
    }

    private void display(boolean active,String description) {
        if (description.equals(getContentDescription()) && active==connected) return;
        connected=active;
        setContentDescription(description);
        invalidate();
    }

    private void link(Object account,String action) {
        boolean youtube="YouTube app only".equals(action);
        if (!(getContext() instanceof android.app.Activity)) return;
        android.app.Activity host=(android.app.Activity)getContext();
        if (com.liskovsoft.smartyoutubetv2.common.prefs.GeneralData.instance(host).isChildModeEnabled()) return;
        com.liskovsoft.smartyoutubetv2.tv.ui.browse.settings.SettingsGridFragment.requestUnlock(host,()->{
            RemoteController receiver=PlaybackPresenter.instance(host).getController(RemoteController.class);
            if (isAttachedToWindow() && !host.isFinishing() && !host.isDestroyed() &&
                    account==MediaServiceManager.instance().getSelectedAccount() &&
                    canLink(youtube,NearbyLink.casting(),NearbyLink.retryPaused()) &&
                    (receiver==null || !receiver.ownsReceiver()) &&
                    !com.liskovsoft.smartyoutubetv2.common.prefs.GeneralData.instance(host).isChildModeEnabled()) {
                if (RemoteSetup.SHOW_CODE.equals(action)) RemoteSetup.showCode(host);
                else if ("Bluetooth".equals(action)) RemoteSetup.bluetooth(host);
                else if (!youtube) NearbyLink.choose(host);
                else new com.liskovsoft.smartyoutubetv2.common.app.presenters.settings.RemoteControlSettingsPresenter(host).linkWithCode();
            }
        });
    }

    static boolean canDisconnect(Object account,Object session,Object currentAccount,Object currentSession) {
        return session!=null && account==currentAccount && session==currentSession;
    }

    static boolean canLink(boolean youtube,boolean casting,boolean paused){
        // A paused TV keeps the interrupted cast until it can resume or disconnect.
        return !casting || (!youtube && paused);
    }

    static boolean shouldRetryNearby(boolean paused, boolean receiverOwned) {
        return paused && !receiverOwned;
    }

    public void showOptions() {
        Context ctx = getContext();
        Object account=MediaServiceManager.instance().getSelectedAccount();
        RemoteController receiver = PlaybackPresenter.instance(ctx).getController(RemoteController.class);
        if (ctx instanceof android.app.Activity && NearbyLink.casting() &&
                shouldRetryNearby(NearbyLink.retryPaused(), receiver!=null && receiver.ownsReceiver())) {
            link(account,"Manage remote");
            return;
        }
        if (NearbyLink.ownsNearby(receiver)) {
            Object session=NearbyLink.castSession();
            Object video=PlaybackPresenter.instance(ctx).getVideo();
            new YourTubeDialog.Builder(ctx).setTitle("YourTube Mobile")
                .setPositiveButton("Disconnect device",(d,i)->{
                    if (video==PlaybackPresenter.instance(ctx).getVideo() &&
                            canDisconnect(account,session,MediaServiceManager.instance().getSelectedAccount(),NearbyLink.castSession()))
                        NearbyLink.endCast();
                })
                .setNegativeButton("Cancel",null).show();
            return;
        }
        if (receiver!=null && receiver.ownsReceiver() && (receiver.isDisconnectingDevice() || receiver.isReconnectingDevice())) {
            updateReceiver(receiver);
            new YourTubeDialog.Builder(ctx).setTitle("Casting").setMessage(getContentDescription().toString())
                    .setPositiveButton("Close",null).show();
            return;
        }
        if (receiver == null || !receiver.isCastConnected()) {
            if (!(ctx instanceof android.app.Activity) ||
                    com.liskovsoft.smartyoutubetv2.common.prefs.GeneralData.instance(ctx).isChildModeEnabled()) return;
            String[] actions={RemoteSetup.SHOW_CODE,NearbyLink.hasPeer(ctx)?
                    "Manage remote":"Bluetooth","YouTube app only"};
            new YourTubeDialog.Builder(ctx).setTitle("Connect a phone")
                    .setMessage(NearbyLink.online()?"YourTube remote is ready. Tap Cast on your phone.":
                            "In YourTube on your phone or tablet, tap Cast and scan or enter the TV code.")
                    .setItemIcon(SettingsIcons::attach)
                    .setItems(actions,(dialog,which)->link(account,actions[which]))
                    .setNegativeButton("Close",null).show();
            return;
        }
        Object session=receiver.castSession();
        new YourTubeDialog.Builder(ctx).setTitle("Casting")
                .setMessage("Disconnecting pauses playback and clears the saved cast queue on this TV. Your phone stays paired.")
                .setPositiveButton("Disconnect device",(dialog,which)->{
                    RemoteController current=PlaybackPresenter.instance(ctx).getController(RemoteController.class);
                    if (current==receiver && canDisconnect(account,session,MediaServiceManager.instance().getSelectedAccount(),
                            current.castSession())) current.pauseAndDisconnect();
                })
                .setNegativeButton("Cancel",null).show();
    }

    @Override protected void onDraw(Canvas c) {
        // Use whole 5:4 pixel blocks so every outside edge lands on a pixel.
        // At the default 720p scale the button is 68 x 49 and the mark 55 x 44.
        int blocks=Math.min(getWidth()/6,Math.round(getHeight()/4.5f));
        if (blocks < 1) return;
        float scale=blocks/4f;
        c.save();
        c.translate((getWidth()-5*blocks)/2,(getHeight()-4*blocks)/2);
        c.scale(scale,scale);
        ink.setStyle(Paint.Style.STROKE);
        c.drawPath(frame,ink);
        c.drawArc(-4.75f,11.25f,4.75f,20.75f,270,90,false,ink);
        c.drawArc(-7.75f,8.25f,7.75f,23.75f,270,90,false,ink);
        ink.setStyle(Paint.Style.FILL);
        c.drawArc(-2.5f,13.5f,2.5f,18.5f,270,90,true,ink);
        if (connected) c.drawPath(panel,ink);
        c.restore();
    }
}
