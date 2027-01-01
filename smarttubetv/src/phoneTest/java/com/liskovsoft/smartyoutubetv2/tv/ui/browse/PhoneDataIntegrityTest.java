package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Application;
import com.liskovsoft.mediaserviceinterfaces.MediaItemService;
import com.liskovsoft.mediaserviceinterfaces.data.SponsorSegment;
import com.liskovsoft.sharedutils.prefs.GlobalPreferences;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Playlist;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.service.DownloadStore;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.controllers.SponsorBlockController;
import com.liskovsoft.smartyoutubetv2.common.app.views.PlaybackView;
import com.liskovsoft.smartyoutubetv2.common.prefs.SponsorBlockData;
import java.io.File;
import java.io.FileWriter;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28, application=Application.class)
public class PhoneDataIntegrityTest {
    @Test public void detectPartialExportBeforeOpeningPicker() throws Exception {
        JSONObject rules=new JSONObject()
            .put("UC1234567890123456789012",new JSONObject().put("age",24).put("name","Alpha"));
        assertEquals(0,PhoneFiles.omittedBySuite(rules));
        rules.put("UC1234567890123456789013",new JSONObject().put("age",6).put("name","Bravo"))
             .put("charlie",new JSONObject().put("age",-1).put("name","Charlie"));
        assertEquals(2,PhoneFiles.omittedBySuite(rules));
        JSONObject exported=SuiteFiles.encode(rules);
        assertEquals("yourtube-channel-filters",exported.getString("format"));
        assertEquals(3,exported.getJSONArray("channelFilters").length());
        JSONObject restored=SuiteFiles.decode(new JSONObject(exported.toString()),new JSONObject());
        assertEquals(3,restored.length());
        assertEquals(6,restored.getJSONObject("UC1234567890123456789013").getInt("age"));
        assertEquals(-1,restored.getJSONObject("charlie").getInt("age"));
        assertEquals(4,SuiteFiles.decode(exported,new JSONObject().put("old",
            new JSONObject().put("age",48).put("name","Old"))).length());
        exported.getJSONArray("channelFilters").put(exported.getJSONArray("channelFilters").getJSONObject(0));
        try{SuiteFiles.decode(exported,new JSONObject());fail("Duplicate rule accepted");}
        catch(org.json.JSONException expected){assertEquals(3,rules.length());}
    }

    @Test public void unreadableMetadataRemainsRepairableOnlyForOwner() throws Exception {
        Application c=RuntimeEnvironment.getApplication();
        GlobalPreferences.instance(c);
        String owner=DownloadStore.owner();
        File dir=DownloadStore.directory(c,owner);
        dir.mkdirs();
        File video=new File(dir,"abcdefghijk.mp4");
        File meta=new File(dir,"abcdefghijk.json");
        assertTrue(video.createNewFile());
        try(FileWriter out=new FileWriter(meta)){
            out.write(new JSONObject().put("scope",owner).put("segments",new JSONArray()).toString());
        }
        assertNotNull(PhoneDownloads.list(c).get(0).offlineSegments);
        try(FileWriter out=new FileWriter(meta)){out.write(new JSONObject().put("scope",owner).toString());}
        List<Video> entries=PhoneDownloads.list(c);
        assertEquals(1,entries.size());
        assertNull(entries.get(0).offlineSegments);
        assertTrue(video.isFile() && meta.isFile());
        try(FileWriter out=new FileWriter(meta)){out.write(new JSONObject().put("scope","foreign").toString());}
        assertTrue(PhoneDownloads.list(c).isEmpty());
    }

    private static java.util.concurrent.ExecutorService downloadsExecutor(String name) throws Exception {
        java.lang.reflect.Field field=PhoneDownloads.class.getDeclaredField(name);
        field.setAccessible(true);
        return (java.util.concurrent.ExecutorService)field.get(null);
    }

    private static void drainDownloads(String name) throws Exception {
        downloadsExecutor(name).submit(()->{}).get(5,java.util.concurrent.TimeUnit.SECONDS);
    }

