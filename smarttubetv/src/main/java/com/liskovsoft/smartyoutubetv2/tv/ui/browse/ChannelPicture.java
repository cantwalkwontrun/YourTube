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
import com.liskovsoft.youtubeapi.next.v2.CardChannels;
import com.liskovsoft.youtubeapi.service.AvatarCandidates;
import java.lang.ref.WeakReference;
import java.util.*;
import java.util.concurrent.*;

/** Load only visible cards. Reuse public artwork by channel and discard stale tile responses. */
public final class ChannelPicture extends FrameLayout {
    private static final Handler MAIN=new Handler(Looper.getMainLooper());
    private static final int MAX_LOOKUPS=3;
    private static final ExecutorService WORK=Executors.newFixedThreadPool(MAX_LOOKUPS);
    private static final LruCache<String,String> CACHE=new LruCache<>(384);
    private static final LruCache<String,Long> RETRY=new LruCache<>(128);
    private static final Map<String,List<WeakReference<ChannelPicture>>> WAITING=new HashMap<>();
    // Visible views only, in request order. Release a slot as soon as a lookup finishes.
    private static final Set<ChannelPicture> QUEUED=new LinkedHashSet<>();
    private final ImageView image;
    private final TextView letter;
    private final Rect visible=new Rect();
    private final Runnable lookup=this::request;
    private final Runnable anticipate=this::anticipate;
    private void anticipate(){
        if(!active || !observing || !isShown() || loaded || getGlobalVisibleRect(visible))return;
        if(candidate()!=null){retry(0);return;}
        if(reserveOrWait(anticipate))request(true);
    }
    private Runnable ownerCheck;
    private String key,videoId,channelId,lastAuthor;
    private boolean observing, windowed, active, hasRequest;

    // Feed cards share the thumbnail window. Standalone and TV views use actual visibility.
    void useArtworkWindow(){
        windowed=true;
    }
    void setArtworkActive(boolean enabled){
        if(active==enabled)return;
        active=enabled;
        if(enabled)awaitVisibility();
        else {
            cancelPending();
            clearImage();
        }
    }
    private void cancelPending(){
        QUEUED.remove(this);
        removeCallbacks(lookup);
        removeCallbacks(anticipate);
        stopObserving();
    }
    private void clearImage(){
        if(hasRequest)Glide.with(getContext().getApplicationContext()).clear(image);
        if(image.getDrawable()!=null)image.setImageDrawable(null);
        hasRequest=false;
        loaded=false;
    }
    private final ViewTreeObserver.OnPreDrawListener whenVisible=()->{
        if(isShown() && getGlobalVisibleRect(visible)){
            stopObserving();
            retry(0);
        }
        return true;
    };
    private void stopObserving(){
        if(!observing)return;
        ViewTreeObserver tree=getViewTreeObserver();
        if(tree.isAlive())tree.removeOnPreDrawListener(whenVisible);
        observing=false;
        removeCallbacks(anticipate);
        cancelPrefetch(anticipate);
    }
    // Android can reuse a cached display list without calling dispatchDraw on scroll.
    private void awaitVisibility(){
        if(observing || loaded || !isAttachedToWindow() || TextUtils.isEmpty(videoId))return;
        if(windowed){
            if(!active)return;
            // Allow a short fling to settle before spending a spare metadata slot.
            if(isShown() && candidate()!=null){retry(0);return;}
            postDelayed(anticipate,120);
        }
        observing=true;
        getViewTreeObserver().addOnPreDrawListener(whenVisible);
    }
    private int attempts;
    private boolean loaded;
    // Glide normally caches the pixels. Keep a working URL when a later card
    // supplies a broken thumbnail or another request is still in flight.
    private static final LruCache<String,String> VERIFIED=new LruCache<>(384);
    static long retryDelay(int failures){
        return Math.min(60000L,2500L << Math.min(7,Math.max(0,failures)));
    }
    private String candidate(){return candidate(key,supplied);}
    private static String candidate(String key,String supplied){
        String verified=VERIFIED.get(key);
        if(usable(verified))return verified;
        String known=CACHE.get(key);
        return usable(known)?known:usable(supplied)?supplied:null;
    }
    private static final LruCache<String,Long> BAD_URL=AvatarCandidates.failures();
    private String supplied;
    private static boolean usable(String url){return AvatarCandidates.usable(url);}
    private void retry(long delay){
        if(!isAttachedToWindow() || loaded || (windowed && !active))return;
        stopObserving();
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
        ownerCheck=null;
        if(!TextUtils.equals(lastAuthor,author)){
            lastAuthor=author;
            String name=author==null?"":author.trim();
            int start=name.startsWith("@")?1:0;
            letter.setText(start==name.length()?"":name.substring(start,name.offsetByCodePoints(start,1)).toUpperCase(Locale.ROOT));
        }
        String owner=video==null?null:video.channelId;
        if(video!=null && TextUtils.isEmpty(owner))owner=CardChannels.cached(video.videoId);
        if(video!=null && videoId!=null && videoId.equals(video.videoId)
                && TextUtils.equals(channelId,owner) && TextUtils.equals(supplied,video.authorImageUrl))return;
        // A recycled tile can show a different upload by the same creator.
        // Keep the decoded portrait until either its source or the owner changes.
        if(loaded && video!=null && !TextUtils.isEmpty(video.videoId) && !TextUtils.isEmpty(channelId)
                && channelId.equals(owner) && TextUtils.equals(supplied,video.authorImageUrl)){
            videoId=video.videoId;
            setVisibility(VISIBLE);
            return;
        }
        cancelPending();
        clearImage();
        supplied=video==null?null:video.authorImageUrl;
        attempts=0;
        videoId=video==null?null:video.videoId;
        channelId=owner;
        key=TextUtils.isEmpty(channelId)?"v:"+videoId:"c:"+channelId;
        setVisibility(TextUtils.isEmpty(videoId)?GONE:VISIBLE);
        if(getVisibility()==GONE)return;
        if(usable(video.authorImageUrl))CACHE.put(key,video.authorImageUrl);
        awaitVisibility();
        invalidate();
    }
    @Override protected void onAttachedToWindow(){
        super.onAttachedToWindow();
        awaitVisibility();
    }

