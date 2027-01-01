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
import com.liskovsoft.smartyoutubetv2.common.prefs.YourTubeAppearance;
import com.liskovsoft.smartyoutubetv2.common.utils.YourTubeDialog;

/** Launches pairing scans and presents invitation QR codes. */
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
        float scale=1f, textScale=1f;
        if(remote){
            // Use the same units as YourTubeDialog. Its content is 602 units wide.
            YourTubeAppearance appearance=YourTubeAppearance.get(host);
            scale=YourTubeAppearance.factor(host,appearance.layout);
            textScale=scale*YourTubeAppearance.font(appearance.text);
            edge=Math.round(324*scale);
        }
        body.addView(qr,edge,edge);
        LinearLayout details=body;
        if(remote){
            details=new LinearLayout(host);
            details.setOrientation(LinearLayout.VERTICAL);
            details.setGravity(Gravity.CENTER);
            details.setPadding(Math.round(12*scale),0,0,0);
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
            code.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,scale*(digits.length()==14?24:30));
            code.setTypeface(android.graphics.Typeface.MONOSPACE,android.graphics.Typeface.BOLD);
            code.setTextDirection(View.TEXT_DIRECTION_LTR);
            code.setGravity(Gravity.CENTER);
        }else code.setVisibility(View.GONE);
        details.addView(code);
        TextView countdown=new TextView(host);
        if(remote)countdown.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,17*textScale);
        else countdown.setTextSize(15);
        countdown.setGravity(Gravity.CENTER);
        countdown.setTextColor(0xffcccccc);
        details.addView(countdown);
        Button reveal=new Button(host);
        reveal.setAllCaps(false);
        reveal.setTextColor(Color.WHITE);
        reveal.setBackgroundColor(Color.TRANSPARENT);
        reveal.setOnFocusChangeListener((v,focused)->v.setBackgroundColor(focused?0x35ffffff:Color.TRANSPARENT));
        reveal.setText(R.string.yt_pair_show);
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
        if(remote){
            // Keep the QR above the fold even with larger text and a long TV code.
            TextView steps=new TextView(host);
            steps.setTextColor(Color.WHITE);
            steps.setGravity(Gravity.CENTER);
            steps.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,18*textScale);
            steps.setPadding(0,0,0,Math.round(12*scale));
            steps.setText(host.getString(qr.getVisibility()==View.VISIBLE?
                    R.string.yt_pair_tv_steps:R.string.yt_pair_tv_number,host.getString(R.string.yt_remote_enter)));
            details.addView(steps,0);
        }
        Dialog d=new YourTubeDialog.Builder(host).setTitle(remote?host.getString(R.string.yt_remote_code):"Pair a device")
            .setMessage(remote?null:"On the other device, scan with YourTube on the same network. Keep this code private.")
            .setView(body).setNegativeButton("Cancel",(dialog,index)->onCancel.run()).create();
        Handler timer=new Handler(Looper.getMainLooper());
        Runnable tick=new Runnable(){
            @Override public void run(){
                if(!d.isShowing())return;
                if(remote && NearbyLink.casting()){
                    d.dismiss();
                    onCancel.run();
                    android.widget.Toast.makeText(host,"Disconnect casting before linking another device.",android.widget.Toast.LENGTH_LONG).show();
                    return;
                }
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
