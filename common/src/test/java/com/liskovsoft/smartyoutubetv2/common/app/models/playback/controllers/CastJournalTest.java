package com.liskovsoft.smartyoutubetv2.common.app.models.playback.controllers;

import org.junit.Test;
import org.junit.Rule;
import org.junit.rules.TemporaryFolder;
import static org.junit.Assert.*;
import java.io.File;
import java.nio.file.Files;
import java.util.Arrays;

public class CastJournalTest {
    @Rule public TemporaryFolder folder=new TemporaryFolder();

    @Test public void distinguishesAbsentEmptyAndDuplicateSenderPositions() {
        assertEquals("absent",CastJournal.order(null));
        assertEquals("0:",CastJournal.order(new String[0]));
        assertEquals("3:aaaaa_11111,bbbbb-22222,aaaaa_11111,",
                CastJournal.order(new String[]{"aaaaa_11111","bbbbb-22222","aaaaa_11111"}));
        assertEquals("?",CastJournal.id("invalid\ncredentials"));
        String[] many=new String[600];
        Arrays.fill(many,"aaaaa_11111");
        assertTrue(CastJournal.order(many).endsWith("..."));
    }

    @Test public void oversizedUtf8EventsStayWithinBudgetAndNewestSurvive() throws Exception {
        File dir=folder.newFolder();
        long now=System.currentTimeMillis();
        char[] block=new char[CastJournal.LIMIT];
        Arrays.fill(block,'\u20ac');
        String large=new String(block);
        for(int i=0;i<10;i++){
            CastJournal.write(dir,now,"event "+i+" "+large);
            long total=0;
            for(File f:dir.listFiles())total+=f.length();
            assertTrue(total<=1024*1024);
        }
        assertEquals(4,dir.listFiles().length);
        for(int i=0;i<4;i++){
            File f=new File(dir,"queue-"+i+".log");
            assertTrue(f.length()<=256*1024);
            String line=Files.readAllLines(f.toPath()).get(0);
            assertTrue(line.startsWith("event "+(9-i)+" "));
            assertTrue(line.endsWith(" [truncated]"));
        }
    }

    @Test public void oversizedLegacyFilesArePrunedOnNextWrite() throws Exception {
        File dir=folder.newFolder();
        File old=new File(dir,"queue-2.log");
        Files.write(old.toPath(),new byte[CastJournal.LIMIT+1]);
        CastJournal.write(dir,System.currentTimeMillis(),"next");
        assertFalse(old.exists());
        assertEquals(1,dir.listFiles().length);
    }

    @Test public void appendsAcrossSessionsAndRotatesAtLimit() throws Exception {
        File dir=folder.newFolder();
        long now=System.currentTimeMillis();
        CastJournal.write(dir,now,"one");
        CastJournal.write(dir,now,"two");
        File current=new File(dir,"queue-0.log");
        assertEquals(Arrays.asList("one","two"),Files.readAllLines(current.toPath()));
        char[] block=new char[CastJournal.LIMIT-1];
        Arrays.fill(block,'a');
        for(int i=0;i<6;i++) CastJournal.write(dir,now,new String(block));
        assertEquals(4,dir.listFiles().length);
        for(File f:dir.listFiles()) assertTrue(f.length()<=CastJournal.LIMIT);
        CastJournal.write(dir,now+8*86400000L,"fresh");
        assertEquals(1,dir.listFiles().length);
        assertEquals(Arrays.asList("fresh"),Files.readAllLines(current.toPath()));
    }
}
