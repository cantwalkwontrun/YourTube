package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import com.liskovsoft.mediaserviceinterfaces.ContentService;
import com.liskovsoft.mediaserviceinterfaces.data.MediaGroup;
import com.liskovsoft.mediaserviceinterfaces.data.MediaItem;
import java.lang.reflect.Proxy;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class PhoneFeedTest {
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
}
