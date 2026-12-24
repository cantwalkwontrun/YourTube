package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Application;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import java.util.Collections;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28,application=Application.class)
public class SyncPlanTest {
    private JSONObject data(int value)throws Exception{return new JSONObject().put("speed",value);}
    private SyncPlan plan(SyncPlan.Mode mode,int phone,int tv)throws Exception{
        JSONObject cloud=SyncPlan.decode(null,"test");
        cloud.getJSONObject("settings").put("playback",data(tv)).put("queue",data(7));
        String previous=SyncPlan.fingerprint(data(1));
        return new SyncPlan(mode,cloud,Collections.singletonMap("playback",data(phone)),
                Collections.singletonMap("playback",previous+"/"+previous),"phone",100L);
    }
    @Test public void singleChangeFlowsInEitherDirection()throws Exception{
        SyncPlan upload=plan(SyncPlan.Mode.AUTO,2,1);
        assertTrue(upload.write);
        assertEquals(2,upload.cloud.getJSONObject("settings").getJSONObject("playback").getInt("speed"));
        assertEquals(7,upload.cloud.getJSONObject("settings").getJSONObject("queue").getInt("speed"));
        SyncPlan download=plan(SyncPlan.Mode.AUTO,1,2);
        assertFalse(download.write);
        assertEquals(2,download.imports.get("playback").getInt("speed"));
        assertFalse(plan(SyncPlan.Mode.AUTO,1,1).write);
    }
    @Test(expected=SyncPlan.Conflict.class) public void twoWritersRequireChoice()throws Exception{
        plan(SyncPlan.Mode.AUTO,2,3);
    }
    @Test(expected=org.json.JSONException.class) public void rejectOtherProfile()throws Exception{
        SyncPlan.decode(plan(SyncPlan.Mode.BACKUP,1,2).cloud.toString().getBytes("UTF-8"),"other");
    }
    @Test public void deferredActiveVideoKeepsNewerCloudResumePoint()throws Exception{
        JSONObject remote=new JSONObject("{progress:[{id:'v',updatedAtMs:5,positionMs:300000}]}");
        JSONObject phone=new JSONObject("{progress:[{id:'v',updatedAtMs:1,positionMs:60000},{id:'b',updatedAtMs:3}]}");
        org.json.JSONArray rows=SyncPlan.progress(remote,phone).getJSONArray("progress");
        assertEquals(2,rows.length());
        assertEquals(300000,rows.getJSONObject(0).getLong("positionMs"));
    }
    @Test public void settingsSurviveDriveJsonRoundTrip() throws Exception {
        android.content.Context context=org.robolectric.RuntimeEnvironment.getApplication();
        for(String key:new String[]{"sponsor","filters","appearance","playback","device"}){
            JSONObject original=SyncPreferences.capture(context,key);
            JSONObject copy=new JSONObject(original.toString());
            SyncPreferences.apply(context,key,copy);
            assertEquals(key,original.toString(),SyncPreferences.capture(context,key).toString());
        }
    }
    @Test public void restartCannotPublishAnEmptyQueue()throws Exception{
        JSONObject cloud=SyncPlan.decode(null,"test");
        JSONObject tail=new JSONObject("{queue:[{id:'abcdefghijk'}]}");
        cloud.getJSONObject("settings").put("queue",tail);
        String previous=SyncPlan.fingerprint(tail);
        SyncPlan plan=new SyncPlan(SyncPlan.Mode.AUTO,cloud,Collections.singletonMap("queue",new SyncPlayback.EmptySession()),
            Collections.singletonMap("queue",previous+"/"+previous),"tablet",100L);
        assertFalse(plan.write);
        assertTrue(plan.imports.containsKey("queue"));
    }


    @Test public void phoneBackupTabletEditTvRestoreAndPhonePull()throws Exception {
        android.content.Context context=org.robolectric.RuntimeEnvironment.getApplication();
        String key="playback";
        JSONObject phone=SyncPreferences.capture(context,key);
        JSONObject device=SyncPreferences.capture(context,"device");
        SyncPlan backup=new SyncPlan(SyncPlan.Mode.BACKUP,SyncPlan.decode(null,"test"),
                Collections.singletonMap(key,phone),Collections.emptyMap(),"phone",100L);
        assertTrue(backup.write);
        JSONObject first=SyncPlan.decode(backup.cloud.toString().getBytes("UTF-8"),"test");
        assertEquals(1,first.getJSONObject("settings").length());
        JSONObject tablet=new JSONObject(phone.toString()).put("loopShorts",!phone.getBoolean("loopShorts"));
        SyncPlan enable=new SyncPlan(SyncPlan.Mode.ENABLE,first,Collections.singletonMap(key,tablet),
                Collections.emptyMap(),"tablet",200L);
        assertFalse(enable.write);
        assertEquals(phone.toString(),enable.imports.get(key).toString());
        String rev=backup.revisions.get(key);
        java.util.Map<String,String> base=Collections.singletonMap(key,rev+"/"+rev);
        SyncPlan change=new SyncPlan(SyncPlan.Mode.AUTO,first,Collections.singletonMap(key,tablet),base,"tablet",300L);
        assertTrue(change.write);
        JSONObject second=SyncPlan.decode(change.cloud.toString().getBytes("UTF-8"),"test");
        for(SyncPlan.Mode mode:new SyncPlan.Mode[]{SyncPlan.Mode.RESTORE,SyncPlan.Mode.AUTO}){
            SyncPlan pull=new SyncPlan(mode,second,Collections.singletonMap(key,phone),base,
                    mode==SyncPlan.Mode.RESTORE?"tv":"phone",400L);
            assertFalse(pull.write);
            SyncPreferences.apply(context,key,pull.imports.get(key));
            assertEquals(tablet.toString(),SyncPreferences.capture(context,key).toString());
            assertEquals(device.toString(),SyncPreferences.capture(context,"device").toString());
            SyncPreferences.apply(context,key,phone);
        }
    }
}
