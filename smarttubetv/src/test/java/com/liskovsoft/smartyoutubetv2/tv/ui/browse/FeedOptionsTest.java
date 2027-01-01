package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Application;
import com.liskovsoft.mediaserviceinterfaces.ContentService;
import com.liskovsoft.mediaserviceinterfaces.data.MediaGroup;
import io.reactivex.Observable;
import io.reactivex.subjects.PublishSubject;
import java.util.Collections;
import com.liskovsoft.mediaserviceinterfaces.oauth.Account;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.service.VideoStateService.State;
import com.liskovsoft.youtubeapi.service.internal.MediaServiceData;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.VideoGroup;
import com.liskovsoft.smartyoutubetv2.common.prefs.BlockedChannelData;
import java.lang.reflect.Field;
import org.json.JSONObject;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, application = Application.class)
public class FeedOptionsTest {
    @Test public void resolvedOwnerMustMatchTheRequestedVideo(){
        String id="UC1234567890123456789012";
        assertNull(com.liskovsoft.youtubeapi.next.v2.CardChannels.remember("testA","testB",id));
        assertNull(com.liskovsoft.youtubeapi.next.v2.CardChannels.remember("testA","testA","name"));
        assertNull(com.liskovsoft.youtubeapi.next.v2.CardChannels.cached("testA"));
        assertEquals(id,com.liskovsoft.youtubeapi.next.v2.CardChannels.remember("testA","testA",id));
        assertEquals(id,com.liskovsoft.youtubeapi.next.v2.CardChannels.cached("testA"));
    }

    @Test public void uploadEditorUsesVerifiedCachedChannelAndAppliesOnlyToThatChannel() throws Exception {
        android.app.Activity activity=org.robolectric.Robolectric.buildActivity(android.app.Activity.class).setup().get();
        Video video=Video.from("0123456789a");
        video.author="Creator";
        String id="UC1234567890123456789012";
        com.liskovsoft.youtubeapi.next.v2.CardChannels.remember(video.videoId,video.videoId,id);
        options.rules.put(id,new JSONObject().put("age",24).put("enabled",false));
        boolean[] saved={false};
        options.editChannel(activity,video,()->true,()->saved[0]=true);
        assertEquals(id,video.channelId);
        android.app.Dialog dialog=org.robolectric.shadows.ShadowDialog.getLatestDialog();
        java.util.ArrayList<android.view.View> found=new java.util.ArrayList<>();
        dialog.getWindow().getDecorView().findViewsWithText(found,"Last 7 days",android.view.View.FIND_VIEWS_WITH_TEXT);
        assertFalse(found.isEmpty());
        android.view.View row=found.get(0);
        while(!row.isClickable())row=(android.view.View)row.getParent();
        row.performClick();
        assertTrue(saved[0]);
        JSONObject rule=options.rules.getJSONObject(id);
        assertEquals(168,rule.getInt("age"));
        assertTrue(rule.getBoolean("enabled"));
        assertFalse(options.rules.has("name:Creator"));
        activity.finish();
    }

    private Application app;
    private FeedOptions options;

    @Test public void pendingPortraitsResumeOnceAndIgnoreCancelledRows(){
        int[] resumed={0};
        Runnable live=()->resumed[0]++;
        Runnable gone=()->resumed[0]+=10;
        String a="busyOwnerA",b="busyOwnerB";
        try{
            assertTrue(ChannelPicture.queueOwnerCheck(a,()->{}));
            assertTrue(ChannelPicture.queueOwnerCheck(b,()->{}));
            assertFalse(ChannelPicture.reserveOrWait(live));
            assertFalse(ChannelPicture.reserveOrWait(live));
            assertFalse(ChannelPicture.reserveOrWait(gone));
            Video unknown=Video.from("unknownLogo");
            assertFalse(ChannelPicture.prefetch(app,unknown,36,live));
            Video supplied=Video.from("suppliedLogo");
            supplied.authorImageUrl="android.resource://android/"+android.R.drawable.ic_media_play;
            assertTrue(ChannelPicture.prefetch(app,supplied,36,live));
            ChannelPicture.cancelPrefetch(gone);
            ChannelPicture.finishOwnerCheck(a);
            org.robolectric.util.ReflectionHelpers.callStaticMethod(ChannelPicture.class,"drainQueue");
            assertEquals(1,resumed[0]);
        }finally{
            ChannelPicture.cancelPrefetch(live);
            ChannelPicture.cancelPrefetch(gone);
            ChannelPicture.finishOwnerCheck(b);
        }
    }

    @Test public void speculativePortraitsReserveCapacityForVisibleCards(){
        assertTrue(ChannelPicture.canPrefetch(0,false));
        assertTrue(ChannelPicture.canPrefetch(1,false));
        assertFalse(ChannelPicture.canPrefetch(2,false));
        assertFalse(ChannelPicture.canPrefetch(0,true));
    }

