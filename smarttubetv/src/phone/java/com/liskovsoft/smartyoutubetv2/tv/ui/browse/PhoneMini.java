package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.view.*;
import android.widget.*;
import com.google.android.exoplayer2.Format;
import com.google.android.exoplayer2.SimpleExoPlayer;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.utils.YourTubeMotion;
import com.liskovsoft.smartyoutubetv2.tv.R;
import com.liskovsoft.smartyoutubetv2.tv.ui.playback.PlaybackFragment;

/** Floating output of the existing player. Never create a second decoder or playlist. */
// Created only in code with required runtime dependencies. No XML inflation.
@android.annotation.SuppressLint("ViewConstructor")
final class PhoneMini extends FrameLayout {
    private final FrameLayout panel,overlay;
    private boolean revealed,lastPlaying;
    private final TextureView picture;
    private final LinearLayout controls;
    private final ImageView close,toggle,full;
    private final View progress;
    private final Runnable expand;
    private SimpleExoPlayer engine;
    private PlaybackFragment active;
    private boolean left,top,pip,drag,secondTap;
    private long lastTap=-1;
    private float tapX,tapY;
    private float downX,downY,originX,originY;
    private int insetTop,insetBottom;
    private float snapX=Float.NaN,snapY=Float.NaN;
    private final Runnable fade=()->{
        if(active!=null && active.getPlayWhenReady() && !drag && !pip)reveal(false);
    };

    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    // touch() invokes performClick for taps.
    @android.annotation.SuppressLint("ClickableViewAccessibility")
    PhoneMini(Context context,Runnable expand){
        super(context);
        this.expand=expand;
        setVisibility(GONE);
        panel=new FrameLayout(context){
            @Override public boolean onInterceptTouchEvent(MotionEvent event){
                if(pip)return false;
                if(event.getActionMasked()==MotionEvent.ACTION_DOWN){
                    begin(event);
                    secondTap=lastTap>=0 && event.getEventTime()-lastTap<=ViewConfiguration.getDoubleTapTimeout()
                            && Math.hypot(downX-tapX,downY-tapY)<=ViewConfiguration.get(context).getScaledDoubleTapSlop();
                    lastTap=-1;
                    // The first tap may have revealed a control beneath the second.
                    if(secondTap)return true;
                    if(!revealed && (event.getX()<full.getLeft() || event.getX()>=full.getRight()
                            || event.getY()>=full.getBottom()))return true;
                }
                if(event.getActionMasked()==MotionEvent.ACTION_MOVE && moved(event)){
                    claimDrag();
                    return true;
                }
                return false;
            }
        };
        GradientDrawable bg=new GradientDrawable();
        bg.setColor(0xff101014);bg.setCornerRadius(dp(12));
        panel.setBackground(bg);panel.setClipToOutline(true);panel.setElevation(dp(9));
        addView(panel,new LayoutParams(-2,-2));
        picture=new TextureView(context);
        panel.addView(picture,new LayoutParams(-1,-1,Gravity.TOP));
        overlay=new FrameLayout(context);
        GradientDrawable scrim=new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
            new int[]{0xe6000000,0x88000000,0x29000000,0x88000000,0xf0000000});
        overlay.setBackground(scrim);
        panel.addView(overlay,new LayoutParams(-1,-1));
        controls=new LinearLayout(context);
        controls.setGravity(Gravity.CENTER);
        overlay.addView(controls,new LayoutParams(-1,dp(48),Gravity.BOTTOM));
        skip(false);
        toggle=button(R.drawable.yt_play,"Play",()->{
            if(active!=null){active.togglePlaybackFromUser();updateControls();reveal(true);}
        });
        controls.addView(toggle,dp(48),dp(46));
        skip(true);
        progress=new View(context);progress.setBackgroundColor(PhoneTimeline.RED);progress.setPivotX(0);
        LayoutParams bar=new LayoutParams(-1,dp(2),Gravity.BOTTOM);
        panel.addView(progress,bar);
        close=button(R.drawable.phone_mini_close,"Close player",this::stop);
        overlay.addView(close,new LayoutParams(dp(44),dp(44),Gravity.TOP|Gravity.END));
        full=button(R.drawable.phone_mini_expand,"Expand player",expand);
        full.setBackgroundColor(0x66000000);
        panel.addView(full,new LayoutParams(dp(48),dp(48),Gravity.TOP|Gravity.START));
        panel.setOnClickListener(v->reveal(!revealed || active!=null && !active.getPlayWhenReady()));
        panel.setOnTouchListener(this::touch);
    }
    private void reveal(boolean show){
        removeCallbacks(fade);
        if(pip)return;
        revealed=show;
        overlay.animate().cancel();
        if(show)overlay.setVisibility(VISIBLE);
        if(YourTubeMotion.enabled(overlay)){
            overlay.animate().alpha(show?1:0).setDuration(show?130:220).withEndAction(()->{
                if(!revealed)overlay.setVisibility(INVISIBLE);
            }).start();
        }else{
            overlay.setAlpha(show?1:0);
            overlay.setVisibility(show?VISIBLE:INVISIBLE);
        }
        android.view.accessibility.AccessibilityManager accessibility=(android.view.accessibility.AccessibilityManager)
                getContext().getSystemService(Context.ACCESSIBILITY_SERVICE);
        if(show && active!=null && active.getPlayWhenReady() && !accessibility.isTouchExplorationEnabled())
            postDelayed(fade,3000);
    }
    private void begin(MotionEvent event){
        downX=event.getRawX();downY=event.getRawY();drag=false;
    }
    private void claimDrag(){
        panel.animate().cancel();
        originX=panel.getX();originY=panel.getY();
        drag=true;
    }
    private boolean moved(MotionEvent event){
        return Math.hypot(event.getRawX()-downX,event.getRawY()-downY)>ViewConfiguration.get(getContext()).getScaledTouchSlop();
    }
    private ImageView button(int id,String label,Runnable click){
        ImageView b=new ImageView(getContext());
        b.setImageResource(id);b.setColorFilter(Color.WHITE);b.setContentDescription(label);
        b.setPadding(dp(9),dp(9),dp(9),dp(9));
        PhoneMotion.responsive(b);
        b.setOnClickListener(v->click.run());
        return b;
    }
    private void skip(boolean forward){
        TextView b=new TextView(getContext());
        b.setText(String.format(java.util.Locale.getDefault(),"%d",10));b.setTextSize(11);b.setTypeface(Typeface.DEFAULT_BOLD);b.setTextColor(Color.WHITE);
        b.setGravity(Gravity.CENTER);b.setPadding(0,dp(4),0,0);
        b.setBackgroundResource(forward?R.drawable.phone_mini_forward:R.drawable.phone_mini_rewind);
        b.setContentDescription(forward?"Forward 10 seconds":"Back 10 seconds");
        PhoneMotion.responsive(b);
        b.setOnClickListener(v->{
            if(active==null || active.getDurationMs()<=0)return;
            active.setPositionMs(Math.max(0,Math.min(active.getDurationMs(),
                active.getPositionMs()+(forward?10000:-10000))));
            updateControls();reveal(true);
        });
        controls.addView(b,dp(46),dp(46));
    }
    private boolean touch(View view,MotionEvent e){
        if(pip)return false;
        float x=e.getRawX(),y=e.getRawY();
        switch(e.getActionMasked()){
            case MotionEvent.ACTION_DOWN:
                begin(e);break;
            case MotionEvent.ACTION_MOVE:
                if(!drag && moved(e))claimDrag();
                if(drag){
                    view.setX(Math.max(0,Math.min(getWidth()-view.getWidth(),originX+x-downX)));
                    view.setY(Math.max(insetTop,Math.min(getHeight()-insetBottom-view.getHeight(),originY+y-downY)));
                }break;
            case MotionEvent.ACTION_UP:
                if(!drag){
                    if(e.getEventTime()-e.getDownTime()<ViewConfiguration.getLongPressTimeout()){
                        if(secondTap){secondTap=false;expand.run();return true;}
                        lastTap=e.getEventTime();
                        tapX=x;tapY=y;
                    }
                    view.performClick();
                    return true;
                }
                left=view.getX()+view.getWidth()/2f<getWidth()/2f;
                top=view.getY()+view.getHeight()/2f<getHeight()/2f;
                drag=false;snap(true);if(revealed)reveal(true);break;
            case MotionEvent.ACTION_CANCEL:drag=false;snap(true);break;
        }
        return true;
    }
    private void snap(boolean animate){
        float x=pip?0:left?dp(8):getWidth()-panel.getWidth()-dp(8);
        float y=pip?0:verticalPosition(getHeight(),panel.getHeight(),insetTop,insetBottom);
        // Layout passes from progress and metadata must not interrupt a corner snap.
        // Cache translations so a relayout in RTL still anchors to the physical corner.
        float tx=x-panel.getLeft(),ty=y-panel.getTop();
        if(!animate && tx==snapX && ty==snapY)return;
        snapX=tx;snapY=ty;
        panel.animate().cancel();
        if(animate && YourTubeMotion.enabled(this))panel.animate().translationX(tx).translationY(ty).setDuration(180).start();
        else {panel.setTranslationX(tx);panel.setTranslationY(ty);}
    }
    private int verticalPosition(int height,int video,int start,int end){
        int preferred=top?start+dp(8):height-end-video-dp(8);
        return Math.max(0,Math.min(preferred,height-video));
    }
    Rect destination(int width,int height,int start,int end){
        int card=Math.min(dp(270),Math.max(dp(166),Math.round(width*.535f)));
        int video=Math.min(height,Math.min(card*9/16,Math.max(dp(82),height-start-end-dp(16))));
        int x=left?dp(8):width-card-dp(8);
        int y=verticalPosition(height,video,start,end);
        return new Rect(x,y,x+card,y+video);
    }
    @Override protected void onMeasure(int w,int h){
        int width=MeasureSpec.getSize(w),height=MeasureSpec.getSize(h);
        Rect target=destination(width,height,insetTop,insetBottom);
        int card=pip?width:target.width();
        int video=pip?height:target.height();
        panel.getLayoutParams().width=card;
        panel.getLayoutParams().height=video;
        picture.getLayoutParams().height=video;
        // Keep the two rows separate even in a short split-screen window.
        int upper=Math.min(dp(48),video/2);
        full.getLayoutParams().height=upper;
        close.getLayoutParams().height=Math.min(dp(44),upper);
        controls.getLayoutParams().height=Math.min(dp(48),video-upper);
        super.onMeasure(w,h);
    }
    @Override protected void onLayout(boolean changed,int l,int t,int r,int b){
        super.onLayout(changed,l,t,r,b);
        if(!drag)snap(false);
        fit();
    }
    private void fit(){
        Format f=engine==null?null:engine.getVideoFormat();
        int w=picture.getWidth(),h=picture.getHeight();
        if(f==null || w<=0 || h<=0 || f.width<=0 || f.height<=0)return;
        float ratio=f.width*(f.pixelWidthHeightRatio>0?f.pixelWidthHeightRatio:1)/f.height;
        if(f.rotationDegrees==90 || f.rotationDegrees==270)ratio=1/ratio;
        Matrix matrix=new Matrix();
        matrix.setScale(Math.min(1,ratio*h/w),Math.min(1,w/(ratio*h)),w/2f,h/2f);
        picture.setTransform(matrix);
    }
    void sync(PlaybackFragment player,Video video,int start,int end){
        if(player==null || video==null || !player.isEngineBlocked() || !player.isEngineInitialized()){
            hide();return;
        }
        SimpleExoPlayer next=player.phoneEngine();
        if(next==null){hide();return;}
        if(insetTop!=start || insetBottom!=end){insetTop=start;insetBottom=end;requestLayout();}
        if(engine!=next || picture.getSurfaceTextureListener()==null){
            releaseOutput();
            active=player;engine=next;
            setVisibility(VISIBLE);
            engine.setVideoTextureView(picture);
            reveal(true);
            if(!pip)YourTubeMotion.enter(overlay,0);
            fit();
        }
        String label="Player controls for "+video.getTitle();
        if(!label.contentEquals(panel.getContentDescription()==null?"":panel.getContentDescription()))panel.setContentDescription(label);
        updateControls();
    }
    private void updateControls(){
        if(active==null)return;
        boolean playing=active.getPlayWhenReady();
        if(lastPlaying!=playing){lastPlaying=playing;reveal(true);}
        String name=playing?"Pause":"Play";
        if(!name.contentEquals(toggle.getContentDescription())){
            toggle.setImageResource(playing?R.drawable.yt_pause:R.drawable.yt_play);
            toggle.setContentDescription(name);
        }
        long duration=active.getDurationMs();
        float fraction=duration>0?Math.max(0f,Math.min(1f,(float)active.getPositionMs()/duration)):0;
        if(playing && fraction>progress.getScaleX() && fraction-progress.getScaleX()<.04f && YourTubeMotion.enabled(this))
            progress.animate().scaleX(fraction).setDuration(460).start();
        else {progress.animate().cancel();progress.setScaleX(fraction);}
    }
    View pictureView(){return picture;}
    void pip(boolean enabled){
        // A system PiP transition can interrupt a drag before UP or CANCEL.
        lastTap=-1;
        secondTap=drag=false;
        panel.animate().cancel();
        snapX=snapY=Float.NaN;
        pip=enabled;
        removeCallbacks(fade);
        overlay.animate().cancel();
        overlay.setVisibility(enabled?GONE:VISIBLE);
        if(!enabled)reveal(true);
        progress.setVisibility(enabled?GONE:VISIBLE);
        full.setVisibility(enabled?GONE:VISIBLE);

        panel.setClipToOutline(!enabled);
        requestLayout();
    }
    void dismissPip(){
        PlaybackFragment old=active;
        hide();
        if(old!=null && old.isEngineInitialized()){
            old.setPlayWhenReady(false);
            old.onFinish();
        }
    }
    void stop(){
        PlaybackFragment old=active;
        hide();
        if(old!=null && old.isEngineInitialized()){old.setPlayWhenReady(false);old.finishReally();}
    }
    private void releaseOutput(){
        if(engine!=null && active!=null && active.phoneEngine()==engine)engine.clearVideoTextureView(picture);
        removeCallbacks(fade);
        engine=null;active=null;
    }
    void hide(){
        if(active==null && engine==null && getVisibility()==GONE)return;
        lastTap=-1;secondTap=drag=false;
        panel.animate().cancel();
        overlay.animate().cancel();
        progress.animate().cancel();
        snapX=snapY=Float.NaN;
        releaseOutput();
        setVisibility(GONE);
    }
    @Override protected void onDetachedFromWindow(){releaseOutput();super.onDetachedFromWindow();}
}