    private static void simulateDownloadRestart(String owner) throws Exception {
        // PhoneScreen tests in the same Robolectric sandbox have already scanned this owner.
        // Reset only the process-start guard, once per test. Retries must release it themselves.
        drainDownloads("EDITS");
        drainDownloads("WORK");
        java.lang.reflect.Field guard=PhoneDownloads.class.getDeclaredField("prepared");
        guard.setAccessible(true);
        ((java.util.Set<?>)guard.get(null)).remove(owner);
        assertTrue(com.liskovsoft.smartyoutubetv2.common.prefs.AccountsData.instance(
            RuntimeEnvironment.getApplication()).isPasswordAccepted());
    }

    private static java.util.concurrent.CountDownLatch holdDownloadWorker() throws Exception {
        java.util.concurrent.CountDownLatch hold=new java.util.concurrent.CountDownLatch(1);
        downloadsExecutor("WORK").submit(()->hold.await(10,java.util.concurrent.TimeUnit.SECONDS));
        return hold;
    }

    @Test public void failedRefreshReleasesStatusBeforeShowingFeedback() throws Exception {
        Application app=RuntimeEnvironment.getApplication();
        GlobalPreferences.instance(app);
        Video video=Video.from("sbtest12345");
        video.playDownload=true;
        video.downloadOwner=DownloadStore.owner();
        File dir=DownloadStore.directory(app,video.downloadOwner);
        assertTrue(dir.isDirectory() || dir.mkdirs());
        // Fail on local metadata before reaching the network.
        File meta=new File(dir,video.videoId+".json");
        try(FileWriter out=new FileWriter(meta)){out.write("{");}
        int[] callbacks={0};
        java.util.concurrent.CountDownLatch hold=holdDownloadWorker();
        try{
            PhoneDownloads.refresh(app,video,null,()->{
                assertEquals(0,PhoneDownloads.statusMessage());
                callbacks[0]++;
            });
            PhoneDownloads.refresh(app,video,null,()->fail("A busy duplicate must not start"));
            assertEquals("Updating SponsorBlock…",app.getString(PhoneDownloads.statusMessage()));
        }finally{hold.countDown();}
        drainDownloads("WORK");
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
        assertEquals(1,callbacks[0]);
        assertEquals(0,PhoneDownloads.statusMessage());
        assertEquals(1,meta.length());
    }

    @Test public void emptyOfflineRefreshClearsPlayingMarkerWithoutReopening() throws Exception {
        Application app=RuntimeEnvironment.getApplication();
        GlobalPreferences.instance(app);
        String owner=DownloadStore.owner();
        File dir=DownloadStore.directory(app,owner);
        assertTrue(dir.isDirectory() || dir.mkdirs());
        JSONObject segment=new JSONObject().put("start",10000).put("end",20000).put("category","sponsor");
        JSONObject data=new JSONObject().put("scope",owner).put("available",true).put("segments",new JSONArray().put(segment));
        Video playing=PhoneDownloads.restoreVideo("sbactive123",owner,data);
        File meta=new File(dir,playing.videoId+".json");
        try(FileWriter out=new FileWriter(meta)){out.write(data.toString());}
        MediaItemService api=(MediaItemService)java.lang.reflect.Proxy.newProxyInstance(
            MediaItemService.class.getClassLoader(),new Class<?>[]{MediaItemService.class},(proxy,method,args)->{
                if(!method.getName().equals("getSponsorSegments"))throw new IllegalArgumentException();
                return java.util.Collections.emptyList();
            });
        int[] markers={-1};
        PlaybackView view=(PlaybackView)java.lang.reflect.Proxy.newProxyInstance(
            PlaybackView.class.getClassLoader(),new Class<?>[]{PlaybackView.class},(proxy,method,args)->{
                switch(method.getName()){
                    case "isEngineInitialized":return true;
                    case "getDurationMs":return 90000L;
                    case "getPositionMs":return 0L;
                    case "isPlaying":return false;
                    case "setSponsorMarkers":markers[0]=args[0]==null?-1:((List<?>)args[0]).size();break;
                }
                return null;
            });
        SponsorBlockController controller=new SponsorBlockController(){
            @Override public android.content.Context getContext(){return app;}
            @Override public Video getVideo(){return playing;}
            @Override public PlaybackView getPlayer(){return view;}
        };
        SponsorBlockData sb=SponsorBlockData.instance(app);
        try{
            sb.setSponsorBlockEnabled(true);
            sb.setAction("sponsor",SponsorBlockData.ACTION_SKIP_ONLY);
            sb.enableColorMarker("sponsor");
            controller.onVideoLoaded(playing);
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
            assertEquals(1,markers[0]);
            PhoneDownloads.refresh(app,Video.from(playing),controller,()->{},()->api);
            drainDownloads("WORK");
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
            assertTrue(playing.offlineSkipsAvailable);
            assertTrue(playing.offlineSegments.isEmpty());
            assertEquals(0,markers[0]);
        }finally{
            controller.onEngineReleased();
            sb.resetPlaybackDefaults();
            meta.delete();
        }
    }