    @Test public void avatarRetrySurvivesLongerOutageWithoutBusyLoop(){
        assertEquals(2500L,ChannelPicture.retryDelay(0));
        assertEquals(20000L,ChannelPicture.retryDelay(3));
        assertEquals(60000L,ChannelPicture.retryDelay(100));
    }

    @Test public void sameChannelKeepsItsPortraitButARecycledOwnerClearsIt(){
        ChannelPicture picture=new ChannelPicture(app);
        Video first=Video.from("firstUpload"),next=Video.from("otherUpload");
        first.channelId=next.channelId="creator";
        picture.bind(first,"Creator");
        android.widget.ImageView photo=org.robolectric.util.ReflectionHelpers.getField(picture,"image");
        photo.setImageResource(android.R.drawable.ic_media_play);
        org.robolectric.util.ReflectionHelpers.setField(picture,"loaded",true);
        android.graphics.drawable.Drawable original=photo.getDrawable();
        assertNotNull(original);
        picture.bind(next,"Creator");
        assertSame(original,photo.getDrawable());
        assertEquals(next.videoId,org.robolectric.util.ReflectionHelpers.getField(picture,"videoId"));
        next.channelId="someoneElse";
        picture.bind(next,"Other");
        assertNull(photo.getDrawable());
    }

    @Test public void videoOnlyCardReusesKnownCreatorsLogo(){
        String creator="UC0000000000000000000001";
        Video first=Video.from("ownerPhoto1");
        first.channelId=creator;
        first.authorImageUrl="https://example.invalid/logo";
        ChannelPicture tile=new ChannelPicture(app);
        tile.bind(first,"Creator");
        Video next=Video.from("ownerPhoto2");
        com.liskovsoft.youtubeapi.next.v2.CardChannels.remember(next.videoId,next.videoId,creator);
        tile.bind(next,"Creator");
        assertEquals(first.authorImageUrl,org.robolectric.util.ReflectionHelpers.callInstanceMethod(tile,"candidate"));
        next.channelId="UC0000000000000000000002";
        tile.bind(next,"Creator");
        assertNull(org.robolectric.util.ReflectionHelpers.callInstanceMethod(tile,"candidate"));
    }

    @Test @org.robolectric.annotation.LooperMode(org.robolectric.annotation.LooperMode.Mode.PAUSED)
    public void visibleLogosQueueWithoutInitialTimerAndDropRecycledViews(){
        android.app.Activity host=org.robolectric.Robolectric.buildActivity(android.app.Activity.class).setup().get();
        android.widget.FrameLayout frame=new android.widget.FrameLayout(host);
        host.setContentView(frame);
        java.util.Map<String,java.util.List<java.lang.ref.WeakReference<ChannelPicture>>> waiting=
                org.robolectric.util.ReflectionHelpers.getStaticField(ChannelPicture.class,"WAITING");
        java.util.Set<ChannelPicture> queued=org.robolectric.util.ReflectionHelpers.getStaticField(ChannelPicture.class,"QUEUED");
        ChannelPicture tile=new ChannelPicture(host);
        try {
            for(int i=0;i<3;i++)waiting.put("busy"+i,new java.util.ArrayList<>());
            frame.addView(tile,48,48);
            tile.bind(Video.from("testQueued1"),"First");
            frame.layout(0,0,360,600);
            tile.layout(0,0,48,48);
            tile.getViewTreeObserver().dispatchOnPreDraw();
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
            assertTrue(queued.contains(tile));
            tile.bind(Video.from("testQueued2"),"Second");
            assertFalse(queued.contains(tile));
            org.robolectric.util.ReflectionHelpers.callInstanceMethod(tile,"request");
            assertTrue(queued.contains(tile));
            waiting.remove("busy0");
            waiting.remove("busy1");
            waiting.put("v:testQueued2",new java.util.ArrayList<>());
            org.robolectric.util.ReflectionHelpers.callStaticMethod(ChannelPicture.class,"drainQueue");
            assertFalse(queued.contains(tile));
            assertSame(tile,waiting.get("v:testQueued2").get(0).get());
            waiting.put("busy0",new java.util.ArrayList<>());
            tile.bind(Video.from("testQueued3"),"Third");
            org.robolectric.util.ReflectionHelpers.callInstanceMethod(tile,"request");
            assertTrue(queued.contains(tile));
            frame.removeView(tile);
            assertFalse(queued.contains(tile));
        } finally {
            frame.removeAllViews();
            for(int i=0;i<3;i++)waiting.remove("busy"+i);
            waiting.remove("v:testQueued2");
            host.finish();
        }
    }

