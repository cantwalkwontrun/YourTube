package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.content.Context;
import android.graphics.*;
import android.view.View;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.controllers.RemoteController;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.PlaybackPresenter;
import com.liskovsoft.smartyoutubetv2.common.utils.YourTubeDialog;

/** Single receiver indicator for Home and the transport overlay. */
public final class CastIcon extends View {
    private final Paint ink=new Paint(Paint.ANTI_ALIAS_FLAG);
    private boolean connected;

    public CastIcon(Context context) {
        super(context);
        ink.setColor(Color.WHITE);
        ink.setStrokeWidth(1.7f);
        setFocusable(true);
        setOnClickListener(v -> showOptions());
        update(false);
    }

    public void update(boolean active) {
        if (getContentDescription()!=null && active==connected) return;
        connected=active;
        setContentDescription(active?"Cast connected. Disconnect device":"Cast disconnected. Casting status");
        invalidate();
    }

    public void showOptions() {
        Context ctx = getContext();
        RemoteController receiver = PlaybackPresenter.instance(ctx).getController(RemoteController.class);
        if (receiver == null || !receiver.isCastConnected()) {
            new YourTubeDialog.Builder(ctx).setTitle("Casting")
                    .setMessage("No device connected. Select YourTube on your phone or link with a TV code in Settings.")
                    .setPositiveButton("Close",null).show();
            return;
        }
        new YourTubeDialog.Builder(ctx).setTitle("Casting")
                .setMessage("Disconnect device pauses playback first. Your phone stays paired for next time.")
                .setPositiveButton("Disconnect device",(dialog,which)->receiver.pauseAndDisconnect())
                .setNegativeButton("Cancel",null).show();
    }

    @Override protected void onDraw(Canvas c) {
        float s=Math.min(getWidth()/24f,getHeight()/24f);
        c.translate((getWidth()-24*s)/2,(getHeight()-24*s)/2);
        c.scale(s,s);
        c.save();
        c.clipRect(12,0,24,24);
        ink.setStyle(connected?Paint.Style.FILL:Paint.Style.STROKE);
        c.drawRoundRect(2,4,22,20,1,1,ink);
        c.restore();
        c.save();
        c.clipRect(0,0,12,9);
        c.drawRoundRect(2,4,22,20,1,1,ink);
        c.restore();
        ink.setStyle(Paint.Style.FILL);
        c.drawArc(-1,18,5,24,270,90,true,ink);
        ink.setStyle(Paint.Style.STROKE);
        for (int r=6;r<=9;r+=3) c.drawArc(2-r,21-r,2+r,21+r,270,90,false,ink);
    }
}
