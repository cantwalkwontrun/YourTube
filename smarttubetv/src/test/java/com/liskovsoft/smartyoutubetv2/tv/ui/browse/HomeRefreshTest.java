package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import com.liskovsoft.mediaserviceinterfaces.ContentService;
import com.liskovsoft.mediaserviceinterfaces.data.MediaGroup;
import com.liskovsoft.mediaserviceinterfaces.data.MediaItem;
import java.lang.reflect.Proxy;
import java.util.*;
import io.reactivex.Observable;
import io.reactivex.subjects.PublishSubject;
import org.junit.Test;
import static org.junit.Assert.*;

public class HomeRefreshTest {
    private static MediaGroup group(String... ids) {
        List<MediaItem> items=new ArrayList<>();
        for(String id:ids) items.add((MediaItem)Proxy.newProxyInstance(MediaItem.class.getClassLoader(),
            new Class[]{MediaItem.class},(o,m,a)->m.getName().equals("getVideoId")?id:null));
        return (MediaGroup)Proxy.newProxyInstance(MediaGroup.class.getClassLoader(),new Class[]{MediaGroup.class},(o,m,a)->{
            switch(m.getName()){
                case "getMediaItems":return items;
                case "isEmpty":return items.isEmpty();
                case "getNextPageKey":return "more";
                default:return null;
            }
        });
    }
    private int calls;
    private ContentService service(Observable<List<MediaGroup>> home,Observable<MediaGroup> subs) {
        return (ContentService)Proxy.newProxyInstance(ContentService.class.getClassLoader(),new Class[]{ContentService.class},(o,m,a)->{
            switch(m.getName()){
                case "getHomeObserve":return home;
                case "getSubscriptionsObserve":calls++;return subs;
                default:throw new AssertionError(m.getName());
            }
        });
    }
    @Test public void laterShelvesAndUploadsDespiteFirstCursor() {
        List<MediaGroup> first=Collections.singletonList(group("old"));
        List<MediaGroup> next=Collections.singletonList(group("a","b","c","d"));
        ContentService api=service(Observable.just(first,next),Observable.just(group("b","sub")));
        HomeRefresh batch=HomeRefresh.request(api,true,Collections.singleton("old")).blockingFirst();
        assertEquals(3,batch.groups.size());
        assertEquals(Arrays.asList("a","b","c","sub","d","old"),
            batch.rank(Arrays.asList("old","a","b","c","d","b","sub"),Collections.singleton("old"),id->id));
        assertEquals(1,calls);
    }
    @Test public void requestSnapshotsTheLiveFeedBeforeSubscription(){
        String[] ids=new String[16];
        for(int i=0;i<ids.length;i++)ids[i]="video"+i;
        Set<String> known=new HashSet<>(Arrays.asList(ids));
        ContentService api=service(Observable.just(Collections.singletonList(group(ids)),
                Collections.singletonList(group("later"))),Observable.never());
        Observable<HomeRefresh> request=HomeRefresh.request(api,false,known);
        known.clear();
        assertEquals(2,request.blockingFirst().groups.size());
    }
    @Test public void noRequestsForAnonymousSubscriptionsOrGenericFeeds(){
        ContentService api=service(Observable.just(Collections.singletonList(group("a"))),Observable.never());
        HomeRefresh batch=HomeRefresh.request(api,false,Collections.emptySet()).blockingFirst();
        assertEquals(0,calls);
        assertEquals(1,batch.groups.size());
    }
    @Test public void unchangedRecommendationsKeepOrderAndNewUploadsDoNotTakeOver(){
        HomeRefresh batch=new HomeRefresh(Collections.singletonList(group("a","b","c")),
                Collections.singletonList(group("s","t","u","v")));
        List<String> ids=Arrays.asList("a","b","c","s","t","u","v");
        assertEquals(Arrays.asList("s","a","b","c","t","u","v"),
                batch.rank(ids,new HashSet<>(ids.subList(0,3)),id->id));
        List<String> same=batch.rank(ids,new HashSet<>(ids),id->id);
        assertEquals(same,batch.rank(same,new HashSet<>(ids),id->id));
    }
    @Test public void failureKeepsSuccessfulBatchesAndPagingStops(){
        Observable<List<MediaGroup>> partial=Observable.just(Collections.singletonList(group("a")))
                .concatWith(Observable.error(new RuntimeException()));
        ContentService api=service(partial,Observable.error(new RuntimeException()));
        assertEquals(1,HomeRefresh.request(api,true,Collections.emptySet()).blockingFirst().groups.size());
        api=service(Observable.just(Collections.singletonList(group("a"))).repeat(),Observable.empty());
        assertEquals(3,HomeRefresh.request(api,true,Collections.emptySet()).blockingFirst().groups.size());
    }
    @Test public void slowSubscriptionsCannotHoldRecommendationsIndefinitely(){
        io.reactivex.schedulers.TestScheduler clock=new io.reactivex.schedulers.TestScheduler();
        io.reactivex.plugins.RxJavaPlugins.setComputationSchedulerHandler(ignored->clock);
        try{
            ContentService api=service(Observable.just(Collections.singletonList(group("a"))),Observable.never());
            io.reactivex.observers.TestObserver<HomeRefresh> request=HomeRefresh.request(api,true,Collections.emptySet()).test();
            request.assertNoValues();
            clock.advanceTimeBy(4,java.util.concurrent.TimeUnit.SECONDS);
            request.assertComplete().assertValue(batch->batch.groups.size()==1);
        } finally { io.reactivex.plugins.RxJavaPlugins.setComputationSchedulerHandler(null); }
    }
    @Test public void visibleUploadsCannotRescueFilteredRecommendations(){
        MediaGroup hidden=group("same","hidden");
        MediaGroup uploads=group("same","upload");
        HomeRefresh batch=new HomeRefresh(Collections.singletonList(hidden),Collections.singletonList(uploads));
        assertFalse(batch.hasRecommendation((shelf,item)->shelf==uploads));
        assertFalse(batch.hasRecommendation((shelf,item)->"upload".equals(item.getVideoId())));
        assertTrue(batch.hasRecommendation((shelf,item)->"same".equals(item.getVideoId())));
    }
    @Test public void failedHomeDoesNotBecomeSubscriptions(){
        ContentService api=service(Observable.error(new RuntimeException()),Observable.just(group("upload")));
        assertTrue(HomeRefresh.request(api,true,Collections.singleton("old")).blockingFirst().groups.isEmpty());
    }
    @Test public void navigatingAwayCancelsBothRequests(){
        PublishSubject<List<MediaGroup>> home=PublishSubject.create();
        PublishSubject<MediaGroup> subs=PublishSubject.create();
        io.reactivex.observers.TestObserver<HomeRefresh> request=HomeRefresh.request(service(home,subs),true,Collections.emptySet()).test();
        assertTrue(home.hasObservers() && subs.hasObservers());
        request.dispose();
        assertFalse(home.hasObservers() || subs.hasObservers());
        request.assertNoValues();
    }
}