    @Test public void clippedAvatarWatchesForVisibilityUntilDetach() throws Exception {
        android.app.Activity activity=org.robolectric.Robolectric.buildActivity(android.app.Activity.class).setup().get();
        android.widget.FrameLayout frame=new android.widget.FrameLayout(activity);
        activity.setContentView(frame);
        ChannelPicture picture=new ChannelPicture(activity);
        picture.bind(Video.from("abcdefghijk"),"Sample");
        Field watching=ChannelPicture.class.getDeclaredField("observing");
        watching.setAccessible(true);
        assertFalse(watching.getBoolean(picture));
        frame.addView(picture,48,48);
        picture.layout(0,4000,48,4048);
        picture.getViewTreeObserver().dispatchOnPreDraw();
        assertTrue(watching.getBoolean(picture));
        frame.removeView(picture);
        assertFalse(watching.getBoolean(picture));
        frame.addView(picture,48,48);
        assertTrue(watching.getBoolean(picture));
        picture.bind(null,null);
        assertFalse(watching.getBoolean(picture));
        activity.finish();
    }

    @Before public void configure() {
        app = RuntimeEnvironment.getApplication();
        com.liskovsoft.sharedutils.prefs.GlobalPreferences.instance(app);
        assertTrue(com.liskovsoft.smartyoutubetv2.common.prefs.AppPrefs.instance(app).setProfileData(FeedOptions.KEY,"{}"));
        options = new FeedOptions(app);
        options.f.hideWatched = false;
        assertTrue(options.save(app));
    }

    @Test public void watchedParentAndOnlyUnwatchedStayConsistent() throws Exception {
        assertFalse(options.f.freshOnly);
        options.f.freshOnly=true;
        assertTrue(options.save(app));
        FeedOptions reopened=new FeedOptions(app);
        assertTrue(reopened.f.hideWatched);
        assertTrue(reopened.f.accepts(0,false,false,false));
        assertFalse(reopened.f.accepts(25,false,false,false));
        JSONObject data=reopened.snapshot();
        FilterExchange.apply(data,new JSONObject().put("watched",false));
        assertFalse(data.getBoolean("fresh"));
        FilterExchange.apply(data,new JSONObject().put("fresh",true));
        assertTrue(data.getBoolean("watched"));
    }

    private static com.liskovsoft.youtubeapi.service.data.YouTubeMediaGroup progressShelf(int... progress) {
        com.liskovsoft.youtubeapi.service.data.YouTubeMediaGroup group =
                new com.liskovsoft.youtubeapi.service.data.YouTubeMediaGroup(0);
        java.util.List<com.liskovsoft.mediaserviceinterfaces.data.MediaItem> videos=new java.util.ArrayList<>();
        for (int i=0;i<progress.length;i++) {
            com.liskovsoft.youtubeapi.service.data.YouTubeMediaItem item =
                    new com.liskovsoft.youtubeapi.service.data.YouTubeMediaItem();
            item.setVideoId("testVideo"+i);
            item.setTitle("Synthetic");
            item.setPercentWatched(progress[i]);
            videos.add(item);
        }
        group.setMediaItems(videos);
        return group;
    }

    @Test public void refreshBudgetReconcilesDuplicatesBeforeStopping() {
        options.f.hideWatched=true;
        options.f.freshOnly=false;
        HomeRefresh.Candidates candidates=new HomeRefresh.Candidates(options,java.util.Collections.emptySet(),VideoGroup::canAdd);
        assertFalse(candidates.enough(java.util.Arrays.asList(progressShelf(0,0),progressShelf(99)),2));
        assertFalse(candidates.enough(java.util.Collections.singletonList(progressShelf(0)),2));
        assertTrue(candidates.enough(java.util.Collections.singletonList(progressShelf(0,0,10)),2));
        assertFalse(new HomeRefresh(java.util.Collections.singletonList(progressShelf(10)),
                java.util.Collections.singletonList(progressShelf(99,0))).hasRecommendation(options,VideoGroup::canAdd));
        assertFalse(new HomeRefresh(java.util.Collections.singletonList(progressShelf(99)),
                java.util.Collections.singletonList(progressShelf(10,0))).hasRecommendation(options,VideoGroup::canAdd));
    }

    @Test public void refreshBudgetCountsOnlySettledRecommendations() {
        options.f.freshOnly=false;
        options.f.hideWatched=true;
        options.f.threshold=90;
        int[] fresh=new int[100];
        int[] watched=new int[16];
        java.util.Arrays.fill(watched,99);
        int[] converted={0};
        HomeRefresh.Eligibility eligible=(video,group)->{converted[0]++;return VideoGroup.canAdd(video,group);};
        HomeRefresh.Candidates candidates=new HomeRefresh.Candidates(options,java.util.Collections.emptySet(),eligible);
        assertFalse(candidates.enough(java.util.Collections.singletonList(progressShelf(new int[16])),
                java.util.Collections.singletonList(progressShelf(watched)),16));
        assertTrue(candidates.enough(java.util.Collections.singletonList(progressShelf(fresh)),16));
        converted[0]=0;
        assertTrue(new HomeRefresh(java.util.Collections.singletonList(progressShelf(fresh)),
                java.util.Collections.emptyList()).hasRecommendation(options,eligible));
        assertEquals(1,converted[0]);
    }

