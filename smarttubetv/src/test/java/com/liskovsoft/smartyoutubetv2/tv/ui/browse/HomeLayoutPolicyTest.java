package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import org.junit.Test;
import static org.junit.Assert.*;

public class HomeLayoutPolicyTest {
    @Test public void onlyBatchAppendsWithTwoRowsToSpare() {
        assertEquals(90,HomeLayoutPolicy.appendDelay(true,3,-1,20));
        assertEquals(90,HomeLayoutPolicy.appendDelay(true,3,8,14));
        assertEquals(600,HomeLayoutPolicy.appendDelay(true,3,8,15));
        assertEquals(90,HomeLayoutPolicy.appendDelay(false,3,8,15));
    }

    @Test public void compactAgesPreserveSingularPluralAndUnrecognisedText(){
        String[] units={"minute","hour","day","week","month","year"};
        String[] labels={"m","h","d","w","mo","y"};
        for(int i=0;i<units.length;i++){
            assertEquals("1"+labels[i]+" ago",new CardMetadata(null,null,null,"1 "+units[i]+" ago").bylineStats(true,false));
            assertEquals("3"+labels[i],new CardMetadata(null,null,null,"3 "+units[i]+"s ago").bylineStats(true,true));
        }
        assertEquals("a while",new CardMetadata(null,null,null,"a while ago").bylineStats(true,true));
    }
    @Test public void singleLineVideoStats(){
        CardMetadata metadata=new CardMetadata("Channel","1.4M views","","3 hours ago");
        assertEquals("∙ 1.4M views ∙ 3 hours ago",metadata.bylineStats(false,false));
        assertEquals("∙ 1.4M views ∙ 3h ago",metadata.bylineStats(true,false));
        assertEquals("∙ 1.4M views ∙ 3h",metadata.bylineStats(true,true));
        assertEquals("1 view",new CardMetadata(null,"1 view",null).bylineStats(false,false));
        assertEquals("Today",new CardMetadata(null,null,null,"Today").bylineStats(false,false));
        assertEquals("",new CardMetadata(null,null,null).bylineStats(false,false));
    }
    @Test public void separateMetadataLines() {
        assertEquals("Channel ∙ 1.4M views",new CardMetadata("Channel",null,"Channel • 1.4M views • yesterday").description());
        assertEquals("12K views",new CardMetadata(null,"12,345 views",null).description());
        assertEquals("1.2K views",new CardMetadata("1,243 views",null,"1,243 views · yesterday").description());
        assertEquals("Studio 42",new CardMetadata("Studio 42",null,"Studio 42").description());
        assertEquals("Channel ∙ 12 watching",new CardMetadata("Channel","12 watching",null).description());
    }
    @Test public void sidebarOpensOnlyAtGridEdge() {
        for (int columns=1; columns<=5; columns++) {
            for (int i=0;i<30;i++) assertEquals(i%columns==0,HomeLayoutPolicy.firstColumn(i,columns));
        }
        assertTrue(HomeLayoutPolicy.firstColumn(-1,0));
    }

    @Test public void gridSizeUsesAvailableWidthAndKeepsTextReadable() {
        assertEquals(3,HomeLayoutPolicy.columns(1260,1,0));
        for (int i=1;i<=4;i++) assertEquals(i+1,HomeLayoutPolicy.columns(1260,1,i));
        assertEquals(3,HomeLayoutPolicy.columns(900,1.3f,4));
        assertEquals(1,HomeLayoutPolicy.columns(340,1,3));
        assertEquals(3,HomeLayoutPolicy.columns(1260,1,99));
    }

    @Test public void runtimeOnlyFillsMissingBadges() {
        assertEquals("01:01",HomeLayoutPolicy.runtimeBadge(" ",61000));
        assertEquals("NEW",HomeLayoutPolicy.runtimeBadge("NEW",3600000));
        assertEquals("",HomeLayoutPolicy.runtimeBadge(null,-1));
    }

    @Test public void aRecycledTileOrReplacedFeedCannotOpenTheWrongCard() {
        Object card=new String("same id"), replacement=new String("same id");
        assertTrue(HomeLayoutPolicy.currentCard(card,card,card));
        assertFalse(HomeLayoutPolicy.currentCard(card,null,card));
        assertFalse(HomeLayoutPolicy.currentCard(card,replacement,card));
        assertFalse(HomeLayoutPolicy.currentCard(card,card,replacement));
        assertFalse(HomeLayoutPolicy.currentCard(null,null,null));
    }

    @Test public void retryOnlyOnFreshDownIntoOrPastLastRowWithUnchangedCount() {
        assertTrue(HomeLayoutPolicy.retryOnDown(HomeLayoutPolicy.down(6,3,12),3,12,12,0));
        assertTrue(HomeLayoutPolicy.retryOnDown(HomeLayoutPolicy.down(10,3,12),3,12,12,0));
        assertTrue(HomeLayoutPolicy.retryOnDown(HomeLayoutPolicy.down(8,3,10),3,10,10,0));
        assertFalse(HomeLayoutPolicy.retryOnDown(6,3,12,12,0));
        assertFalse(HomeLayoutPolicy.retryOnDown(9,3,12,12,1));
        assertFalse(HomeLayoutPolicy.retryOnDown(9,3,12,10,0));
    }

