package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.os.*;
import android.text.TextUtils;
import android.util.LruCache;
import android.view.*;
import android.widget.*;
import android.graphics.drawable.Drawable;
import com.bumptech.glide.Glide;
import com.bumptech.glide.load.DataSource;
import com.bumptech.glide.load.engine.GlideException;
import com.bumptech.glide.request.RequestListener;
import com.bumptech.glide.request.target.Target;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.youtubeapi.service.YouTubeMediaItemService;
import com.liskovsoft.youtubeapi.service.AvatarCandidates;
import java.lang.ref.WeakReference;
import java.util.*;
import java.util.concurrent.*;

/** Load only visible cards. Reuse public artwork by channel and discard stale tile responses. */
public final class ChannelPicture extends FrameLayout {
    private static final Handler MAIN=new Handler(Looper.getMainLooper());
    private static final ExecutorService WORK=Executors.newFixedThreadPool(2);
    private static final LruCache<String,String> CACHE=new LruCache<>(384);
    private static final LruCache<String,Long> RETRY=new LruCache<>(128);
    private static final Map<String,List<WeakReference<ChannelPicture>>> WAITING=new HashMap<>();
    private final ImageView image;
    private final TextView letter;
    private final Rect visible=new Rect();
    private final Runnable lookup=this::request;
    private String key,videoId,channelId;
    private boolean scheduled;
    private int attempts;
    private boolean loaded;
    // Glide normally caches the pixels. Keep a working URL when a later card
    // supplies a broken thumbnail or another request is still in flight.
    private static final LruCache<String,String> VERIFIED=new LruCache<>(384);
    static long retryDelay(int failures){
        return Math.min(300000L,2500L << Math.min(7,Math.max(0,failures)));
    }
    private String candidate(){
        String verified=VERIFIED.get(key);
        if(usable(verified))return verified;
        String known=CACHE.get(key);
        return usable(known)?known:usable(supplied)?supplied:null;
    }
    private static final LruCache<String,Long> BAD_URL=AvatarCandidates.failures();
    private String supplied;
    private static boolean usable(String url){return AvatarCandidates.usable(url);}
    private void retry(long delay){
        if(!isAttachedToWindow() || loaded)return;
        scheduled=true;
        removeCallbacks(lookup);
        postDelayed(lookup,delay);
    }