    @Test public void subscriptionProgressCanRequireAnotherHomeBatch() {
        options.f.freshOnly=false;
        options.f.hideWatched=true;
        options.f.threshold=90;
        int[] watched=new int[16];
        java.util.Arrays.fill(watched,99);
        MediaGroup uploads=progressShelf(watched);
        for(boolean delayed : new boolean[]{false,true}) {
            PublishSubject<MediaGroup> subscriptions=PublishSubject.create();
            PublishSubject<java.util.List<MediaGroup>> home=PublishSubject.create();
            ContentService api=(ContentService)java.lang.reflect.Proxy.newProxyInstance(
                    ContentService.class.getClassLoader(),new Class[]{ContentService.class},(o,m,args)->{
                        switch(m.getName()){
                            case "getHomeObserve":return home;
                            case "getSubscriptionsObserve":return subscriptions;
                            default:throw new AssertionError(m.getName());
                        }
                    });
            io.reactivex.observers.TestObserver<HomeRefresh> result=HomeRefresh.request(
                    api,true,Collections.emptySet(),options,VideoGroup::canAdd).test();
            try {
                if(!delayed)subscriptions.onNext(uploads);
                home.onNext(Collections.singletonList(progressShelf(new int[16])));
                if(delayed)subscriptions.onNext(uploads);
                result.assertNoValues();
                assertTrue(home.hasObservers());
                home.onNext(Collections.singletonList(progressShelf(new int[32])));
                result.assertComplete().assertValueCount(1);
                assertEquals(3,result.values().get(0).groups.size());
                assertFalse(home.hasObservers());
            } finally {
                result.dispose();
            }
        }
    }

    @Test public void tvPreflightRetainsFirstSameShelfMetadata() {
        options.f.upcoming=true;
        com.liskovsoft.youtubeapi.service.data.YouTubeMediaGroup shelf=progressShelf(0,0);
        ((com.liskovsoft.youtubeapi.service.data.YouTubeMediaItem)shelf.getMediaItems().get(0)).setUpcoming(true);
        ((com.liskovsoft.youtubeapi.service.data.YouTubeMediaItem)shelf.getMediaItems().get(1)).setVideoId("testVideo0");
        HomeRefresh batch=new HomeRefresh(java.util.Collections.singletonList(shelf),java.util.Collections.emptyList());
        assertFalse(batch.hasRecommendation(options,VideoGroup::canAdd));
        assertTrue(batch.hasRecommendation(options,null));
    }

    @Test public void blockedOnlyRecommendationsCannotReplaceHome() {
        BlockedChannelData blocked=BlockedChannelData.instance(app);
        String id="UC1234567890123456789012";
        com.liskovsoft.youtubeapi.service.data.YouTubeMediaGroup group=progressShelf(0);
        ((com.liskovsoft.youtubeapi.service.data.YouTubeMediaItem)group.getMediaItems().get(0)).setChannelId(id);
        HomeRefresh batch=new HomeRefresh(java.util.Collections.singletonList(group),java.util.Collections.emptyList());
        assertTrue(batch.hasRecommendation(options,VideoGroup::canAdd));
        blocked.addChannel(id,"Creator");
        try {
            assertFalse(batch.hasRecommendation(options,VideoGroup::canAdd));
        } finally {
            blocked.removeChannel(id,"Creator");
        }
    }

    @Test public void authorTokensAreNotHomeBadges() {
        options.home.set(HomeFilters.Rule.PODCASTS,true);
        String author="Studio • Podcast";
        assertTrue(options.home.accepts(null,null,null,author,author+" • 200 views",null,false,false,false));
        assertTrue(options.home.accepts(null,null,null,author,author+"\n200 views",null,false,false,false));
        assertFalse(options.home.accepts(null,"Podcast",null,author,author+" • 200 views",null,false,false,false));
        assertFalse(options.home.accepts(null,null,null,author,author+" · Podcast · 200 views",null,false,false,false));
    }

    @Test public void hiddenShelfDoesNotCountTowardsRefreshBudget() {
        com.liskovsoft.youtubeapi.service.data.YouTubeMediaGroup group =
                new com.liskovsoft.youtubeapi.service.data.YouTubeMediaGroup(0);
        group.setTitle("Podcasts");
        com.liskovsoft.youtubeapi.service.data.YouTubeMediaItem item =
                new com.liskovsoft.youtubeapi.service.data.YouTubeMediaItem();
        item.setVideoId("testVideo0");
        item.setTitle("Synthetic");
        group.setMediaItems(java.util.Collections.singletonList(item));
        HomeRefresh.Candidates candidates=new HomeRefresh.Candidates(options,java.util.Collections.emptySet(),VideoGroup::canAdd);
        HomeRefresh batch=new HomeRefresh(java.util.Collections.singletonList(group),
                java.util.Collections.singletonList(progressShelf(0,0)));
        options.home.set(HomeFilters.Rule.PODCASTS,true);
        assertFalse(candidates.enough(java.util.Collections.singletonList(group),1));
        assertFalse(batch.hasRecommendation(options,VideoGroup::canAdd));
        group.setTitle("Recommendations");
        assertTrue(batch.hasRecommendation(options,VideoGroup::canAdd));
        assertTrue(candidates.enough(java.util.Collections.singletonList(group),1));
    }

