package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.graphics.*;
import android.content.Context;
import androidx.core.content.ContextCompat;
import com.liskovsoft.mediaserviceinterfaces.data.SponsorSegment;
import android.graphics.drawable.Drawable;
import android.os.*;
import android.util.LruCache;
import android.widget.ImageView;
import com.liskovsoft.smartyoutubetv2.common.prefs.AppPrefs;
import com.liskovsoft.smartyoutubetv2.common.prefs.SponsorBlockData;
import com.liskovsoft.smartyoutubetv2.common.prefs.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.*;
import org.json.*;

/** Whole-video SponsorBlock labels. Short timed sections never mark a thumbnail. */
public final class SponsorBadge extends Drawable {
    static final String HIDDEN="mobile.v1.hideSponsorLabels";
    private static final WeakHashMap<ImageView,SponsorBadge> views=new WeakHashMap<>();
    private static final Handler main=new Handler(Looper.getMainLooper());
    private static final ExecutorService work=Executors.newFixedThreadPool(2);
    private static final LruCache<String,Result> cache=new LruCache<>(512);
    private static final Set<String> pending=new HashSet<>();
    private static final Rect visible=new Rect();
    private static boolean scheduled;
    private static final android.view.View.OnAttachStateChangeListener lifecycle=new android.view.View.OnAttachStateChangeListener(){
        @Override public void onViewAttachedToWindow(android.view.View view){schedule(100);}
        @Override public void onViewDetachedFromWindow(android.view.View view){}
    };
    private static long cooldown;
    private final String video;
    private String channel;
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Path SHIELD=new Path(), PLAY=new Path();
    static {
        // Filled variant of yt_sponsor, on the same 24-unit grid.
        SHIELD.moveTo(12,21.6f);
        SHIELD.quadTo(2.2f,16.3f,2.2f,5);
        SHIELD.quadTo(12,-.5f,21.8f,5);
        SHIELD.quadTo(21.8f,16.3f,12,21.6f);
        SHIELD.close();
        PLAY.moveTo(8.6f,6.6f);PLAY.lineTo(15.5f,10.4f);PLAY.lineTo(8.6f,14.3f);PLAY.close();
    }
    private String mark="";
    private int fill,opacity=230;
    private SponsorBadge(String id){video=id;paint.setStrokeJoin(Paint.Join.ROUND);paint.setStrokeCap(Paint.Cap.ROUND);}
    static SponsorBadge sample(Context context,String category){
        SponsorBadge badge=new SponsorBadge("");
        badge.setMark(context,category);
        return badge;
    }
    private void setMark(Context context,String category){
        int next=category.isEmpty()?0:com.liskovsoft.smartyoutubetv2.common.utils.SponsorCategoryIcons.color(context,category);
        if(mark.equals(category)&&next==fill)return;
        fill=next;
        mark=category;

        invalidateSelf();
    }
    private static final class Result {
        final String label;
        final long until;
        Result(String label,long ttl){this.label=label;until=SystemClock.elapsedRealtime()+ttl;}
    }
    public static void bind(ImageView image,String id){
        bind(image,id,null);
    }
    public static void bind(ImageView image,String id,String channel){
        SponsorBadge old=views.get(image);
        if(old!=null && old.video.equals(id)){old.channel=channel;schedule(0);return;}
        if(old!=null){image.getOverlay().remove(old);views.remove(image);image.removeOnAttachStateChangeListener(lifecycle);}
        if(id==null || !id.matches("[a-zA-Z0-9_-]{11}"))return;
        SponsorBadge badge=new SponsorBadge(id);
        badge.channel=channel;
        image.getOverlay().add(badge);
        views.put(image,badge);image.addOnAttachStateChangeListener(lifecycle);
        schedule(100);
    }
    private static void schedule(long ms){
        if(!scheduled){scheduled=true;main.postDelayed(tick,ms);}
    }
    private static void update(){
        scheduled=false;
        if(views.isEmpty())return;
        Boolean enabled=null;
        String base=null;boolean exclusive=false,attached=false;
        long now=SystemClock.elapsedRealtime();
        for(Map.Entry<ImageView,SponsorBadge> entry:views.entrySet()){
            ImageView view=entry.getKey();
            if(view==null || !view.isAttachedToWindow())continue;
            attached=true;
            if(view.getWindowVisibility()!=android.view.View.VISIBLE || !view.isShown() || !view.getGlobalVisibleRect(visible))continue;
            if(enabled==null){
                SponsorBlockData sb=SponsorBlockData.instance(view.getContext());
                enabled=sb.isSponsorBlockEnabled() && !"1".equals(AppPrefs.instance(view.getContext()).getProfileData(HIDDEN));
                base=SponsorServiceOptions.base(view.getContext());exclusive=new SponsorOptions(view.getContext()).on("exclusive");
            }
            SponsorBadge badge=entry.getValue();
            SponsorProfiles profile=enabled && badge.channel!=null?
                    new SponsorProfiles(view.getContext(),badge.channel,null):null;
            if(!enabled || profile!=null && !profile.enabled()){
                badge.show(view,"");
                continue;
            }
            String key=base+":"+badge.video;
            Result cached=cache.get(key);
            if((cached==null || cached.until<now) && pending.size()<2 && now>=cooldown && pending.add(key))
                fetch(key,badge.video,base);
            String label=cached!=null?cached.label:"";
            if("exclusive_access".equals(label)){
                int choice=profile==null?SponsorProfiles.INHERIT:profile.choice(label);
                if(choice==SponsorProfiles.IGNORE || choice==SponsorProfiles.INHERIT && !exclusive)label="";
            }
            badge.show(view,label);
        }
        if(attached)schedule(800);
    }
    private void show(ImageView view,String label){
        float d=view.getResources().getDisplayMetrics().density;
        int size=Math.round(Math.min(24*d,Math.max(14*d,view.getHeight()*.21f)));
        int inset=Math.round(size*.28f);
        setBounds(inset,inset,inset+size,inset+size);
        setMark(view.getContext(),label);
    }
    static String prefix(String id)throws Exception{
        byte[] hash=MessageDigest.getInstance("SHA-256").digest(id.getBytes(StandardCharsets.UTF_8));
        return String.format(Locale.ROOT,"%02x%02x",hash[0]&255,hash[1]&255);
    }
    static String parse(String id,JSONArray items){
        String result="";
        for(int i=0;i<items.length();i++){
            JSONObject row=items.optJSONObject(i);
            if(row==null || !id.equals(row.optString("videoID")))continue;
            JSONArray list=row.optJSONArray("segments");
            if(list==null)continue;
            for(int j=0;j<list.length();j++){
                JSONObject item=list.optJSONObject(j);
                if(item==null || !"full".equals(item.optString("actionType")))continue;
                if("sponsor".equals(item.optString("category")))return SponsorSegment.CATEGORY_SPONSOR;
                if(result.isEmpty() && "exclusive_access".equals(item.optString("category")))result="exclusive_access";
                if("selfpromo".equals(item.optString("category")))result=SponsorSegment.CATEGORY_SELF_PROMO;
            }
        }
        return result;
    }
    private static void fetch(String key,String id,String server){
        work.execute(()->{
            Result result;
            long wait=0;
            HttpURLConnection connection=null;
            try{
                String base=server+"/api/skipSegments";
                connection=(HttpURLConnection)new URL(base+"/"+prefix(id)+"?category=sponsor&category=selfpromo&category=exclusive_access&actionType=full").openConnection();
                connection.setInstanceFollowRedirects(false);connection.setConnectTimeout(4000);connection.setReadTimeout(5000);
                int status=connection.getResponseCode();
                if(status==429)wait=60000;
                if(status==404)result=new Result("",1800000);
                else if(status==200){
                    try(InputStream in=connection.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){
                        byte[] buf=new byte[4096];int n;
                        while((n=in.read(buf))!=-1){
                            if(out.size()+n>262144)throw new IOException();
                            out.write(buf,0,n);
                        }
                        result=new Result(parse(id,new JSONArray(out.toString("UTF-8"))),1800000);
                    }
                }else throw new IOException();
            }catch(Exception unavailable){result=new Result("",60000);wait=Math.max(wait,3000);}
            finally{if(connection!=null)connection.disconnect();}
            Result loaded=result;
            long delay=wait;
            main.post(()->{
                pending.remove(key);cache.put(key,loaded);
                cooldown=Math.max(cooldown,SystemClock.elapsedRealtime()+delay);
                main.removeCallbacks(refresh);
                main.postDelayed(refresh,60);
            });
        });
    }
    private static final Runnable tick=SponsorBadge::update;
    private static final Runnable refresh=()->{
        main.removeCallbacks(tick);
        update();
    };

