package com.liskovsoft.smartyoutubetv2.tv.ui.browse;
import android.app.*;
import android.view.*;
import android.widget.*;
import com.liskovsoft.mediaserviceinterfaces.data.MediaGroup;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import java.util.*;
import java.lang.reflect.*;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28,application=Application.class,qualifiers="w360dp-h740dp-port-mdpi")
public class FilterFlowRegressionTest {
    Activity host;PhoneScreen screen;ViewGroup feed;
    @Before public void init()throws Exception{
        host=Robolectric.buildActivity(Activity.class).get();host.getWindow().setContentView(new FrameLayout(host));
        com.liskovsoft.sharedutils.prefs.GlobalPreferences.instance(host);
        Constructor<PhoneScreen> ctor=PhoneScreen.class.getDeclaredConstructor(Activity.class);
        ctor.setAccessible(true);screen=ctor.newInstance(host);feed=(ViewGroup)field("feed");
    }
    Object field(String name)throws Exception{Field f=PhoneScreen.class.getDeclaredField(name);f.setAccessible(true);return f.get(screen);}
    Video sample(int i){
        Video v=Video.from(String.format(Locale.ROOT,"v%010d",i));
        v.cardImageUrl="android.resource://android/"+android.R.drawable.ic_media_play;
        v.title="Synthetic "+i;
        return v;
    }
    void measure(View item,int width){
        item.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(0,View.MeasureSpec.UNSPECIFIED));
        item.layout(0,0,width,item.getMeasuredHeight());
    }
    @Test @SuppressWarnings("unchecked")
    public void unchangedFiltersKeepHomeViewsAndExternalChangesApplyOnce() throws Exception {
        com.liskovsoft.sharedutils.prefs.GlobalPreferences.instance(host);
        Field page=PhoneScreen.class.getDeclaredField("page");
        page.setAccessible(true);page.setInt(screen,0);
        ((PhonePages)field("pages")).visit(0,"");
        ((List<Video>)field("videos")).add(sample(1));
        FeedOptions options=(FeedOptions)field("options");
        FeedOptions external=new FeedOptions(host);
        options.save(host);
        screen.feedLoader.redraw();
        View original=feed.getChildAt(0);
        assertNotNull(original);
        screen.feedLoader.refreshFiltersIfChanged();
        assertSame(original,feed.getChildAt(0));
        external.read();
        external.f.shorts=!external.f.shorts;
        external.save(host);
        screen.feedLoader.refreshFiltersIfChanged();
        View updated=feed.getChildAt(0);
        assertNotSame(original,updated);
        assertEquals(external.f.shorts,options.f.shorts);
        screen.feedLoader.refreshFiltersIfChanged();
        assertSame(updated,feed.getChildAt(0));
    }

    @Test @SuppressWarnings("unchecked")
    public void syncedFilterWhileHomeIsLoadingAppliesToFirstShelf() throws Exception {
        com.liskovsoft.sharedutils.prefs.GlobalPreferences.instance(host);
        Field page=PhoneScreen.class.getDeclaredField("page");
        page.setAccessible(true);page.setInt(screen,0);
        ((PhonePages)field("pages")).visit(0,"");
        FeedOptions options=(FeedOptions)field("options");
        options.f.shorts=false;
        assertTrue(options.save(host));
        screen.feedLoader.refreshFiltersIfChanged();

        FeedOptions external=new FeedOptions(host);
        external.f.shorts=true;
        assertTrue(external.save(host));
        screen.feedLoader.refreshFiltersIfChanged();
        Video hidden=sample(1),visible=sample(2);
        hidden.isShorts=true;
        ((List<Video>)field("videos")).addAll(Arrays.asList(hidden,visible));
        screen.feedWindow.renderWindow();
        assertEquals(Collections.singletonList(visible),field("visibleFeed"));
        View first=feed.getChildAt(0);
        screen.feedLoader.refreshFiltersIfChanged();
        assertSame(first,feed.getChildAt(0));
        assertEquals(Collections.singletonList(visible),field("visibleFeed"));
    }

    private MediaGroup shelf(Video video){
        return (MediaGroup)Proxy.newProxyInstance(MediaGroup.class.getClassLoader(),new Class[]{MediaGroup.class},(o,m,a)->
                "getMediaItems".equals(m.getName())?Collections.singletonList(
                    com.liskovsoft.smartyoutubetv2.common.app.models.data.SimpleMediaItem.from(video)):null);
    }

    @Test @SuppressWarnings("unchecked")
    public void cachedHomeWaitsForFirstEligibleShelfBeforeReplacingOldResults() throws Exception {
        org.robolectric.util.ReflectionHelpers.setField(screen,"page",0);
        ((PhonePages)field("pages")).visit(0,"");
        ((FeedOptions)field("options")).f.shorts=true;
        List<Video> raw=(List<Video>)field("videos");
        raw.add(sample(1));
        Video hidden=sample(2),visible=sample(3);
        hidden.isShorts=true;
        io.reactivex.subjects.PublishSubject<List<MediaGroup>> refresh=io.reactivex.subjects.PublishSubject.create();
        io.reactivex.functions.Function<? super io.reactivex.Scheduler,? extends io.reactivex.Scheduler> previous=
                io.reactivex.plugins.RxJavaPlugins.getIoSchedulerHandler();
        try{
            io.reactivex.plugins.RxJavaPlugins.setIoSchedulerHandler(s->io.reactivex.schedulers.Schedulers.trampoline());
            screen.feedLoader.loadFeed(refresh,true);
        }finally{io.reactivex.plugins.RxJavaPlugins.setIoSchedulerHandler(previous);}
        try{
            refresh.onNext(Collections.singletonList(shelf(hidden)));
            Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
            assertEquals(sample(1).videoId,raw.get(0).videoId);
            refresh.onNext(Collections.singletonList(shelf(visible)));
            Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
            assertEquals(visible.videoId,raw.get(0).videoId);
            assertEquals(1,raw.size());
        }finally{((io.reactivex.disposables.Disposable)field("loading")).dispose();}
    }

    @Test @SuppressWarnings("unchecked")
    public void filteredHomeContinuesUntilFirstVisibleCard() throws Exception {
        com.liskovsoft.sharedutils.prefs.GlobalPreferences.instance(host);
        Field page=PhoneScreen.class.getDeclaredField("page");
        page.setAccessible(true);page.setInt(screen,0);
        PhoneFeed window=((PhonePages)field("pages")).visit(0,"").feed;
        ((FeedOptions)field("options")).f.shorts=true;
        List<Video> raw=(List<Video>)field("videos");
        Video hidden=sample(1);
        hidden.isShorts=true;
        raw.add(hidden);
        screen.feedWindow.renderWindow();
        assertEquals(false,screen.feedWindow.needsNextPage());
        MediaGroup shelf=(MediaGroup)Proxy.newProxyInstance(MediaGroup.class.getClassLoader(),
                new Class[]{MediaGroup.class},(o,m,a)->m.getName().equals("getNextPageKey")?"next":null);
        window.offer(shelf);
        assertEquals(true,screen.feedWindow.needsNextPage());
        window.cursors.removeFirst();
        window.offer(shelf);
        assertEquals(false,screen.feedWindow.needsNextPage());

        Video match=sample(2);
        match.videoId="fixture-2";
        raw.add(match);
        ((List<Video>)field("visibleFeed")).add(match);
        screen.feedWindow.appendCards();
        assertEquals(false,field("first"));
        assertEquals(1,feed.getChildCount());
        assertEquals(match.videoId,feed.getChildAt(0).getTag());
        assertEquals(2,raw.size());
    }

    @Test public void repeatedShelfScansOldRowsOnlyOnceAndReplacesOnlyHiddenCopies() throws Exception {
        class CountingList extends PhoneFeed.Rows{
            int reads;
            @Override public Video get(int index){reads++;return super.get(index);}
        }
        CountingList rows=new CountingList();
        Set<String> ids=new HashSet<>();
        for(int i=0;i<500;i++){
            Video video=sample(i);
            video.isShorts=i==470 || i==490;
            ids.add(video.videoId);
            rows.add(video);
        }
        FeedOptions options=(FeedOptions)field("options");
        options.f.shorts=true;
        PhoneFeed.Merge merge=new PhoneFeed.Merge(rows,ids,options);
        for(int i=499;i>=460;i--)merge.add(sample(i));
        Video newShort=sample(500);
        newShort.isShorts=true;
        merge.add(newShort);
        merge.add(sample(500));
        assertTrue("Single index pass and one lookup per duplicate",rows.reads<=541);
        assertEquals(Arrays.asList(470,490),new ArrayList<>(merge.replaced.keySet()));
        assertEquals(501,rows.size());
        assertFalse(rows.get(470).isShorts);
        assertFalse(rows.get(500).isShorts);
        assertEquals(501,ids.size());

        rows.reads=0;
        for(int page=0;page<3;page++){
            PhoneFeed.Merge next=new PhoneFeed.Merge(rows,ids,options);
            next.add(sample(501+page));
            next.add(sample(501+page));
            next.add(sample(470));
            assertTrue(next.replaced.isEmpty());
        }
        assertEquals("Only the two duplicate lookups per page read old rows",6,rows.reads);
    }

    @Test public void feedbackRemovalAndRefreshInvalidateDuplicatePositions() throws Exception {
        FeedOptions options=(FeedOptions)field("options");
        options.f.shorts=true;
        PhoneFeed.Rows rows=new PhoneFeed.Rows();
        Set<String> ids=new HashSet<>();
        PhoneFeed.Merge first=new PhoneFeed.Merge(rows,ids,options);
        Video hidden=sample(2);
        hidden.isShorts=true;
        first.add(sample(1));
        first.add(hidden);
        first.add(sample(3));
        first.add(sample(3));
        Iterator<Video> it=rows.iterator();
        it.next();
        it.remove();
        PhoneFeed.Merge next=new PhoneFeed.Merge(rows,ids,options);
        next.add(sample(2));
        assertEquals(Collections.singleton(0),next.replaced.keySet());
        assertFalse(rows.get(0).isShorts);
        assertEquals(sample(3).videoId,rows.get(1).videoId);

        rows.clear();
        rows.addAll(Arrays.asList(sample(3),hidden));
        PhoneFeed.Merge refreshed=new PhoneFeed.Merge(rows,ids,options);
        refreshed.add(sample(2));
        assertEquals(Collections.singleton(1),refreshed.replaced.keySet());
        assertFalse(rows.get(1).isShorts);
    }

    @Test public void duplicateShelvesCannotResurrectWatchedVideos() throws Exception {
        FeedOptions options=(FeedOptions)field("options");
        options.f.hideWatched=true;
        options.f.freshOnly=false;
        options.f.threshold=90;
        for(boolean highFirst:new boolean[]{true,false}){
            PhoneFeed.Rows rows=new PhoneFeed.Rows();
            java.util.Set<String> seen=new java.util.HashSet<>();
            Video first=sample(1),second=sample(1);
            first.percentWatched=highFirst?99:10;
            second.percentWatched=highFirst?10:99;
            new PhoneFeed.Merge(rows,seen,options).add(first);
            PhoneFeed.Merge incoming=new PhoneFeed.Merge(rows,seen,options);
            incoming.add(second);
            assertEquals(1,rows.size());
            assertFalse(options.accept(rows.get(0),0));
            assertEquals(!highFirst,incoming.visibilityChanged);
            options.f.hideWatched=false;
            assertTrue(options.accept(rows.get(0),0));
            options.f.hideWatched=true;
        }
    }

    @Test public void onlyHomeMergesProgressWithinOneBatch() throws Exception {
        FeedOptions options=(FeedOptions)field("options");
        options.f.hideWatched=true;
        options.f.freshOnly=false;
        options.f.threshold=90;
        for(boolean home:new boolean[]{true,false}){
            PhoneFeed.Rows rows=new PhoneFeed.Rows();
            PhoneFeed.Merge batch=new PhoneFeed.Merge(rows,new HashSet<>(),home?options:null);
            Video first=sample(2),last=sample(2);
            first.percentWatched=10;
            last.percentWatched=90;
            batch.add(first);
            batch.add(last);
            assertSame(first,rows.get(0));
            assertEquals(home?90f:10f,first.getFeedProgress(),0f);
            assertFalse(batch.visibilityChanged);
        }
    }

    @Test public void allFilteredDoesNotDropRawPage() throws Exception {
        Field page=PhoneScreen.class.getDeclaredField("page");
        page.setAccessible(true);page.setInt(screen,0);
        PhonePages pages=(PhonePages)field("pages");
        PhonePages.Page home=pages.visit(0,"");
        List<Video> raw=(List<Video>)field("videos");
        FeedOptions options=(FeedOptions)field("options");
        options.f.shorts=true;
        for(int i=0;i<60;i++){
            Video row=sample(i);row.isShorts=true;raw.add(row);if(i<40)home.items.add(row);
        }
        screen.feedWindow.renderWindow();
        screen.navigationUi.rememberPage();
        assertTrue(((List<?>)field("visibleFeed")).isEmpty());
        pages.visit(1,"");
        assertEquals("Tab return should retain the full raw list",60,pages.visit(0,"").items.size());
    }
}