    @Test public void failedAvatarCanFallBackToDifferentCandidate() {
        String first="file:///missing-image";
        com.liskovsoft.youtubeapi.service.AvatarCandidates.failures().put(first,
                android.os.SystemClock.elapsedRealtime()+1000);
        assertFalse(com.liskovsoft.youtubeapi.service.AvatarCandidates.usable(first));
        assertTrue(com.liskovsoft.youtubeapi.service.AvatarCandidates.usable("file:///alternate-image"));
        com.liskovsoft.youtubeapi.service.AvatarCandidates.failures().remove(first);
    }

    @Test public void filterCountExcludesInactiveAndNameOnlyAgeRules() throws Exception {
        options.f.shorts=options.f.upcoming=options.f.live=false;
        options.rules.put("name:Old",new JSONObject().put("age",24));
        options.rules.put("channel",new JSONObject().put("age",24).put("enabled",false));
        assertEquals(0,options.activeFilters(false,false,false,false));
        options.home.set(HomeFilters.Rule.MEMBERS,true);
        assertEquals(1,options.activeFilters(false,false,false,false));
        assertEquals(5,options.activeFilters(true,true,true,true));
        options.home.set(HomeFilters.Rule.MIXES,true);
        options.f.upcoming=true;
        assertEquals(5,options.activeFilters(true,true,true,true));
    }

    @Test public void playbackChoiceDefaultsToCompactAndSurvivesReload() throws Exception {
        assertEquals(0,options.homePlayback);
        for(int mode:new int[]{1,2,0}) {
            options.homePlayback=mode;
            assertTrue(options.save(app));
            assertEquals(mode,new FeedOptions(app).homePlayback);
            assertEquals(mode,com.liskovsoft.smartyoutubetv2.common.prefs.YourTubeAppearance.get(app).homePlayback);
        }
    }

    private static Video clip(String id, long ms) throws Exception {
        Video v = Video.from(id);
        Field runtime = Video.class.getDeclaredField("durationMs");
        runtime.setAccessible(true);
        runtime.setLong(v, ms);
        return v;
    }

    @Test public void homeRechecksTheSameUploadWhenTheOwnerArrivesLater() throws Exception {
        Video v=clip("idless-home",300000);
        v.author="Creator";
        v.secondTitle="Creator • 2K views • 3 months ago";
        String owner="UC1234567890123456789012";
        options.rules.put(owner,new JSONObject().put("name","Creator").put("age",168));
        assertTrue(options.save(app));
        options.read();
        assertTrue(options.accept(v,0));
        assertTrue(options.needsChannelCheck(v,"Creator",0));
        assertFalse(options.needsChannelCheck(v,"Another Creator",0));
        v.secondTitle="1 hour ago";
        assertFalse(options.needsChannelCheck(v,"Creator",0));
        v.secondTitle="3 months ago";
        ChannelPicture avatar=new ChannelPicture(app);
        avatar.bind(v,v.author);
        int[] redraws={0};
        options.verifyHomeCard(v,"Creator",avatar,()->redraws[0]++);
        assertEquals(0,redraws[0]);
        com.liskovsoft.youtubeapi.next.v2.CardChannels.remember(v.videoId,v.videoId,owner);
        org.robolectric.util.ReflectionHelpers.callInstanceMethod(avatar,"checkOwner");
        org.robolectric.util.ReflectionHelpers.callInstanceMethod(avatar,"checkOwner");
        assertEquals(1,redraws[0]);
        assertFalse(options.accept(v,0));
        assertFalse(options.needsChannelCheck(v,"Creator",0));
        v.channelId="UC9999999999999999999999";
        assertTrue("A confirmed different channel must survive",options.accept(v,0));
        options.rules.getJSONObject(owner).put("enabled",false);
        v.channelId=null;
        assertTrue(options.accept(v,0));
        options.verifyHomeCard(v,"Creator",null,()->redraws[0]++);
        assertEquals(1,redraws[0]);
    }

    @Test public void compactCardsShareTheLookupAcrossHomeRefreshes() throws Exception {
        String id="compact-old",owner="UC1234567890123456789012";
        options.rules.put(owner,new JSONObject().put("name","Creator").put("age",168));
        assertTrue(options.save(app));
        options.read();
        int[] callbacks={0,0};
        assertTrue(ChannelPicture.queueOwnerCheck(id,()->callbacks[0]++));
        for(String separator:new String[]{"•","·","∙","⋅","|"}) {
            Video replacement=clip(id,300000);
            replacement.secondTitle=String.join(" "+separator+" ","Creator","3.2K views","Streamed 9 days ago","HD");
            String byline=new CardMetadata(replacement).channel;
            assertEquals("Creator",byline);
            assertTrue(options.needsChannelCheck(replacement,byline,0));
            options.verifyHomeCard(replacement,byline,null,()->callbacks[1]++);
        }
        assertArrayEquals(new int[]{0,0},callbacks);
        com.liskovsoft.youtubeapi.next.v2.CardChannels.remember(id,id,owner);
        ChannelPicture.finishOwnerCheck(id);
        assertArrayEquals(new int[]{1,5},callbacks);
        assertTrue(ChannelPicture.queueOwnerCheck("no-owner",()->fail("Unverified upload")));
        ChannelPicture.finishOwnerCheck("no-owner");
        assertFalse(ChannelPicture.queueOwnerCheck("no-owner",()->fail("Unexpected retry")));
    }