    @Test public void refreshReplacesSkipsForQueuedAndParkedDownloadsOnly() throws Exception {
        Application app=RuntimeEnvironment.getApplication();
        GlobalPreferences.instance(app);
        String owner=DownloadStore.owner();
        File dir=DownloadStore.directory(app,owner);
        assertTrue(dir.isDirectory() || dir.mkdirs());
        JSONObject data=new JSONObject().put("scope",owner).put("segments",new JSONArray());
        Video a=PhoneDownloads.restoreVideo("a1234567890",owner,data);
        Video b=PhoneDownloads.restoreVideo("b1234567890",owner,data);
        Video parked=Video.from(b),foreign=Video.from(b),stream=Video.from(b.videoId);
        foreign.downloadOwner="other";
        File meta=new File(dir,b.videoId+".json");
        try(FileWriter out=new FileWriter(meta)){out.write(data.toString());}
        SponsorSegment skip=PhoneDownloads.readSegment(new JSONObject().put("start",1200).put("end",4800).put("category","sponsor"));
        MediaItemService api=(MediaItemService)java.lang.reflect.Proxy.newProxyInstance(
            MediaItemService.class.getClassLoader(),new Class<?>[]{MediaItemService.class},(proxy,method,args)->{
                if(!method.getName().equals("getSponsorSegments") || !b.videoId.equals(args[0]))throw new IllegalArgumentException();
                return java.util.Collections.singletonList(skip);
            });
        Playlist queue=Playlist.instance();
        queue.clear();
        try{
            queue.replaceUpcoming(stream,java.util.Arrays.asList(parked,foreign));
            queue.openDownloads(java.util.Arrays.asList(a,b),a);
            long revision=queue.orderRevision();
            int[] callbacks={0};
            SponsorBlockController controller=new SponsorBlockController(){
                @Override public Video getVideo(){return stream;}
                @Override public void refresh(){fail("A stream with the same video ID must keep its live data");}
            };
            PhoneDownloads.refresh(app,Video.from(b),controller,()->callbacks[0]++,()->api);
            drainDownloads("WORK");
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
            assertEquals(1,callbacks[0]);
            JSONObject committed=PhoneDownloads.readForRecovery(meta);
            assertNotNull(committed);
            assertTrue("Refresh did not commit the index",committed.getBoolean("available"));
            assertEquals(1200,committed.getJSONArray("segments").getJSONObject(0).getLong("start"));
            assertEquals(revision,queue.orderRevision());
            assertSame(b,queue.getNext());
            assertTrue(b.offlineSkipsAvailable);
            assertEquals(1200,b.offlineSegments.get(0).getStartMs());
            assertFalse(a.offlineSkipsAvailable);
            queue.resumeStreamingQueue();
            assertSame(parked,queue.getNext());
            assertTrue(parked.offlineSkipsAvailable);
            assertEquals(4800,parked.offlineSegments.get(0).getEndMs());
            assertFalse(foreign.offlineSkipsAvailable);
            assertFalse(stream.offlineSkipsAvailable);
        }finally{queue.clear();}
    }

