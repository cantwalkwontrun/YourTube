package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Activity;
import android.app.Application;
import android.content.Context;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.widget.SeekBar;
import android.os.Looper;
import com.liskovsoft.sharedutils.prefs.GlobalPreferences;
import com.liskovsoft.smartyoutubetv2.common.prefs.AppPrefs;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Playlist;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import java.util.Queue;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.util.ReflectionHelpers;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28,application=Application.class,qualifiers="w360dp-h740dp-port-mdpi")
public class PhoneRemoteTest {
    private View find(View v,String label){
        if(label.equals(v.getContentDescription()) || v instanceof TextView && label.contentEquals(((TextView)v).getText()))return v;
        if(v instanceof ViewGroup){
            ViewGroup group=(ViewGroup)v;
            for(int i=0;i<group.getChildCount();i++){
                View match=find(group.getChildAt(i),label);
                if(match!=null)return match;
            }
        }
        return null;
    }

    @Test public void wholeCircularPadIsMappedByPhysicalDirection(){
        assertEquals(0,PhoneRemote.sector(50,-60,100));
        assertEquals(1,PhoneRemote.sector(60,50,100));
        assertEquals(2,PhoneRemote.sector(-50,60,100));
        assertEquals(3,PhoneRemote.sector(-60,-50,100));
        assertEquals(4,PhoneRemote.sector(-10,18,100));
        assertEquals(-1,PhoneRemote.sector(90,90,100));
    }
    @Test public void connectedControlsWorkWithoutAPlayingVideo() throws Exception { exercise(); }
    @Test @Config(qualifiers="w960dp-h600dp-land-mdpi")
    public void tabletRemoteTargetsOnlyOriginalSession() throws Exception { exercise(); }
    @Test @Config(qualifiers="w490dp-h410dp-land-mdpi")
    public void splitScreenRemoteFitsBothColumns() throws Exception { exercise(); }
    @Test @Config(qualifiers="w300dp-h570dp-port-mdpi")
    public void narrowPopupKeepsBothFooterActionsAndEqualTiles() throws Exception { exercise(); }
    private static void idle(int ms){
        org.robolectric.Shadows.shadowOf(Looper.getMainLooper()).idleFor(ms,java.util.concurrent.TimeUnit.MILLISECONDS);
    }
    private static void touch(View key,int action){
        long now=android.os.SystemClock.uptimeMillis();
        MotionEvent event=MotionEvent.obtain(now,now,action,key.getLeft()+20,key.getTop()+20,0);
        try{((ViewGroup)key.getParent()).dispatchTouchEvent(event);}finally{event.recycle();}
    }
    private static void secondFinger(View key,int action){
        long now=android.os.SystemClock.uptimeMillis();
        MotionEvent.PointerCoords[] coords={new MotionEvent.PointerCoords(),new MotionEvent.PointerCoords()};
        coords[0].x=key.getLeft()+20;
        coords[1].x=key.getLeft()-28;
        coords[0].y=coords[1].y=key.getTop()+20;
        MotionEvent event=MotionEvent.obtain(now,now,action,2,new int[]{0,1},coords,0,1,1,0,0,
                android.view.InputDevice.SOURCE_TOUCHSCREEN,0);
        try{((ViewGroup)key.getParent()).dispatchTouchEvent(event);}finally{event.recycle();}
    }
    @Test @Config(qualifiers="w490dp-h320dp-land-mdpi")
    public void playbackRemoteInSplitScreen() throws Exception { exercise(true); }
    @Test public void playbackRemoteOnPhone() throws Exception { exercise(true); }

