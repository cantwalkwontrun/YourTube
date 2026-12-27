package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Application;
import com.liskovsoft.mediaserviceinterfaces.data.MediaItem;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import android.view.View;
import android.widget.LinearLayout;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28,application=Application.class)
public class PhonePagesTest {
    @Test public void removingFromHistorySearchSurvivesBackAndLeavesHomeIntact(){
        PhonePages pages=new PhonePages();
        Video target=Video.from("historyItem");
        Video other=Video.from("anotherItem");
        PhonePages.Page home=pages.visit(0,"");
        home.items.add(target);
        PhonePages.Page history=pages.visit(3,"");
        history.items.add(Video.from(target.videoId));
        history.items.add(other);
        PhonePages.Page search=pages.visit(HistorySearch.PAGE,"clip");
        search.items.add(target);
        pages.visit(4,"creator");
        pages.removeHistoryItem(target.videoId);
        assertTrue(pages.back(0).items.isEmpty());
        assertEquals(java.util.Collections.singletonList(other),pages.back(0).items);
        assertSame(target,home.items.get(0));
    }

    @Test public void historyRemovalNeedsAMatchingItemWithADirectToken(){
        PhonePages pages=new PhonePages();
        Video target=Video.from("historyItem");
        String[] token={" "};
        target.mediaItem=(MediaItem)java.lang.reflect.Proxy.newProxyInstance(
            MediaItem.class.getClassLoader(),new Class<?>[]{MediaItem.class},(proxy,method,args)->{
                if(method.getName().equals("getVideoId"))return "historyItem";
                if(method.getName().equals("getFeedbackToken"))return token[0];
                return null;
            });
        PhonePages.Page history=pages.visit(3,"");
        assertFalse(PhoneHistoryRemoval.available(history,target));
        token[0]="history action";
        assertTrue(PhoneHistoryRemoval.available(history,target));
        java.util.List<Video> rows=new java.util.ArrayList<>();
        rows.add(target);
        assertTrue(PhoneHistoryRemoval.available(history,target,rows));
        Video refreshed=Video.from(target.videoId);
        refreshed.mediaItem=target.mediaItem;
        rows.set(0,refreshed);
        assertEquals(target,refreshed);
        assertFalse(PhoneHistoryRemoval.available(history,target,rows));
        assertTrue(PhoneHistoryRemoval.available(history,refreshed,rows));
        assertTrue(PhoneHistoryRemoval.available(pages.visit(HistorySearch.PAGE,"clip"),target));
        assertFalse(PhoneHistoryRemoval.available(pages.visit(0,""),target));
        target.videoId="anotherItem";
        assertFalse(PhoneHistoryRemoval.available(history,target));
    }
    @Test public void newTabsAreOptionalAndRemembered(){
        PhoneTabs tabs=new PhoneTabs("7,1,0");
        for(int id:new int[]{PhoneTabs.SHORTS,PhoneTabs.PROFILE,PhoneTabs.TRENDING}){
            assertEquals(-1,tabs.index(id));tabs.toggle(id);
            assertTrue(new PhonePages().visit(id,"").tab());
        }
        assertEquals("7,1,0,11,12,13",new PhoneTabs(tabs.save()).save());
    }
    @Test public void reorderAndHidePreservesDownloads(){
        PhoneTabs tabs=new PhoneTabs("");
        PhonePages nav=new PhonePages();
        PhonePages.Page downloads=nav.visit(PhoneTabs.DOWNLOADS,"");
        tabs.move(PhoneTabs.DOWNLOADS,-1);
        tabs.toggle(0);
        tabs=new PhoneTabs(tabs.save());
        assertEquals(2,tabs.index(PhoneTabs.DOWNLOADS));
        assertEquals(1,tabs.page(0));
        nav.visit(1,"");
        assertSame(downloads,nav.visit(tabs.page(2),""));
    }
    @Test public void profileShortcutsKeepTheirOriginWhenHidden(){
        PhoneTabs tabs=new PhoneTabs("0,12");
        PhonePages pages=new PhonePages();
        PhonePages.Page profile=pages.visit(PhoneTabs.PROFILE,"",null,tabs);
        profile.position=new PhonePages.Position(240,null,0);
        for(int id:new int[]{PhoneTabs.SHORTS,PhoneTabs.DOWNLOADS,1,2,3}){
            PhonePages.Page hidden=pages.visit(id,"",null,tabs);
            assertTrue(pages.hasParent());
            pages.visit(4,"channel",null,tabs);
            assertSame(hidden,pages.back(tabs.page(0)));
            assertSame(profile,pages.back(tabs.page(0)));
            assertEquals(240,pages.current.position.y);
            assertFalse(pages.hasParent());
            tabs.toggle(id);
            assertSame(hidden,pages.visit(id,"",null,tabs));
            assertFalse(pages.hasParent());
            pages.visit(PhoneTabs.PROFILE,"",null,tabs);
        }
    }