    @Test public void oldProfileLimitsNeverLeakAcrossChannels() throws Exception {
        JSONObject previous=options.snapshot().put("hours",168).put("hideUndated",true)
                .put("min",3).put("max",7).put("strictMaxDuration",true);
        previous.getJSONObject("channels")
                .put("limited",new JSONObject().put("name","Example").put("age",24))
                .put("disabled",new JSONObject().put("name","Example").put("age",24).put("enabled",false))
                .put("longer",new JSONObject().put("name","Example").put("age",720));
        assertTrue(options.prefs.setProfileData(FeedOptions.KEY,previous.toString()));
        options.read();
        for (long duration : new long[]{-1,60000,240000,7200000}) {
            Video v=clip("example",duration);
            v.secondTitle="2 weeks ago";
            assertTrue(options.accept(v,0));
            v.channelId="limited";
            assertFalse(options.accept(v,0));
            for (String channel : new String[]{"other","disabled","longer"}) {
                v.channelId=channel;
                assertTrue(channel,options.accept(v,0));
            }
            v.channelId="limited";
            v.secondTitle=null;
            assertTrue(options.accept(v,0));
        }
        for (JSONObject data : new JSONObject[]{options.snapshot(),SettingsSchema.normalise(previous)}) {
            for (String key : new String[]{"hours","min","max"}) assertEquals(0,data.getInt(key));
            assertFalse(data.has("hideUndated"));
            assertEquals(3,data.getJSONObject("channels").length());
        }
    }

    @Test public void replayFilterRecognizesStreamDatesJoinedToViewCounts() {
        Video video=Video.from("replay");
        video.author="Creator";
        video.secondTitle="Creator • 999 views Streamed 2 weeks ago";
        assertTrue(options.accept(video,0));
        options.home.set(HomeFilters.Rule.REPLAYS,true);
        assertFalse(options.accept(video,0));
        video.secondTitle="Creator • \u200f\u202a1.2K views\u202c\u200f Streamed 3 days ago";
        assertFalse(options.accept(video,0));
        video.secondTitle="Creator • No views 2 weeks ago";
        assertTrue(options.accept(video,0));
        video.secondTitle="Creator • 999 views Premiered 2 weeks ago";
        assertTrue(options.accept(video,0));
    }

    @Test public void replayFilterIgnoresVideoTitlesAndChannelNames() {
        options.home.set(HomeFilters.Rule.REPLAYS,true);
        Video video=Video.from("upload");
        video.title="999 views Streamed 2 weeks ago";
        video.author="1K views Streamed 3 days ago";
        video.secondTitle=video.author+" • 5 views 1 hour ago";
        assertTrue(options.accept(video,0));
    }

    @Test public void membershipIsBasedOnMetadataAndSurvivesReload() throws Exception {
        options.home.set(HomeFilters.Rule.MEMBERS,true);
        assertTrue(options.save(app));
        FeedOptions restored=new FeedOptions(app);
        Video v=clip("member",300000);
        v.title="Members only";
        assertTrue(restored.accept(v,0));
        v.badge="Members only";
        assertFalse(restored.accept(v,0));
        v.badge="Paid promotion";
        assertTrue(restored.accept(v,0));
    }

    @Test public void stalePickerCannotReplaceANewerFilter() {
        FeedOptions first = new FeedOptions(app);
        options.f.threshold = 11;
        assertTrue(options.save(app));
        first.f.threshold = 10;
        assertFalse(first.save(app));
        assertEquals(11,first.f.threshold);
        assertEquals(11,new FeedOptions(app).f.threshold);
    }

    @Test public void alternatingProfilesNeverShareWatchThresholds() throws Exception {
        java.lang.reflect.Method select=options.prefs.getClass().getDeclaredMethod("setProfileName",String.class);
        select.setAccessible(true);
        options.prefs.enableMultiProfiles(true);
        for (int i=0;i<40;i++) {
            int user=i%2;
            select.invoke(options.prefs,"test"+user);
            FeedOptions current=new FeedOptions(app);
            if (i<2) {
                current.f.threshold=user==0 ? 7 : 23;
                assertTrue(current.save(app));
            }
            assertEquals(user==0 ? 7 : 23,current.f.threshold);
            select.invoke(options.prefs,"test"+(1-user));
            current.f.threshold=100;
            assertFalse(current.save(app));
        }
    }

