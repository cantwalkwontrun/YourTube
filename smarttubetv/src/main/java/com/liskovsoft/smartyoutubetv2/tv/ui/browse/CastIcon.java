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