    public ChannelPicture(Context context){
        super(context);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        GradientDrawable circle=new GradientDrawable();
        circle.setShape(GradientDrawable.OVAL);
        circle.setColor(0xff33363c);
        setBackground(circle);
        setClipToOutline(true);
        letter=new TextView(context);
        letter.setTextColor(Color.WHITE);
        letter.setGravity(Gravity.CENTER);
        letter.setIncludeFontPadding(false);
        addView(letter,-1,-1);
        image=new ImageView(context);
        addView(image,-1,-1);
    }
    @Override protected void onSizeChanged(int w,int h,int oldW,int oldH){
        super.onSizeChanged(w,h,oldW,oldH);
        letter.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,Math.min(w,h)*.46f);
    }
    public void bind(Video video,String author){
        String name=author==null?"":author.trim().replaceFirst("^@","");
        letter.setText(name.isEmpty()?"":name.substring(0,name.offsetByCodePoints(0,1)).toUpperCase(Locale.ROOT));
        if(video!=null && videoId!=null && videoId.equals(video.videoId)
                && TextUtils.equals(channelId,video.channelId) && TextUtils.equals(supplied,video.authorImageUrl))return;
        supplied=video==null?null:video.authorImageUrl;
        removeCallbacks(lookup);
        loaded=false;
        attempts=0;
        videoId=video==null?null:video.videoId;
        channelId=video==null?null:video.channelId;
        key=TextUtils.isEmpty(channelId)?"v:"+videoId:"c:"+channelId;
        scheduled=false;
        Glide.with(getContext().getApplicationContext()).clear(image);
        image.setImageDrawable(null);
        setVisibility(TextUtils.isEmpty(videoId)?GONE:VISIBLE);
        if(getVisibility()==GONE)return;
        if(usable(video.authorImageUrl))CACHE.put(key,video.authorImageUrl);
        String known=candidate();
        if(known!=null)load(known);
        invalidate();
    }
    @Override protected void dispatchDraw(Canvas canvas){
        super.dispatchDraw(canvas);
        if(!loaded && !scheduled && !TextUtils.isEmpty(videoId)){
            scheduled=true;
            postDelayed(lookup,180);
        }
    }
    private void request(){
        if(loaded)return;
        if(!isShown() || !getGlobalVisibleRect(visible)){scheduled=false;return;}
        String known=candidate();
        if(known!=null){load(known);return;}
        Long retry=RETRY.get(key);
        if(retry!=null && retry>SystemClock.elapsedRealtime()){
            retry(retry-SystemClock.elapsedRealtime()+50);
            return;
        }
        List<WeakReference<ChannelPicture>> waiting=WAITING.get(key);
        if(waiting!=null){
            for(WeakReference<ChannelPicture> ref:waiting)if(ref.get()==this)return;
            waiting.add(new WeakReference<>(this));return;
        }
        if(WAITING.size()>=18){postDelayed(lookup,450);return;}
        waiting=new ArrayList<>();
        waiting.add(new WeakReference<>(this));
        WAITING.put(key,waiting);
        fetch(key,videoId,channelId);
    }
    private static void fetch(String key,String id,String channel){
        WORK.execute(()->{
            String url=null;
            try{url=YouTubeMediaItemService.cardAvatar(id,channel);}
            catch(RuntimeException ignored){ /* Initial remains visible when offline. */ }
            final String result=url;
            MAIN.post(()->{
                List<WeakReference<ChannelPicture>> views=WAITING.remove(key);
                boolean found=usable(result);
                if(found){CACHE.put(key,result);RETRY.remove(key);}
                long cooldown=0;
                for(WeakReference<ChannelPicture> ref:views){
                    ChannelPicture tile=ref.get();
                    if(tile!=null && !tile.loaded && tile.isAttachedToWindow() && key.equals(tile.key)){
                        String current=tile.candidate();
                        if(current!=null)tile.load(current);
                        else {
                            long delay=retryDelay(tile.attempts++);
                            cooldown=Math.max(cooldown,delay);
                            tile.retry(delay+50);
                        }
                    }
                }
                if(cooldown>0)RETRY.put(key,SystemClock.elapsedRealtime()+cooldown);
            });
        });
    }
    private void load(String url){
        scheduled=true;
        String bound=key;
        Glide.with(getContext().getApplicationContext()).load(url.startsWith("//")?"https:"+url:url)
            .circleCrop().listener(new RequestListener<Drawable>(){
                @Override public boolean onLoadFailed(GlideException e,Object model,Target<Drawable> target,boolean first){
                    if(bound.equals(key)){
                        if(url.equals(CACHE.get(bound)))CACHE.remove(bound);
                        if(url.equals(VERIFIED.get(bound)))VERIFIED.remove(bound);
                        loaded=false;
                        BAD_URL.put(url,SystemClock.elapsedRealtime()+60000);
                        retry(500);
                    }
                    return false;
                }
                @Override public boolean onResourceReady(Drawable result,Object model,Target<Drawable> target,DataSource source,boolean first){
                    if(bound.equals(key)){
                        loaded=true;
                        attempts=0;
                        removeCallbacks(lookup);
                        BAD_URL.remove(url);
                        VERIFIED.put(bound,url);
                        RETRY.remove(bound);
                    }
                    return false;
                }
            }).into(image);
    }
    @Override protected void onDetachedFromWindow(){
        removeCallbacks(lookup);
        scheduled=false;
        super.onDetachedFromWindow();
    }
}