    @Test public void clearingSearchOnHiddenHistoryLeavesOneStepBackToProfile(){
        PhoneTabs tabs=new PhoneTabs("0,12");
        PhonePages pages=new PhonePages();
        PhonePages.Page profile=pages.visit(PhoneTabs.PROFILE,"",null,tabs);
        PhonePages.Page history=pages.visit(3,"",null,tabs);
        pages.visit(HistorySearch.PAGE,"clip",null,tabs);
        assertSame(history,pages.visit(3,"",null,tabs));
        assertSame(profile,pages.back(tabs.page(0)));
        assertFalse(pages.hasParent());
    }

    @Test public void reopeningHiddenHomeFromAChannelReturnsOnceToItsOrigin(){
        PhoneTabs tabs=new PhoneTabs("12");
        PhonePages pages=new PhonePages();
        PhonePages.Page profile=pages.visit(PhoneTabs.PROFILE,"",null,tabs);
        PhonePages.Page home=pages.visit(0,"",null,tabs);
        home.position=new PhonePages.Position(320,null,0);
        pages.visit(0,"clip",null,tabs);
        pages.visit(4,"creator",null,tabs);
        assertSame(home,pages.visit(0,"",null,tabs));
        assertEquals(320,pages.current.position.y);
        assertSame(profile,pages.back(tabs.page(0)));
        assertFalse(pages.hasParent());
    }

    @Test public void neverLoseLastTab(){
        PhoneTabs tabs=new PhoneTabs("7,7,99");
        tabs.toggle(7);
        assertEquals("7",tabs.save());
        tabs.toggle(0);
        assertEquals("7,0",tabs.save());
        assertEquals(5,new PhoneTabs("bad").size());
    }
    @Test public void independentTabsAndFreshSession(){
        PhonePages nav=new PhonePages();
        for(int i=0;i<4;i++)nav.visit(i,"").position=new PhonePages.Position(500*i,null,0);
        for(int i=3;i>=0;i--)assertEquals(500*i,nav.visit(i,"").position.y);
        assertNull(new PhonePages().visit(1,"").position);
    }

    @Test public void channelReturnsToOriginEvenThroughSearch(){
        PhonePages nav=new PhonePages();
        PhonePages.Page subscriptions=nav.visit(1,"");
        PhonePages.Page search=nav.visit(0,"clip");
        nav.visit(4,"creator");
        assertSame(search,nav.back(0));
        assertSame(subscriptions,nav.back(0));
        nav.visit(4,"creator");
        nav.visit(2,"");
        assertFalse(nav.hasParent());
    }

    @Test public void resubmittingHistoryRefreshesWithoutAddingAnotherBackStep(){
        PhonePages nav=new PhonePages();
        PhonePages.Page history=nav.visit(3,"");
        PhonePages.Page first=nav.visit(HistorySearch.PAGE,"clip");
        first.searched=true;
        nav.visit(6,"");
        assertSame(first,nav.back(0));
        PhonePages.Page refreshed=nav.visit(HistorySearch.PAGE,"clip");
        assertNotSame(first,refreshed);
        assertFalse(refreshed.searched);
        assertSame(history,nav.back(0));
        assertFalse(nav.hasParent());
    }

    @Test public void inlineSearchRefinementsReturnToOriginalFeed(){
        for(int scope:new int[]{0,HistorySearch.PAGE,PhonePages.PLAYLIST_RESULTS}){
            PhonePages nav=new PhonePages();
            PhonePages.Page origin=nav.visit(scope==HistorySearch.PAGE?3:0,"");
            origin.position=new PhonePages.Position(450,null,0);
            nav.visit(scope,"first");
            nav.visit(scope,"second");
            assertSame(origin,nav.back(0));
            assertEquals(450,nav.current.position.y);
            assertFalse(nav.hasParent());
        }
    }

    @Test public void playlistResultsAndVideoSearchStaySeparate(){
        PhonePages nav=new PhonePages();
        PhonePages.Page home=nav.visit(0,"");
        PhonePages.Page videos=nav.visit(0,"clip");
        nav.visit(PhonePages.PLAYLIST_RESULTS,"");
        PhonePages.Page playlists=nav.visit(PhonePages.PLAYLIST_RESULTS,"clip");
        nav.visit(6,"");
        assertSame(playlists,nav.back(0));
        assertSame(videos,nav.back(0));
        assertSame(home,nav.back(0));
    }