    @Test public void receiverIdentifiesLiveStreamsBeforePhoneMetadataArrives() throws Exception {
        Video stream=Video.from("abcdefghij1");
        stream.isLive=true;
        JSONObject item=ReflectionHelpers.callStaticMethod(NearbyLink.class,"card",
                ReflectionHelpers.ClassParameter.from(Video.class,stream));
        JSONObject snapshot=new JSONObject().put("current",item).put("duration",60000);
        assertTrue(NearbyLink.isLive(snapshot));
        assertTrue(PhonePlaybackState.unpack(item).isLive);
        item.remove("live"); // Older receivers omit this flag.
        assertFalse(NearbyLink.isLive(snapshot));
        assertFalse(PhonePlaybackState.unpack(item).isLive);
    }

    @Test public void previousSelectionExpiresWhenTvAdvances(){
        Playlist queue=ReflectionHelpers.callConstructor(Playlist.class);
        queue.setCurrent(Video.from("first"));
        queue.setCurrent(Video.from("second"));
        queue.add(Video.from("third"));
        long revision=queue.orderRevision();
        assertEquals(2,queue.currentPosition());
        queue.setCurrent(queue.selectNextQueueRow());
        assertEquals(3,queue.currentPosition());
        assertNull(queue.selectQueueRow(revision,0,"first"));
    }

