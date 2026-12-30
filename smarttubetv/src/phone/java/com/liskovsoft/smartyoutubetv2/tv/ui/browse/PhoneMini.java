package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.view.*;
import android.widget.*;
import com.google.android.exoplayer2.Format;
import com.google.android.exoplayer2.SimpleExoPlayer;
import com.google.android.exoplayer2.video.VideoListener;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.SeekBarSegment;
import com.liskovsoft.smartyoutubetv2.common.utils.YourTubeMotion;
import com.liskovsoft.smartyoutubetv2.common.prefs.PlayerData;
import com.liskovsoft.smartyoutubetv2.tv.R;
import com.liskovsoft.smartyoutubetv2.tv.ui.playback.PlaybackFragment;
import java.util.Collections;
import java.util.List;

/** Floating output of the existing player. Never create a second decoder or playlist. */
// Created only in code with required runtime dependencies. No XML inflation.
@android.annotation.SuppressLint("ViewConstructor")
final class PhoneMini extends FrameLayout implements VideoListener {
    // Android can report PiP exit before onStop. Only a return to the foreground
    // distinguishes an expansion from a dismissal in that callback order.
    static final class MiniPipSession {
        private boolean pending;
        boolean isPending(){return pending;}
        void changed(boolean enabled){if(enabled)pending=true;}
        void resumed(){pending=false;}
        boolean stopped(){
            boolean dismiss=pending;
            pending=false;
            return dismiss;
        }
    }

    private final FrameLayout panel,overlay;
    private boolean revealed,lastPlaying;
    private final TextureView picture;
    private final Matrix transform=new Matrix();
    private float videoRatio, fittedRatio;
    private int fittedWidth,fittedHeight;
    private final LinearLayout controls;
    private final ImageView close,toggle,full;
    private final TextView rewind,forward;
    private int seekMs;
    private final View progress;
    private final PhoneTimeline timeline;
    private final ValueAnimator advance=new ValueAnimator();
    private boolean showMarkers;
    private List<SeekBarSegment> marks=Collections.emptyList();
    private long markerRevision;
    private final Runnable expand;
    private SimpleExoPlayer engine;
    private PlaybackFragment active;
    private boolean left,top,pip,drag,secondTap;
    private long lastTap=-1;
    private float tapX,tapY;
    private float downX,downY,originX,originY;
    private int insetTop,insetBottom,insetLeft,insetRight;
    void sideInsets(int start,int end){
        if(insetLeft==start && insetRight==end)return;
        insetLeft=start;
        insetRight=end;
        requestLayout();
    }
    private float snapX=Float.NaN,snapY=Float.NaN;
    private final Runnable fade=()->{
        if(active!=null && active.getPlayWhenReady() && !drag && !pip)reveal(false);
    };