    @Test public void legacyNonHomeFlagsCannotReactivateOnReadOrImport() throws Exception {
        JSONObject old = options.snapshot().put("search",true).put("subscriptions",true);
        assertTrue(options.prefs.setProfileData(FeedOptions.KEY,old.toString()));
        options.read();
        for (JSONObject data : new JSONObject[]{options.snapshot(),SettingsSchema.normalise(old)}) {
            assertFalse(data.getBoolean("search"));
            assertFalse(data.getBoolean("subscriptions"));
            assertEquals(0,data.getInt("max"));
        }
    }

    @Test public void homeAppendSkipsReplayedCardsButKeepsBetterCopies() throws Exception {
        Video original=clip("abcdefghij7",600_000);
        Video replacement=clip(original.videoId,600_000);
        assertNotSame(original,replacement);
        HomeLayoutPolicy.CardFilter unexpected=(card,now)->{
            throw new AssertionError("A replay or new ID should not scan history during append");
        };
        assertFalse(HomeLayoutPolicy.acceptAppend(original,original,unexpected));
        assertTrue(HomeLayoutPolicy.acceptAppend(null,replacement,unexpected));
        assertTrue(HomeLayoutPolicy.acceptAppend(original,replacement,(card,now)->card==replacement));
        assertFalse(HomeLayoutPolicy.acceptAppend(original,replacement,(card,now)->true));
        assertFalse(HomeLayoutPolicy.acceptAppend(original,replacement,(card,now)->false));
    }

    @Test public void shortClipCompletionKeepsExactHomePositionAfterReload() throws Exception {
        options.f.hideWatched=true;
        options.f.freshOnly=false;
        Video v=clip("progress005",8_000);
        for (int position:new int[]{7_192,7_200,8_000}) {
            State end=State.completed(v,position,8_000,1f);
            v.markPlaybackCompleted();
            State restored=State.from(end.withSpeed(1.25f).toString());
            assertEquals(1.25f,restored.speed,0);
            assertEquals(8_000,restored.positionMs);
            assertEquals(position,restored.measuredPositionMs);
            options.history.save(restored);
            assertEquals(position<7_200,options.accept(v,0));
            assertEquals(100f,options.progress(v),0f);
        }
    }

    @Test public void malformedThresholdFallsBackToNinety() throws Exception {
        for(int invalid:new int[]{0,101}) {
            assertTrue(options.prefs.setProfileData(FeedOptions.KEY,new JSONObject().put("watched",true)
                    .put("fresh",false).put("percent",invalid).toString()));
            assertEquals(90,new FeedOptions(app).f.threshold);
        }
    }

    @Test public void bothSourcesAndSharedFallbackRespectHomeModes() throws Exception {
        MediaServiceData shared=MediaServiceData.instance();
        int flag=MediaServiceData.CONTENT_WATCHED_HOME;
        boolean previous=shared.isContentHidden(flag);
        try {
            Video v=clip("progress003",100_000);
            for (int millis:new int[]{0,10_000,50_000,80_000,80_100,89_000,89_900,90_000,91_000,99_000,100_000}) {
                options.history.save(new State(v,millis,100_000));
                v.percentWatched=-1;
                options.f.hideWatched=true;
                options.f.freshOnly=false;
                shared.setContentHidden(flag,true);
                assertEquals(millis<90_000,options.accept(v,0));
                assertEquals(millis<90_000,options.accept(v,0,options.progressSnapshot()));
                options.f.freshOnly=true;
                assertEquals(millis==0,options.accept(v,0));
                options.f.hideWatched=false;
                assertEquals(millis<=80_000,options.accept(v,0));
                shared.setContentHidden(flag,false);
                assertTrue(options.accept(v,0));
            }
            v.isShorts=true;
            assertFalse(options.accept(v,0));
        } finally {
            shared.setContentHidden(flag,previous);
        }
    }

    private static Account watchProfile(int id) {
        return new Account() {
            public int getId(){return id;}
            public String getName(){return "Watch test "+id;}
            public String getEmail(){return null;}
            public String getAvatarImageUrl(){return null;}
            public boolean isSelected(){return true;}
            public boolean isEmpty(){return false;}
        };
    }

    private FeedOptions freshServices() {
        // Robolectric can retain singletons across tests with different app storage.
        org.robolectric.util.ReflectionHelpers.setStaticField(options.history.getClass(),"sInstance",null);
        org.robolectric.util.ReflectionHelpers.setStaticField(options.prefs.getClass(),"sInstance",null);
        return new FeedOptions(app);
    }