    // The avatar request also resolves the uploader. Reuse it when the shelf omitted the ID.
    boolean awaitOwner(Runnable check) {
        if (candidate()!=null || loaded) return false;
        ownerCheck=check;
        return true;
    }

    private void checkOwner() {
        if (ownerCheck!=null && CardChannels.cached(videoId)!=null) {
            Runnable check=ownerCheck;
            ownerCheck=null;
            check.run();
        }
    }

    // Compact cards and supplied artwork have no avatar request to listen to.
    private static final Map<String,List<Runnable>> OWNER_CHECKS=new HashMap<>();
    static void resolveOwner(String id,Runnable check) {
        if (!queueOwnerCheck(id,check)) return;
        WORK.execute(()->{
            try { YouTubeMediaItemService.resolveCardChannel(id); }
            catch (RuntimeException unavailable) { /* Keep unverified cards visible offline. */ }
            MAIN.post(()->{
                finishOwnerCheck(id);
                drainQueue();
            });
        });
    }

    // A replacement Home page can bind the same ID before the first request returns.
    static boolean queueOwnerCheck(String id,Runnable check) {
        List<Runnable> pending=OWNER_CHECKS.get(id);
        if (pending!=null) {
            pending.add(check);
            return false;
        }
        String key="owner:"+id;
        Long retry=RETRY.get(key);
        if (retry!=null && retry>SystemClock.elapsedRealtime()) return false;
        pending=new ArrayList<>();
        pending.add(check);
        OWNER_CHECKS.put(id,pending);
        return true;
    }

    static void finishOwnerCheck(String id) {
        List<Runnable> pending=OWNER_CHECKS.remove(id);
        if (pending==null) return;
        if (CardChannels.cached(id)==null) {
            RETRY.put("owner:"+id,SystemClock.elapsedRealtime()+30000);
            return;
        }
        for (Runnable check:pending) check.run();
    }

    // One callback per active portrait or TV row. Never poll a saturated pool.
    private static final Set<Runnable> DEFERRED=new LinkedHashSet<>();
    static void cancelPrefetch(Runnable task){DEFERRED.remove(task);}
    static boolean reserveOrWait(Runnable task){
        if(spareSlot())return true;
        DEFERRED.add(task);
        return false;
    }
    private static boolean spareSlot(){
        return canPrefetch(WAITING.size()+OWNER_CHECKS.size(),!QUEUED.isEmpty());
    }

    static boolean canPrefetch(int busy,boolean visibleWaiting){
        return !visibleWaiting && busy<MAX_LOOKUPS-1;
    }

    // TV has no attached views for the next row. Join the same per-owner
    // lookup as visible tiles and keep at least one worker available.
    static boolean prefetch(Context context,Video video,int size,Runnable resume){
        if(TextUtils.isEmpty(video.videoId))return true;
        String owner=TextUtils.isEmpty(video.channelId)?CardChannels.cached(video.videoId):video.channelId;
        String key=TextUtils.isEmpty(owner)?"v:"+video.videoId:"c:"+owner;
        String url=candidate(key,video.authorImageUrl);
        if(url!=null){warm(context,url,size);return true;}
        Long retry=RETRY.get(key);
        if((retry!=null && retry>SystemClock.elapsedRealtime()) || WAITING.containsKey(key))return true;
        if(!reserveOrWait(resume))return false;
        WAITING.put(key,new ArrayList<>());
        fetch(key,video.videoId,owner,context.getApplicationContext(),size);
        return true;
    }

