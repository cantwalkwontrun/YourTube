package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import java.io.File;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import static org.junit.Assert.*;

public class PhoneDownloadsTest {
    @Rule public final TemporaryFolder temp=new TemporaryFolder();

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