    @Test public void clearingPlaylistSearchDoesNotStackTwoUnfilteredLists(){
        PhoneTabs tabs=new PhoneTabs("0,12");
        PhonePages pages=new PhonePages();
        PhonePages.Page profile=pages.visit(PhoneTabs.PROFILE,"",null,tabs);
        PhonePages.Page lists=pages.visit(2,"",null,tabs);
        assertSame(lists,pages.visit(PhonePages.PLAYLIST_RESULTS,"",null,tabs));
        pages.visit(PhonePages.PLAYLIST_RESULTS,"mix",null,tabs);
        assertSame(lists,pages.visit(PhonePages.PLAYLIST_RESULTS,"",null,tabs));
        assertSame(profile,pages.back(tabs.page(0)));
        assertFalse(pages.hasParent());
    }

    @Test public void switchingSearchScopesBackAndForthRestoresTheOriginalResults(){
        for(int scope:new int[]{0,PhonePages.PLAYLIST_RESULTS}){
            PhonePages pages=new PhonePages();
            PhonePages.Page origin=pages.visit(scope==0?0:2,"");
            PhonePages.Page results=pages.visit(scope,"clip");
            results.position=new PhonePages.Position(180,null,0);
            for(int i=0;i<3;i++){
                pages.visit(scope==0?PhonePages.PLAYLIST_RESULTS:0,"clip");
                assertSame(results,pages.visit(scope,"clip"));
                assertEquals(180,pages.current.position.y);
            }
            assertSame(origin,pages.back(0));
            assertFalse(pages.hasParent());
        }
    }

    @Test public void switchingBackToAnEditedSearchRestoresItsOriginalResults(){
        for(int scope:new int[]{0,PhonePages.PLAYLIST_RESULTS}){
            PhonePages pages=new PhonePages();
            PhonePages.Page origin=pages.visit(0,"");
            PhonePages.Page original=pages.visit(scope,"first");
            pages.visit(scope==0?PhonePages.PLAYLIST_RESULTS:0,"second");
            assertSame(original,pages.visit(scope,"first"));
            assertSame(origin,pages.back(0));
        }
    }

    @Test public void changingTheQueryInAnotherScopePreservesBothSearches(){
        PhonePages pages=new PhonePages();
        PhonePages.Page home=pages.visit(0,"");
        PhonePages.Page first=pages.visit(0,"first");
        pages.visit(PhonePages.PLAYLIST_RESULTS,"first");
        PhonePages.Page second=pages.visit(PhonePages.PLAYLIST_RESULTS,"second");
        pages.visit(0,"second");
        assertSame(second,pages.back(0));
        assertSame(first,pages.back(0));
        assertSame(home,pages.back(0));
    }

    @Test public void restoreSameVideoAfterRowHeightsChange(){
        Application app=RuntimeEnvironment.getApplication();
        LinearLayout feed=new LinearLayout(app);
        for(int i=0;i<3;i++){
            View row=new View(app);
            row.setTag("video"+i);
            feed.addView(row);
            row.layout(0,i*100,320,(i+1)*100);
        }
        PhonePages.Position saved=PhonePages.Position.capture(feed,135);
        feed.getChildAt(1).layout(0,160,320,260);
        assertEquals(195,saved.resolve(feed));
        feed.removeViewAt(1);
        assertEquals(135,saved.resolve(feed));
    }

    @Test public void refreshingAPlaylistKeepsOneBackStepAndItsPosition(){
        PhonePages pages=new PhonePages();
        PhonePages.Page results=pages.visit(PhonePages.PLAYLIST_RESULTS,"mix");
        PhonePages.Page playlist=pages.visit(6,"");
        playlist.position=new PhonePages.Position(320,"track",4);
        for(int i=0;i<3;i++)assertSame(playlist,pages.visit(6,""));
        assertEquals(320,pages.current.position.y);
        assertSame(results,pages.back(2));
    }

    @Test public void profileShortcutsRestoreBothRowsAndSkipCycles(){
        PhonePages pages=new PhonePages();
        PhoneTabs tabs=new PhoneTabs("0,3,2,7,12");
        PhonePages.Page profile=pages.visit(PhoneTabs.PROFILE,"",null,tabs);
        profile.profileHistoryX=157;
        profile.profileListsX=330;
        for(int number:new int[]{3,2,PhoneTabs.DOWNLOADS,PhoneTabs.SHORTS,1}){
            assertEquals(number,pages.fromProfile(number).number);
            assertSame(profile,pages.back(0));
            assertFalse(pages.hasParent());
            assertEquals(157,profile.profileHistoryX);
            assertEquals(330,profile.profileListsX);
        }
        PhonePages.Page history=pages.visit(3,"",null,tabs);
        pages.visit(PhoneTabs.PROFILE,"",null,new PhoneTabs("0,3"));
        assertSame(history,pages.fromProfile(3));
        assertFalse(pages.hasParent());
    }
}