    @Test public void downReachesPartialRowBeforeRequestingAnotherPage() {
        assertEquals(3,HomeLayoutPolicy.down(2,3,4));
        assertEquals(4,HomeLayoutPolicy.down(2,3,5));
        assertEquals(5,HomeLayoutPolicy.down(4,3,5));
        assertEquals(-1,HomeLayoutPolicy.down(-1,3,0));
        assertEquals(-1,HomeLayoutPolicy.down(1,0,3));
        assertEquals(-1,HomeLayoutPolicy.down(3,3,3));
        for (int cols=1;cols<=5;cols++) for (int size=1;size<=500;size++) {
            for (int i=0;i<size;i++) {
                int next=HomeLayoutPolicy.down(i,cols,size);
                if (i/cols==(size-1)/cols) assertEquals(size,next);
                else {
                    assertTrue(next>i && next<size);
                    assertEquals(i/cols+1,next/cols);
                    assertTrue(next==size-1 || next%cols==i%cols);
                }
            }
        }
    }

    @Test public void recycledCardsHaveOneAccessibleLabelWithOnlyVisibleMetadata() {
        assertEquals("One. Author. LIVE. 100% watched",HomeLayoutPolicy.describe("One","Author","LIVE",132));
        assertEquals("Two",HomeLayoutPolicy.describe("Two","","",0));
        assertEquals("Video. Upcoming",HomeLayoutPolicy.describe(null,null,"Upcoming",-5));
        assertEquals("Title. 03:56. 8% watched",HomeLayoutPolicy.describe("Title",null,"03:56",8));
    }

    @Test public void continuedRowsRespectDismissalsUntilRefresh() {
        HomeDismissals hidden=new HomeDismissals();
        hidden.video("first");
        hidden.channel("ignored");
        assertTrue(hidden.contains("first",null));
        assertFalse(hidden.contains("second","first"));
        assertTrue(hidden.contains("new","ignored"));
        assertFalse(hidden.contains("new",null));
        hidden.clear();
        assertFalse(hidden.contains("first","ignored"));
    }

    @Test public void gridFitsDefaultAndSidebarAcrossZoomLevels() {
        assertEquals(3,HomeLayoutPolicy.columns(987,1f));
        assertEquals(2,HomeLayoutPolicy.columns(657,1f));
        assertEquals(2,HomeLayoutPolicy.columns(987,1.3f));
        assertEquals(1,HomeLayoutPolicy.columns(405,1.3f));
        assertEquals(1,HomeLayoutPolicy.columns(0,1f));
        assertEquals(3,HomeLayoutPolicy.columns(1920,.85f));
    }

    @Test public void longVideosNeverWrapAtAnHour() {
        assertEquals("59:59",HomeLayoutPolicy.time(3599999));
        assertEquals("1:00:00",HomeLayoutPolicy.time(3600000));
        assertEquals("27:01:04",HomeLayoutPolicy.time(97264000));
        assertEquals("00:00 / 1:01:00",HomeLayoutPolicy.position(-1,3660000,false));
    }

    @Test public void unknownDurationsNeverLookFinished() {
        assertEquals("Live",HomeLayoutPolicy.position(123456,Long.MIN_VALUE,true));
        assertEquals("01:02",HomeLayoutPolicy.position(62000,0,false));
        assertEquals("—",HomeLayoutPolicy.position(Long.MIN_VALUE,-1,false));
        assertEquals(0,HomeLayoutPolicy.progress(62000,-1));
        assertEquals(0,HomeLayoutPolicy.progress(62000,0));
    }

    @Test public void progressClampsToTheActualRangeWithoutOverflow() {
        assertEquals(0,HomeLayoutPolicy.progress(-2000,2000));
        assertEquals(50,HomeLayoutPolicy.progress(1000,2000));
        assertEquals(100,HomeLayoutPolicy.progress(3000,2000));
        assertEquals(100,HomeLayoutPolicy.progress(Long.MAX_VALUE,Long.MAX_VALUE));
    }

    @Test public void unlockRequiresSameAccountPasswordAndVisibleSettings() {
        SettingsAccess access=new SettingsAccess();
        Object owner=new Object();
        assertTrue(access.allowed(null,owner,false));
        assertFalse(access.allowed("record",owner,true));
        long challenge=access.invalidate();
        assertTrue(access.accept(challenge,"record",owner));
        assertFalse(access.accept(challenge,"record",owner));
        assertTrue(access.allowed("record",owner,true));
        assertFalse(access.allowed("record",new Object(),true));
        assertFalse(access.allowed("changed",owner,true));
        assertFalse(access.allowed("record",owner,false));
        access.invalidate();
        assertFalse(access.allowed("record",owner,true));
    }

    @Test public void homeEditIsBoundToOneVisitAndCannotUnlockSettings() {
        SettingsAccess access=new SettingsAccess();
        Object owner=new Object();
        long visit=access.invalidate();
        assertTrue(access.sameVisit(visit,"pw","pw",owner,owner));
        assertFalse(access.allowed("pw",owner,true));
        assertFalse(access.sameVisit(visit,"pw","pw",owner,new Object()));
        assertFalse(access.sameVisit(visit,null,"pw",owner,owner));
        assertFalse(access.sameVisit(visit,"pw",null,owner,owner));
        access.invalidate();
        assertFalse(access.sameVisit(visit,"pw","pw",owner,owner));
    }

    @Test public void callbackAfterExitCannotReopenSettings() {
        SettingsAccess access=new SettingsAccess();
        long old=access.invalidate();
        access.invalidate();
        assertFalse(access.accept(old,"record",null));
        assertFalse(access.allowed("record",null,true));
    }
}