    @Test public void temporaryHttpFailureKeepsTheOriginalRequestUnlessFallbackSucceeds() throws Exception {
        Application app=RuntimeEnvironment.getApplication();
        GlobalPreferences.instance(app);
        String owner=DownloadStore.owner();
        File dir=DownloadStore.directory(app,owner);
        assertTrue(dir.isDirectory() || dir.mkdirs());
        Video source=Video.from("r1234567890");
        PhoneDownloads.persist(dir,source,owner,720,true);
        File request=new File(dir,source.videoId+".request");
        byte[] before=java.nio.file.Files.readAllBytes(request.toPath());
        Video recovered=PhoneDownloads.paused(dir,owner).get(0);
        PhoneDownloads.Transfer transfer=new PhoneDownloads.Transfer(app,recovered,owner,0);
        PhoneDownloads.Transfer timeout=new PhoneDownloads.Transfer(app,recovered,owner,0);
        timeout.recordFailure(new java.net.SocketTimeoutException());
        timeout.recordFailure(new java.io.IOException());
        assertTrue(timeout.pauseOrClearRequest(false,false));
        assertArrayEquals(before,java.nio.file.Files.readAllBytes(request.toPath()));
        // A permanent failure on another format must not mask a temporary outage.
        for(int status:new int[]{503,404}){
            try{transfer.checkResponse(status);fail("Unexpected success");}
            catch(java.io.IOException expected){}
        }
        assertTrue(transfer.pauseOrClearRequest(false,false));
        assertArrayEquals(before,java.nio.file.Files.readAllBytes(request.toPath()));
        transfer.checkResponse(200);
        assertFalse(transfer.pauseOrClearRequest(false,true));
        assertFalse(request.exists());
    }

    @Test public void offlineLaunchPreservesRequestButCleansCompletedPairs() throws Exception {
        Application c=RuntimeEnvironment.getApplication();
        GlobalPreferences.instance(c);
        String owner=DownloadStore.owner();
        File dir=DownloadStore.directory(c,owner);
        assertTrue(dir.isDirectory() || dir.mkdirs());
        simulateDownloadRestart(owner);
        Video waiting=Video.from("a1234567890"),done=Video.from("b1234567890");
        PhoneDownloads.persist(dir,waiting,owner,720,true);
        PhoneDownloads.persist(dir,done,owner,360,false);
        assertTrue(new File(dir,done.videoId+".mp4").createNewFile());
        assertTrue(new File(dir,done.videoId+".json").createNewFile());
        File job=new File(dir,waiting.videoId+".request");
        byte[] before=java.nio.file.Files.readAllBytes(job.toPath());
        org.robolectric.Shadows.shadowOf(c.getSystemService(android.net.ConnectivityManager.class)).clearAllNetworks();
        assertTrue(PhoneOffline.disconnected(c));
        assertEquals(0,DownloadNetwork.limit(c));
        java.util.concurrent.CountDownLatch hold=holdDownloadWorker();
        try{
            PhoneDownloads.initialise(c);
            drainDownloads("EDITS");
            // This distinguishes a skipped scan from a scan that deferred the unfinished job.
            assertFalse(new File(dir,done.videoId+".request").exists());
            assertArrayEquals(before,java.nio.file.Files.readAllBytes(job.toPath()));
            assertTrue("Offline scan queued network work",PhoneDownloads.pending().isEmpty());
        }finally{
            // Even a regression that submitted the job must find a local pair before WORK resumes.
            try{
                new File(dir,waiting.videoId+".mp4").createNewFile();
                new File(dir,waiting.videoId+".json").createNewFile();
            }finally{
                hold.countDown();
                drainDownloads("WORK");
            }
        }
        assertTrue(job.exists());
        // A new scan must still reconcile files while offline.
        PhoneDownloads.initialise(c);
        drainDownloads("EDITS");
        assertFalse(job.exists());
    }

