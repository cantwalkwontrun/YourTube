package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import java.io.File;
import org.json.JSONObject;
import com.liskovsoft.mediaserviceinterfaces.data.SponsorSegment;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import static org.junit.Assert.*;

public class PhoneDownloadsTest {
    @Rule public final TemporaryFolder temp=new TemporaryFolder();

    @Test public void chapterIdentitySurvivesOfflineIndexRoundTrip() throws Exception {
        JSONObject entry=new JSONObject().put("category","chapter").put("action","chapter")
            .put("start",15000).put("end",32000).put("duration",60000);
        SponsorSegment legacy=PhoneDownloads.readSegment(entry);
        assertNull(legacy.getDescription());
        assertNull(legacy.getUuid());
        assertEquals(15000,legacy.getStartMs());
        assertEquals(32000,legacy.getEndMs());
        entry.put("description","Opening").put("uuid","sample");
        String saved=PhoneDownloads.writeSegment(PhoneDownloads.readSegment(entry)).toString();
        SponsorSegment restored=PhoneDownloads.readSegment(new JSONObject(saved));
        assertEquals("Opening",restored.getDescription());
        assertEquals("sample",restored.getUuid());
        assertEquals("chapter",restored.getCategory());
        assertEquals("chapter",restored.getAction());
        assertEquals(60000,restored.getVideoDurationMs());
    }

    @Test public void unknownLengthTransferCannotSpendReserve(){
        long mib=1024L*1024;
        assertEquals(36*mib,PhoneDownloads.budget(100*mib));
        assertEquals(0,PhoneDownloads.budget(64*mib));
        assertEquals(0,PhoneDownloads.budget(8*mib));
    }

    @Test public void rejectsMismatchedOrLiveDownload(){
        assertFalse(PhoneDownloads.matchingVideo("original","trailer",false));
        assertFalse(PhoneDownloads.matchingVideo("original","original",true));
        assertTrue(PhoneDownloads.matchingVideo("original","original",false));
    }

    @Test public void removesOnlyUnpairedFilesInCurrentDirectory() throws Exception {
        File dir=temp.newFolder("current");
        File other=temp.newFolder("other");
        File keep=new File(dir,"abcdefghijk.mp4"),index=new File(dir,"abcdefghijk.json");
        File[] saved={keep,index,new File(dir,"misc.txt"),new File(other,"abcdefghijk.part")};
        File[] abandoned={new File(dir,"abcdefghi12.part"),new File(dir,"abcdefghijk.tmp"),
            new File(dir,"abcdefghij1.mp4"),new File(dir,"abcdefghij2.json")};
        for(File f:saved)assertTrue(f.createNewFile());
        for(File f:abandoned)assertTrue(f.createNewFile());
        PhoneDownloads.reconcile(dir,"test");
        for(File f:saved)assertTrue(f.exists());
        for(File f:abandoned)assertFalse(f.exists());
    }
}
