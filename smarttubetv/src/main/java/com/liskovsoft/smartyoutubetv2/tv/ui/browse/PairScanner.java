package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Activity;
import com.liskovsoft.smartyoutubetv2.tv.R;
import android.app.Dialog;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import com.google.zxing.BarcodeFormat;
import com.google.zxing.WriterException;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.liskovsoft.smartyoutubetv2.common.utils.YourTubeDialog;

final class PairScanner {
    static final int REQUEST=0x5954, REMOTE_REQUEST=0x5955;
    static final String SCAN_ID="yourtube.remote.scanId";
    static final String REMOTE="yourtube.remote.scan";
    static final String TOKEN="yourtube.pair.code";
    private PairScanner() {}

    static void scan(Activity host) {
        host.startActivityForResult(new Intent(host,PairScannerActivity.class),REQUEST);
    }

    static Bitmap encode(String token) throws WriterException {
        return encode(token,720);
    }

    private static Bitmap encode(String token,int edge) throws WriterException {
        BitMatrix bits=new QRCodeWriter().encode(token,BarcodeFormat.QR_CODE,edge,edge);
        int size=bits.getWidth();
        int[] pixels=new int[size*size];
        for(int y=0;y<size;y++)for(int x=0;x<size;x++)pixels[y*size+x]=bits.get(x,y)?Color.BLACK:Color.WHITE;
        return Bitmap.createBitmap(pixels,size,size,Bitmap.Config.ARGB_8888);
    }

    static Dialog show(Activity host,String token,long timeoutMs,Runnable onCancel) {
        return show(host,token,null,timeoutMs,onCancel);
    }

    static Dialog show(Activity host,String token,String digits,long timeoutMs,Runnable onCancel) {
        return show(host,token,digits,timeoutMs,onCancel,onCancel);
    }

    static Dialog show(Activity host,String token,String digits,long timeoutMs,Runnable onCancel,Runnable onExpired) {
        boolean remote=digits!=null;
        long end=SystemClock.elapsedRealtime()+timeoutMs;
        DisplayMetrics metrics=host.getResources().getDisplayMetrics();
        LinearLayout body=new LinearLayout(host);
        body.setOrientation(remote?LinearLayout.HORIZONTAL:LinearLayout.VERTICAL);
        body.setGravity(Gravity.CENTER);
        ImageView qr=new ImageView(host);
        qr.setContentDescription("Private pairing QR code");
        qr.setScaleType(ImageView.ScaleType.FIT_CENTER);
        int edge=Math.min(Math.round(280*metrics.density),Math.min(metrics.widthPixels*2/3,metrics.heightPixels*2/5));
        if(remote){
            // Match the dialog scale on both 720p and 1080p TVs, including compact layouts.
            edge=Math.min(edge,Math.round(Math.min(metrics.widthPixels/5f,metrics.heightPixels*.36f)));
        }
        body.addView(qr,edge,edge);
        LinearLayout details=body;
        if(remote){
            details=new LinearLayout(host);
            details.setOrientation(LinearLayout.VERTICAL);
            details.setGravity(Gravity.CENTER);
            body.addView(details,new LinearLayout.LayoutParams(0,-2,1));
        }
        TextView code=new TextView(host);
        code.setTextColor(Color.WHITE);
        code.setTextSize(16);
        code.setTextIsSelectable(!remote);
        if(!remote)code.setText(token);
        if(remote){
            android.text.SpannableString spoken=new android.text.SpannableString(RemoteTvCode.display(digits));
            spoken.setSpan(new android.text.style.TtsSpan.DigitsBuilder(digits).build(),0,spoken.length(),0);
            code.setText(spoken);
            code.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,edge*(digits.length()==14?.104f:.125f));
            code.setTypeface(android.graphics.Typeface.MONOSPACE,android.graphics.Typeface.BOLD);
            code.setTextDirection(View.TEXT_DIRECTION_LTR);
        }else code.setVisibility(View.GONE);
        details.addView(code);
        TextView countdown=new TextView(host);
        countdown.setTextSize(15);
        countdown.setTextColor(0xffcccccc);
        details.addView(countdown);
        Button reveal=new Button(host);
        reveal.setAllCaps(false);
        reveal.setTextColor(Color.WHITE);
        reveal.setBackgroundColor(Color.TRANSPARENT);
        reveal.setOnFocusChangeListener((v,focused)->v.setBackgroundColor(focused?0x35ffffff:Color.TRANSPARENT));
        reveal.setText(R.string.yt_pair_show);
        reveal.setAllCaps(false);
        reveal.setOnClickListener(v->{
            boolean showCode=code.getVisibility()!=View.VISIBLE;
            code.setVisibility(showCode?View.VISIBLE:View.GONE);
            qr.setVisibility(showCode?View.GONE:View.VISIBLE);
            reveal.setText(showCode?R.string.yt_pair_show_qr:R.string.yt_pair_show);
        });
        if(!remote)body.addView(reveal);
        try {
            // Encode at the display size. Fractional downscaling blurs small QR modules.
            qr.setImageBitmap(remote?encode(token,edge):encode(token));
            if(remote)qr.getDrawable().setFilterBitmap(false);
        }
        catch (WriterException | IllegalArgumentException invalid) {
            qr.setVisibility(View.GONE);
            code.setVisibility(View.VISIBLE);
            reveal.setVisibility(View.GONE);
        }
        String steps=qr.getVisibility()==View.VISIBLE?
                "On your phone, tap Cast → Scan TV QR code or Link with TV code.":
                "QR unavailable. On your phone, tap Cast → Link with TV code and enter this number.";
        Dialog d=new YourTubeDialog.Builder(host).setTitle(remote?"YourTube TV code":"Pair a device")
            .setMessage(remote?steps:
                    "On the other device, scan with YourTube on the same network. Keep this code private.")
            .setView(body).setNegativeButton("Cancel",(dialog,index)->onCancel.run()).create();
        Handler timer=new Handler(Looper.getMainLooper());
        Runnable tick=new Runnable(){
            @Override public void run(){
                if(!d.isShowing())return;
                long seconds=(end-SystemClock.elapsedRealtime()+999)/1000;
                if(seconds<=0){d.dismiss();onExpired.run();return;}
                countdown.setText(host.getString(R.string.yt_pair_expires,seconds/60,seconds%60));
                timer.postDelayed(this,1000);
            }
        };
        d.setOnCancelListener(dialog->onCancel.run());
        d.setOnDismissListener(dialog->timer.removeCallbacks(tick));
        if(d.getWindow()!=null)d.getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON |
                (remote?WindowManager.LayoutParams.FLAG_SECURE:0));
        d.show();
        tick.run();
        return d;
    }
}
