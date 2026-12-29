package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Activity;
import com.liskovsoft.smartyoutubetv2.common.prefs.PlayerData;
import com.liskovsoft.smartyoutubetv2.common.prefs.PlayerTweaksData;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.manager.PlayerConstants;
import android.app.Application;
import android.app.Dialog;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CompoundButton;
import android.widget.TextView;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowDialog;

import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28,application=Application.class,qualifiers="w320dp-h600dp-port-mdpi")
public class WatchTimeSheetTest {
    private Activity host;
    private WatchTime time;
    private WatchTimeSheet sheet;
    private int toggles;

    @Before public void setup(){
        host=Robolectric.buildActivity(Activity.class).setup().get();
        time=new WatchTime(host.getSharedPreferences("test_time_sheet",0));
        time.clear();
        time.setInterval(0);
        time.setBedtime(-1);
    }

    @After public void close(){
        if(sheet!=null)sheet.dismiss();
        host.finish();
    }

    private View find(View root,String name){
        if(name.contentEquals(String.valueOf(root.getContentDescription())) ||
                root instanceof TextView && name.contentEquals(((TextView)root).getText()))return root;
        if(root instanceof ViewGroup){
            ViewGroup group=(ViewGroup)root;
            for(int i=0;i<group.getChildCount();i++){
                View child=find(group.getChildAt(i),name);
                if(child!=null)return child;
            }
        }
        return null;
    }

    private View find(String name){return find(sheet.getWindow().getDecorView(),name);}

    @Test public void profileSwitchHonoursDisabledRepeatAndStaleShuffle(){
        com.liskovsoft.sharedutils.prefs.GlobalPreferences.instance(host);
        PhoneScreen screen=org.robolectric.util.ReflectionHelpers.callConstructor(PhoneScreen.class,
                org.robolectric.util.ReflectionHelpers.ClassParameter.from(Activity.class,host));
        host.setContentView(screen);
        PlayerData data=PlayerData.instance(host);
        PlayerTweaksData tweaks=PlayerTweaksData.instance(host);
        int key=PlayerTweaksData.PLAYER_BUTTON_REPEAT_MODE;
        int previous=data.getPlaybackMode();
        boolean enabled=tweaks.isPlayerButtonEnabled(key);
        try{
            data.setPlaybackMode(PlayerConstants.PLAYBACK_MODE_PAUSE);
            tweaks.setPlayerButtonDisabled(key);
            org.robolectric.util.ReflectionHelpers.callInstanceMethod(screen,"openWatchTime");
            sheet=org.robolectric.util.ReflectionHelpers.getField(screen,"watchDialog");
            assertNull(find("Auto-play on mobile/tablet"));
            sheet.dismiss();
            tweaks.setPlayerButtonEnabled(key);
            org.robolectric.util.ReflectionHelpers.callInstanceMethod(screen,"openWatchTime");
            sheet=org.robolectric.util.ReflectionHelpers.getField(screen,"watchDialog");
            View toggle=find("Auto-play on mobile/tablet");
            assertNotNull(toggle);
            toggle.performClick();
            assertEquals(PlayerConstants.PLAYBACK_MODE_ALL,data.getPlaybackMode());
            data.setPlaybackMode(PlayerConstants.PLAYBACK_MODE_SHUFFLE);
            toggle.performClick();
            assertEquals(PlayerConstants.PLAYBACK_MODE_SHUFFLE,data.getPlaybackMode());
        }finally{
            if(!enabled)tweaks.setPlayerButtonDisabled(key);
            data.setPlaybackMode(previous);
        }
    }

    @Test public void closeAndAutoplayWorkWithoutAPlayer(){
        sheet=new WatchTimeSheet(host,time,true,on->{toggles++;return true;});
        sheet.show();
        assertNotNull(find("Time watched"));
        assertNotNull(find("Last seven days"));
        assertNotNull(find("0 min daily average"));
        CompoundButton auto=(CompoundButton)find("Auto-play on mobile/tablet");
        assertTrue(auto.isChecked());
        auto.performClick();
        assertFalse(auto.isChecked());
        assertEquals(1,toggles);
        find("Close").performClick();
        assertFalse(sheet.isShowing());
    }

    @Test public void restrictedAutoplayAndCancelledRemindersDontWriteSettings(){
        sheet=new WatchTimeSheet(host,time,false,null);
        sheet.show();
        assertNull(find("Auto-play on mobile/tablet"));
        for(String title:new String[]{"Remind me to take a break","Remind me when it’s bedtime"}){
            CompoundButton toggle=(CompoundButton)find(title);
            toggle.performClick();
            Dialog picker=ShadowDialog.getLatestDialog();
            assertNotSame(sheet,picker);
            assertTrue(picker.isShowing());
            picker.cancel();
            assertFalse(toggle.isChecked());
        }
        assertEquals(0,time.interval());
        assertEquals(-1,time.bedtime());
    }

    @Test public void intervalChoicePersistsAndCanBeTurnedOff(){
        sheet=new WatchTimeSheet(host,time,false,null);
        sheet.show();
        CompoundButton breaks=(CompoundButton)find("Remind me to take a break");
        breaks.performClick();
        Dialog choices=ShadowDialog.getLatestDialog();
        View thirty=find(choices.getWindow().getDecorView(),"30 min");
        assertNotNull(thirty);
        while(!thirty.isClickable() && thirty.getParent() instanceof View)thirty=(View)thirty.getParent();
        thirty.performClick();
        assertTrue(breaks.isChecked());
        assertEquals(30,new WatchTime(host.getSharedPreferences("test_time_sheet",0)).interval());
        breaks.performClick();
        assertEquals(0,time.interval());
    }

    @Test public void disablingRemindersAndCancellingClearKeepsTime(){
        time.setInterval(45);
        time.setBedtime(21*60);
        long wall=System.currentTimeMillis();
        time.sample(1000,wall-1000);
        time.sample(2000,wall);
        sheet=new WatchTimeSheet(host,time,true,on->true);
        sheet.show();
        find("Remind me to take a break").performClick();
        find("Remind me when it’s bedtime").performClick();
        assertEquals(0,time.interval());
        assertEquals(-1,time.bedtime());
        find("Clear watch time").performClick();
        ShadowDialog.getLatestDialog().cancel();
        assertNotNull(find("<1 min"));
    }
}
