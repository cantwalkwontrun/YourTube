package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Activity;
import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioManager;
import android.provider.Settings;
import android.view.*;
import android.widget.FrameLayout;
import android.widget.TextView;

import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.PlaybackPresenter;
import com.liskovsoft.smartyoutubetv2.common.app.views.PlaybackView;
import com.liskovsoft.smartyoutubetv2.common.prefs.AppPrefs;
import com.liskovsoft.smartyoutubetv2.common.utils.YourTubeDialog;

/** Full-screen gestures only see touches outside interactive player controls. */
final class PhoneGestures {
    static final int HOLD_INTERVAL_MS=480;
    static int interval(Context host){
        String jump=AppPrefs.instance(host).getProfileData("mobile.v1.jump");
        return jump!=null && jump.matches("5|10|15|20|30|60")?Integer.parseInt(jump):10;
    }
    private static final String[] KEYS={"NoBrightness","NoVolume","Swap","NoHold","NoRepeat"};
    private static final String PREFIX="mobile.v1.gesture";
    private static boolean flag(Context c,String key){
        return "1".equals(AppPrefs.instance(c).getProfileData(PREFIX+key));
    }
    static void reset(Context c){
        for(String key:KEYS)AppPrefs.instance(c).setProfileData(PREFIX+key,"0");
    }
    static void open(Activity host,Runnable changed){
        show(host,changed,0);
    }
    private static String state(boolean value){return value?"   ·   On":"   ·   Off";}
    private static void show(Activity host,Runnable changed,int focus){
        if(host.isFinishing() || host.isDestroyed())return;
        AppPrefs prefs=AppPrefs.instance(host);
        String scope=prefs.activeScope();
        boolean swap=flag(host,"Swap");
        String[] rows={
            "Brightness on the "+(swap?"right":"left")+state(!flag(host,"NoBrightness")),
            "Volume on the "+(swap?"left":"right")+state(!flag(host,"NoVolume")),
            "Swap swipe controls"+state(swap),
            "Hold to seek"+state(!flag(host,"NoHold")),
            "Keep tapping to seek further"+state(!flag(host,"NoRepeat")),
            "Reset full screen gestures"
        };
        new YourTubeDialog.Builder(host).setTitle("Full screen gestures")
            .setMessage("Swipe up or down to change screen brightness or media volume. Hold left to rewind or right to fast-forward. Each tap after a double tap adds another seek interval.")
            .setInitialFocus(focus).setItems(rows,(dialog,index)->{
                if(!scope.equals(prefs.activeScope()))return;
                if(index==KEYS.length)reset(host);
                else prefs.setProfileData(PREFIX+KEYS[index],flag(host,KEYS[index])?"0":"1");
                show(host,changed,index);
            }).setNegativeButton("Done",(dialog,index)->changed.run()).setBackAction(changed).show();
    }
    interface Active {boolean enabled();}
    private final Activity host;
    private final PhonePlayerOverlay surface;
    private final PlaybackPresenter presenter;
    private final Active active;
    private final AudioManager audio;
    private final TextView indicator;
    private final int slop;
    private float x,y,initialLight,originalLight;
    private boolean pressed,dragging,holding,lightChanged,volume,swipe,discard;
    private int initialVolume,maxVolume,side,lastSide,step;
    private long previousTap=-1,origin,target;
    private String id;
    private PlaybackView player;
    private final Runnable hide=()->hideHud();
    private final Runnable single=()->click();
    private final Runnable hold=()->repeat();
    PhoneGestures(Activity activity,PhonePlayerOverlay view,PlaybackPresenter playback,Active enabled){
        host=activity;surface=view;presenter=playback;active=enabled;
        audio=(AudioManager)activity.getApplicationContext().getSystemService(Context.AUDIO_SERVICE);
        slop=ViewConfiguration.get(host).getScaledTouchSlop();
        indicator=new TextView(host);
        indicator.setTextSize(16);indicator.setTextColor(0xffffffff);
        indicator.setPadding(dp(16),dp(9),dp(16),dp(9));
        GradientDrawable bg=new GradientDrawable();bg.setColor(0xd5191a20);bg.setCornerRadius(dp(22));
        indicator.setBackground(bg);indicator.setVisibility(View.GONE);
        FrameLayout.LayoutParams lp=new FrameLayout.LayoutParams(-2,-2,Gravity.CENTER);
        surface.addView(indicator,lp);
        surface.addOnLayoutChangeListener((v,l,t,r,b,pl,pt,pr,pb)->{if(!active.enabled())resetSession();});
        surface.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener(){
            @Override public void onViewAttachedToWindow(View v){}
            @Override public void onViewDetachedFromWindow(View v){resetSession();}
        });
    }
    private int dp(int v){return Math.round(v*host.getResources().getDisplayMetrics().density);}
    private void hideHud(){indicator.setVisibility(View.GONE);}
    private void hud(String text){
        indicator.setText(text);indicator.setVisibility(View.VISIBLE);
        surface.removeCallbacks(hide);surface.postDelayed(hide,800);
    }
    private void click(){
        if(same() && !pressed && !discard)surface.performClick();
    }
    private void resetSession(){
        pressed=false;previousTap=-1;
        surface.removeCallbacks(hold);surface.removeCallbacks(single);surface.removeCallbacks(hide);
        hideHud();
        if(lightChanged){
            WindowManager.LayoutParams params=host.getWindow().getAttributes();
            params.screenBrightness=originalLight;host.getWindow().setAttributes(params);lightChanged=false;
        }
    }
    static long seek(long from,int side,int seconds,long duration){
        return Math.max(0,Math.min(duration,from+side*1000L*seconds));
    }
    static float level(float start,float delta,float floor){
        return Math.min(1f,Math.max(floor,start+delta*1.35f));
    }
    static boolean continues(long last,long now,int before,int side){
        return last>=0 && now>=last && now-last<=ViewConfiguration.getDoubleTapTimeout() && before==side;
    }
    private boolean same(){
        Video video=presenter.getVideo();
        return active.enabled() && surface.isShown() && surface.hasWindowFocus() &&
            player==presenter.getPlayer() && android.text.TextUtils.equals(id,video==null?null:video.videoId);
    }
    private boolean seekable(){
        return same() && player!=null && id!=null && !presenter.getVideo().isLive && player.getDurationMs()>0;
    }
    private void move(int seconds){
        long next=seek(target,side,seconds,player.getDurationMs());
        if(next==target)return;
        player.setPositionMs(next);
        target=next;
        hideHud();
        surface.showSeek(target-origin);
    }
    private void repeat(){
        if(!pressed || discard || !seekable())return;
        holding=true;previousTap=-1;
        move(step);
        if(side<0?target>0:target<player.getDurationMs())surface.postDelayed(hold,HOLD_INTERVAL_MS);
    }
    private void begin(MotionEvent e){
        pressed=true;dragging=holding=discard=false;
        x=e.getX();y=e.getY();side=x<surface.getWidth()*.5f?-1:1;
        Video video=presenter.getVideo();
        String current=video==null?null:video.videoId;
        if(player!=presenter.getPlayer() || current==null || !current.equals(id))previousTap=-1;
        player=presenter.getPlayer();id=current;
        if(!continues(previousTap,e.getEventTime(),lastSide,side)){
            previousTap=-1;target=origin=player==null?0:player.getPositionMs();
        }
        step=interval(host);
        volume=(side>0)!=flag(host,"Swap");
        swipe=!flag(host,volume?"NoVolume":"NoBrightness");
        if(!flag(host,"NoHold"))surface.postDelayed(hold,ViewConfiguration.getLongPressTimeout());
    }
    private void adjust(float delta){
        try{
            if(volume){
                if(audio==null || audio.isVolumeFixed()){hud("Volume fixed");return;}
                if(!dragging){
                    maxVolume=audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
                    initialVolume=audio.getStreamVolume(AudioManager.STREAM_MUSIC);
                }
                if(maxVolume<=0)return;
                int value=Math.round(maxVolume*level(initialVolume/(float)maxVolume,delta,0));
                if(value!=audio.getStreamVolume(AudioManager.STREAM_MUSIC))
                    audio.setStreamVolume(AudioManager.STREAM_MUSIC,value,0);
                hud("Volume  "+Math.round(audio.getStreamVolume(AudioManager.STREAM_MUSIC)*100f/maxVolume)+"%");
            }else{
                WindowManager.LayoutParams params=host.getWindow().getAttributes();
                if(!dragging){
                    if(!lightChanged)originalLight=params.screenBrightness;
                    initialLight=params.screenBrightness<0?Settings.System.getInt(host.getContentResolver(),
                        Settings.System.SCREEN_BRIGHTNESS,128)/255f:params.screenBrightness;
                }
                params.screenBrightness=level(initialLight,delta,.04f);
                host.getWindow().setAttributes(params);lightChanged=true;
                hud("Brightness  "+Math.round(params.screenBrightness*100)+"%");
            }
        }catch(SecurityException denied){hud("Control unavailable");}
    }
    boolean handle(MotionEvent event){
        if(!active.enabled())return false;
        int action=event.getActionMasked();
        if(action==MotionEvent.ACTION_DOWN){
            surface.removeCallbacks(single);surface.removeCallbacks(hold);begin(event);return true;
        }
        if(!pressed)return true;
        if(action==MotionEvent.ACTION_CANCEL || event.getPointerCount()>1 || !same()){
            pressed=false;previousTap=-1;surface.removeCallbacks(hold);return true;
        }
        // A quick swipe can first cross touch slop on release.
        if((action==MotionEvent.ACTION_MOVE || action==MotionEvent.ACTION_UP) && !holding && !discard){
            float dx=Math.abs(event.getX()-x),dy=y-event.getY();
            if(dragging || Math.max(dx,Math.abs(dy))>slop){
                previousTap=-1;surface.removeCallbacks(hold);
                if(!dragging && (!swipe || Math.abs(dy)<dx*1.25f))discard=true;
                else{
                    adjust(dy/Math.max(1,surface.getHeight()));
                    dragging=true;
                }
            }
        }
        if(action==MotionEvent.ACTION_UP){
            pressed=false;surface.removeCallbacks(hold);
            if(discard || dragging || holding)return true;
            if(!seekable() || "1".equals(AppPrefs.instance(host).getProfileData("mobile.v1.noTap"))){
                previousTap=-1;click();return true;
            }
            boolean repeated=previousTap>=0;
            lastSide=side;previousTap=event.getEventTime();
            if(repeated){
                move(step);
                if(flag(host,"NoRepeat"))previousTap=-1;
            }else surface.postDelayed(single,ViewConfiguration.getDoubleTapTimeout());
        }
        return true;
    }
}
