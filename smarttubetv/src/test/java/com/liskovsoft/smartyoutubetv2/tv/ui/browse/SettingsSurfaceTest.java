package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import com.liskovsoft.smartyoutubetv2.common.app.models.data.SettingsItem;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.VideoGroup;
import com.liskovsoft.smartyoutubetv2.common.app.models.errors.ErrorFragmentData;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.OptionCategory;
import com.liskovsoft.smartyoutubetv2.common.app.views.BrowseView;
import com.liskovsoft.smartyoutubetv2.common.utils.AppDialogUtil;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.AppDialogPresenter;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.UiOptionItem;
import android.app.Application;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.service.VideoStateService;
import com.liskovsoft.smartyoutubetv2.common.utils.YourTubeDialog;
import android.view.KeyEvent;
import android.view.View;
import android.widget.FrameLayout;
import com.liskovsoft.mediaserviceinterfaces.data.MediaGroup;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.BrowseSection;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.SettingsGroup;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.BrowsePresenter;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.service.SidebarService;
import com.liskovsoft.smartyoutubetv2.common.prefs.AppPrefs;
import com.liskovsoft.smartyoutubetv2.common.prefs.PlayerData;
import com.liskovsoft.smartyoutubetv2.common.prefs.RemoteControlData;
import com.liskovsoft.smartyoutubetv2.common.misc.AppDataSourceManager;
import java.util.Collections;
import java.lang.reflect.Field;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28, application=Application.class,qualifiers="w1280dp-h720dp-land-mdpi")
public class SettingsSurfaceTest {
    @Test public void defaultShortcutsPutWatchLaterFirstAndKeepCustomOrder() throws Exception {
        org.json.JSONObject saved=new org.json.JSONObject().put("menuVersion",3);
        String defaults="Next,Last,Later,Save,Channel,Queue,Sponsor,Original,Options";
        assertEquals(defaults,SettingsSchema.menu(saved));
        assertEquals(defaults,SettingsSchema.menu(saved.put("menu",defaults.replace("Later,Save","Save,Later"))));
        assertEquals("Save,Next,Later",SettingsSchema.menu(saved.put("menu","Save,Next,Later")));
    }

