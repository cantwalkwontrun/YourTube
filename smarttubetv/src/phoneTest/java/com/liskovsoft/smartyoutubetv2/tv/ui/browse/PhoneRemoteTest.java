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
    private void exercise() throws Exception {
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
            assertEquals(7,((SeekBar)find(root,"TV volume")).getProgress());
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
            Queue<JSONObject> commands=ReflectionHelpers.getField(phone,"commands");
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
