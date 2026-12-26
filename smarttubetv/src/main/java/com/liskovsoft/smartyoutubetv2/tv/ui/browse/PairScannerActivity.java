package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import com.liskovsoft.smartyoutubetv2.tv.R;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.widget.ScrollView;
import android.widget.ImageButton;
import android.graphics.ImageFormat;
import android.hardware.Camera;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.view.Gravity;
import android.view.Surface;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import com.google.zxing.BinaryBitmap;
import com.google.zxing.PlanarYUVLuminanceSource;
import com.google.zxing.ReaderException;
import com.google.zxing.common.HybridBinarizer;
import com.google.zxing.qrcode.QRCodeReader;
import com.liskovsoft.smartyoutubetv2.common.utils.YourTubeDialog;
import java.io.IOException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Only a one-shot preview frame is decoded. No image leaves the activity. */
@SuppressWarnings("deprecation")
public final class PairScannerActivity extends Activity implements SurfaceHolder.Callback {
    private static final int CAMERA_REQUEST=42;
    private final ExecutorService decoder=Executors.newSingleThreadExecutor();
    private final Handler main=new Handler(Looper.getMainLooper());
    private Camera camera;
    private SurfaceView preview;
    private FrameLayout frame;
    private TextView status;
    private Button scan;
    private boolean active,requested,manual,remote,permissionDenied,permissionBlocked;
    private int generation;
    private YourTubeDialog manualDialog;