    @Test public void freshServicesReadSavedThresholdAndPlayheadsAfterRestart() throws Exception {
        options=freshServices();
        options.f.hideWatched=true;
        options.f.freshOnly=false;
        options.f.threshold=90;
        assertTrue(options.save(app));
        options.history.save(new State(clip("restart0001",100_000),89_900,100_000));
        options.history.save(new State(clip("restart0002",100_000),90_000,100_000));
        options.prefs.flushPendingProfileEdits();
        assertEquals("data before restart",options.loadedFilters(),options.prefs.getProfileData(FeedOptions.KEY));
        String scope=options.prefs.activeScope();
        String historyScope=options.prefs.historyScope();
        FeedOptions restarted=freshServices();
        assertNotSame(options.history,restarted.history);
        assertNotSame(options.prefs,restarted.prefs);
        assertEquals("app storage",options.prefs.getContext().getFilesDir(),restarted.prefs.getContext().getFilesDir());
        assertEquals("filter scope",scope,restarted.prefs.activeScope());
        assertEquals("history scope",historyScope,restarted.prefs.historyScope());
        assertEquals("stored filter settings",options.loadedFilters(),restarted.loadedFilters());
        assertTrue(restarted.f.hideWatched);
        assertFalse(restarted.f.freshOnly);
        assertEquals(90,restarted.f.threshold);
        assertEquals(89_900,restarted.history.getByVideoId("restart0001").positionMs);
        assertTrue(restarted.accept(clip("restart0001",100_000),0));
        assertFalse(restarted.accept(clip("restart0002",100_000),0));
    }

    @Test public void reloadAndProfileSwitchRestoreTheirOwnProgress() throws Exception {
        options.prefs.enableMultiProfiles(true);
        Video video=clip("progress004",100_000);
        for (int pass=0;pass<4;pass++) {
            int id=pass%2+1;
            options.prefs.onAccountChanged(watchProfile(id));
            FeedOptions current=new FeedOptions(app);
            if (pass<2) {
                current.f.hideWatched=true;
                current.f.freshOnly=false;
                assertTrue(current.save(app));
                current.history.save(new State(video,id==1?90_000:89_900,100_000));
            }
            current.prefs.flushPendingProfileEdits();
            current.history.onProfileChanged();
            FeedOptions restored=new FeedOptions(app);
            assertEquals(id==1?90_000:89_900,restored.history.getByVideoId(video.videoId).positionMs);
            assertFalse(restored.f.freshOnly);
            assertEquals(id==2,restored.accept(clip(video.videoId,100_000),0,restored.progressSnapshot()));
        }
    }

    @Test public void localSyncMustNotBecomeOrEraseYoutubeProgress() throws Exception {
        options.f.hideWatched=true;
        options.f.freshOnly=false;
        com.liskovsoft.smartyoutubetv2.common.prefs.BlockedChannelData.instance(app);
        Video card=clip("progress001",100_000);
        card.percentWatched=-1;
        options.history.save(new State(card,95_000,100_000));
        com.liskovsoft.smartyoutubetv2.common.app.models.data.VideoGroup.from(java.util.Collections.<Video>emptyList()).add(card);
        assertEquals(95,card.percentWatched,0.01);
        assertFalse(options.accept(card,0));
        options.history.removeByVideoId(card.videoId);
        assertTrue("cleared history",options.accept(card,0,options.progressSnapshot()));
        assertTrue(options.accept(card.copy(),0));
    }

    @Test public void playbackDoesNotEraseHigherRemoteProgress() throws Exception {
        options.f.hideWatched=true;
        options.f.freshOnly=false;
        Video card=clip("progress002",100_000);
        card.percentWatched=99;
        State local=
                new State(card,10_000,100_000);
        options.history.save(local);
        card.sync(local);
        assertFalse(options.accept(card,0));
        assertFalse(options.accept(card.copy(),0,options.progressSnapshot()));
        card.markNotViewed();
        assertFalse(options.accept(card,0));
    }

    @Test public void homeFilteringUsesLatestProgressForMixedLinkAndCard() throws Exception {
        Video card = clip("abcdefghij7", 600_000);
        card.itemType = com.liskovsoft.mediaserviceinterfaces.data.MediaItem.TYPE_VIDEO;
        Video link = Video.from(card.videoId);
        assertNotEquals(card, link);
        options.f.hideWatched = true;
        options.f.freshOnly = false;
        options.f.threshold = 90;
        options.history.save(new State(card,570_000,600_000));
        options.history.save(new State(link,60_000,600_000));
        long now = System.currentTimeMillis();
        assertSame(options.history.getByVideoId(card.videoId), options.progressSnapshot().get(card.videoId));
        assertTrue(options.accept(card,now));
        assertTrue(options.accept(card,now,options.progressSnapshot()));
        options.history.save(new State(card,580_000,600_000));
        assertFalse(options.accept(card,now,options.progressSnapshot()));
    }

    @Test public void partialFreshOnlySyncUpdatesItsParentFilter() throws Exception {
        assertTrue(FilterExchange.merge(app,new JSONObject().put("fresh",true)));
        assertTrue(new FeedOptions(app).f.freshOnly);
        assertTrue(FilterExchange.merge(app,new JSONObject().put("watched",false)));
        assertFalse(new FeedOptions(app).f.freshOnly);
    }
}
