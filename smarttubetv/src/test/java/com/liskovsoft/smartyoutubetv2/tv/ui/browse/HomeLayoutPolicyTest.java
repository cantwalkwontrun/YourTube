package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import org.junit.Test;
import static org.junit.Assert.*;

public class HomeLayoutPolicyTest {
    @Test public void timedUploadWinsOverUnknownOrCollectionWhenIdsRepeat() {
        assertTrue(HomeLayoutPolicy.upgradesRuntime(-1,false,307000,false));
        assertTrue(HomeLayoutPolicy.upgradesRuntime(0,false,307000,false));
        assertTrue(HomeLayoutPolicy.upgradesRuntime(3600000,true,307000,false));
        assertFalse(HomeLayoutPolicy.upgradesRuntime(307000,false,3600000,true));
        assertFalse(HomeLayoutPolicy.upgradesRuntime(307000,false,308000,false));
        assertFalse(HomeLayoutPolicy.upgradesRuntime(-1,false,307000,true));
        assertFalse(HomeLayoutPolicy.upgradesRuntime(-1,true,0,false));
    }

    @Test public void filteredTilesShowTheRuntimeUsedForMatching() {
        assertEquals("09:59",HomeLayoutPolicy.runtimeBadge("10:00",599000,true));
        assertEquals("01:01",HomeLayoutPolicy.runtimeBadge(" ",61000,false));
        assertEquals("1:00:00",HomeLayoutPolicy.runtimeBadge("NEW",3600000,true));
        assertEquals("NEW",HomeLayoutPolicy.runtimeBadge("NEW",3600000,false));
        assertEquals("",HomeLayoutPolicy.runtimeBadge(null,-1,false));
    }

    @Test public void aRecycledTileOrReplacedFeedCannotOpenTheWrongCard() {
        Object card=new String("same id"), replacement=new String("same id");
        assertTrue(HomeLayoutPolicy.currentCard(card,card,card));
        assertFalse(HomeLayoutPolicy.currentCard(card,null,card));
        assertFalse(HomeLayoutPolicy.currentCard(card,replacement,card));
        assertFalse(HomeLayoutPolicy.currentCard(card,card,replacement));
        assertFalse(HomeLayoutPolicy.currentCard(null,null,null));
    }

    @Test public void downReachesPartialRowBeforeRequestingAnotherPage() {
        assertEquals(3,HomeLayoutPolicy.down(2,3,4));
        assertEquals(4,HomeLayoutPolicy.down(2,3,5));
        assertEquals(5,HomeLayoutPolicy.down(4,3,5));
        assertEquals(-1,HomeLayoutPolicy.down(-1,3,0));
        assertEquals(-1,HomeLayoutPolicy.down(1,0,3));
        assertEquals(-1,HomeLayoutPolicy.down(3,3,3));
        for (int cols=1;cols<=3;cols++) for (int size=1;size<=500;size++) {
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

    @Test public void callbackAfterExitCannotReopenSettings() {
        SettingsAccess access=new SettingsAccess();
        long old=access.invalidate();
        access.invalidate();
        assertFalse(access.accept(old,"record",null));
        assertFalse(access.allowed("record",null,true));
    }
}