    private static void layout(View view) {
        view.measure(View.MeasureSpec.makeMeasureSpec(1280,View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(720,View.MeasureSpec.EXACTLY));
        view.layout(0,0,1280,720);
    }

    @Test public void phoneBackOnlyClosesTheFocusedDialogAndReturnsToParent() {
        int[] returns={0};
        YourTubeDialog parent=new YourTubeDialog.Builder(surface.host).setTitle("SponsorBlock")
                .setNegativeButton("Close",null).show();
        parent.onWindowFocusChanged(true);
        YourTubeDialog child=new YourTubeDialog.Builder(surface.host).setTitle("Segments")
                .setBackAction(()->returns[0]++).setNegativeButton("Back",null).show();
        child.onWindowFocusChanged(true);
        parent.onWindowFocusChanged(false);
        assertTrue(YourTubeDialog.remoteBack());
        org.robolectric.shadows.ShadowLooper.shadowMainLooper().idle();
        assertEquals(1,returns[0]);
        assertFalse(child.isShowing());
        assertTrue(parent.isShowing());
        parent.onWindowFocusChanged(true);
        assertTrue(YourTubeDialog.remoteBack());
        assertFalse(parent.isShowing());
        assertFalse(YourTubeDialog.remoteBack());
    }

    private YourTubeSurface surface;
    private SettingsPanel panel;

    private org.robolectric.android.controller.ActivityController<BrowseActivity> controller;
    @org.junit.Before public void setup() throws Exception {
        controller=Robolectric.buildActivity(BrowseActivity.class);
        BrowseActivity host=controller.get();
        host.getWindow().setContentView(new FrameLayout(host));
        controller.visible();
        // The file-backed profile can outlive Robolectric's Activity sandbox.
        assertTrue(com.liskovsoft.smartyoutubetv2.common.prefs.AppPrefs.instance(host)
                .setProfileData(FeedOptions.KEY,"{}"));
        BrowseSection section=new BrowseSection(MediaGroup.TYPE_SETTINGS,"Settings",BrowseSection.TYPE_SETTINGS_GRID,-1);
        BrowsePresenter presenter=BrowsePresenter.instance(host);
        Field current=BrowsePresenter.class.getDeclaredField("mCurrentSection");
        current.setAccessible(true);
        current.set(presenter,section);
        surface=new YourTubeSurface(host,presenter,()->Collections.singletonList(section),pinned->{});
        surface.update(SettingsGroup.from(AppDataSourceManager.instance().getSettingItems(host),section));
        layout(surface);
        Field field=YourTubeSurface.class.getDeclaredField("panel");
        field.setAccessible(true);
        panel=(SettingsPanel)field.get(surface);
        assertTrue(panel.active());
    }
    @Test public void offlineHomeShowsConnectionMessageAndClearsItWhenVideosReturn() throws Exception {
        BrowseSection home=new BrowseSection(MediaGroup.TYPE_HOME,"Home",BrowseSection.TYPE_GRID,-1);
        Field current=BrowsePresenter.class.getDeclaredField("mCurrentSection");
        current.setAccessible(true);
        current.set(surface.presenter,home);
        com.liskovsoft.smartyoutubetv2.common.app.models.data.VideoGroup empty=
            com.liskovsoft.smartyoutubetv2.common.app.models.data.VideoGroup.from(home);
        empty.setAction(com.liskovsoft.smartyoutubetv2.common.app.models.data.VideoGroup.ACTION_REPLACE);
        surface.update(empty);
        surface.homeLoadFinished(new com.liskovsoft.smartyoutubetv2.common.app.models.errors.CategoryEmptyError(
            surface.host,new java.net.UnknownHostException("private.example")));
        layout(surface);
        Field field=YourTubeSurface.class.getDeclaredField("offline");
        field.setAccessible(true);
        android.widget.LinearLayout offline=(android.widget.LinearLayout)field.get(surface);
        assertTrue(offline.isShown());
        assertEquals("Offline",((android.widget.TextView)offline.getChildAt(0)).getText());
        com.liskovsoft.smartyoutubetv2.common.app.models.data.VideoGroup loaded=
            com.liskovsoft.smartyoutubetv2.common.app.models.data.VideoGroup.from(Collections.singletonList(
            com.liskovsoft.smartyoutubetv2.common.app.models.data.Video.from("sample")),home);
        loaded.setAction(com.liskovsoft.smartyoutubetv2.common.app.models.data.VideoGroup.ACTION_REPLACE);
        surface.update(loaded);
        layout(surface);
        assertFalse(offline.isShown());
    }

    private VideoGroup homeBatch(int action,Video... items) throws Exception {
        BrowseSection home=new BrowseSection(MediaGroup.TYPE_HOME,"Home",BrowseSection.TYPE_GRID,-1);
        org.robolectric.util.ReflectionHelpers.setField(surface.presenter,"mCurrentSection",home);
        VideoGroup group=VideoGroup.from(java.util.Arrays.asList(items),home);
        group.setAction(action);
        surface.update(group);
        surface.filter();
        layout(surface);
        return group;
    }

    private Video watched(String id,float percent) {
        Video v=Video.from(id);
        v.title=id;
        v.percentWatched=percent;
        org.robolectric.util.ReflectionHelpers.setField(v,"durationMs",100_000L);
        return v;
    }

    @Test public void prefetchCoversOneUnseenRowAndClampsAtEnd(){
        assertEquals(6,HomeLayoutPolicy.nextRow(0,6,3,25));
        assertEquals(9,HomeLayoutPolicy.nextRow(3,5,3,25));
        assertEquals(9,HomeLayoutPolicy.nextRow(3,6,3,10));
        assertEquals(-1,HomeLayoutPolicy.nextRow(6,4,3,10));
        assertEquals(-1,HomeLayoutPolicy.nextRow(0,0,3,25));
        assertEquals(-1,HomeLayoutPolicy.nextRow(0,3,0,25));
    }

    @Test public void measurementTileHasItsOwnStableRecyclePool() throws Exception {
        homeBatch(VideoGroup.ACTION_REPLACE,watched("alpha",0),watched("beta",0));
        android.widget.GridView grid=org.robolectric.util.ReflectionHelpers.getField(surface,"grid");
        assertEquals(2,grid.getAdapter().getViewTypeCount());
        assertTrue(grid.getAdapter().getItemViewType(0)!=grid.getAdapter().getItemViewType(1));
    }

    @Test public void homeThresholdAndFreshOnlyReachGridAndRecycledTiles() throws Exception {
        Video[] batch={watched("zero",0),watched("ten",10),watched("below",89),watched("near",89.9f),
                watched("exact",90),watched("above",99),watched("end",100),watched("unknown",-1),
                watched("half",50),watched("over",91)};
        surface.options.f.freshOnly=false;
        surface.options.markers=true;
        assertTrue(surface.options.save(surface.host));
        homeBatch(VideoGroup.ACTION_REPLACE,batch);
        assertEquals(java.util.Arrays.asList(batch[0],batch[1],batch[2],batch[3],batch[7],batch[8]),surface.cards);
        android.widget.GridView grid=org.robolectric.util.ReflectionHelpers.getField(surface,"grid");
        View tile=grid.getAdapter().getView(3,null,grid);
        android.widget.ProgressBar bar=org.robolectric.util.ReflectionHelpers.getField(tile,"watched");
        assertEquals(89,bar.getProgress());
        assertTrue(tile.getContentDescription().toString().contains("89% watched"));
        assertSame(tile,grid.getAdapter().getView(0,tile,grid));
        assertEquals(View.GONE,bar.getVisibility());
        assertEquals(0,bar.getProgress());
        assertFalse(tile.getContentDescription().toString().contains("% watched"));
        surface.options.f.threshold=50;
        assertTrue(surface.options.save(surface.host));
        surface.pause();
        surface.resume();
        assertEquals(java.util.Arrays.asList(batch[0],batch[1],batch[7]),surface.cards);
        surface.options.f.threshold=100;
        surface.filter();
        assertEquals(9,surface.cards.size());
        assertFalse(surface.cards.contains(batch[6]));
        surface.options.f.freshOnly=true;
        surface.filter();
        assertEquals(java.util.Arrays.asList(batch[0],batch[7]),surface.cards);
        surface.options.f.freshOnly=false;
        surface.options.f.hideWatched=false;
        surface.filter();
        assertEquals(java.util.Arrays.asList(batch),surface.cards);
    }

    @Test public void returningFromPlaybackReevaluatesTheCurrentCard() throws Exception {
        surface.options.f.freshOnly=false;
        assertTrue(surface.options.save(surface.host));
        Video card=watched("return001",-1);
        homeBatch(VideoGroup.ACTION_REPLACE,card);
        for (int pos:new int[]{89_900,90_000,10_000}) {
            surface.pause();
            VideoStateService.State state=
                    new VideoStateService.State(card,pos,100_000);
            surface.options.history.save(state);
            card.sync(state);
            surface.resume();
            layout(surface);
            assertEquals(pos<90_000,surface.cards.contains(card));
        }
        surface.pause();
        surface.options.history.removeByVideoId(card.videoId);
        surface.resume();
        android.widget.GridView grid=org.robolectric.util.ReflectionHelpers.getField(surface,"grid");
        View tile=grid.getAdapter().getView(0,null,grid);
        assertFalse(tile.getContentDescription().toString().contains("% watched"));
    }

    @Test public void playbackSyncPreservesHomeMetadataAndChannelRules() throws Exception {
        surface.options.f.freshOnly=false;
        surface.options.rules.put("blocked",new org.json.JSONObject().put("age",-1));
        assertTrue(surface.options.save(surface.host));
        Video hidden=watched("hidden001",0), card=watched("visible001",40);
        hidden.channelId="blocked";
        card.homeShelfTitle="Recommendations";
        card.deArrowTitle="Edited title";
        Video unknown=watched("unknown001",20);
        VideoGroup shelf=homeBatch(VideoGroup.ACTION_REPLACE,hidden,card,unknown);
        assertEquals(java.util.Arrays.asList(card,unknown),surface.cards);
        surface.pause();
        surface.resume();
        Video resolved=Video.from(unknown.videoId);
        resolved.channelId="blocked";
        VideoGroup sync=VideoGroup.from(java.util.Arrays.asList(Video.from(hidden.videoId),watched(card.videoId,10),resolved));
        sync.setAction(VideoGroup.ACTION_SYNC);
        surface.update(sync);
        org.robolectric.shadows.ShadowLooper clock=org.robolectric.shadows.ShadowLooper.shadowMainLooper();
        clock.idleFor(1,java.util.concurrent.TimeUnit.SECONDS);
        assertEquals(1,surface.cards.size());
        assertSame(hidden,surface.source.get(hidden.videoId));
        assertEquals("blocked",unknown.channelId);
        assertEquals(20f,unknown.percentWatched,0f);
        assertSame(card,surface.cards.get(0));
        assertSame(shelf,card.getGroup());
        assertEquals("Recommendations",card.homeShelfTitle);
        assertEquals("Edited title",card.deArrowTitle);
        assertEquals(40f,card.getFeedProgress(),0f);
        assertEquals(10f,card.percentWatched,0f);

        Video duplicate=watched(card.videoId,95);
        duplicate.unlocalizedTitle="Original title";
        sync=VideoGroup.from(Collections.singletonList(duplicate));
        sync.setAction(VideoGroup.ACTION_SYNC);
        surface.update(sync);
        clock.idleFor(1,java.util.concurrent.TimeUnit.SECONDS);
        assertTrue(surface.cards.isEmpty());
        assertSame(card,surface.source.get(card.videoId));
        assertEquals("Original title",card.unlocalizedTitle);
        assertEquals(95f,card.getFeedProgress(),0f);
    }

    @Test public void fullGridRechecksDuplicateOnlyPagesAndQueueSyncWithoutManualRefresh() throws Exception {
        surface.options.f.freshOnly=false;
        assertTrue(surface.options.save(surface.host));
        Video[] items=new Video[36];
        for (int i=0;i<items.length;i++) items[i]=watched("page"+i,i==1?99:0);
        VideoGroup original=homeBatch(VideoGroup.ACTION_REPLACE,items);
        android.widget.GridView grid=org.robolectric.util.ReflectionHelpers.getField(surface,"grid");
        grid.setSelection(22);
        layout(surface);
        original.add(watched("page0",90));
        original.setAction(VideoGroup.ACTION_APPEND);
        surface.update(original);
        org.robolectric.shadows.ShadowLooper clock=org.robolectric.shadows.ShadowLooper.shadowMainLooper();
        clock.idleFor(1,java.util.concurrent.TimeUnit.SECONDS);
        assertEquals(34,surface.cards.size());
        VideoGroup shelf=VideoGroup.from(Collections.singletonList(watched("page2",90)),original.getSection());
        shelf.setAction(VideoGroup.ACTION_APPEND);
        surface.update(shelf);
        clock.idleFor(1,java.util.concurrent.TimeUnit.SECONDS);
        assertEquals(33,surface.cards.size());
        VideoGroup synced=VideoGroup.from(Collections.singletonList(watched("page1",10)));
        synced.setAction(VideoGroup.ACTION_SYNC);
        surface.update(synced);
        clock.idleFor(1,java.util.concurrent.TimeUnit.SECONDS);
        assertEquals(33,surface.cards.size());
        grid.setSelection(0);
        layout(surface);
        assertEquals("page3",surface.cards.get(0).videoId);
    }

    @Test public void continuationDoesNotResurrectOrIgnoreWatchedDuplicates() throws Exception {
        surface.options.f.freshOnly=false;
        assertTrue(surface.options.save(surface.host));
        Video keep=watched("keep",0);
        homeBatch(VideoGroup.ACTION_REPLACE,keep,watched("first",99),watched("second",10));
        assertEquals(2,surface.cards.size());
        homeBatch(VideoGroup.ACTION_APPEND,watched("first",0),watched("second",90));
        assertEquals(Collections.singletonList(keep),surface.cards);
        homeBatch(VideoGroup.ACTION_REPLACE,watched("first",0),watched("second",10));
        assertEquals(2,surface.cards.size());
    }

    @Test public void homeUsesSurfaceWithoutBuildingHiddenAdapterRows() throws Exception {
        BrowseSection home=new BrowseSection(MediaGroup.TYPE_HOME,"Home",BrowseSection.TYPE_GRID,-1);
        Field current=BrowsePresenter.class.getDeclaredField("mCurrentSection");
        current.setAccessible(true);
        current.set(surface.presenter,home);
        BrowseFragment fragment=new BrowseFragment();
        org.robolectric.util.ReflectionHelpers.setField(fragment,"surface",surface);
        org.robolectric.util.ReflectionHelpers.setField(fragment,"mBrowsePresenter",surface.presenter);
        com.liskovsoft.smartyoutubetv2.common.app.models.data.VideoGroup empty=
                com.liskovsoft.smartyoutubetv2.common.app.models.data.VideoGroup.from(home);
        empty.setAction(com.liskovsoft.smartyoutubetv2.common.app.models.data.VideoGroup.ACTION_REPLACE);
        fragment.updateSection(empty);
        assertTrue(fragment.isEmpty());
        com.liskovsoft.smartyoutubetv2.common.app.models.data.Video item=
                com.liskovsoft.smartyoutubetv2.common.app.models.data.Video.from("sample");
        item.title="Initial";
        com.liskovsoft.smartyoutubetv2.common.app.models.data.VideoGroup batch=
                com.liskovsoft.smartyoutubetv2.common.app.models.data.VideoGroup.from(Collections.singletonList(item),home);
        batch.setAction(com.liskovsoft.smartyoutubetv2.common.app.models.data.VideoGroup.ACTION_APPEND);
        fragment.updateSection(batch);
        // Presenter checks synchronously, before the posted redraw and filtering.
        assertFalse(fragment.isEmpty());
        surface.filter();
        layout(surface);
        assertEquals(1,surface.cards.size());
        android.widget.GridView grid=org.robolectric.util.ReflectionHelpers.getField(surface,"grid");
        View recycled=grid.getAdapter().getView(0,null,grid);
        android.widget.TextView title=org.robolectric.util.ReflectionHelpers.getField(recycled,"title");
        assertEquals(2,title.getMaxLines());
        android.widget.LinearLayout details=org.robolectric.util.ReflectionHelpers.getField(recycled,"details");
        View portrait=details.getChildAt(0), lines=details.getChildAt(1);
        int width=View.MeasureSpec.makeMeasureSpec(440,View.MeasureSpec.EXACTLY);
        int height=View.MeasureSpec.makeMeasureSpec(0,View.MeasureSpec.UNSPECIFIED);
        details.measure(width,height);
        details.layout(0,0,440,details.getMeasuredHeight());
        assertTrue(Math.abs(portrait.getTop()+portrait.getBottom()-lines.getTop()-lines.getBottom())<=2);
        int reserved=details.getHeight();
        title.setText("Wrapped title\nsecond line");
        details.measure(width,height);
        details.layout(0,0,440,details.getMeasuredHeight());
        assertEquals(lines.getTop(),portrait.getTop());
        assertEquals(reserved,details.getHeight());
        item.title="Changed";
        grid.getAdapter().getView(0,recycled,grid);
        assertTrue(recycled.getContentDescription().toString().contains("Changed"));
        fragment.updateSection(empty);
        assertTrue(fragment.isEmpty());
    }

    @Test public void failedArtworkRetriesAreBoundedAndNewKeysLoadImmediately(){
        YourTubeSurface.ArtworkAttempt art=new YourTubeSurface.ArtworkAttempt();
        int requests=0;
        for(long now=0;now<60000;now+=1500)if(art.shouldLoad("one",null,320,false,now))requests++;
        assertEquals(3,requests);
        assertTrue(art.shouldLoad("two",null,320,false,60000));
        assertFalse(art.shouldLoad("two",null,320,true,90000));
        assertTrue(art.shouldLoad("two",null,480,true,90001));
        assertFalse(art.shouldLoad("two",null,480,true,90002));
        assertTrue(art.shouldLoad("two","backup",480,true,90003));
    }

    @Test public void filteredHomeOffersMorePagesEvenAfterAutomaticPagingStops() {
        BrowseSection home=new BrowseSection(MediaGroup.TYPE_HOME,"Home",BrowseSection.TYPE_GRID,-1);
        org.robolectric.util.ReflectionHelpers.setField(surface.presenter,"mCurrentSection",home);
        Video clip=Video.from("filtered");
        clip.isShorts=true;
        VideoGroup loaded=VideoGroup.from(Collections.singletonList(clip),home);
        loaded.setAction(VideoGroup.ACTION_REPLACE);
        surface.update(loaded);
        surface.options.f.shorts=true;
        java.util.List<VideoGroup> groups=org.robolectric.util.ReflectionHelpers.getField(surface,"groups");
        groups.add(new VideoGroup(){@Override public String getNextPageKey(){return "page-five";}});
        org.robolectric.util.ReflectionHelpers.setField(surface,"fillBudget",0);
        surface.filter();
        layout(surface);
        assertTrue(surface.cards.isEmpty());
        View empty=org.robolectric.util.ReflectionHelpers.getField(surface,"empty");
        assertTrue(empty.requestFocus());
        empty.performClick();
        android.app.Dialog dialog=org.robolectric.shadows.ShadowDialog.getLatestDialog();
        assertNotNull(dialog);
        try {
            for(String choice:new String[]{"Load more videos","Refresh Home","Change filters"}){
                java.util.ArrayList<View> matches=new java.util.ArrayList<>();
                dialog.getWindow().getDecorView().findViewsWithText(matches,choice,View.FIND_VIEWS_WITH_TEXT);
                assertEquals(choice,1,matches.size());
                assertTrue(matches.get(0).isFocusable());
            }
        } finally { dialog.dismiss(); }
        assertTrue(surface.options.f.shorts);
        assertTrue(surface.presenter.isHomeSection());
    }

    @org.robolectric.annotation.Implements(value=HomeRefresh.class,isInAndroidSdk=false)
    public static class RefreshProbe {
        static int calls;
        @org.robolectric.annotation.Implementation protected static io.reactivex.Observable<HomeRefresh> request(
                com.liskovsoft.mediaserviceinterfaces.ContentService service,boolean signedIn,java.util.Set<String> previous,FeedOptions options,
                HomeRefresh.Eligibility eligibility){
            calls++;
            return io.reactivex.Observable.never();
        }
    }

    @Test @Config(shadows=RefreshProbe.class)
    public void completedHoldRefreshesOnReleaseBeforeTheNextFrame() {
        BrowseSection home=new BrowseSection(MediaGroup.TYPE_HOME,"Home",BrowseSection.TYPE_GRID,-1);
        org.robolectric.util.ReflectionHelpers.setField(surface.presenter,"mCurrentSection",home);
        VideoGroup loaded=VideoGroup.from(Collections.singletonList(Video.from("sample")),home);
        loaded.setAction(VideoGroup.ACTION_REPLACE);
        surface.update(loaded);
        layout(surface);
        controller.windowFocusChanged(true);
        surface.onWindowFocusChanged(true);
        layout(surface);
        View grid=org.robolectric.util.ReflectionHelpers.getField(surface,"grid");
        assertTrue(grid.requestFocus());
        RefreshProbe.calls=0;
        int key=KeyEvent.KEYCODE_DPAD_UP;
        for(int duration:new int[]{899,910,900}){
            long start=android.os.SystemClock.uptimeMillis();
            assertTrue(grid.dispatchKeyEvent(new KeyEvent(start,start,KeyEvent.ACTION_DOWN,key,0)));
            KeyEvent release=new KeyEvent(start,start+duration,KeyEvent.ACTION_UP,key,0);
            if(duration==910)release=KeyEvent.changeFlags(release,KeyEvent.FLAG_CANCELED);
            assertTrue(grid.dispatchKeyEvent(release));
            assertEquals(duration==900?1:0,RefreshProbe.calls);
        }
        org.robolectric.shadows.ShadowLooper.shadowMainLooper().idleFor(1,java.util.concurrent.TimeUnit.SECONDS);
        assertEquals(1,RefreshProbe.calls);
    }

    @Test public void homeRefreshIsReachableAtBothEdges() throws Exception {
        BrowseSection home=new BrowseSection(MediaGroup.TYPE_HOME,"Home",BrowseSection.TYPE_GRID,-1);
        Field current=BrowsePresenter.class.getDeclaredField("mCurrentSection");
        current.setAccessible(true);
        current.set(surface.presenter,home);
        com.liskovsoft.smartyoutubetv2.common.app.models.data.VideoGroup loaded=
                com.liskovsoft.smartyoutubetv2.common.app.models.data.VideoGroup.from(Collections.singletonList(
                com.liskovsoft.smartyoutubetv2.common.app.models.data.Video.from("sample")),home);
        loaded.setAction(com.liskovsoft.smartyoutubetv2.common.app.models.data.VideoGroup.ACTION_REPLACE);
        surface.update(loaded);
        layout(surface);
        controller.windowFocusChanged(true);
        surface.onWindowFocusChanged(true);
        layout(surface);
        assertEquals(1,surface.cards.size());
        Field top=YourTubeSurface.class.getDeclaredField("refreshTop");
        Field end=YourTubeSurface.class.getDeclaredField("refreshEnd");
        Field grid=YourTubeSurface.class.getDeclaredField("grid");
        top.setAccessible(true);
        end.setAccessible(true);
        grid.setAccessible(true);
        View list=(View)grid.get(surface);
        list.requestFocus();
        assertEquals(View.INVISIBLE,((View)top.get(surface)).getVisibility());
        assertTrue(((View)end.get(surface)).isShown());
        list.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN,KeyEvent.KEYCODE_DPAD_DOWN));
        assertTrue(((View)end.get(surface)).hasFocus());
        list.requestFocus();
        int[] before=new int[2];list.getLocationInWindow(before);
        int height=list.getHeight();
        android.os.SystemClock.sleep(30000);
        surface.onWindowFocusChanged(true);
        layout(surface);
        assertFalse(((View)top.get(surface)).isShown());
        int[] after=new int[2];list.getLocationInWindow(after);
        assertEquals(before[1],after[1]);
        assertEquals(height,list.getHeight());
        assertTrue(list.hasFocus());
        list.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN,KeyEvent.KEYCODE_DPAD_UP));
        assertTrue(list.hasFocus());
        list.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_UP,KeyEvent.KEYCODE_DPAD_UP));
        assertFalse(list.hasFocus());
    }

    @org.junit.After public void dispose() {
        if (surface!=null) surface.dispose();
    }
    @Test public void sidebarReturnsOnLeftAndReleasesSpaceWhenHidden() {
        View rail=surface.getChildAt(0),main=surface.getChildAt(1);
        assertTrue(main.hasFocus());
        assertEquals(0,rail.getRight());
        assertEquals(1280,main.getWidth());
        assertTrue(surface.consume(new KeyEvent(KeyEvent.ACTION_DOWN,KeyEvent.KEYCODE_DPAD_LEFT)));
        layout(surface);
        assertTrue(rail.hasFocus());
        assertEquals(0,rail.getLeft());
        assertEquals(1280,main.getWidth());
        assertEquals(rail.getWidth(),main.getLeft());
        surface.options.pinSidebar=true;
        main.requestFocus();
        layout(surface);
        assertTrue(main.hasFocus());
        assertEquals(1280-rail.getWidth(),main.getWidth());
        assertEquals(0,rail.getLeft());
        surface.options.pinSidebar=false;
        surface.applySidebar();
        layout(surface);
        assertEquals(0,rail.getRight());
    }
    @Test @Config(qualifiers="de-rDE") public void translatedGridSearchHasItsOwnScope() {
        panel.query="Rastergröße";
        panel.refresh();
        layout(surface);
        assertNotNull(panel.rows.findViewWithTag("Bildschirm und Player/Rastergröße der Startseite"));
        assertNotNull(panel.rows.findViewWithTag("Konten und App/Darstellung der Mediathek"));
    }

    @Test @org.robolectric.annotation.LooperMode(org.robolectric.annotation.LooperMode.Mode.PAUSED)
    public void pauseSettlesBothPanesDuringSidebarReveal() {
        float scale=android.animation.ValueAnimator.getDurationScale();
        try {
            org.robolectric.shadows.ShadowValueAnimator.setDurationScale(1f);
            View rail=surface.getChildAt(0),main=surface.getChildAt(1);
            assertTrue(surface.consume(new KeyEvent(KeyEvent.ACTION_DOWN,KeyEvent.KEYCODE_DPAD_LEFT)));
            layout(surface);
            View focused=rail.findFocus();
            assertNotNull(focused);
            assertTrue(rail.getTranslationX()!=0f);
            assertTrue(main.getTranslationX()!=0f);
            surface.pause();
            assertEquals(0f,rail.getTranslationX(),0f);
            assertEquals(0f,main.getTranslationX(),0f);
            // A live animator would move the panes again on its next frame.
            org.robolectric.shadows.ShadowLooper.shadowMainLooper().idleFor(64,java.util.concurrent.TimeUnit.MILLISECONDS);
            assertEquals(0f,rail.getTranslationX(),0f);
            assertEquals(0f,main.getTranslationX(),0f);
            surface.resume();
            layout(surface);
            assertSame(focused,surface.findFocus());
        } finally {
            org.robolectric.shadows.ShadowValueAnimator.setDurationScale(scale);
        }
    }

    @Test public void repeatedRailSlidesKeepWidthAndRestoreSelection() {
        View main=surface.getChildAt(1);
        View target=panel.rows.findViewWithTag("Screen and player/Grid size");
        assertTrue(target.requestFocus());
        for (int i=0;i<10;i++) {
            assertTrue(surface.consume(new KeyEvent(KeyEvent.ACTION_DOWN,KeyEvent.KEYCODE_DPAD_LEFT)));
            layout(surface);
            assertEquals(1280,main.getWidth());
            surface.navigate(MediaGroup.TYPE_SETTINGS);
            layout(surface);
            assertTrue(target.hasFocus());
            assertEquals(0,main.getLeft());
        }
    }

    @Test public void everyLibraryPageUsesTheSurfaceAndBypassesHomeRules() throws Exception {
        Field current=BrowsePresenter.class.getDeclaredField("mCurrentSection");
        current.setAccessible(true);
        surface.options.f.hideWatched=true;
        surface.options.f.shorts=true;
        for(int id:new int[]{MediaGroup.TYPE_HISTORY,MediaGroup.TYPE_SUBSCRIPTIONS,
                MediaGroup.TYPE_USER_PLAYLISTS,MediaGroup.TYPE_PLAYBACK_QUEUE}) {
            BrowseSection library=new BrowseSection(id,"Library",BrowseSection.TYPE_GRID,-1);
            current.set(surface.presenter,library);
            com.liskovsoft.smartyoutubetv2.common.app.models.data.Video item=
                    com.liskovsoft.smartyoutubetv2.common.app.models.data.Video.from("example");
            item.percentWatched=100;item.isShorts=true;
            com.liskovsoft.smartyoutubetv2.common.app.models.data.VideoGroup group=
                    com.liskovsoft.smartyoutubetv2.common.app.models.data.VideoGroup.from(java.util.Arrays.asList(item,item),library);
            group.setAction(com.liskovsoft.smartyoutubetv2.common.app.models.data.VideoGroup.ACTION_REPLACE);
            surface.update(group);
            layout(surface);
            assertEquals(View.VISIBLE,surface.getVisibility());
            assertEquals(0f,surface.original.getAlpha(),0f);
            assertEquals(2,surface.cards.size());
            assertSame(item,surface.cards.get(0));
            surface.pause();surface.resume();layout(surface);
            assertEquals(2,surface.cards.size());
        }
    }
    @Test public void loadingNeverDisplaysAnIsolatedPlayerOrStaleCards() throws Exception {
        BrowseSection section=new BrowseSection(MediaGroup.TYPE_HISTORY,"History",BrowseSection.TYPE_GRID,-1);
        Field current=BrowsePresenter.class.getDeclaredField("mCurrentSection");
        current.setAccessible(true);
        current.set(surface.presenter,section);
        Field bodyField=YourTubeSurface.class.getDeclaredField("body");
        Field queueField=YourTubeSurface.class.getDeclaredField("queue");
        bodyField.setAccessible(true);
        queueField.setAccessible(true);
        com.liskovsoft.smartyoutubetv2.common.app.models.data.VideoGroup empty=
                com.liskovsoft.smartyoutubetv2.common.app.models.data.VideoGroup.from(section);
        empty.setAction(com.liskovsoft.smartyoutubetv2.common.app.models.data.VideoGroup.ACTION_REPLACE);
        surface.update(empty);
        layout(surface);
        View body=(View)bodyField.get(surface);
        View bar=(View)queueField.get(surface);
        assertEquals(View.INVISIBLE,body.getVisibility());
        assertEquals(View.GONE,bar.getVisibility());
        surface.homeLoadFinished(null);
        layout(surface);
        assertEquals(View.VISIBLE,body.getVisibility());
        surface.update(empty);
        assertEquals(View.INVISIBLE,body.getVisibility());
        com.liskovsoft.smartyoutubetv2.common.app.models.data.VideoGroup loaded=
                com.liskovsoft.smartyoutubetv2.common.app.models.data.VideoGroup.from(Collections.singletonList(
                com.liskovsoft.smartyoutubetv2.common.app.models.data.Video.from("sample")),section);
        loaded.setAction(com.liskovsoft.smartyoutubetv2.common.app.models.data.VideoGroup.ACTION_REPLACE);
        surface.update(loaded);
        layout(surface);
        assertEquals(View.VISIBLE,body.getVisibility());
        assertEquals(1,surface.cards.size());
        assertEquals(0,bar.getTop());
        android.view.ViewGroup controls=(android.view.ViewGroup)bar;
        View play=controls.getChildAt(3),next=controls.getChildAt(4);
        assertTrue(play instanceof android.widget.ImageButton);
        assertTrue(next instanceof android.widget.ImageButton);
        assertEquals("Play",play.getContentDescription());
        assertEquals("Next video",next.getContentDescription());
    }

    @Test public void dateCanBeHiddenWithoutHidingTheClock() throws Exception {
        Field date=YourTubeSurface.class.getDeclaredField("date");
        date.setAccessible(true);
        View row=panel.rows.findViewWithTag("Screen and player/Show date under clock");
        assertEquals(View.VISIBLE,((View)date.get(surface)).getVisibility());
        assertTrue(row.performClick());
        assertEquals(View.GONE,((View)date.get(surface)).getVisibility());
        assertFalse(new FeedOptions(surface.host).showDate);
    }

    @Test public void blankSettingsSearchFocusesTheFirstAction(){
        assertTrue(panel.search.requestFocus());
        assertTrue(panel.search.performClick());
        android.app.Dialog dialog=org.robolectric.shadows.ShadowDialog.getLatestDialog();
        android.widget.EditText edit=(android.widget.EditText)dialog.getCurrentFocus();
        edit.setText("   ");
        dialog.findViewById(android.R.id.button1).performClick();
        org.robolectric.shadows.ShadowLooper.shadowMainLooper().idle();
        assertEquals("",panel.query);
        assertNotNull(panel.rows.findFocus());
        assertTrue(panel.rows.findFocus().isClickable());
    }

    @Test public void backRestoresSearchPreferenceFocus() {
        View search=panel.rows.findViewWithTag("Search/Search preferences");
        assertNotNull(search);
        assertTrue(search.requestFocus());
        assertTrue(search.performClick());
        assertTrue(panel.pages.opened());
        assertTrue(panel.rows.getChildCount()>1);
        panel.pages.goBack();
        assertFalse(panel.pages.opened());
        assertEquals("Search/Search preferences",panel.rows.findFocus().getTag());
        assertNotNull(panel.rows.findViewWithTag("Screen and player/Grid size"));
    }

    @Test public void leavingAndReturningToRailRestoresTheSameSetting() {
        View grid=panel.rows.findViewWithTag("Screen and player/Grid size");
        assertTrue(grid.requestFocus());
        assertTrue(surface.consume(new KeyEvent(KeyEvent.ACTION_DOWN,KeyEvent.KEYCODE_DPAD_LEFT)));
        layout(surface);
        assertTrue(surface.getChildAt(0).hasFocus());
        surface.navigate(MediaGroup.TYPE_SETTINGS);
        layout(surface);
        assertTrue(grid.hasFocus());
    }
    @Test public void sleepTimerSearchRoutesToPlayerAndRestoresTheResult() {
        panel.query="Sleep timer";
        panel.refresh();
        layout(surface);
        assertNull(panel.rows.findViewWithTag("Accounts and app/General"));
        View player=panel.rows.findViewWithTag("Viewing/Player settings");
        assertNotNull(player);
        assertTrue(player.requestFocus());
        assertTrue(player.performClick());
        layout(surface);
        assertEquals("Player settings/Sleep timer",panel.rows.findFocus().getTag());
        panel.pages.goBack();
        assertEquals("Sleep timer",panel.query);
        assertEquals(player.getTag(),panel.rows.findFocus().getTag());
    }

    @Test public void removeAllDevicesDefaultsToCancelAndReturnsToItsParent() {
        assertTrue(panel.rows.findViewWithTag("Queue and casting/YouTube app only").performClick());
        String parent="YouTube app only/Remove all devices";
        assertTrue(panel.rows.findViewWithTag(parent).performClick());
        layout(surface);
        assertEquals(View.GONE,panel.search.getVisibility());
        assertEquals("Remove all devices/Cancel",panel.rows.findFocus().getTag());
        assertTrue(panel.rows.findViewWithTag("Remove all devices/Confirm").requestFocus());
        returnFromSidebarAfterResume();
        assertEquals("Remove all devices/Cancel",panel.rows.findFocus().getTag());
        assertTrue(panel.rows.findFocus().performClick());
        layout(surface);
        assertEquals(parent,panel.rows.findFocus().getTag());
        assertEquals(View.VISIBLE,panel.search.getVisibility());
    }

    @Test public void remoteControlSwitchReadsTheCurrentLinkStateOnResume() {
        RemoteControlData remote=RemoteControlData.instance(surface.host);
        boolean previous=remote.isDeviceLinkEnabled();
        try {
            remote.enableDeviceLink(false);
            assertTrue(panel.rows.findViewWithTag("Queue and casting/YouTube app only").performClick());
            for (boolean enabled:new boolean[]{false,true}) {
                // Add device enables linking outside the switch while this page stays open.
                if (enabled) {
                    surface.pause();
                    remote.enableDeviceLink(true);
                    surface.resume();
                }
                layout(surface);
                View row=panel.rows.findViewWithTag("YouTube app only/Remote control");
                android.view.accessibility.AccessibilityNodeInfo node=row.createAccessibilityNodeInfo();
                try {
                    assertTrue(node.isCheckable());
                    assertEquals(enabled,node.isChecked());
                } finally {
                    node.recycle();
                }
            }
        } finally {
            remote.enableDeviceLink(previous);
        }
    }

    @Test public void matchingChildGetsFocusButIsNotActivated() {
        String term="Disable OK button long press";
        panel.query=term;
        panel.refresh();
        layout(surface);
        View general=panel.rows.findViewWithTag("Accounts and app/General");
        assertNotNull(general);
        general.requestFocus();
        assertTrue(general.performClick());
        layout(surface);
        View category=panel.rows.findFocus();
        assertNotNull(category);
        assertEquals("General/More options",category.getTag());
        assertTrue(category.performClick());
        layout(surface);
        assertEquals("More options/"+term,panel.rows.findFocus().getTag());
        panel.pages.goBack();
        assertEquals("General/More options",panel.rows.findFocus().getTag());
        panel.pages.goBack();
        assertEquals(term,panel.query);
        assertEquals("Accounts and app/General",panel.rows.findFocus().getTag());
    }
    @Test public void sidebarDefaultsAreMinimalAndEveryOptionalSectionCanBeEditedTogether() {
        boolean tv="app.yourtube.tv".equals(surface.host.getPackageName());
        SidebarService sidebar=SidebarService.instance(surface.host);
        AppPrefs prefs=AppPrefs.instance(surface.host);
        String original=prefs.getSidebarData(false);
        android.app.Dialog editor=null;
        try {
            prefs.setSidebarData(false,"");
            sidebar.onProfileChanged();
            java.util.List<Integer> visible=new java.util.ArrayList<>();
            for (Video item:sidebar.getPinnedItems()) visible.add(item.sectionId);
            if (tv) {
                assertEquals(java.util.Arrays.asList(MediaGroup.TYPE_HOME,MediaGroup.TYPE_SUBSCRIPTIONS,
                        MediaGroup.TYPE_HISTORY,MediaGroup.TYPE_USER_PLAYLISTS,MediaGroup.TYPE_SETTINGS),visible);
            } else {
                // The shared test source also runs with mobile resources. Its legacy
                // section storage must not inherit the TV defaults.
                assertTrue(visible.contains(MediaGroup.TYPE_MUSIC));
                assertTrue(visible.contains(MediaGroup.TYPE_SHORTS));
            }
            View visibility=panel.rows.findViewWithTag("Screen and player/Auto-hide sidebar");
            View sections=panel.rows.findViewWithTag("Screen and player/Sidebar sections");
            assertEquals(panel.rows.indexOfChild(visibility)+1,panel.rows.indexOfChild(sections));
            sections.performClick();
            editor=org.robolectric.shadows.ShadowDialog.getLatestDialog();
            View root=editor.getWindow().getDecorView();
            for (int id:sidebar.getDefaultSections().values()) {
                View row=root.findViewWithTag(id);
                if (id==MediaGroup.TYPE_SETTINGS) {assertNull(row);continue;}
                assertTrue(row instanceof android.widget.CompoundButton);
                assertEquals(visible.contains(id),((android.widget.CompoundButton)row).isChecked());
            }
            root.findViewWithTag(MediaGroup.TYPE_SHORTS).performClick();
            root.findViewWithTag(MediaGroup.TYPE_HISTORY).performClick();
            assertTrue(editor.isShowing());
            sidebar.onProfileChanged();
            visible.clear();
            for (Video item:sidebar.getPinnedItems()) visible.add(item.sectionId);
            assertFalse(visible.contains(MediaGroup.TYPE_HISTORY));
            assertEquals(tv,visible.contains(MediaGroup.TYPE_SHORTS));
            if (tv) assertEquals(java.util.Arrays.asList(MediaGroup.TYPE_HOME,MediaGroup.TYPE_SHORTS,
                    MediaGroup.TYPE_SUBSCRIPTIONS,MediaGroup.TYPE_USER_PLAYLISTS,MediaGroup.TYPE_SETTINGS),visible);
        } finally {
            if (editor!=null) editor.dismiss();
            prefs.setSidebarData(false,original==null?"":original);
            sidebar.onProfileChanged();
        }
    }

    @Test @Config(qualifiers="en-rBY") public void sidebarOmitsNewsWherePresenterDoesNotProvideIt() {
        View sections=panel.rows.findViewWithTag("Screen and player/Sidebar sections");
        assertTrue(sections.performClick());
        android.app.Dialog editor=org.robolectric.shadows.ShadowDialog.getLatestDialog();
        try {
            View root=editor.getWindow().getDecorView();
            assertNotNull(root.findViewWithTag(MediaGroup.TYPE_HOME));
            assertNull(root.findViewWithTag(MediaGroup.TYPE_NEWS));
        } finally {
            editor.dismiss();
        }
    }

    @Test public void sidebarChoiceSurvivesReloadAndKeepsFocus() {
        for (boolean pinned:new boolean[]{true,false}) {
            View toggle=panel.rows.findViewWithTag("Screen and player/Auto-hide sidebar");
            assertTrue(toggle.requestFocus());
            assertTrue(toggle.performClick());
            layout(surface);
            assertEquals(pinned,new FeedOptions(surface.host).pinSidebar);
            assertEquals(pinned,surface.getChildAt(0).getRight()>0);
            assertEquals(toggle.getTag(),panel.rows.findFocus().getTag());
        }
    }

    @Test public void largeTextAndPinnedSidebarKeepLabelsAndHelpReachable() throws Exception {
        surface.options.layout=3;
        surface.options.text=3;
        surface.options.margin=4;
        surface.options.gridSize=4;
        surface.options.pinSidebar=true;
        surface.options.reduceMotion=true;
        assertTrue(surface.options.save(surface.host));
        assertEquals(4,new FeedOptions(surface.host).gridSize);
        panel.refresh();
        layout(surface);
        Field field=YourTubeSurface.class.getDeclaredField("panel");
        field.setAccessible(true);
        SettingsPanel rebuilt=(SettingsPanel)field.get(surface);
        View grid=rebuilt.rows.findViewWithTag("Screen and player/Grid size");
        assertTrue(grid.requestFocus());
        layout(surface);
        assertTrue(grid.getWidth()>280);
        assertTrue(grid.getHeight()>=60);
        assertTrue(grid.getContentDescription().toString().contains("5 across"));
        assertTrue(surface.getChildAt(0).getRight()>0);
        assertEquals(0,surface.getChildAt(0).getTranslationX(),0.01f);
    }

    @Test public void queryCannotSteerAConfirmation() {
        panel.query="fi";
        panel.pages.open(new SettingsItem("Profiles",()->{
            AppDialogPresenter p=AppDialogPresenter.instance(surface.host);
            p.appendSingleButton(UiOptionItem.from("Sofia",o->{
                p.appendStringsCategory("Sign out",java.util.Arrays.asList(
                        UiOptionItem.from("Cancel",v->{}),UiOptionItem.from("Confirm",v->fail())));
                p.showDialog("Sign out");
            }));
            p.showDialog("Profiles");
        }));
        assertTrue(panel.rows.findViewWithTag("Profiles/Sofia").performClick());
        layout(surface);
        assertEquals("Sign out/Cancel",panel.rows.findFocus().getTag());
        assertEquals(View.GONE,panel.search.getVisibility());
        panel.query="fi";
        panel.refresh();
        assertEquals("",panel.query);
        assertNotNull(panel.rows.findViewWithTag("Sign out/Cancel"));
    }

    @Test public void sidebarRestoresRebuiltSettingsAndReturnsToCancelOnConfirmation() {
        View setting=panel.rows.findViewWithTag("Screen and player/Grid size");
        assertTrue(setting.requestFocus());
        returnFromSidebarAfterResume();
        assertFalse(setting.isAttachedToWindow());
        assertTrue(panel.rows.findViewWithTag(setting.getTag()).hasFocus());

        panel.pages.open(new SettingsItem("Sign out",()->{
            AppDialogPresenter p=AppDialogPresenter.instance(surface.host);
            p.appendStringsCategory("Sign out",java.util.Arrays.asList(
                    UiOptionItem.from("Cancel",v->fail()),UiOptionItem.from("Confirm",v->fail())));
            p.showDialog("Sign out");
        }));
        layout(surface);
        assertEquals(View.GONE,panel.search.getVisibility());
        assertTrue(panel.rows.findViewWithTag("Sign out/Confirm").requestFocus());
        assertTrue(surface.consume(new KeyEvent(KeyEvent.ACTION_DOWN,KeyEvent.KEYCODE_DPAD_LEFT)));
        layout(surface);
        View nav=surface.getChildAt(0).findFocus();
        assertNotNull(nav);
        assertTrue(nav.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN,KeyEvent.KEYCODE_DPAD_RIGHT)));
        layout(surface);
        assertTrue(panel.rows.findViewWithTag("Sign out/Cancel").hasFocus());
        assertTrue(panel.rows.findViewWithTag("Sign out/Confirm").requestFocus());
        surface.pause();
        surface.resume();
        layout(surface);
        assertTrue(panel.rows.findViewWithTag("Sign out/Cancel").hasFocus());
        assertTrue(panel.rows.findViewWithTag("Sign out/Confirm").requestFocus());
        returnFromSidebarAfterResume();
        assertTrue(panel.rows.findViewWithTag("Sign out/Cancel").hasFocus());
    }

    private void returnFromSidebarAfterResume() {
        assertTrue(surface.consume(new KeyEvent(KeyEvent.ACTION_DOWN,KeyEvent.KEYCODE_DPAD_LEFT)));
        layout(surface);
        surface.pause();
        surface.resume();
        layout(surface);
        View nav=surface.getChildAt(0).findFocus();
        assertNotNull(nav);
        assertTrue(nav.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN,KeyEvent.KEYCODE_DPAD_RIGHT)));
        layout(surface);
    }

    @Test public void groupAndOptionSearchFocusesTheOptionWithoutSelectingIt() {
        panel.query="Choice Third";
        int[] picks={0};
        panel.pages.open(new SettingsItem("Sample",()->{
            AppDialogPresenter p=AppDialogPresenter.instance(surface.host);
            p.appendSingleSwitch(UiOptionItem.from("Enabled",o->{},false));
            p.appendRadioCategory("Choice",java.util.Arrays.asList(
                    UiOptionItem.from("First",o->picks[0]++,false),
                    UiOptionItem.from("Second",o->picks[0]++,true),
                    UiOptionItem.from("Third",o->picks[0]++,false)));
            p.showDialog("Sample");
        }));
        layout(surface);
        assertEquals("Sample/Choice",panel.rows.findFocus().getTag());
        assertTrue(panel.rows.findFocus().performClick());
        layout(surface);
        assertEquals("Choice/Third",panel.rows.findFocus().getTag());
        checkRadio("Second",true);
        checkRadio("Third",false);
        assertEquals(0,picks[0]);
    }

    @Test public void inheritedPickersApplyOnceAndRestoreTheirParent() {
        panel.query="Choice";
        boolean[] enabled={false};
        int[] picks={0};
        SettingsItem item=
                new SettingsItem("Sample",()->{
            AppDialogPresenter p=
                    AppDialogPresenter.instance(surface.host);
            p.appendSingleSwitch(UiOptionItem.from(
                    "Enabled",o->enabled[0]=o.isSelected(),false));
            p.appendRadioCategory("Choice",java.util.Arrays.asList(
                    UiOptionItem.from("First",o->picks[0]++,false),
                    UiOptionItem.from("Second",o->picks[0]++,true)));
            p.showDialog("Sample");
        });
        panel.pages.open(item);
        assertTrue(panel.rows.findViewWithTag("Sample/Enabled").performClick());
        assertTrue(enabled[0]);
        assertTrue(panel.rows.findViewWithTag("Sample/Choice").performClick());
        layout(surface);
        assertEquals("Choice/Second",panel.rows.findFocus().getTag());
        checkRadio("First",false);
        checkRadio("Second",true);
        assertTrue(panel.rows.findViewWithTag("Choice/First").performClick());
        assertEquals(1,picks[0]);
        assertEquals("Sample/Choice",panel.rows.findFocus().getTag());
        assertTrue(panel.rows.findViewWithTag("Sample/Choice").performClick());
        assertEquals("Choice/First",panel.rows.findFocus().getTag());
        checkRadio("First",true);
        checkRadio("Second",false);
        panel.pages.goBack();
        assertEquals(1,picks[0]);
    }

    private void checkRadio(String name,boolean checked) {
        View row=panel.rows.findViewWithTag("Choice/"+name);
        android.view.accessibility.AccessibilityNodeInfo node=row.createAccessibilityNodeInfo();
        assertEquals(android.widget.RadioButton.class.getName(),node.getClassName());
        assertTrue(node.isCheckable());
        assertEquals(checked,node.isChecked());
        node.recycle();
    }

    @Test public void everySynchronousGroupOpensInsideThePanel() {
        int groups=0;
        for (SettingsItem item:
                AppDataSourceManager.instance().getSettingItems(surface.host)) {
            if (item.imageResId==com.liskovsoft.smartyoutubetv2.common.R.drawable.settings_account) continue;
            panel.pages.open(item);
            layout(surface);
            assertTrue(item.title,panel.pages.opened());
            assertTrue(item.title,panel.rows.getChildCount()>1);
            assertTrue(item.title,panel.rows.hasFocus());
            panel.pages.finish();
            assertFalse(item.title,panel.pages.opened());
            groups++;
        }
        assertEquals(12,groups);
    }

    @Test public void tvCanUndoShortsSkippingWithoutChangingFrameRateMatching() {
        PlayerData player=PlayerData.instance(surface.host);
        boolean playback=player.isSkipShortsEnabled(),afr=player.skipShortsForAfr();
        try {
            player.setSkipShortsEnabled(true);
            player.setSkipShortsForAfr(true);
            panel.refresh();
            for(boolean enabled:new boolean[]{true,false}){
                View row=panel.rows.findViewWithTag("Viewing/Skip Shorts during playback");
                assertNotNull(row);
                android.view.accessibility.AccessibilityNodeInfo node=row.createAccessibilityNodeInfo();
                assertTrue(node.isCheckable());
                assertEquals(enabled,node.isChecked());
                node.recycle();
                assertTrue(row.performClick());
                assertEquals(!enabled,player.isSkipShortsEnabled());
                assertTrue(player.skipShortsForAfr());
            }
        } finally {
            player.setSkipShortsEnabled(playback);
            player.setSkipShortsForAfr(afr);
        }
    }

    @Test public void rememberSpeedReopensWithOnlyTheChosenModeSelected() {
        OptionCategory group = AppDialogUtil.createRememberSpeedCategory(surface.host);
        assertEquals(4, group.options.size());
        for (int selected : new int[]{1, 2, 3, 0}) {
            group.options.get(selected).onSelect(true);
            group = AppDialogUtil.createRememberSpeedCategory(surface.host);
            for (int i = 0; i < group.options.size(); i++) {
                assertEquals("mode " + selected + ", option " + i,
                        i == selected, group.options.get(i).isSelected());
            }
        }
    }

    @org.robolectric.annotation.LooperMode(org.robolectric.annotation.LooperMode.Mode.PAUSED)
    @Test public void laterHomeTimeoutDoesNotClearEarlierRowsButEmptyHomeRetries() throws Exception {
        BrowseSection home=new BrowseSection(MediaGroup.TYPE_HOME,"Home",BrowseSection.TYPE_ROW,-1);
        BrowsePresenter presenter=surface.presenter;
        org.robolectric.util.ReflectionHelpers.setField(presenter,"mCurrentSection",home);
        java.util.Map<?,?> rows=org.robolectric.util.ReflectionHelpers.getField(presenter,"mRowMapping");
        rows.remove(MediaGroup.TYPE_HOME); // retries still issue empty REPLACE without network
        class Probe extends FrameLayout implements BrowseView {
            int errors, replacements;
            Probe(android.content.Context c) {super(c);}
            public void showError(ErrorFragmentData data){errors++;}
            public boolean isEmpty(){return surface.homeEmpty();}
            public void updateSection(VideoGroup group){
                if(group.getAction()==VideoGroup.ACTION_REPLACE)replacements++;
                surface.update(group);
            }
            public void addSection(int i,BrowseSection s){}
            public void removeSection(BrowseSection s){}
            public void removeAllSections(){}
            public void selectSection(int i,boolean b){}
            public void updateSection(SettingsGroup g){}
            public void clearSection(BrowseSection s){}
            public void selectSectionItem(int i){}
            public void selectSectionItem(Video item){}
            public void showProgressBar(boolean show){}
            public boolean isProgressBarShowing(){return false;}
            public void focusOnContent(){}
            public void updateBadge(){}
        }
        Probe probe=new Probe(surface.host);
        presenter.setView(probe);
        assertSame(probe,presenter.getView());
        java.lang.reflect.Method result=BrowsePresenter.class.getDeclaredMethod("handleLoadError",Throwable.class);
        result.setAccessible(true);
        Throwable timeout=new IllegalStateException(new java.net.SocketTimeoutException());
        org.robolectric.shadows.ShadowLooper clock=org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper());
        VideoGroup loaded=VideoGroup.from(Collections.singletonList(Video.from("sample")),home);
        loaded.setAction(VideoGroup.ACTION_REPLACE);
        surface.update(loaded);
        assertFalse(probe.isEmpty());
        result.invoke(presenter,timeout);
        clock.idleFor(31,java.util.concurrent.TimeUnit.SECONDS);
        assertEquals(0,probe.errors);
        assertEquals(0,probe.replacements);
        assertFalse(probe.isEmpty());
        VideoGroup empty=VideoGroup.from(home);
        empty.setAction(VideoGroup.ACTION_REPLACE);
        surface.update(empty);
        result.invoke(presenter,timeout);
        clock.idleFor(31,java.util.concurrent.TimeUnit.SECONDS);
        assertEquals(1,probe.errors);
        assertEquals(1,probe.replacements);

        surface.update(empty);
        result.invoke(presenter,timeout);
        surface.update(loaded);
        presenter.onViewResumed();
        clock.idleFor(31,java.util.concurrent.TimeUnit.SECONDS);
        assertFalse(probe.isEmpty());
        assertEquals("A recovered Home must survive the delayed retry",1,probe.replacements);
    }

    @Test public void unsubscribeRemovesTheChannelCardThroughPaginationUntilRefresh() {
        LibraryFeed feed=new LibraryFeed();
        Video channel=new Video(), other=new Video(), upload=Video.from("video");
        channel.channelId=upload.channelId="one";
        other.channelId="two";
        VideoGroup page=VideoGroup.from(java.util.Arrays.asList(channel,other,upload));
        feed.update(page,true);
        VideoGroup removed=VideoGroup.from(Collections.singletonList(channel));
        removed.setAction(VideoGroup.ACTION_REMOVE);
        feed.update(removed,true);
        java.util.List<Video> shown=new java.util.ArrayList<>();
        feed.copyInto(shown);
        assertEquals(java.util.Arrays.asList(other,upload),shown);
        feed.update(page,true);
        shown.clear();
        feed.copyInto(shown);
        assertEquals(java.util.Arrays.asList(other,upload),shown);
        page.setAction(VideoGroup.ACTION_REPLACE);
        feed.update(page,true);
        shown.clear();
        feed.copyInto(shown);
        assertEquals(java.util.Arrays.asList(channel,other,upload),shown);
    }

    @Test public void removingAPlaylistLeavesOtherPlaylistsWithTheSameFirstVideo() {
        LibraryFeed feed=new LibraryFeed();
        Video first=Video.from("seed"),second=Video.from("seed"),upload=Video.from("seed");
        first.itemType=second.itemType=com.liskovsoft.mediaserviceinterfaces.data.MediaItem.TYPE_PLAYLIST;
        first.playlistId="first";
        second.playlistId="second";
        feed.update(VideoGroup.from(java.util.Arrays.asList(first,second,upload)),false);
        VideoGroup removed=VideoGroup.from(Collections.singletonList(first));
        removed.setAction(VideoGroup.ACTION_REMOVE);
        feed.update(removed,false);
        java.util.List<Video> shown=new java.util.ArrayList<>();
        feed.copyInto(shown);
        assertEquals(2,shown.size());
        assertSame(second,shown.get(0));
        assertSame(upload,shown.get(1));
    }

    @Test public void pairingSearchLeadsToYourTubeCodesBeforeOtherAppsOrBackups() {
        for (String term : new String[]{"TV code","Link with TV code","QR code","scan","pair phone","pairing code","phone pairing","link devices","connect a phone","connect tablet"}) {
            panel.query=term;
            panel.refresh();
            layout(surface);
            View action=panel.rows.findViewWithTag("Queue and casting/Show QR and TV code");
            assertNotNull(term,action);
            assertTrue(action.isFocusable());
            for(String other:new String[]{"Queue and casting/YouTube app only","Data/Backup and sync"}){
                View legacy=panel.rows.findViewWithTag(other);
                if("QR code".equals(term) && other.startsWith("Data/"))assertNotNull(legacy);
                if(legacy!=null)assertTrue(panel.rows.indexOfChild(action)<panel.rows.indexOfChild(legacy));
            }
        }
    }
}