    @Test public void restoredJobSurvivesConnectionAndProfileChangesWhileQueued() throws Exception {
        Application c=RuntimeEnvironment.getApplication();
        GlobalPreferences.instance(c);
        String owner=DownloadStore.owner();
        File dir=DownloadStore.directory(c,owner);
        assertTrue(dir.isDirectory() || dir.mkdirs());
        simulateDownloadRestart(owner);
        Video source=Video.from("c1234567890");
        PhoneDownloads.persist(dir,source,owner,720,true);
        File job=new File(dir,source.videoId+".request");
        byte[] before=java.nio.file.Files.readAllBytes(job.toPath());
        android.net.ConnectivityManager cm=c.getSystemService(android.net.ConnectivityManager.class);
        for(boolean switchProfile:new boolean[]{false,true}){
            org.robolectric.Shadows.shadowOf(cm).setActiveNetworkInfo(
                org.robolectric.shadows.ShadowNetworkInfo.newInstance(android.net.NetworkInfo.DetailedState.CONNECTED,
                    android.net.ConnectivityManager.TYPE_WIFI,0,true,true));
            android.net.NetworkCapabilities link=org.robolectric.shadows.ShadowNetworkCapabilities.newInstance();
            org.robolectric.Shadows.shadowOf(link).addTransportType(android.net.NetworkCapabilities.TRANSPORT_WIFI);
            org.robolectric.Shadows.shadowOf(link).addCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET);
            org.robolectric.Shadows.shadowOf(cm).setNetworkCapabilities(cm.getActiveNetwork(),link);
            assertFalse(PhoneOffline.disconnected(c));
            java.util.concurrent.CountDownLatch hold=holdDownloadWorker();
            try{
                PhoneDownloads.initialise(c);
                drainDownloads("EDITS");
                List<Video> pending=PhoneDownloads.pending();
                assertEquals("Expected restored job before "+(switchProfile?"profile switch":"disconnect"),1,pending.size());
                assertEquals(source.videoId,pending.get(0).videoId);
                assertEquals(owner,pending.get(0).downloadOwner);
                if(switchProfile){
                    com.liskovsoft.youtubeapi.service.internal.MediaServicePrefs.INSTANCE.onAccountChanged(null);
                    assertTrue(PhoneDownloads.pending().isEmpty());
                }else{
                    org.robolectric.Shadows.shadowOf(cm).clearAllNetworks();
                    assertTrue(PhoneOffline.disconnected(c));
                }
            }finally{
                hold.countDown();
                drainDownloads("WORK");
            }
            assertTrue(PhoneDownloads.pending().isEmpty());
            assertArrayEquals(before,java.nio.file.Files.readAllBytes(job.toPath()));
        }
        assertTrue(new File(dir,source.videoId+".mp4").createNewFile());
        assertTrue(new File(dir,source.videoId+".json").createNewFile());
        PhoneDownloads.initialise(c);
        drainDownloads("EDITS");
        assertFalse("Profile interruption must allow another scan",job.exists());
    }

    private static void downloadRoute(Application c,boolean cellular){
        android.net.ConnectivityManager cm=c.getSystemService(android.net.ConnectivityManager.class);
        org.robolectric.Shadows.shadowOf(cm).setActiveNetworkInfo(
            org.robolectric.shadows.ShadowNetworkInfo.newInstance(android.net.NetworkInfo.DetailedState.CONNECTED,
                cellular?android.net.ConnectivityManager.TYPE_MOBILE:android.net.ConnectivityManager.TYPE_WIFI,0,true,true));
        android.net.NetworkCapabilities link=org.robolectric.shadows.ShadowNetworkCapabilities.newInstance();
        org.robolectric.Shadows.shadowOf(link).addTransportType(cellular?
            android.net.NetworkCapabilities.TRANSPORT_CELLULAR:android.net.NetworkCapabilities.TRANSPORT_WIFI);
        org.robolectric.Shadows.shadowOf(link).addCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET);
        if(!cellular)org.robolectric.Shadows.shadowOf(link).addCapability(android.net.NetworkCapabilities.NET_CAPABILITY_NOT_METERED);
        org.robolectric.Shadows.shadowOf(cm).setNetworkCapabilities(cm.getActiveNetwork(),link);
        assertFalse(PhoneOffline.disconnected(c));
    }

    @Test public void newJobSurvivesSwitchToBlockedCellular() throws Exception {
        checkMeteredPause(-1);
    }

    @Test public void newExactJobSurvivesSwitchToLowerCellularCap() throws Exception {
        checkMeteredPause(360);
    }

    private static void checkMeteredPause(int cap) throws Exception {
        Application c=RuntimeEnvironment.getApplication();
        GlobalPreferences.instance(c);
        com.liskovsoft.smartyoutubetv2.common.prefs.AppPrefs prefs=com.liskovsoft.smartyoutubetv2.common.prefs.AppPrefs.instance(c);
        String key="mobile.v1.downloadData",old=prefs.getProfileData(key);
        try{
            assertTrue(prefs.setProfileData(key,String.valueOf(cap)));
            checkMeteredPause(c,cap);
        }finally{assertTrue(prefs.setProfileData(key,old==null?"0":old));}
    }

    private static void checkMeteredPause(Application c,int cap)throws Exception{
        String owner=DownloadStore.owner();
        simulateDownloadRestart(owner);
        downloadRoute(c,false);
        assertEquals(0,DownloadNetwork.limit(c));
        PhoneDownloads.initialise(c);
        drainDownloads("EDITS");
        Video source=Video.from("e1234567890");
        File dir=DownloadStore.directory(c,owner);
        File job=new File(dir,source.videoId+".request");
        byte[] before;
        java.util.concurrent.CountDownLatch hold=holdDownloadWorker();
        boolean blocked=false;
        try{
            PhoneDownloads.startExact(c,source,720);
            drainDownloads("EDITS");
            before=java.nio.file.Files.readAllBytes(job.toPath());
            assertEquals(1,PhoneDownloads.pending().size());
            downloadRoute(c,true);
            assertEquals(cap,DownloadNetwork.limit(c));
            // An exact quality above the cap skips all format lookups.
            blocked=true;
        }finally{
            if(!blocked)org.robolectric.Shadows.shadowOf(c.getSystemService(android.net.ConnectivityManager.class)).clearAllNetworks();
            hold.countDown();
            drainDownloads("WORK");
        }
        assertTrue(PhoneDownloads.pending().isEmpty());
        assertTrue("Metered route discarded a persisted download",job.isFile());
        assertArrayEquals(before,java.nio.file.Files.readAllBytes(job.toPath()));

        downloadRoute(c,false);
        assertEquals(0,DownloadNetwork.limit(c));
        hold=holdDownloadWorker();
        try{
            PhoneDownloads.initialise(c);
            drainDownloads("EDITS");
            List<Video> retry=PhoneDownloads.pending();
            assertEquals(1,retry.size());
            assertEquals(source.videoId,retry.get(0).videoId);
            assertEquals(owner,retry.get(0).downloadOwner);
        }finally{
            // Complete locally before releasing the worker so the retry never needs a network.
            try{
                new File(dir,source.videoId+".mp4").createNewFile();
                new File(dir,source.videoId+".json").createNewFile();
            }finally{
                hold.countDown();
                drainDownloads("WORK");
            }
        }
        assertFalse(job.exists());
    }

    @Test public void persistedNewJobSurvivesProfileChangeWhileQueued() throws Exception {
        Application c=RuntimeEnvironment.getApplication();
        GlobalPreferences.instance(c);
        String owner=DownloadStore.owner();
        File dir=DownloadStore.directory(c,owner);
        assertTrue(dir.isDirectory() || dir.mkdirs());
        simulateDownloadRestart(owner);
        PhoneDownloads.initialise(c);
        drainDownloads("EDITS");
        Video source=Video.from("d1234567890");
        File job=new File(dir,source.videoId+".request");
        byte[] before;
        java.util.concurrent.CountDownLatch hold=holdDownloadWorker();
        try{
            PhoneDownloads.startExact(c,source,720);
            drainDownloads("EDITS");
            before=java.nio.file.Files.readAllBytes(job.toPath());
            assertEquals(1,PhoneDownloads.pending().size());
        }finally{
            try{
                com.liskovsoft.youtubeapi.service.internal.MediaServicePrefs.INSTANCE.onAccountChanged(null);
            }finally{
                hold.countDown();
                drainDownloads("WORK");
            }
        }
        assertTrue(PhoneDownloads.pending().isEmpty());
        assertTrue("Profile change discarded a persisted download",job.isFile());
        assertArrayEquals(before,java.nio.file.Files.readAllBytes(job.toPath()));
        assertTrue(new File(dir,source.videoId+".mp4").createNewFile());
        assertTrue(new File(dir,source.videoId+".json").createNewFile());
        PhoneDownloads.initialise(c);
        drainDownloads("EDITS");
        assertFalse("Interrupted job must allow another scan",job.exists());
    }
}
