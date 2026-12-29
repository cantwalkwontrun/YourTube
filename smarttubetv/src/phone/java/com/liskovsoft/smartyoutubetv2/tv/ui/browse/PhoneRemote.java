package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Activity;
import android.app.Dialog;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.SystemClock;
import android.speech.RecognizerIntent;
import android.text.TextUtils;
import android.view.*;
import android.widget.*;
import com.liskovsoft.smartyoutubetv2.common.misc.MotherActivity;
import com.liskovsoft.smartyoutubetv2.common.utils.YourTubeDialog;
import com.liskovsoft.smartyoutubetv2.tv.R;
import java.util.List;
import org.json.JSONObject;
import static android.view.ViewGroup.LayoutParams.*;

/** One connected Cast card and its remote, bound to the TV that opened it. */
final class PhoneRemote extends Dialog {
    private static final int VOICE=726;
    private static final int WHITE=Color.WHITE, PANEL=0xff212121, RED=0xffff0033;
    private final Activity host;
    private final Object session;
    private final String name;
    private final LinearLayout body;
    private SeekBar level;
    private boolean gainScale;
    private boolean dragging,remote;
    private long syncAfter;
    private int layoutWidth,layoutHeight,gesture;
    private YourTubeDialog editor;
    private TextView heading;
    private View close,disconnect,playback,previous,backward,forward,next;
    private JSONObject renderedVideo,pressedVideo;
    private boolean reconnecting;

    PhoneRemote(Activity host,Object session,String name){
        super(host,android.R.style.Theme_Material_Dialog_NoActionBar);
        this.host=host;
        this.session=session;
        this.name=TextUtils.isEmpty(name)?"YourTube TV":name;
        NearbyLink.routeVolumeKeys(this);
        ScrollView scroll=new ScrollView(host);
        scroll.setBackground(shape(PANEL,24));
        scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        scroll.setClipToOutline(true);
        scroll.setVerticalScrollBarEnabled(false);
        body=line(true);
        body.setMotionEventSplittingEnabled(false);
        body.setPadding(dp(16),dp(12),dp(16),dp(10));
        scroll.addView(body,MATCH_PARENT,WRAP_CONTENT);
        setContentView(scroll);
        getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        getWindow().setDimAmount(.64f);
        connected();
    }