    private int dp(int n){return PhoneUi.dp(getContext(),n);}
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
        panel.setTag(PhoneNotice.FLOATING_PLAYER);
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
        rewind=skip(false);
        toggle=button(R.drawable.yt_play,"Play",()->{
            if(active!=null){active.togglePlaybackFromUser();updateControls();reveal(true);}
        });
        controls.addView(toggle,dp(48),dp(46));
        forward=skip(true);
        updateSeekLabels();
        progress=new View(context);
        timeline=new PhoneTimeline(dp(2),()->marks);
        progress.setBackground(timeline);
        // Animate only the played portion. Markers stay anchored to the full track.
        advance.setDuration(460);
        advance.setInterpolator(null);
        advance.addUpdateListener(animation->timeline.setLevel((Integer)animation.getAnimatedValue()));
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
            overlay.animate().alpha(show?1:0).setDuration(PhoneMotion.controlsDuration(show)).withEndAction(()->{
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
    private void updateSeekLabels(){
        int ms=PlayerData.instance(getContext()).getSeekIncrementMs();
        if(seekMs==ms)return;
        seekMs=ms;
        String seconds=String.format(java.util.Locale.getDefault(),"%d",ms/1000);
        rewind.setText(seconds);
        forward.setText(seconds);
        String duration=seconds+(ms==1000?" second":" seconds");
        rewind.setContentDescription("Back "+duration);
        forward.setContentDescription("Forward "+duration);
    }
    private TextView skip(boolean forward){
        TextView b=new TextView(getContext());
        b.setTextSize(11);b.setTypeface(Typeface.DEFAULT_BOLD);b.setTextColor(Color.WHITE);
        b.setGravity(Gravity.CENTER);b.setPadding(0,dp(4),0,0);
        b.setBackgroundResource(forward?R.drawable.phone_mini_forward:R.drawable.phone_mini_rewind);
        PhoneMotion.responsive(b);
        b.setOnClickListener(v->{
            if(active==null || active.getDurationMs()<=0)return;
            updateSeekLabels();
            active.setPositionMs(Math.max(0,Math.min(active.getDurationMs(),
                active.getPositionMs()+(forward?seekMs:-seekMs))));
            updateControls();reveal(true);
        });
        controls.addView(b,dp(46),dp(46));
        return b;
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
                    view.setX(Math.max(insetLeft,Math.min(getWidth()-insetRight-view.getWidth(),originX+x-downX)));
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
                left=view.getX()+view.getWidth()/2f<(insetLeft+getWidth()-insetRight)/2f;
                top=view.getY()+view.getHeight()/2f<getHeight()/2f;
                drag=false;snap(true);if(revealed)reveal(true);break;
            case MotionEvent.ACTION_CANCEL:drag=false;snap(true);break;
        }
        return true;
    }
    private void snap(boolean animate){
        float x=pip?0:cornerX(getWidth(),panel.getWidth());
        float y=pip?0:verticalPosition(getHeight(),panel.getHeight(),insetTop,insetBottom);
        // Layout passes from progress and metadata must not interrupt a corner snap.
        // Cache translations so a relayout in RTL still anchors to the physical corner.
        float tx=x-panel.getLeft(),ty=y-panel.getTop();
        if(!animate && tx==snapX && ty==snapY)return;
        snapX=tx;snapY=ty;
        panel.animate().cancel();
        if(animate && YourTubeMotion.enabled(this))panel.animate().translationX(tx).translationY(ty)
                .setDuration(210).setInterpolator(YourTubeMotion.SETTLE).start();
        else {panel.setTranslationX(tx);panel.setTranslationY(ty);}
    }
    private int verticalPosition(int height,int video,int start,int end){
        int preferred=top?start+dp(8):height-end-video-dp(8);
        return Math.max(0,Math.min(preferred,height-video));
    }
    private int cornerX(int width,int card){
        int margin=Math.max(0,Math.min(dp(8),(width-insetLeft-insetRight-card)/2));
        return left?insetLeft+margin:width-insetRight-card-margin;
    }
    Rect destination(int width,int height,int start,int end){
        int available=Math.max(0,width-insetLeft-insetRight);
        int card=Math.min(available,Math.min(dp(270),Math.max(dp(166),Math.round(available*.535f))));
        int video=Math.min(height,Math.min(card*9/16,Math.max(dp(82),height-start-end-dp(16))));
        int x=cornerX(width,card);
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
    // Autoplay can change aspect ratio without changing the engine or the panel bounds.
    @Override public void onVideoSizeChanged(int width,int height,int rotation,float pixelRatio){
        if(width<=0 || height<=0)return;
        float ratio=width*(pixelRatio>0?pixelRatio:1)/height;
        videoRatio=rotation==90 || rotation==270?1/ratio:ratio;
        fit();
    }
    private void fit(){
        int w=picture.getWidth(),h=picture.getHeight();
        if(w<=0 || h<=0 || videoRatio<=0)return;
        if(w==fittedWidth && h==fittedHeight && videoRatio==fittedRatio)return;
        fittedWidth=w;
        fittedHeight=h;
        fittedRatio=videoRatio;
        transform.setScale(Math.min(1,videoRatio*h/w),Math.min(1,w/(videoRatio*h)),w/2f,h/2f);
        picture.setTransform(transform);
    }
    void sync(PlaybackFragment player,Video video,int start,int end,boolean showMarkers){
        if(player==null || video==null || !player.isEngineBlocked() || !player.isEngineInitialized()){
            hide();return;
        }
        SimpleExoPlayer next=player.phoneEngine();
        if(next==null){hide();return;}
        if(insetTop!=start || insetBottom!=end){insetTop=start;insetBottom=end;requestLayout();}
        this.showMarkers=showMarkers;
        if(active!=player || engine!=next || picture.getSurfaceTextureListener()==null){
            releaseOutput();
            active=player;engine=next;
            setVisibility(VISIBLE);
            engine.addVideoListener(this);
            Format f=engine.getVideoFormat();
            if(f!=null)onVideoSizeChanged(f.width,f.height,f.rotationDegrees,f.pixelWidthHeightRatio);
            engine.setVideoTextureView(picture);
            reveal(true);
            if(!pip)YourTubeMotion.enter(overlay,0);
        }
        String label="Player controls for "+video.getTitle();
        if(!label.contentEquals(panel.getContentDescription()==null?"":panel.getContentDescription()))panel.setContentDescription(label);
        updateControls();
    }
    private void updateControls(){
        if(active==null)return;
        updateSeekLabels();
        boolean playing=active.getPlayWhenReady();
        if(lastPlaying!=playing){lastPlaying=playing;reveal(true);}
        String name=playing?"Pause":"Play";
        if(!name.contentEquals(toggle.getContentDescription())){
            toggle.setImageResource(playing?R.drawable.yt_pause:R.drawable.yt_play);
            toggle.setContentDescription(name);
        }
        updateProgress(active,playing,showMarkers);
    }
    void updateProgress(PlaybackFragment player,boolean playing,boolean showMarkers){
        long duration=player.getDurationMs();
        boolean visible=showMarkers && duration>0;
        List<SeekBarSegment> source=visible?player.timelineMarks():Collections.emptyList();
        long revision=visible?player.timelineRevision():-1;
        // Markers can arrive or change while playback is paused at the same level.
        if(source!=marks || revision!=markerRevision){
            marks=source;
            markerRevision=revision;
            timeline.invalidateSelf();
        }
        long position=duration>0?Math.max(0,Math.min(duration,player.getPositionMs())):0;
        int level=duration>0?(int)(10000d*position/duration):0;
        advance.cancel();
        int current=timeline.getLevel();
        if(playing && !pip && level>current && level-current<400 && YourTubeMotion.enabled(this)){
            advance.setIntValues(current,level);
            advance.start();
        }else timeline.setLevel(level);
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
        if(engine!=null)engine.removeVideoListener(this);
        if(engine!=null && active!=null && active.phoneEngine()==engine)engine.clearVideoTextureView(picture);
        if(fittedRatio!=0){
            transform.reset();
            picture.setTransform(transform);
        }
        videoRatio=fittedRatio=0;
        advance.cancel();
        marks=Collections.emptyList();
        timeline.setLevel(0);
        removeCallbacks(fade);
        engine=null;active=null;
    }
    void hide(){
        if(active==null && engine==null && getVisibility()==GONE)return;
        lastTap=-1;secondTap=drag=false;
        panel.animate().cancel();
        overlay.animate().cancel();
        snapX=snapY=Float.NaN;
        releaseOutput();
        setVisibility(GONE);
    }
    @Override protected void onDetachedFromWindow(){releaseOutput();super.onDetachedFromWindow();}
}
