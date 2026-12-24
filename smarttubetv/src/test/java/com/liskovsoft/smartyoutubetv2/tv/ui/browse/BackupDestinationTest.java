package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Application;
import android.content.Context;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28,application=Application.class)
public class BackupDestinationTest {
    private static byte[] document(String profile,long time)throws Exception{
        JSONObject data=SyncPlan.decode(null,profile);
        data.getJSONObject("settings").put("playback",new JSONObject().put("loopShorts",true));
        return data.put("updated",time).toString().getBytes(StandardCharsets.UTF_8);
    }

    @Test public void localReadBackAcrossInstancesAndStaleWriter()throws Exception{
        Context context=RuntimeEnvironment.getApplication();
        BackupDestination a=new BackupDestination(context,"guest");
        BackupDestination b=new BackupDestination(context,null);
        assertFalse(a.configured());
        assertNull(a.read());
        assertNull(b.read());
        byte[] settings=document("guest",1L);
        a.write(settings);
        assertArrayEquals(settings,new BackupDestination(context,"guest").read());
        try{b.write(document("guest",2L));fail("Stale write");}catch(IOException expected){}
        assertNull(new BackupDestination(context,"other").read());
        assertArrayEquals(settings,b.read());
        b.write(document("guest",3L));
        assertArrayEquals(document("guest",3L),a.read());
    }

    @Test public void rejectDifferentProfileEvenAtEmptyDestination()throws Exception{
        BackupDestination a=new BackupDestination(RuntimeEnvironment.getApplication(),"accountA");
        assertNull(a.read());
        try{a.write(document("accountB",1L));fail("Wrong profile");}catch(org.json.JSONException expected){}
        assertNull(a.read());
    }

    @Test public void refusePartialOversizedAndUntrustedInputs()throws Exception{
        try{BackupDestination.bounded(new ByteArrayInputStream(new byte[4194305]));fail();}catch(IOException expected){}
        try{BackupDestination.bounded(null);fail();}catch(IOException expected){}
        try{new BackupDestination(RuntimeEnvironment.getApplication(),"../another");fail();}catch(IllegalArgumentException expected){}
    }

    @Test public void webDavOnlyUsesCleanHttpsFolders()throws Exception{
        assertEquals("https://example.test/dav/home/",BackupDestinationDav.folder("https://example.test/dav/home"));
        for(String invalid:new String[]{"http://example.test/","https://user:pass@example.test","file:///tmp",
                "https://example.test/?token=123","https://example.test/#hash","https://example.test:66000"}){
            try{BackupDestinationDav.folder(invalid);fail(invalid);}catch(IOException expected){}
        }
    }
}