    private int dp(int n){return Math.round(n*host.getResources().getDisplayMetrics().density);}
    private GradientDrawable shape(int color,int radius){
        GradientDrawable g=new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(radius));
        return g;
    }
    private LinearLayout line(boolean vertical){
        LinearLayout l=new LinearLayout(host);
        l.setOrientation(vertical?LinearLayout.VERTICAL:LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER);
        l.setBaselineAligned(false);
        return l;
    }
    private TextView text(String value,int size){
        TextView t=new TextView(host);
        t.setText(value);t.setTextSize(size);t.setTextColor(WHITE);
        t.setGravity(Gravity.CENTER);
        return t;
    }
    private ImageView icon(int drawable,String label,Runnable action){
        return icon(drawable,label,action,null);
    }
    private ImageView icon(int drawable,String label,Runnable action,Drawable background){
        ImageView v=new ImageView(host);
        if(background!=null)v.setBackground(background);
        v.setImageResource(drawable);v.setColorFilter(WHITE);
        v.setContentDescription(label);
        v.setPadding(dp(12),dp(12),dp(12),dp(12));
        v.setOnClickListener(x->action.run());
        PhoneMotion.responsive(v);
        return v;
    }
    private TextView button(String label,int drawable,Runnable action){
        TextView t=text(label,14);
        if(drawable!=0){
            Drawable d=androidx.core.content.ContextCompat.getDrawable(host,drawable).mutate();
            d.setBounds(0,0,dp(23),dp(23));d.setTint(WHITE);
            t.setCompoundDrawablesRelative(null,d,null,null);
            t.setCompoundDrawablePadding(dp(6));
            t.setBackground(shape(0xff383838,16));
        }
        int inset=dp(drawable==0?10:4);
        t.setPadding(inset,dp(10),inset,dp(10));
        t.setMinHeight(dp(48));
        t.setMinWidth(dp(48));
        t.setOnClickListener(v->action.run());
        PhoneMotion.responsive(t);
        return t;
    }
    private void header(){
        LinearLayout bar=line(false);
        TextView title=heading=text(name,19);
        title.setGravity(Gravity.CENTER_VERTICAL|Gravity.START);
        title.setMaxLines(1);title.setEllipsize(TextUtils.TruncateAt.END);
        title.setPaddingRelative(dp(6),0,0,0);
        title.setMinHeight(dp(48));
        bar.addView(title,new LinearLayout.LayoutParams(0,WRAP_CONTENT,1));
        if(!remote)bar.addView(icon(R.drawable.yt_settings,"Manage TV",()->{
            if(current()){dismiss();NearbyLink.choose(host);}
        }),dp(48),dp(48));
        else{
            close=icon(R.drawable.yt_action_close,"Close",this::dismiss);
            bar.addView(close,dp(48),dp(48));
        }
        body.addView(bar,MATCH_PARENT,WRAP_CONTENT);
    }
    private void connected(){
        header();
        LinearLayout sound=line(false);
        ImageView volume=new ImageView(host);
        volume.setImageResource(R.drawable.yt_pref_volume);
        volume.setColorFilter(WHITE);
        sound.addView(volume,dp(25),dp(25));
        level=new SeekBar(host);
        level.setContentDescription("TV volume");
        level.setProgressTintList(ColorStateList.valueOf(WHITE));
        level.setThumbTintList(ColorStateList.valueOf(WHITE));
        level.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onStartTrackingTouch(SeekBar bar){dragging=true;}
            public void onStopTrackingTouch(SeekBar bar){if(dragging){dragging=false;volumeTo(bar);}}
            public void onProgressChanged(SeekBar bar,int value,boolean user){
                if(user && !dragging)volumeTo(bar);
            }
        });
        sound.addView(level,new LinearLayout.LayoutParams(0,dp(52),1));
        body.addView(sound,MATCH_PARENT,WRAP_CONTENT);
        syncVolume();
        LinearLayout actions=line(false);
        actions.setPadding(0,dp(8),0,0);
        boolean voice=FeedOptions.voiceAllowed(host);
        actions.addView(button(voice?"Voice search":"Search",voice?R.drawable.yt_pref_mic:R.drawable.phone_search,
                this::search),new LinearLayout.LayoutParams(0,MATCH_PARENT,1));
        LinearLayout.LayoutParams padParams=new LinearLayout.LayoutParams(0,MATCH_PARENT,1);
        padParams.setMarginStart(dp(12));
        actions.addView(button("Remote",R.drawable.phone_remote,this::pad),padParams);
        body.addView(actions,MATCH_PARENT,WRAP_CONTENT);
        // Measure both labels before assigning space so Disconnect never gets squeezed out.
        LinearLayout footer=new LinearLayout(host){
            @Override protected void onMeasure(int width,int height){
                int required=0;
                for(int i=0;i<getChildCount();i++){
                    View child=getChildAt(i);
                    child.measure(MeasureSpec.UNSPECIFIED,MeasureSpec.UNSPECIFIED);
                    required+=child.getMeasuredWidth();
                }
                boolean stack=required+dp(12)>MeasureSpec.getSize(width);
                setOrientation(stack?VERTICAL:HORIZONTAL);
                for(int i=0;i<getChildCount();i++){
                    LinearLayout.LayoutParams params=(LinearLayout.LayoutParams)getChildAt(i).getLayoutParams();
                    params.width=stack?MATCH_PARENT:WRAP_CONTENT;
                    params.setMarginStart(stack || i==0?0:dp(12));
                }
                super.onMeasure(width,height);
            }
        };
        footer.setBaselineAligned(false);
        footer.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);
        footer.setPadding(0,dp(8),0,0);
        close=button("Close",0,this::dismiss);
        disconnect=button("Disconnect",0,()->{
            if(sameSession()){NearbyLink.command("disconnect",null,0);dismiss();}
        });
        footer.addView(close);
        footer.addView(disconnect);
        body.addView(footer,MATCH_PARENT,WRAP_CONTENT);
    }
    private void syncVolume(){
        if(remote || dragging)return;
        JSONObject state=NearbyLink.state();
        boolean gain=state.optBoolean("volumeGain");
        if(gain==gainScale && SystemClock.uptimeMillis()<syncAfter)return;
        gainScale=gain;
        int max=state.optInt("volumeMax");
        ((View)level.getParent()).setVisibility(max>0?View.VISIBLE:View.GONE);
        if(max>0){
            level.setMax(max);
            level.setProgress(state.optInt("volumeLevel"));
        }
    }
    private void volumeTo(SeekBar bar){
        if(!current() || bar.getMax()<=0)return;
        syncAfter=SystemClock.uptimeMillis()+900;
        NearbyLink.remote(session,gainScale?"volumeGain":"volume",Math.round(1000f*bar.getProgress()/bar.getMax()),null);
    }
    private void pad(){
        if(!current())return;
        remote=true;
        gesture++;
        pressedVideo=null;
        disconnect=null;
        body.removeAllViews();
        header();
        int w=host.getResources().getConfiguration().screenWidthDp;
        int h=host.getResources().getConfiguration().screenHeightDp;
        boolean wide=h<490 && w>=490;
        // A short split-screen window must fit the 208dp button column, 32dp
        // body padding and 24dp dialog margins beside the entire direction ring.
        int diameter=dp(Math.max(184,Math.min(278,Math.min(w-(wide?264:78),h-(wide?132:316)))));
        // Make the entire ring usable, including the spaces between arrow icons.
        FrameLayout circle=new FrameLayout(host){
            private float dx,dy;
            @Override public boolean dispatchTouchEvent(MotionEvent event){
                int action=event.getActionMasked();
                if(action==MotionEvent.ACTION_DOWN || action==MotionEvent.ACTION_UP || action==MotionEvent.ACTION_CANCEL)
                    gesture++;
                if(action==MotionEvent.ACTION_DOWN){
                    float x=event.getX()-getWidth()/2f,y=event.getY()-getHeight()/2f;
                    int part=sector(x,y,getWidth()/2f);
                    if(part<0)return false;
                    View target=getChildAt(part);
                    dx=target.getLeft()+target.getWidth()/2f-event.getX();
                    dy=target.getTop()+target.getHeight()/2f-event.getY();
                }
                MotionEvent mapped=MotionEvent.obtain(event);
                mapped.offsetLocation(dx,dy);
                try{return super.dispatchTouchEvent(mapped);}
                finally{mapped.recycle();}
            }
        };
        // The offset belongs to the first finger. A second finger must not trigger another key.
        circle.setMotionEventSplittingEnabled(false);
        circle.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        circle.setBackground(shape(0xff393939,200));
        int edge=diameter/3;
        direction(circle,"up","Up",0,Gravity.TOP|Gravity.CENTER_HORIZONTAL,edge);
        direction(circle,"right","Right",90,Gravity.END|Gravity.CENTER_VERTICAL,edge);
        direction(circle,"down","Down",180,Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL,edge);
        direction(circle,"left","Left",270,Gravity.START|Gravity.CENTER_VERTICAL,edge);
        View select=new View(host);
        select.setBackground(shape(0xff626262,100));
        select.setContentDescription("Select");
        select.setOnClickListener(v->press("select"));
        PhoneMotion.responsive(select);
        circle.addView(select,new FrameLayout.LayoutParams(edge,edge,Gravity.CENTER));
        LinearLayout controls=line(!wide);
        controls.setMotionEventSplittingEnabled(false);
        controls.setPadding(0,dp(12),0,0);
        controls.addView(circle,diameter,diameter);
        LinearLayout bottom=line(true);
        bottom.setMotionEventSplittingEnabled(false);
        playbackKeys(bottom);
        FrameLayout buttons=new FrameLayout(host);
        ImageView back=icon(R.drawable.phone_settings_back,"Back on TV",()->press("back"),shape(0xff393939,40));
        boolean voice=FeedOptions.voiceAllowed(host);
        ImageView mic=icon(voice?R.drawable.yt_pref_mic:R.drawable.phone_search,voice?"Voice search":"Search",this::search,shape(RED,50));
        mic.setPadding(dp(17),dp(17),dp(17),dp(17));
        buttons.addView(back,new FrameLayout.LayoutParams(dp(48),dp(48),Gravity.START|Gravity.CENTER_VERTICAL));
        buttons.addView(mic,new FrameLayout.LayoutParams(dp(68),dp(68),Gravity.CENTER));
        if(voice){
            ImageView keyboard=icon(R.drawable.phone_search,"Type search on TV",()->{
                if(current())typeSearch();
            },shape(0xff393939,40));
            buttons.addView(keyboard,new FrameLayout.LayoutParams(dp(48),dp(48),Gravity.END|Gravity.CENTER_VERTICAL));
        }
        bottom.setPadding(wide?dp(16):0,wide?0:dp(18),0,0);
        bottom.addView(buttons,wide?dp(192):Math.max(dp(192),diameter),dp(76));
        bottom.addView(text(voice?"Tap mic to speak":"Search on TV",14),MATCH_PARENT,dp(36));
        controls.addView(bottom);
        body.addView(controls,MATCH_PARENT,WRAP_CONTENT);
        resize();
    }
    private void playbackKeys(LinearLayout bottom){
        LinearLayout keys=new LinearLayout(host){
            @Override public boolean dispatchKeyEvent(KeyEvent event){
                int code=event.getKeyCode();
                if(code!=KeyEvent.KEYCODE_DPAD_CENTER && code!=KeyEvent.KEYCODE_ENTER &&
                        code!=KeyEvent.KEYCODE_NUMPAD_ENTER && code!=KeyEvent.KEYCODE_SPACE)
                    return super.dispatchKeyEvent(event);
                if(event.getAction()==KeyEvent.ACTION_DOWN && event.getRepeatCount()==0){
                    gesture++;
                    pressedVideo=renderedVideo;
                }
                boolean handled=super.dispatchKeyEvent(event);
                if(event.getAction()==KeyEvent.ACTION_UP){gesture++;pressedVideo=null;}
                return handled;
            }
            @Override public boolean dispatchTouchEvent(MotionEvent event){
                int action=event.getActionMasked();
                if(action==MotionEvent.ACTION_DOWN){
                    gesture++;
                    pressedVideo=renderedVideo;
                }
                if(action==MotionEvent.ACTION_POINTER_DOWN){
                    // Cancel the whole press. Neither finger may inherit an active hold.
                    gesture++;
                    MotionEvent cancel=MotionEvent.obtain(event);
                    cancel.setAction(MotionEvent.ACTION_CANCEL);
                    try{super.dispatchTouchEvent(cancel);}finally{cancel.recycle();}
                    pressedVideo=null;
                    return true;
                }
                if(action==MotionEvent.ACTION_UP || action==MotionEvent.ACTION_CANCEL)gesture++;
                boolean handled=super.dispatchTouchEvent(event);
                if(action==MotionEvent.ACTION_UP || action==MotionEvent.ACTION_CANCEL || !handled){
                    // Android can post performClick after UP. Retain the original occurrence until then.
                    int ended=gesture;
                    post(()->{if(gesture==ended)pressedVideo=null;});
                }
                return handled;
            }
        };
        keys.setGravity(Gravity.CENTER);
        keys.setMotionEventSplittingEnabled(false);
        keys.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        previous=icon(R.drawable.yt_previous,"Previous video",()->{
            JSONObject state=playbackTarget();
            if(state!=null)NearbyLink.openPrevious(state);
        });
        next=icon(R.drawable.yt_next,"Next video",()->{
            JSONObject state=playbackTarget();
            if(state!=null && PhoneCastBar.canSkip(state))NearbyLink.remotePlayback(state,"next",0);
        });
        backward=skip(false);
        forward=skip(true);
        for(View key:new View[]{previous,backward,forward,next})keys.addView(key,dp(48),dp(48));
        bottom.addView(keys,MATCH_PARENT,dp(56));
        playback=keys;
        syncPlayback();
    }
    private JSONObject playbackTarget(){
        if(!current())return null;
        JSONObject state=NearbyLink.state();
        JSONObject target=pressedVideo!=null?pressedVideo:renderedVideo;
        return target!=null && NearbyQueue.sameOccurrence(target,state)?state:null;
    }
    private void syncPlayback(){
        if(playback==null)return;
        JSONObject state=NearbyLink.state();
        renderedVideo=state;
        boolean active=state.optJSONObject("current")!=null;
        playback.setVisibility(active?View.VISIBLE:View.GONE);
        boolean seekable=active && state.optLong("duration")>0 && state.optLong("position",-1)>=0;
        enableKey(backward,seekable);
        enableKey(forward,seekable);
        enableKey(previous,active && NearbyLink.previousRow(state)!=null);
        enableKey(next,active && PhoneCastBar.canSkip(state));
    }
    private void enableKey(View key,boolean ready){
        key.setEnabled(ready);
        key.setAlpha(ready?1f:.38f);
    }
    private View skip(boolean ahead){
        TextView key=text("10",12);
        key.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        key.setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP,12);
        key.setPadding(0,dp(4),0,0);
        key.setBackgroundResource(ahead?R.drawable.phone_mini_forward:R.drawable.phone_mini_rewind);
        key.setContentDescription(ahead?"Forward 10 seconds":"Back 10 seconds");
        long delta=ahead?10000L:-10000L;
        key.setOnClickListener(v->jump(playbackTarget(),delta,false));
        key.setOnLongClickListener(v->{
            JSONObject start=playbackTarget();
            int held=++gesture;
            if(jump(start,delta,true))v.postDelayed(new Runnable(){
                @Override public void run(){
                    if(held!=gesture || !v.isPressed() || !v.isEnabled() || !v.isShown() || !v.hasWindowFocus())return;
                    if(jump(start,delta,true))v.postDelayed(this,PhoneGestures.HOLD_INTERVAL_MS);
                }
            },PhoneGestures.HOLD_INTERVAL_MS);
            return true;
        });
        PhoneMotion.responsive(key);
        return key;
    }
    private boolean jump(JSONObject start,long delta,boolean held){
        if(start==null || !current())return false;
        JSONObject state=NearbyLink.state();
        long duration=state.optLong("duration");
        if(!NearbyQueue.sameOccurrence(start,state) || duration<=0 || state.optLong("position",-1)<0)return false;
        if(held && NearbyLink.isLive(state))return false;
        // Repeated holds wait for acknowledgement. Deliberate rapid taps accumulate.
        if(held && NearbyLink.pendingChanges())return true;
        long from=NearbyLink.seekOrigin(state);
        long target=Math.max(0,Math.min(duration,from+delta));
        return target!=from && NearbyLink.remotePlayback(state,"seek",target) && target>0 && target<duration;
    }
    static int sector(float x,float y,float radius){
        double distance=Math.hypot(x,y);
        if(distance>radius)return -1;
        if(distance<=radius/3)return 4;
        if(Math.abs(x)>Math.abs(y))return x>0?1:3;
        return y>0?2:0;
    }

    private void direction(FrameLayout pad,String key,String label,int angle,int gravity,int edge){
        ImageView arrow=icon(R.drawable.yt_queue_expand,label,()->press(key));
        arrow.setRotation(angle);
        arrow.setOnLongClickListener(v->{
            press(key);
            // A rapid second touch can press the same view before the old repeat timer fires.
            int held=++gesture;
            v.postDelayed(new Runnable(){
                @Override public void run(){
                    if(held!=gesture || !v.isPressed() || !v.isAttachedToWindow() || !current())return;
                    NearbyLink.repeatDirection(session,key);
                    v.postDelayed(this,160);
                }
            },160);
            return true;
        });
        int inset=(edge-dp(32))/2;
        arrow.setPadding(inset,inset,inset,inset);
        pad.addView(arrow,new FrameLayout.LayoutParams(edge,edge,gravity));
    }
    private void press(String key){
        if(current())NearbyLink.remote(session,key,0,null);
    }
    private void search(){
        if(!current())return;
        if(!FeedOptions.voiceAllowed(host) || !(host instanceof MotherActivity)){typeSearch();return;}
        Intent intent=new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        // Let a missing recognizer reach the typed-search fallback.
        try{host.startActivityForResult(intent,VOICE,null);}
        catch(android.content.ActivityNotFoundException | SecurityException | IllegalStateException unavailable){typeSearch();return;}
        java.lang.ref.WeakReference<PhoneRemote> request=new java.lang.ref.WeakReference<>(this);
        ((MotherActivity)host).addOnResult((code,result,data)->{
            PhoneRemote card=request.get();
            if(code!=VOICE || result!=Activity.RESULT_OK || data==null || card==null || !card.sameSession())return;
            List<String> words=data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
            if(words!=null && !words.isEmpty()){
                if(card.current())card.submit(words.get(0));
                else card.typeSearch(words.get(0));
            }
        });
    }
    private void typeSearch(){typeSearch("");}
    private void typeSearch(String draft){
        EditText input=new EditText(host);
        input.setHint("Search on TV");
        input.setSingleLine();
        input.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(256)});
        input.setText(draft);
        input.setSelection(input.length());
        editor=new YourTubeDialog.Builder(host).setTitle("Search on TV").setView(input)
                .setPositiveButton("Search",null)
                .setNegativeButton("Cancel",null).show();
        editor.getButton(BUTTON_POSITIVE).setOnClickListener(v->{
            if(!current() || input.getText().toString().trim().isEmpty())return;
            submit(input.getText().toString());
            editor.dismiss();
        });
        searchReady(current());
        input.requestFocus();
    }
    private void submit(String query){
        String term=query==null?"":query.trim();
        if(current() && !term.isEmpty()){
            NearbyLink.remote(session,"search",0,term.substring(0,Math.min(256,term.length())));
            if(!remote)pad();
        }
    }
    private void searchReady(boolean ready){
        if(editor==null || !editor.isShowing())return;
        TextView submit=editor.getButton(BUTTON_POSITIVE);
        submit.setEnabled(ready);
        submit.setText(ready?"Search":"Reconnecting…");
    }
    private void enableOnlineActions(View view,boolean ready){
        if(view==close || view==disconnect)return;
        if(view instanceof ViewGroup){
            ViewGroup group=(ViewGroup)view;
            for(int i=0;i<group.getChildCount();i++)enableOnlineActions(group.getChildAt(i),ready);
        }else if(view.isClickable() || view instanceof SeekBar){
            view.setEnabled(ready);
            view.setAlpha(ready?1f:.5f);
        }
    }
    private boolean sameSession(){return isShowing() && NearbyLink.remoteSession(session);}
    private boolean current(){return isShowing() && NearbyLink.remoteReady(session);}
    private final Runnable update=new Runnable(){
        @Override public void run(){
            if(!sameSession() || host.isFinishing() || host.isDestroyed()){dismiss();return;}
            boolean ready=current();
            if(ready==reconnecting){
                reconnecting=!ready;
                gesture++;
                heading.setText(ready?name:"Reconnecting…");
                if(!ready){dragging=false;syncAfter=0;pressedVideo=null;}
                enableOnlineActions(body,ready);
                searchReady(ready);
            }
            if(!ready){body.postDelayed(this,500);return;}
            // The host handles rotations and split-screen changes without recreating the dialog.
            android.content.res.Configuration c=host.getResources().getConfiguration();
            if(c.screenWidthDp!=layoutWidth || c.screenHeightDp!=layoutHeight){
                if(remote)pad();
                else resize();
            }
            syncVolume();
            syncPlayback();
            body.postDelayed(this,500);
        }
    };
    private void resize(){
        android.content.res.Configuration c=host.getResources().getConfiguration();
        layoutWidth=c.screenWidthDp;
        layoutHeight=c.screenHeightDp;
        int width=remote && c.screenHeightDp<490 && c.screenWidthDp>=490?560:392;
        getWindow().setLayout(Math.min(dp(width),dp(c.screenWidthDp-24)),WRAP_CONTENT);
    }
    @Override protected void onStart(){
        super.onStart();
        resize();
        body.post(update);
    }
    @Override protected void onStop(){
        gesture++;
        body.removeCallbacks(update);
        if(editor!=null)editor.dismiss();
        super.onStop();
    }
}