    @Override protected void onCreate(Bundle savedInstanceState){
        super.onCreate(savedInstanceState);
        remote=getIntent().getBooleanExtra(PairScanner.REMOTE,false);
        if(remote)setResult(RESULT_CANCELED,resultIntent());
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON|WindowManager.LayoutParams.FLAG_SECURE);
        boolean wide=getResources().getConfiguration().orientation==Configuration.ORIENTATION_LANDSCAPE;
        hasCamera=getPackageManager().hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY);
        FrameLayout safe=new FrameLayout(this);
        safe.setFitsSystemWindows(true);
        safe.setBackgroundColor(0xff0b0c10);
        LinearLayout root=new LinearLayout(this);
        root.setOrientation(wide ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER);
        root.setPadding(dp(16),dp(12),dp(16),dp(12));
        safe.addView(root);

        frame=new FrameLayout(this);
        preview=new SurfaceView(this);
        preview.getHolder().addCallback(this);
        frame.addView(preview,new FrameLayout.LayoutParams(-1,-1,Gravity.CENTER));
        frame.addView(new Finder(),new FrameLayout.LayoutParams(-1,-1));
        scan=action(R.string.yt_pair_scan,R.drawable.yt_action_castcode,v->startCamera());
        frame.addView(scan,new FrameLayout.LayoutParams(-2,-2,Gravity.CENTER));
        root.addView(frame,wide ? new LinearLayout.LayoutParams(0,-1,1)
                : new LinearLayout.LayoutParams(-1,0,1));

        ScrollView scroll=new ScrollView(this){
            @Override protected void onMeasure(int width,int height){
                // Reserve camera space even when the instructions wrap at large font sizes.
                if(hasCamera && !wide && MeasureSpec.getMode(height)!=MeasureSpec.UNSPECIFIED)
                    height=MeasureSpec.makeMeasureSpec(MeasureSpec.getSize(height)/2,MeasureSpec.AT_MOST);
                super.onMeasure(width,height);
            }
        };
        LinearLayout controls=new LinearLayout(this);
        controls.setOrientation(LinearLayout.VERTICAL);
        controls.setGravity(Gravity.CENTER_HORIZONTAL);
        controls.setPadding(dp(12),dp(12),dp(12),dp(10));
        scroll.addView(controls);
        root.addView(scroll,wide ? new LinearLayout.LayoutParams(0,-2,1)
                : new LinearLayout.LayoutParams(-1,-2));
        status=new TextView(this);
        status.setTextColor(0xffdedee4);
        status.setGravity(Gravity.CENTER);
        status.setMaxWidth(dp(400));
        status.setTextSize(17);
        status.setPadding(0,0,0,dp(12));
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        if(remote)status.setText(hasCamera?R.string.yt_remote_scan:R.string.yt_remote_manual);
        else status.setText(hasCamera ? R.string.yt_pair_instructions : R.string.yt_pair_no_camera);
        controls.addView(status);
        controls.addView(action(remote?R.string.yt_remote_enter:R.string.yt_pair_manual,R.drawable.yt_action_edit,v->manualEntry()));

        ImageButton close=new ImageButton(this);
        close.setImageResource(R.drawable.yt_action_close);
        close.setContentDescription(getString(android.R.string.cancel));
        close.setOnClickListener(v->finish());
        close.setBackgroundColor(Color.TRANSPARENT);
        close.setImageTintList(actionColors());
        safe.addView(close,new FrameLayout.LayoutParams(dp(52),dp(52),Gravity.TOP|Gravity.END));
        if(!hasCamera)frame.setVisibility(View.GONE);
        else if(allowed())requested=true;
        setContentView(safe);
        if(hasCamera && savedInstanceState!=null && savedInstanceState.getBoolean("permissionDenied") && !allowed())
            showPermissionHelp();
        if(savedInstanceState!=null && savedInstanceState.getBoolean("manual"))manualEntry();
        // Cast is an explicit request to scan. Keep manual entry available after denial.
        if(remote && savedInstanceState==null && hasCamera && !allowed())startCamera();
    }

    @Override protected void onSaveInstanceState(Bundle state){
        super.onSaveInstanceState(state);
        state.putBoolean("manual",manual);
        state.putBoolean("permissionDenied",permissionDenied);
    }

    private Intent resultIntent(){
        Intent result=new Intent();
        if(remote)result.putExtra(PairScanner.SCAN_ID,getIntent().getStringExtra(PairScanner.SCAN_ID));
        return result;
    }

    private boolean hasCamera;
    private int dp(int size){return Math.round(getResources().getDisplayMetrics().density*size);}

    private ColorStateList actionColors(){
        return new ColorStateList(new int[][]{{android.R.attr.state_pressed},{android.R.attr.state_focused},{}},
                new int[]{0xffff647c,0xffff647c,Color.WHITE});
    }

    private Button action(int label,int icon,View.OnClickListener listener){
        Button b=new Button(this);
        b.setBackgroundColor(Color.TRANSPARENT);
        b.setStateListAnimator(null);
        b.setText(label);
        b.setTextSize(16);
        b.setTextColor(actionColors());
        b.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        b.setAllCaps(false);
        b.setCompoundDrawablesRelativeWithIntrinsicBounds(icon,0,0,0);
        b.setCompoundDrawablePadding(dp(10));
        b.setPadding(dp(12),dp(8),dp(12),dp(8));
        b.setMinHeight(dp(52));
        b.setOnClickListener(listener);
        return b;
    }

    private final class Finder extends View {
        private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        Finder(){
            super(PairScannerActivity.this);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setColor(Color.WHITE);
            paint.setStrokeWidth(dp(3));
            paint.setShadowLayer(dp(2),0,0,Color.BLACK);
        }
        @Override protected void onDraw(Canvas canvas){
            super.onDraw(canvas);
            float half=Math.min(dp(170),Math.min(getWidth(),getHeight())*0.39f);
            float length=Math.min(dp(26),half/4);
            canvas.save();
            canvas.translate(getWidth()/2f,getHeight()/2f);
            for(int corner=0;corner<4;corner++){
                canvas.drawLine(-half,-half,-half+length,-half,paint);
                canvas.drawLine(-half,-half,-half,-half+length,paint);
                canvas.rotate(90);
            }
            canvas.restore();
        }
    }

    private void manualEntry(){
        if(manual || isFinishing() || isDestroyed())return;
        manual=true;
        release();
        if(remote){
            manualDialog=RemoteSetup.askCode(this,this::complete);
            manualDialog.setOnDismissListener(d->{
                manual=false;
                if(!isFinishing())tryOpen();
            });
            return;
        }
        EditText field=new EditText(this);
        field.setHint(getString(R.string.yt_pair_hint));
        field.setSingleLine();
        field.setTextColor(Color.WHITE);
        field.setHintTextColor(0xffa6a7af);
        field.setSaveEnabled(false);
        field.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS|InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD);
        YourTubeDialog dialog=new YourTubeDialog.Builder(this).setTitle(getString(R.string.yt_pair_manual))
                .setMessage("Select Show pairing text on the other device. Paste its entire code here.")
                .setView(field).setPositiveButton("Continue",null).setNegativeButton("Cancel",null).create();
        manualDialog=dialog;
        dialog.setOnDismissListener(d->{manual=false;if(!isFinishing())tryOpen();});
        if(dialog.getWindow()!=null)dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        dialog.show();
        View submit=dialog.getButton(android.content.DialogInterface.BUTTON_POSITIVE);
        submit.setOnClickListener(v->{
            String token=field.getText().toString().trim();
            if(valid(token))complete(token);
            else field.setError(getString(R.string.yt_pair_invalid));
        });
        field.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_DONE);
        field.setOnEditorActionListener((v,action,event)->
                action==android.view.inputmethod.EditorInfo.IME_ACTION_DONE && submit.performClick());
        field.requestFocus();
    }

    private boolean valid(String token){
        return remote ? RemoteWifi.validCode(token) : NearbyPair.validCode(token);
    }

    private void complete(String token){
        if(isFinishing())return;
        release();
        setResult(RESULT_OK,resultIntent().putExtra(PairScanner.TOKEN,token));
        finish();
    }

    private boolean allowed(){
        return Build.VERSION.SDK_INT<23 || checkSelfPermission(Manifest.permission.CAMERA)==PackageManager.PERMISSION_GRANTED;
    }

    private void startCamera(){
        if(Build.VERSION.SDK_INT>=23 && !allowed()){
            if(permissionBlocked){
                try{
                    startActivity(new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            android.net.Uri.fromParts("package",getPackageName(),null)));
                }catch(android.content.ActivityNotFoundException|SecurityException e){
                    scan.setVisibility(View.GONE);
                    status.setText(remote?R.string.yt_remote_manual:R.string.yt_pair_no_access);
                }
                return;
            }
            requestPermissions(new String[]{Manifest.permission.CAMERA},CAMERA_REQUEST);
            return;
        }
        if(permissionDenied){
            permissionDenied=permissionBlocked=false;
            scan.setText(R.string.yt_pair_scan);
            status.setText(remote?R.string.yt_remote_scan:R.string.yt_pair_instructions);
        }
        requested=true;
        tryOpen();
    }

    @Override public void onRequestPermissionsResult(int request,String[] names,int[] results){
        super.onRequestPermissionsResult(request,names,results);
        if(request!=CAMERA_REQUEST || isFinishing() || isDestroyed())return;
        if(allowed())startCamera();
        else if(results.length>0)showPermissionHelp();
    }

    private void showPermissionHelp(){
        requested=false;
        permissionDenied=true;
        permissionBlocked=Build.VERSION.SDK_INT>=23 && !shouldShowRequestPermissionRationale(Manifest.permission.CAMERA);
        scan.setText(permissionBlocked?R.string.yt_scan_settings:R.string.yt_pair_scan);
        status.setText(remote?getString(R.string.yt_scan_access)+" "+getString(R.string.yt_remote_manual):getString(R.string.yt_pair_no_access));
    }

    @Override protected void onResume(){
        super.onResume();
        active=true;
        // Camera access can change outside the scanner, including one-time grants.
        if(hasCamera && permissionDenied && allowed())startCamera();
        else if(hasCamera && requested && !allowed())showPermissionHelp();
        else tryOpen();
    }
    @Override protected void onPause(){active=false;release();super.onPause();}
    @Override protected void onDestroy(){
        if(manualDialog!=null){
            manualDialog.setOnDismissListener(null);
            manualDialog.dismiss();
        }
        decoder.shutdownNow();
        super.onDestroy();
    }
    @Override public void surfaceCreated(SurfaceHolder holder){tryOpen();}
    @Override public void surfaceChanged(SurfaceHolder holder,int format,int width,int height){tryOpen();}
    @Override public void surfaceDestroyed(SurfaceHolder holder){release();}

    private void release(){
        generation++;
        main.removeCallbacksAndMessages(null);
        if(camera!=null){
            Camera last=camera;
            camera=null;
            try { last.setOneShotPreviewCallback(null); last.stopPreview(); }
            catch(RuntimeException ignored){ /* Device disconnected. */ }
            last.release();
        }
        scan.setVisibility(hasCamera ? View.VISIBLE : View.GONE);
    }

    private void unavailable(){
        requested=false;
        release();
        status.setText(remote?R.string.yt_remote_manual:R.string.yt_pair_failed);
    }

    @SuppressLint("MissingPermission")
    private void tryOpen(){
        if(!active || isFinishing() || manual || !requested || camera!=null || !allowed() ||
                frame.getWidth()==0 || frame.getHeight()==0)return;
        Surface surface=preview.getHolder().getSurface();
        if(surface==null || !surface.isValid())return;
        try{
            Camera.CameraInfo info=new Camera.CameraInfo();
            int id=0;
            for(int i=0;i<Camera.getNumberOfCameras();i++){
                Camera.getCameraInfo(i,info);
                if(info.facing==Camera.CameraInfo.CAMERA_FACING_BACK){id=i;break;}
            }
            Camera.getCameraInfo(id,info);
            camera=Camera.open(id);
            Camera.Parameters options=camera.getParameters();
            Camera.Size best=null;
            for(Camera.Size size:options.getSupportedPreviewSizes()){
                if(best==null || Math.abs(size.width-1280)<Math.abs(best.width-1280))best=size;
            }
            if(best==null){unavailable();return;}
            options.setPreviewSize(best.width,best.height);
            options.setPreviewFormat(ImageFormat.NV21);
            if(options.getSupportedFocusModes().contains(Camera.Parameters.FOCUS_MODE_CONTINUOUS_PICTURE))
                options.setFocusMode(Camera.Parameters.FOCUS_MODE_CONTINUOUS_PICTURE);
            camera.setParameters(options);
            int turn=getWindowManager().getDefaultDisplay().getRotation();
            int degrees=turn==Surface.ROTATION_90?90:turn==Surface.ROTATION_180?180:turn==Surface.ROTATION_270?270:0;
            int rotation=info.facing==Camera.CameraInfo.CAMERA_FACING_FRONT
                    ? (360-(info.orientation+degrees)%360)%360 : (360+info.orientation-degrees)%360;
            camera.setDisplayOrientation(rotation);
            int width=rotation%180==0?best.width:best.height;
            int height=rotation%180==0?best.height:best.width;
            float scale=Math.min((float)frame.getWidth()/width,(float)frame.getHeight()/height);
            preview.setLayoutParams(new FrameLayout.LayoutParams(Math.round(width*scale),Math.round(height*scale),Gravity.CENTER));
            camera.setPreviewDisplay(preview.getHolder());
            camera.setErrorCallback((error,source)->{if(camera==source)unavailable();});
            camera.startPreview();
            scan.setVisibility(View.GONE);
            if(remote)status.setText(R.string.yt_remote_scan);
            else status.setText(getString(R.string.yt_pair_preview));
            next(generation,best.width,best.height);
        }catch(IOException|RuntimeException e){unavailable();}
    }

    private void next(int session,int width,int height){
        if(session!=generation || camera==null || !active)return;
        try {
            camera.setOneShotPreviewCallback((bytes,source)->{
                if(session!=generation || source!=camera || !active)return;
                decoder.execute(()->{
                    String value=decode(bytes,width,height);
                    main.post(()->{
                        if(session!=generation || !active)return;
                        if(value!=null && valid(value))complete(value);
                        else{
                            if(value!=null){
                                boolean otherMode=remote?NearbyPair.validCode(value):RemoteWifi.validCode(value);
                                String hint=otherMode?getString(remote?R.string.yt_remote_wrong_qr:R.string.yt_pair_wrong_qr)
                                        :getString(R.string.yt_scan_unknown)+" "+getString(remote?R.string.yt_remote_scan:R.string.yt_pair_instructions);
                                if(!hint.contentEquals(status.getText()))status.setText(hint);
                            }
                            main.postDelayed(()->next(session,width,height),100);
                        }
                    });
                });
            });
        }catch(RuntimeException e){unavailable();}
    }

    static String decode(byte[] bytes,int width,int height){
        if(bytes==null || width<=0 || height<=0 || (long)width*height>bytes.length)return null;
        try{
            PlanarYUVLuminanceSource image=new PlanarYUVLuminanceSource(bytes,width,height,0,0,width,height,false);
            BinaryBitmap frame=new BinaryBitmap(new HybridBinarizer(image));
            QRCodeReader reader=new QRCodeReader();
            try{
                return reader.decode(frame).getText();
            }catch(ReaderException missed){
                // Some rotated codes confuse finder detection in one scan direction.
                // Retry once on the cached matrix without copying the camera frame.
                frame.getBlackMatrix().rotate180();
                return reader.decode(frame).getText();
            }
        }catch(ReaderException|RuntimeException malformed){return null;}
    }
}
