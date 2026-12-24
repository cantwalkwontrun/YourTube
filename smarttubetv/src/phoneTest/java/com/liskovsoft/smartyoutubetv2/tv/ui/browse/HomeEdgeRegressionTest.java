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

public class HomeEdgeRegressionTest {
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
    @Test public void failedHomeCannotLookLikeSuccess(){
        ContentService api=service(Observable.error(new RuntimeException("no home")),Observable.just(group("sub")));
        HomeRefresh result=HomeRefresh.request(api,true,Collections.singleton("old")).blockingFirst();
        assertTrue("Failed Home returned "+result.groups.size()+" group(s) for replacement",result.groups.isEmpty());
    }
}
