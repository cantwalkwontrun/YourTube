package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Application;
import com.liskovsoft.sharedutils.prefs.GlobalPreferences;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.service.DownloadStore;
import java.io.File;
import java.io.FileWriter;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28, application=Application.class)
public class PhoneDataIntegrityTest {
    @Test public void detectPartialExportBeforeOpeningPicker() throws Exception {
        JSONObject rules=new JSONObject()
            .put("UC1234567890123456789012",new JSONObject().put("age",24).put("name","Alpha"));
        assertEquals(0,PhoneFiles.omittedBySuite(rules));
        rules.put("UC1234567890123456789013",new JSONObject().put("age",6).put("name","Bravo"))
             .put("charlie",new JSONObject().put("age",-1).put("name","Charlie"));
        assertEquals(2,PhoneFiles.omittedBySuite(rules));
        JSONObject exported=SuiteFiles.encode(rules);
        assertEquals("yourtube-channel-filters",exported.getString("format"));
        assertEquals(3,exported.getJSONArray("channelFilters").length());
        JSONObject restored=SuiteFiles.decode(new JSONObject(exported.toString()),new JSONObject());
        assertEquals(3,restored.length());
        assertEquals(6,restored.getJSONObject("UC1234567890123456789013").getInt("age"));
        assertEquals(-1,restored.getJSONObject("charlie").getInt("age"));
        assertEquals(4,SuiteFiles.decode(exported,new JSONObject().put("old",
            new JSONObject().put("age",48).put("name","Old"))).length());
        exported.getJSONArray("channelFilters").put(exported.getJSONArray("channelFilters").getJSONObject(0));
        try{SuiteFiles.decode(exported,new JSONObject());fail("Duplicate rule accepted");}
        catch(org.json.JSONException expected){assertEquals(3,rules.length());}
    }

    @Test public void unreadableMetadataRemainsRepairableOnlyForOwner() throws Exception {
        Application c=RuntimeEnvironment.getApplication();
        GlobalPreferences.instance(c);
        String owner=DownloadStore.owner();
        File dir=DownloadStore.directory(c,owner);
        dir.mkdirs();
        File video=new File(dir,"abcdefghijk.mp4");
        File meta=new File(dir,"abcdefghijk.json");
        assertTrue(video.createNewFile());
        try(FileWriter out=new FileWriter(meta)){
            out.write(new JSONObject().put("scope",owner).put("segments",new JSONArray()).toString());
        }
        assertNotNull(PhoneDownloads.list(c).get(0).offlineSegments);
        try(FileWriter out=new FileWriter(meta)){out.write(new JSONObject().put("scope",owner).toString());}
        List<Video> entries=PhoneDownloads.list(c);
        assertEquals(1,entries.size());
        assertNull(entries.get(0).offlineSegments);
        assertTrue(video.isFile() && meta.isFile());
        try(FileWriter out=new FileWriter(meta)){out.write(new JSONObject().put("scope","foreign").toString());}
        assertTrue(PhoneDownloads.list(c).isEmpty());
    }
}