    private void playback(PhoneRemote card,NearbyLink phone,JSONObject state,ViewGroup body,Queue<JSONObject> commands) throws Exception {
        Runnable reply=new Runnable(){
            @Override public void run(){
                if(card.isShowing()){
                    ReflectionHelpers.setField(phone,"lastReply",android.os.SystemClock.elapsedRealtime());
                    body.postDelayed(this,500);
                }
            }
        };
        reply.run();
        View back=find(body,"Back 10 seconds"),forward=find(body,"Forward 10 seconds");
        View prev=find(body,"Previous video"),next=find(body,"Next video");
        assertNotNull(back);
        assertFalse(back.isShown());
        org.json.JSONArray rows=new org.json.JSONArray();
        for(int i=0;i<3;i++)rows.put(new JSONObject().put("id",i==2?"other":"repeat").put("index",i)
                .put("revision",7).put("absolute",true));
        state.put("receiver","tv").put("queue",rows).put("current",rows.get(1)).put("fullQueue",true)
                .put("revision",7).put("queuePosition",2).put("duration",60000).put("position",24000);
        idle(550);
        body.measure(View.MeasureSpec.makeMeasureSpec(card.getWindow().getAttributes().width,View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0,View.MeasureSpec.UNSPECIFIED));
        body.layout(0,0,body.getMeasuredWidth(),body.getMeasuredHeight());
        Object info=ReflectionHelpers.getField(body,"mAttachInfo");
        ReflectionHelpers.setField(info,"mWindowVisibility",View.VISIBLE);
        ReflectionHelpers.setField(info,"mHasWindowFocus",true);
        ReflectionHelpers.setField(info,"mInTouchMode",true);
        for(View key:new View[]{prev,back,forward,next}){
            assertTrue(key.isShown() && key.isEnabled());
            assertTrue(key.getWidth()>=48 && key.getHeight()>=48);
        }
        assertTrue(prev.getRight()<=back.getLeft() && back.getRight()<=forward.getLeft() && forward.getRight()<=next.getLeft());
        prev.performClick();
        JSONObject row=commands.remove();
        assertEquals("openRow",row.getString("action"));
        assertEquals(0,row.getInt("index"));
        assertEquals(7,row.getInt("revision"));
        next.performClick();
        assertEquals("next",commands.remove().getString("action"));
        // A live DVR can report a duration. A deliberate tap still seeks, a hold must not.
        state.getJSONObject("current").put("live",true);
        touch(back,MotionEvent.ACTION_DOWN);
        idle(android.view.ViewConfiguration.getLongPressTimeout()+PhoneGestures.HOLD_INTERVAL_MS+100);
        touch(back,MotionEvent.ACTION_UP);
        idle(100);
        assertTrue(commands.isEmpty());
        touch(forward,MotionEvent.ACTION_DOWN);touch(forward,MotionEvent.ACTION_UP);idle(100);
        assertEquals(1,commands.size());
        state.getJSONObject("current").remove("live");
        forward.performClick();
        assertEquals(34000,commands.remove().getLong("value"));
        assertEquals(44000,commands.remove().getLong("value"));
        state.put("position",2000);
        back.performClick();
        assertEquals(0,commands.remove().getLong("value"));
        state.put("position",58000);
        forward.performClick();
        assertEquals(60000,commands.remove().getLong("value"));
        state.put("position",24000);
        for(int stop:new int[]{MotionEvent.ACTION_UP,MotionEvent.ACTION_CANCEL}){
            View key=stop==MotionEvent.ACTION_UP?forward:back;
            int delta=key==forward?10000:-10000;
            touch(key,MotionEvent.ACTION_DOWN);
            idle(android.view.ViewConfiguration.getLongPressTimeout()+1100);
            assertEquals(1,commands.size()); // still waiting for acknowledgement
            JSONObject seek=commands.remove();
            assertEquals("seek",seek.getString("action"));
            assertEquals(2,seek.getInt("at"));
            assertEquals(24000+delta,seek.getLong("value"));
            state.put("position",24000+delta);
            idle(500);
            assertEquals(24000+2*delta,commands.remove().getLong("value"));
            touch(key,stop);
            idle(600);
            assertTrue(commands.isEmpty());
            state.put("position",24000);
        }
        touch(forward,MotionEvent.ACTION_DOWN);
        idle(android.view.ViewConfiguration.getLongPressTimeout()+200);
        assertEquals(34000,commands.remove().getLong("value"));
        secondFinger(forward,MotionEvent.ACTION_POINTER_DOWN | (1<<MotionEvent.ACTION_POINTER_INDEX_SHIFT));
        secondFinger(forward,MotionEvent.ACTION_POINTER_UP);
        idle(600);
        touch(back,MotionEvent.ACTION_UP);
        assertTrue("Repeating after first finger released",commands.isEmpty());
        touch(forward,MotionEvent.ACTION_DOWN);
        idle(android.view.ViewConfiguration.getLongPressTimeout()+200);
        assertEquals(34000,commands.remove().getLong("value"));
        JSONObject changed=new JSONObject(state.toString()).put("queuePosition",1);
        ReflectionHelpers.setField(phone,"state",changed);
        idle(600);
        touch(forward,MotionEvent.ACTION_UP);
        idle(100);
        assertTrue(commands.isEmpty());
        assertFalse(prev.isEnabled());
        View keys=(View)forward.getParent();
        assertTrue(forward.requestFocusFromTouch());
        keys.dispatchKeyEvent(new android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN,android.view.KeyEvent.KEYCODE_ENTER));
        ReflectionHelpers.setField(phone,"state",state);
        ReflectionHelpers.callInstanceMethod(card,"syncPlayback");
        keys.dispatchKeyEvent(new android.view.KeyEvent(android.view.KeyEvent.ACTION_UP,android.view.KeyEvent.KEYCODE_ENTER));
        assertTrue(commands.isEmpty());
        ReflectionHelpers.setField(phone,"state",changed);
        changed.put("loopQueue",true);
        idle(550);
        assertTrue(prev.isEnabled());
        prev.performClick();
        assertEquals(2,commands.remove().getInt("index"));
        ReflectionHelpers.setField(phone,"state",state);
        // TV advanced between UI refreshes. Avoid seeking the new occurrence.
        forward.performClick();
        assertTrue(commands.isEmpty());
        idle(550);
        touch(back,MotionEvent.ACTION_DOWN);
        idle(android.view.ViewConfiguration.getLongPressTimeout()+200);
        assertEquals(14000,commands.remove().getLong("value"));
        ReflectionHelpers.setField(phone,"online",false);
        idle(700);
        assertFalse(back.isEnabled());
        touch(back,MotionEvent.ACTION_UP);
        assertTrue(commands.isEmpty());
    }
    private void exercise() throws Exception { exercise(false); }
    private void exercise(boolean playing) throws Exception {
        Activity host=Robolectric.buildActivity(Activity.class).setup().get();
        GlobalPreferences.instance(host);
        AppPrefs prefs=AppPrefs.instance(host);
        NearbyLink old=NearbyLink.current();
        NearbyLink.wifiPrefs(host).edit().putString("peer","test")
                .putString("scope",prefs.activeScope()).putString("viewer",prefs.castScope()).apply();
        NearbyLink phone=ReflectionHelpers.callConstructor(NearbyLink.class,
                ReflectionHelpers.ClassParameter.from(Context.class,host));
        ReflectionHelpers.setStaticField(NearbyLink.class,"link",phone);
        for(String flag:new String[]{"online","casting","compatible","phone"})ReflectionHelpers.setField(phone,flag,true);
        Object session=new Object();
        ReflectionHelpers.setField(phone,"castSession",session);
        JSONObject state=new JSONObject().put("volumeLevel",7).put("volumeMax",20);
        ReflectionHelpers.setField(phone,"state",state);
        PhoneRemote card=new PhoneRemote(host,session,"Living room");
        try{
            assertFalse(NearbyLink.remoteReady(session));
            state.put("tvRemote",true);
            assertTrue(NearbyLink.remoteReady(session));
            card.show();
            View root=card.getWindow().getDecorView();
            SeekBar slider=(SeekBar)find(root,"TV volume");
            assertEquals(7,slider.getProgress());
            Queue<JSONObject> commands=ReflectionHelpers.getField(phone,"commands");
            ReflectionHelpers.callInstanceMethod(card,"volumeTo",ReflectionHelpers.ClassParameter.from(SeekBar.class,slider));
            assertEquals("volume",commands.remove().getString("id"));
            // A fallback acknowledgement must supersede the normal 900ms slider debounce.
            state.put("volumeGain",true).put("volumeLevel",4);
            ReflectionHelpers.callInstanceMethod(card,"syncVolume");
            assertEquals(4,slider.getProgress());
            ReflectionHelpers.callInstanceMethod(card,"volumeTo",ReflectionHelpers.ClassParameter.from(SeekBar.class,slider));
            assertEquals("volumeGain",commands.remove().getString("id"));
            assertNotNull(find(root,"Disconnect"));
            assertNotNull(find(root,"Manage TV"));
            ViewGroup body=ReflectionHelpers.getField(card,"body");
            View voice=find(body,"Voice search"),remote=find(body,"Remote");
            View close=find(body,"Close"),disconnect=find(body,"Disconnect");
            if(host.getResources().getConfiguration().screenWidthDp==300){
                ((TextView)voice).setTextSize(27);
                ((TextView)close).setTextSize(28);
                ((TextView)disconnect).setTextSize(28);
            }
            body.measure(View.MeasureSpec.makeMeasureSpec(card.getWindow().getAttributes().width,View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(0,View.MeasureSpec.UNSPECIFIED));
            body.layout(0,0,body.getMeasuredWidth(),body.getMeasuredHeight());
            assertTrue(remote.getHeight()>=48);
            assertEquals(voice.getHeight(),remote.getHeight());
            assertEquals(voice.getWidth(),remote.getWidth(),1);
            assertTrue(close.getWidth()>=48 && disconnect.getWidth()>=48);
            assertTrue(close.getRight()<=disconnect.getLeft() || close.getBottom()<=disconnect.getTop());
            find(root,"Remote").performClick();
            assertNotNull(find(root,"Voice search"));
            if(playing){playback(card,phone,state,body,commands);return;}
            for(String name:new String[]{"Up","Right","Down","Left","Select","Back on TV"}){
                find(root,name).performClick();
                JSONObject cmd=commands.remove();
                assertEquals("remote",cmd.getString("action"));
                assertEquals(name.split(" ")[0].toLowerCase(java.util.Locale.ROOT),cmd.getString("id"));
            }
            View up=find(root,"Up");
            ViewGroup circle=(ViewGroup)up.getParent();
            assertFalse(circle.isMotionEventSplittingEnabled());
            if(host.getResources().getConfiguration().screenHeightDp<490){
                assertTrue(circle.getLayoutParams().width+208+32<=card.getWindow().getAttributes().width);
            }
            up.setPressed(true);
            assertTrue(up.performLongClick());
            assertEquals("up",commands.remove().getString("id"));
            MotionEvent cancel=MotionEvent.obtain(0,0,MotionEvent.ACTION_CANCEL,0f,0f,0);
            try{circle.dispatchTouchEvent(cancel);}finally{cancel.recycle();}
            up.setPressed(true); // Second gesture on the same arrow, before the pending repeat.
            org.robolectric.Shadows.shadowOf(Looper.getMainLooper()).idleFor(180,java.util.concurrent.TimeUnit.MILLISECONDS);
            up.setPressed(false);
            assertTrue(commands.isEmpty());
            assertTrue(find(root,"Type search on TV").performClick());
            android.app.Dialog editor=ReflectionHelpers.getField(card,"editor");
            android.widget.EditText input=(android.widget.EditText)find(editor.getWindow().getDecorView(),"");
            input.setText("draft");
            ReflectionHelpers.setField(phone,"online",false);
            org.robolectric.Shadows.shadowOf(Looper.getMainLooper()).idleFor(1050,java.util.concurrent.TimeUnit.MILLISECONDS);
            assertTrue(card.isShowing());
            assertTrue(editor.isShowing());
            editor.findViewById(android.R.id.button1).performClick();
            assertTrue(editor.isShowing());
            assertEquals("draft",input.getText().toString());
            assertTrue(commands.isEmpty());
            ReflectionHelpers.setField(phone,"online",true);
            org.robolectric.Shadows.shadowOf(Looper.getMainLooper()).idleFor(550,java.util.concurrent.TimeUnit.MILLISECONDS);
            editor.findViewById(android.R.id.button1).performClick();
            assertEquals("search",commands.remove().getString("id"));
            assertFalse(editor.isShowing());
            // A stale dialog must never disconnect the replacement TV.
            PhoneRemote oldCard=new PhoneRemote(host,session,"Living room");
            oldCard.show();
            ReflectionHelpers.setField(phone,"castSession",new Object());
            find(oldCard.getWindow().getDecorView(),"Disconnect").performClick();
            assertTrue(commands.isEmpty());
            oldCard.dismiss();
            find(root,"Select").performClick();
            assertTrue(commands.isEmpty());
            org.robolectric.Shadows.shadowOf(Looper.getMainLooper()).idleFor(600,java.util.concurrent.TimeUnit.MILLISECONDS);
            assertFalse(card.isShowing());
            card=new PhoneRemote(host,NearbyLink.castSession(),"Other TV");
            card.show();
            ReflectionHelpers.setField(card,"dragging",true);
            ReflectionHelpers.setField(phone,"online",false);
            org.robolectric.Shadows.shadowOf(Looper.getMainLooper()).idleFor(550,java.util.concurrent.TimeUnit.MILLISECONDS);
            assertFalse((boolean)ReflectionHelpers.getField(card,"dragging"));
            View offline=card.getWindow().getDecorView();
            assertFalse(find(offline,"Remote").isEnabled());
            assertTrue(find(offline,"Close").isEnabled());
            assertTrue(find(offline,"Disconnect").isEnabled());
            find(offline,"Disconnect").performClick();
            assertFalse(card.isShowing());
            assertEquals("disconnect",commands.remove().getString("action"));
            assertTrue(commands.isEmpty());
        }finally{
            card.dismiss();
            ReflectionHelpers.setStaticField(NearbyLink.class,"link",old);
            NearbyLink.wifiPrefs(host).edit().clear().apply();
        }
    }
}
