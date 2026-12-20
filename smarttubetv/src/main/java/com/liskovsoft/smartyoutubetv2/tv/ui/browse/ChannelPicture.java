package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.os.*;
import android.text.TextUtils;
import android.util.LruCache;
import android.view.*;
import android.widget.*;
import com.bumptech.glide.Glide;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.youtubeapi.service.YouTubeMediaItemService;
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
        removeCallbacks(lookup);
        videoId=video==null?null:video.videoId;
        channelId=video==null?null:video.channelId;
        key=TextUtils.isEmpty(channelId)?"v:"+videoId:"c:"+channelId;
        scheduled=false;
        Glide.with(getContext().getApplicationContext()).clear(image);
        image.setImageDrawable(null);
        String name=author==null?"":author.trim().replaceFirst("^@","");
        letter.setText(name.isEmpty()?"":name.substring(0,name.offsetByCodePoints(0,1)).toUpperCase(Locale.ROOT));
        setVisibility(TextUtils.isEmpty(videoId)?GONE:VISIBLE);
        if(getVisibility()==GONE)return;
        if(!TextUtils.isEmpty(video.authorImageUrl))CACHE.put(key,video.authorImageUrl);
        String known=CACHE.get(key);
        if(known!=null)load(known);
        invalidate();
    }
    @Override protected void dispatchDraw(Canvas canvas){
        super.dispatchDraw(canvas);
        if(!scheduled && !TextUtils.isEmpty(videoId)){
            scheduled=true;
            postDelayed(lookup,180);
        }
    }
    private void request(){
        if(!isShown() || !getGlobalVisibleRect(visible)){scheduled=false;return;}
        String known=CACHE.get(key);
        if(known!=null){load(known);return;}
        Long retry=RETRY.get(key);
        if(retry!=null && retry>SystemClock.elapsedRealtime())return;
        List<WeakReference<ChannelPicture>> waiting=WAITING.get(key);
        if(waiting!=null){waiting.add(new WeakReference<>(this));return;}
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
                if(TextUtils.isEmpty(result)){RETRY.put(key,SystemClock.elapsedRealtime()+60000);return;}
                CACHE.put(key,result);
                for(WeakReference<ChannelPicture> ref:views){
                    ChannelPicture tile=ref.get();
                    if(tile!=null && tile.isAttachedToWindow() && key.equals(tile.key))tile.load(result);
                }
            });
        });
    }
    private void load(String url){
        scheduled=true;
        Glide.with(getContext().getApplicationContext()).load(url).circleCrop().into(image);
    }
    @Override protected void onDetachedFromWindow(){
        removeCallbacks(lookup);
        scheduled=false;
        super.onDetachedFromWindow();
    }
}