    @Override public void draw(Canvas c){
        if(mark.isEmpty())return;
        Rect r=getBounds();
        int saved=c.save();
        c.translate(r.left,r.top);
        c.scale(r.width()/24f,r.height()/24f);
        int ink=Color.argb(opacity,12,13,16);
        int color=androidx.core.graphics.ColorUtils.setAlphaComponent(fill,opacity);
        paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(2.5f);paint.setColor(ink);
        c.drawPath(SHIELD,paint);
        paint.setStyle(Paint.Style.FILL);paint.setColor(color);c.drawPath(SHIELD,paint);
        paint.setColor(ink);c.drawPath(PLAY,paint);
        c.drawCircle(17.7f,17.5f,6.1f,paint);
        paint.setColor(color);c.drawCircle(17.7f,17.5f,4.9f,paint);
        paint.setColor(ink);paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(1.7f);
        c.drawCircle(17.7f,17.5f,3.6f,paint);
        c.drawLine(15.2f,20.1f,20.2f,14.9f,paint);
        c.restoreToCount(saved);
    }
    @Override public int getOpacity(){return PixelFormat.TRANSLUCENT;}
    @Override public void setAlpha(int alpha){opacity=alpha;invalidateSelf();}
    @Override public void setColorFilter(ColorFilter filter){paint.setColorFilter(filter);invalidateSelf();}
}