    private static void warm(Context context,String url,int size){
        Glide.with(context.getApplicationContext()).load(url.startsWith("//")?"https:"+url:url)
                .circleCrop().priority(com.bumptech.glide.Priority.LOW).preload(size,size);
    }

    private void request(){request(false);}
    private void request(boolean speculative){
        if(loaded || (windowed && !active))return;
        String known=candidate();
        if(!isShown() || (!speculative && (!windowed || known==null) && !getGlobalVisibleRect(visible))){
            awaitVisibility();
            return;
        }
        if(known!=null){
            checkOwner();
            if(isAttachedToWindow() && (!windowed || active))load(known);
            return;
        }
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
        if(WAITING.size()>=MAX_LOOKUPS){QUEUED.add(this);return;}
        waiting=new ArrayList<>();
        waiting.add(new WeakReference<>(this));
        WAITING.put(key,waiting);
        fetch(key,videoId,channelId,null,0);
    }
    private static void drainQueue(){
        while(WAITING.size()<MAX_LOOKUPS && !QUEUED.isEmpty()){
            ChannelPicture next=QUEUED.iterator().next();
            QUEUED.remove(next);
            if(next.isAttachedToWindow())next.request();
        }
        while(!DEFERRED.isEmpty() && spareSlot()){
            Runnable next=DEFERRED.iterator().next();
            DEFERRED.remove(next);
            next.run();
        }
    }
    private static void fetch(String key,String id,String channel,Context prefetchContext,int size){
        WORK.execute(()->{
            long start=SystemClock.elapsedRealtime();
            String url=null;
            try{url=YouTubeMediaItemService.cardAvatar(id,channel);}
            catch(RuntimeException ignored){ /* Initial remains visible when offline. */ }
            if(android.util.Log.isLoggable("YTArtwork",android.util.Log.DEBUG))
                android.util.Log.d("YTArtwork","lookup "+(SystemClock.elapsedRealtime()-start)+"ms");
            final String result=url;
            MAIN.post(()->{
                List<WeakReference<ChannelPicture>> views=WAITING.remove(key);
                boolean found=usable(result);
                if(found){
                    CACHE.put(key,result);
                    RETRY.remove(key);
                    // A video-only card may have resolved its uploader during this lookup.
                    String owner=TextUtils.isEmpty(channel)?CardChannels.cached(id):null;
                    if(owner!=null)CACHE.put("c:"+owner,result);
                }
                if(found && prefetchContext!=null && views.isEmpty())warm(prefetchContext,result,size);
                long cooldown=!found && views.isEmpty()?retryDelay(0):0;
                for(WeakReference<ChannelPicture> ref:views){
                    ChannelPicture tile=ref.get();
                    if(tile!=null && !tile.loaded && tile.isAttachedToWindow() && key.equals(tile.key)){
                        tile.checkOwner();
                        String current=tile.candidate();
                        if(current!=null)tile.retry(0);
                        else {
                            long delay=retryDelay(tile.attempts++);
                            cooldown=Math.max(cooldown,delay);
                            tile.retry(delay+50);
                        }
                    }
                }
                if(cooldown>0)RETRY.put(key,SystemClock.elapsedRealtime()+cooldown);
                drainQueue();
            });
        });
    }
    private void load(String url){
        hasRequest=true;
        String bound=key;
        com.bumptech.glide.RequestBuilder<Drawable> request=Glide.with(getContext().getApplicationContext())
                .load(url.startsWith("//")?"https:"+url:url).circleCrop();
        if(com.liskovsoft.smartyoutubetv2.common.utils.YourTubeMotion.enabled(this))
            request=request.transition(com.bumptech.glide.load.resource.drawable.DrawableTransitionOptions.withCrossFade(145));
        request.listener(new RequestListener<Drawable>(){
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
                        stopObserving();
                        attempts=0;
                        removeCallbacks(lookup);
                        BAD_URL.remove(url);
                        VERIFIED.put(bound,url);
                        RETRY.remove(bound);
                    }
                    return false;
                }
            });
        CardArtwork.timed(request,"logo").into(image);
    }
    @Override protected void onDetachedFromWindow(){
        cancelPending();
        if(!loaded || windowed)clearImage();
        super.onDetachedFromWindow();
    }
}
