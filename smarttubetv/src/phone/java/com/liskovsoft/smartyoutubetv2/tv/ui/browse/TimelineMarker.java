package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.util.Base64;
import android.widget.SeekBar;
import com.liskovsoft.smartyoutubetv2.common.misc.MotherActivity;
import java.util.Arrays;

/** The picker stores one small PNG per profile. Invalid saved images use the default thumb. */
final class TimelineMarker {
    private static final int SIZE=64;

    private TimelineMarker(){}

    static Bitmap decode(String encoded){
        // Bound allocations before decoding data restored from preferences.
        if(encoded==null || encoded.isEmpty() || encoded.length()>65536)return null;
        try{
            byte[] bytes=Base64.decode(encoded,Base64.DEFAULT);
            BitmapFactory.Options bounds=new BitmapFactory.Options();
            bounds.inJustDecodeBounds=true;
            BitmapFactory.decodeByteArray(bytes,0,bytes.length,bounds);
            if(bounds.outWidth!=SIZE || bounds.outHeight!=SIZE)return null;
            return BitmapFactory.decodeByteArray(bytes,0,bytes.length);
        }catch(IllegalArgumentException invalid){
            return null;
        }
    }

    static void apply(SeekBar seek,PhoneSettings preferences){
        String marker=preferences.read("marker","Red");
        apply(seek,marker,"Custom".equals(marker)?preferences.read("markerImage",""):null);
    }

    static void apply(SeekBar seek,String marker,String encoded){
        android.content.Context host=seek.getContext();
        int size=PhoneUi.dp(host,22);
        Bitmap thumb=null;
        if("Custom".equals(marker)){
            Bitmap saved=decode(encoded);
            if(saved!=null)thumb=Bitmap.createScaledBitmap(saved,size,size,true);
        }else if("YourTube".equals(marker)){
            Drawable icon=host.getPackageManager().getApplicationIcon(host.getApplicationInfo()).mutate();
            thumb=Bitmap.createBitmap(size,size,Bitmap.Config.ARGB_8888);
            icon.setBounds(0,0,size,size);
            icon.draw(new Canvas(thumb));
        }
        if(thumb!=null)seek.setThumb(new BitmapDrawable(host.getResources(),thumb));
        else seek.setThumbTintList(android.content.res.ColorStateList.valueOf(
                "White".equals(marker)?android.graphics.Color.WHITE:PhoneTimeline.RED));
    }

    static void choose(Activity host,PhoneScreen screen,FeedOptions options,PhoneSettings preferences,Runnable changed){
        if(!(host instanceof MotherActivity)){
            screen.notice("No Android image picker available.");
            return;
        }
        android.content.Intent picker=new android.content.Intent(android.content.Intent.ACTION_OPEN_DOCUMENT)
            .setType("image/*").addCategory(android.content.Intent.CATEGORY_OPENABLE);
        String scope=options.prefs.activeScope();
        ((MotherActivity)host).addOnResult((request,result,data)->{
            if(request!=812 || result!=Activity.RESULT_OK || data==null || data.getData()==null)return;
            android.net.Uri uri=data.getData();
            if(!"content".equals(uri.getScheme()))return;
            new Thread(()->{
                try{
                    BitmapFactory.Options decode=new BitmapFactory.Options();
                    decode.inJustDecodeBounds=true;
                    try(java.io.InputStream stream=host.getContentResolver().openInputStream(uri)){
                        BitmapFactory.decodeStream(stream,null,decode);
                    }
                    if(decode.outWidth<1 || decode.outHeight<1 || decode.outWidth>16384 || decode.outHeight>16384 ||
                        !Arrays.asList("image/png","image/jpeg","image/webp").contains(decode.outMimeType))throw new java.io.IOException();
                    decode.inJustDecodeBounds=false;decode.inSampleSize=1;
                    while(Math.max(decode.outWidth,decode.outHeight)/decode.inSampleSize>192)decode.inSampleSize*=2;
                    Bitmap loaded;
                    try(java.io.InputStream stream=host.getContentResolver().openInputStream(uri)){
                        loaded=BitmapFactory.decodeStream(stream,null,decode);
                    }
                    if(loaded==null)throw new java.io.IOException();
                    java.io.ByteArrayOutputStream out=new java.io.ByteArrayOutputStream();
                    if(!Bitmap.createScaledBitmap(loaded,SIZE,SIZE,true).compress(Bitmap.CompressFormat.PNG,100,out))
                        throw new java.io.IOException();
                    String png=android.util.Base64.encodeToString(out.toByteArray(),android.util.Base64.NO_WRAP);
                    screen.post(()->{
                        if(!screen.isAttachedToWindow() || !scope.equals(options.prefs.activeScope()))return;
                        preferences.write("markerImage",png);
                        preferences.write("marker","Custom");
                        changed.run();
                    });
                }catch(Exception e){screen.post(()->screen.notice("Choose a PNG, JPEG or WebP image."));}
            },"YourTube marker").start();
        });
        try{host.startActivityForResult(picker,812);}
        catch(android.content.ActivityNotFoundException e){screen.notice("No Android image picker available.");}
    }
}
