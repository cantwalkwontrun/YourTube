package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import com.liskovsoft.mediaserviceinterfaces.ContentService;
import com.liskovsoft.mediaserviceinterfaces.MediaItemService;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import io.reactivex.Observable;
import com.liskovsoft.mediaserviceinterfaces.data.MediaGroup;
import com.liskovsoft.mediaserviceinterfaces.data.MediaItem;
import java.lang.reflect.Proxy;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class PhoneFeedTest {
    @Test public void restoreOnlyInflatesThroughTheVisibleRows(){
        org.junit.Assert.assertEquals(45,PhoneFeed.eagerEnd(0,39,true,false,1,79));
        org.junit.Assert.assertEquals(91,PhoneFeed.eagerEnd(40,79,true,false,2,119));
        org.junit.Assert.assertEquals(40,PhoneFeed.eagerEnd(0,-1,true,false,1,40));
        org.junit.Assert.assertEquals(12,PhoneFeed.eagerEnd(0,-1,false,true,1,40));
    }

    @Test public void appendedCardsKeepEarlierBrandingUntilRecycled(){
        PhoneFeed.Branding requests=new PhoneFeed.Branding();
        io.reactivex.disposables.Disposable first=io.reactivex.disposables.Disposables.empty();
        io.reactivex.disposables.Disposable second=io.reactivex.disposables.Disposables.empty();
        requests.add(0,40,first);
        requests.add(0,80,second);
        org.junit.Assert.assertFalse(first.isDisposed());
        requests.add(40,120,io.reactivex.disposables.Disposables.empty());
        org.junit.Assert.assertTrue(first.isDisposed());
        org.junit.Assert.assertFalse(second.isDisposed());
        requests.dispose();
        org.junit.Assert.assertTrue(second.isDisposed());
        io.reactivex.disposables.Disposable late=io.reactivex.disposables.Disposables.empty();
        requests.add(40,120,late);
        org.junit.Assert.assertTrue(late.isDisposed());
    }

    private static <T>T fixture(Class<T> type,java.lang.reflect.InvocationHandler handler){
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(),new Class[]{type},handler));
    }
    private MediaGroup group(String title,String key){
        MediaItem item=fixture(MediaItem.class,(o,m,a)->m.getName().equals("getTitle")?title:null);
        return fixture(MediaGroup.class,(o,m,a)->{
            switch(m.getName()){
                case "getNextPageKey":return key;
                case "getMediaItems":return Collections.singletonList(item);
                default:return null;
            }
        });
    }
    @Test public void homePrefetchRequiresMeasuredViewportAndApproachingBottom(){
        assertFalse(PhoneFeed.nearEnd(0,0,600));
        assertFalse(PhoneFeed.nearEnd(600,600,0));
        assertFalse(PhoneFeed.nearEnd(2000,799,600));
        assertTrue(PhoneFeed.nearEnd(2000,800,600));
        assertTrue(PhoneFeed.nearEnd(430,0,600));
    }
    @Test public void homeAppendsShortPagesAndTrimsOnlyCompleteRows(){
        for(int columns=1;columns<=5;columns++){
            int start=0,end=0;
            for(int count:new int[]{17,40,41,66,80,103,177,329}){
                while(end<count){
                    int trim=PhoneFeed.trimRows(end-start,columns);
                    assertEquals(0,trim%columns);
                    if(trim>0)assertTrue(end-start-trim>=PhoneFeed.SIZE);
                    start+=trim;
                    int next=PhoneFeed.pageEnd(end,count);
                    assertTrue(next>end && next<=count && next-end<=PhoneFeed.SIZE);
                    end=next;
                }
                assertEquals(count,end);
            }
            assertEquals(40,PhoneFeed.pageEnd(0,end));
        }
    }
    @Test public void longHomeScrollBoundsRetainedRowsEvenWhenPageSizeIsNotDivisible(){
        for(int columns=1;columns<=6;columns++){
            int retained=0;
            for(int page=0;page<500;page++){
                int trim=PhoneFeed.trimRows(retained,columns);
                assertEquals(0,trim%columns);
                retained+=PhoneFeed.SIZE-trim;
                assertTrue(retained<2*PhoneFeed.SIZE+columns);
            }
        }
    }
    @Test public void restoredHomeAnchorKeepsItsGridColumn(){
        PhoneFeed feed=new PhoneFeed();
        for(int columns:new int[]{2,3,4,5}){
            for(int anchor=0;anchor<160;anchor++){
                feed.position(160,anchor,columns);
                assertEquals(anchor%columns,(anchor-feed.start)%columns);
                assertTrue(feed.start<=anchor && anchor<feed.start+PhoneFeed.SIZE);
            }
        }
    }
    @Test public void previousWindowMeetsThreeColumnTrimWithoutAGap(){
        PhoneFeed feed=new PhoneFeed();
        feed.start+=PhoneFeed.trimRows(80,3);
        feed.start+=PhoneFeed.trimRows(120-feed.start,3);
        int trimmedStart=feed.start;
        assertEquals(78,trimmedStart);

        // Previous clears the restore anchor before rendering its target.
        feed.start-=PhoneFeed.stride(3);
        feed.position(160,-1,3);
        assertEquals(39,feed.start);
        assertTrue(trimmedStart<=PhoneFeed.pageEnd(feed.start,160));
        feed.start-=PhoneFeed.stride(3);
        feed.position(160,-1,3);
        assertEquals(0,feed.start);
    }
    @Test public void previousStaysContiguousAfterExtraGridRowIsReclaimed(){
        PhoneFeed feed=new PhoneFeed();
        for(int end=80;end<=160;end+=40)feed.start+=PhoneFeed.trimRows(end-feed.start,3);
        assertEquals(120,feed.start);
        while(feed.start>0){
            int current=feed.start;
            feed.start=Math.max(0,current-PhoneFeed.stride(3));
            feed.position(200,-1,3);
            assertEquals(0,feed.start%3);
            assertTrue(feed.start<current);
            assertTrue(current<=PhoneFeed.pageEnd(feed.start,200));
        }
    }
    @Test public void beyondOldLimitsAndBack(){
        PhoneFeed feed=new PhoneFeed();
        int count=167;
        for(int i=0;i<count;i++){
            feed.position(count,i);
            assertTrue(feed.start<=i && i<feed.start+PhoneFeed.SIZE);
            assertEquals(i/40<4,feed.more(count));
        }
        feed.position(27,-1);
        assertEquals(0,feed.start);
        assertFalse(feed.more(27));
    }
    @Test public void failedShelvesYieldOnceAndRemainRetryable(){
        PhoneFeed feed=new PhoneFeed();
        MediaGroup first=group("first","a"),second=group("second","b");
        feed.offer(first);
        assertFalse(feed.defer(first,1));
        feed.offer(second);
        assertFalse(feed.defer(second,2));
        assertTrue(feed.defer(first,2));
        assertSame(second,feed.cursors.peekFirst());
        assertFalse(feed.defer(second,1));
        assertSame(first,feed.cursors.peekFirst());
        assertEquals(2,feed.cursors.size());
    }

    @Test public void repeatedContinuationDoesNotLoop(){
        PhoneFeed feed=new PhoneFeed();
        MediaGroup first=group("one","cursor");
        feed.offer(first);
        assertTrue(feed.more(17));
        assertSame(first,feed.cursors.removeFirst());
        feed.offer(group("two","cursor"));
        assertFalse(feed.more(17));
        feed.reset();
        feed.offer(first);
        assertTrue(feed.more(17));
    }
    @Test public void exhaustedPlaylistCursorKeepsEarlierMatches(){
        ContentService api=fixture(ContentService.class,(o,m,a)->{
            assertEquals("continueFeed",m.getName());
            return null;
        });
        List<MediaItem> rows=PhoneFeed.playlists(api,group("Concerts","cursor"),"concert");
        assertEquals(1,rows.size());
        assertEquals("Concerts",rows.get(0).getTitle());
    }
    @Test(expected=IllegalStateException.class)
    public void playlistFetchFailureStillReachesRetry(){
        ContentService api=fixture(ContentService.class,(o,m,a)->{
            assertEquals("continueFeed",m.getName());
            throw new IllegalStateException("Page unavailable");
        });
        PhoneFeed.playlists(api,group("Concerts","cursor"),"concert");
    }
    @Test public void playlistSearchIncludesLaterGroups(){
        ContentService api=fixture(ContentService.class,(o,m,a)->group("Acoustic sessions","cursor"));
        List<MediaItem> result=PhoneFeed.playlists(api,group("Concerts","cursor"),"acoustic");
        assertEquals(1,result.size());
        assertEquals("Acoustic sessions",result.get(0).getTitle());
    }
    @Test public void effectiveWatchMode(){
        assertTrue(PhoneFeed.threshold(true,true,90).endsWith("any progress"));
        assertTrue(PhoneFeed.threshold(false,false,90).endsWith("off"));
        assertTrue(PhoneFeed.threshold(false,true,90).endsWith("90%"));
    }

    @Test public void originalTitlesWorkWithAndWithoutCommunityThumbnails(){
        Video v=Video.from("id");
        v.title="Translated";
        v.altCardImageUrl="thumb";
        v.deArrowTitle="Community";
        v.unlocalizedTitle="Original";
        for(boolean thumbnails:new boolean[]{false,true}){
            PhoneFeed.TitleSource.choose(true,thumbnails,false).retain(v);
            assertEquals("Original",v.getTitle());
            assertEquals("thumb",v.altCardImageUrl);
        }
        PhoneFeed.TitleSource.choose(false,false,false).retain(v);
        assertEquals("Translated",v.getTitle());
        assertEquals(PhoneFeed.TitleSource.COMMUNITY,PhoneFeed.TitleSource.choose(true,true,true));
    }

    @Test public void originalTitleBatchSkipsCachedIdsAndIsolatesUnavailableTitles(){
        List<String> requested=Collections.synchronizedList(new ArrayList<>());
        MediaItemService api=fixture(MediaItemService.class,(o,m,a)->{
            assertEquals("getUnlocalizedTitleObserve",m.getName());
            requested.add((String)a[0]);
            if(a[0].equals("failed"))return Observable.error(new IllegalStateException());
            return Observable.just(a[0].equals("blank")?" ":"Original");
        });
        Video cached=Video.from("cached"), target=Video.from("target");
        cached.unlocalizedTitle="Previously loaded";
        List<Video> window=Arrays.asList(cached,Video.from("failed"),Video.from("blank"),target,target);
        Map.Entry<Video,String> result=PhoneFeed.originalTitles(api,window).blockingSingle();
        assertSame(target,result.getKey());
        assertEquals("Original",result.getValue());
        Collections.sort(requested);
        assertEquals(Arrays.asList("blank","failed","target"),requested);
    }

    @Test public void leavingFeedCancelsOriginalTitleBatch() throws Exception {
        io.reactivex.subjects.PublishSubject<String> waiting=io.reactivex.subjects.PublishSubject.create();
        List<String> calls=Collections.synchronizedList(new ArrayList<>());
        java.util.concurrent.CountDownLatch started=new java.util.concurrent.CountDownLatch(2);
        MediaItemService api=fixture(MediaItemService.class,(o,m,a)->{
            calls.add((String)a[0]);
            return waiting.doOnSubscribe(d->started.countDown());
        });
        List<Video> window=Arrays.asList(Video.from("a"),Video.from("b"),Video.from("c"));
        io.reactivex.observers.TestObserver<Map.Entry<Video,String>> observer=PhoneFeed.originalTitles(api,window).test();
        assertTrue(started.await(5,java.util.concurrent.TimeUnit.SECONDS));
        Collections.sort(calls);
        assertEquals(Arrays.asList("a","b"),calls);
        observer.dispose();
        assertFalse(waiting.hasObservers());
        waiting.onNext("late");
        observer.assertNoValues();
        assertEquals(2,calls.size());
    }
}
