package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import com.liskovsoft.mediaserviceinterfaces.ContentService;
import com.liskovsoft.mediaserviceinterfaces.data.MediaGroup;
import com.liskovsoft.mediaserviceinterfaces.data.MediaItem;
import java.lang.reflect.Proxy;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

@org.junit.runner.RunWith(org.robolectric.RobolectricTestRunner.class)
@org.robolectric.annotation.Config(sdk=28,application=android.app.Application.class)
@org.robolectric.annotation.LooperMode(org.robolectric.annotation.LooperMode.Mode.PAUSED)
public class FeedRulesRegressionTest {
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
    @Test public void playlistWorker() throws Exception {
        java.util.concurrent.atomic.AtomicReference<Thread> worker=new java.util.concurrent.atomic.AtomicReference<>();
        ContentService api=fixture(ContentService.class,(o,m,a)->{
            worker.set(Thread.currentThread());
            return group("Acoustic sessions",null);
        });
        io.reactivex.observers.TestObserver<List<MediaItem>> observer=PhoneFeed.playlistResults(api,com.liskovsoft.sharedutils.rx.RxHelper.fromCallable(()->group("Concerts","cursor")),"acoustic")
            .subscribeOn(io.reactivex.schedulers.Schedulers.io())
            .observeOn(io.reactivex.android.schedulers.AndroidSchedulers.mainThread()).test();
        for(int i=0;i<100 && observer.values().isEmpty();i++){
            Thread.sleep(10);
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
        }
        observer.assertNoErrors().assertValue(rows->rows.size()==1);
        assertNotSame("Playlist continuation dispatched on main",android.os.Looper.getMainLooper().getThread(),worker.get());
    }
    @Test public void spaceBudget() throws Exception {
        long mib=1024L*1024, free=266*mib, size=100*mib;
        try { PhoneDownloads.checkAdaptiveSpace(free,size); } catch(PhoneDownloads.StorageFull rejected){ return; }
        if(size>PhoneDownloads.budget(free-size))return;
        try { DownloadMux.checkSpace(free-size,size,size); }
        catch(PhoneDownloads.StorageFull expected){fail("Both gates pass before mux rejects the same space");}
    }
}
