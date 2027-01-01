package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import java.io.File;
import java.io.FileOutputStream;
import java.util.Arrays;
import java.util.HashSet;
import org.json.JSONObject;
import com.liskovsoft.mediaserviceinterfaces.data.SponsorSegment;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import static org.junit.Assert.*;

public class PhoneDownloadsTest {
    private static com.liskovsoft.mediaserviceinterfaces.data.MediaFormat format(String language,String itag){
        Class<com.liskovsoft.mediaserviceinterfaces.data.MediaFormat> type=com.liskovsoft.mediaserviceinterfaces.data.MediaFormat.class;
        return type.cast(java.lang.reflect.Proxy.newProxyInstance(type.getClassLoader(),new Class<?>[]{type},(proxy,method,args)->{
            switch(method.getName()){
                case "getLanguage":return language;
                case "getITag":return itag;
                case "getQualityLabel":return "720p";
                case "getHeight":return 720;
                case "getWidth":return 1280;
                default:return null;
            }
        }));
    }

    @Test public void equalLanguagePreservesFileOrderButPreferredLanguageWins(){
        DownloadFormats.Variant direct=new DownloadFormats.Variant(null,format("en","18"),null);
        DownloadFormats.Variant adaptive=new DownloadFormats.Variant(null,format(null,"137"),format("en","140"));
        DownloadFormats.Variant french=new DownloadFormats.Variant(null,format("fr","18"),null);
        java.util.List<DownloadFormats.Variant> choices=Arrays.asList(direct,adaptive,french);
        DownloadFormats.sort(choices,"fr");
        assertEquals(Arrays.asList(french,direct,adaptive),choices);
    }

    @Test public void restoredDownloadKeepsDurationAndDistinguishesEmptyFromUnavailable() throws Exception {
        JSONObject data=new JSONObject().put("duration",120000L).put("segments",new org.json.JSONArray());
        Video failed=PhoneDownloads.restoreVideo("abcdefghijk","test",data.put("available",false));
        assertEquals(120000L,failed.getDurationMs());
        assertFalse(failed.offlineSkipsAvailable);
        Video empty=PhoneDownloads.restoreVideo("abcdefghijk","test",data.put("available",true));
        assertTrue(empty.offlineSkipsAvailable);
        assertTrue(empty.offlineSegments.isEmpty());
        data.remove("duration");
        assertEquals(-1L,PhoneDownloads.restoreVideo("abcdefghijk","test",data).getDurationMs());
        data.put("badge","1:10:00");
        assertEquals(4_200_000L,PhoneDownloads.restoreVideo("abcdefghijk","test",data).getDurationMs());
        data.put("duration",120000L);
        assertEquals(120000L,PhoneDownloads.restoreVideo("abcdefghijk","test",data).getDurationMs());
    }

    @Test public void audioLanguageAndOriginalTakePriorityOverItag(){
        int english=DownloadFormats.audioRank("de","en (original)","en.4","140");
        assertTrue(DownloadFormats.audioRank("de","de-DE (dubbed)","de-DE.10","139")>english);
        assertTrue(DownloadFormats.audioRank("de",null,"de.10","139")>english);
        assertTrue(DownloadFormats.audioRank("de","de (descriptive)","de.2","140")<english);
        assertTrue(DownloadFormats.audioRank("", "fr (original)",null,"139")>
                DownloadFormats.audioRank("", "de (dubbed-auto)",null,"140"));
        assertTrue(DownloadFormats.audioRank(null,null,null,"140")>
                DownloadFormats.audioRank(null,null,null,"139"));
    }

    @Test public void recoveryDistinguishesUnavailableStorageFromEmptyFolder()throws Exception{
        File dir=temp.newFolder("interrupted");
        PhoneDownloads.persist(dir,Video.from("abcdefghijk"),"A",720,true);
        File saved=PhoneDownloads.requests(dir).get(0);
        File unmounted=new File(dir,"unmounted");
        assertNull(PhoneDownloads.requests(unmounted));
        assertTrue(PhoneDownloads.paused(unmounted,"A").isEmpty());
        assertNull(PhoneDownloads.readForRecovery(new File(unmounted,saved.getName())));
        File staleMetadata=new File(saved.getPath()){
            @Override public long length(){return 0;}
        };
        assertEquals(720,PhoneDownloads.readForRecovery(staleMetadata).getInt("height"));
        assertTrue(saved.isFile());
    }

    @Test public void recoveredRequestsKeepQuality()throws Exception{
        File dir=temp.newFolder("pending");
        com.liskovsoft.smartyoutubetv2.common.app.models.data.Video v=
            com.liskovsoft.smartyoutubetv2.common.app.models.data.Video.from("a1234567890");
        PhoneDownloads.persist(dir,v,"A",720,true);
        File part=new File(dir,"a1234567890.part");
        assertTrue(part.createNewFile());
        PhoneDownloads.reconcile(dir,"A");
        assertFalse(part.exists());
        assertEquals(1,PhoneDownloads.requests(dir).size());
        File saved=PhoneDownloads.requests(dir).get(0);
        JSONObject request=new JSONObject(new String(java.nio.file.Files.readAllBytes(saved.toPath()),"UTF-8"));
        assertEquals("A",request.getString("scope"));
        assertEquals(720,request.getInt("height"));
        assertTrue(request.getBoolean("exact"));
        assertTrue(PhoneDownloads.requests(temp.newFolder("guest")).isEmpty());
    }
    @Test public void pausedRowsSurviveOfflineReopeningAndStaySeparateFromCompletedFiles()throws Exception{
        File dir=temp.newFolder("paused");
        com.liskovsoft.smartyoutubetv2.common.app.models.data.Video v=
            com.liskovsoft.smartyoutubetv2.common.app.models.data.Video.from("a1234567890");
        v.title="My paused video";
        v.author="Creator";
        PhoneDownloads.persist(dir,v,"A",720,true);
        assertTrue(PhoneDownloads.paused(dir,"B").isEmpty());
        for(int i=0;i<2;i++){
            assertEquals(1,PhoneDownloads.paused(dir,"A").size());
            com.liskovsoft.smartyoutubetv2.common.app.models.data.Video paused=PhoneDownloads.paused(dir,"A").get(0);
            assertEquals(v.videoId,paused.videoId);
            assertEquals(v.title,paused.title);
            assertEquals(v.author,paused.author);
            assertEquals("A",paused.downloadOwner);
            assertFalse(paused.playDownload);
        }
        assertTrue(new File(dir,v.videoId+".mp4").createNewFile());
        assertTrue(new File(dir,v.videoId+".json").createNewFile());
        assertTrue(PhoneDownloads.paused(dir,"A").isEmpty());
        assertEquals(1,PhoneDownloads.requests(dir).size());
    }

    @Test public void discardPausedRequestKeepsOtherRequestsAndCompletedVideos()throws Exception{
        File dir=temp.newFolder("discard");
        String a="aaaaaaaaaaa",b="bbbbbbbbbbb";
        for(String id:Arrays.asList(a,b))
            PhoneDownloads.persist(dir,com.liskovsoft.smartyoutubetv2.common.app.models.data.Video.from(id),"A",720,true);
        java.util.List<Video> rows=PhoneDownloads.paused(dir,"A");
        Video first=rows.get(0),second=rows.get(1);
        saved(dir,b,"A");
        assertFalse(PhoneDownloads.discardPaused(dir,"B",first));
        assertFalse(PhoneDownloads.discardPaused(dir,"A",Video.from("../"+a)));
        assertEquals(1,PhoneDownloads.paused(dir,"A").size());
        assertTrue(PhoneDownloads.discardPaused(dir,"A",first));
        assertFalse(PhoneDownloads.discardPaused(dir,"A",first));
        assertTrue(PhoneDownloads.paused(dir,"A").isEmpty());
        assertEquals(1,PhoneDownloads.requests(dir).size());
        assertTrue(PhoneDownloads.discardPaused(dir,"A",second));
        assertEquals(Arrays.asList(b),PhoneDownloads.orderedIds(dir));
    }

    @Test public void olderRequestWithoutIdCanStillBeCancelled()throws Exception{
        File dir=temp.newFolder("legacy");
        JSONObject request=new JSONObject().put("scope","A").put("height",720).put("exact",true);
        java.nio.file.Files.write(new File(dir,"abcdefghijk.request").toPath(),request.toString().getBytes("UTF-8"));
        Video old=PhoneDownloads.paused(dir,"A").get(0);
        assertTrue(PhoneDownloads.discardPaused(dir,"A",old));
    }

    @Test public void staleCancelCannotDeleteNewRequestForSameVideo()throws Exception{
        File dir=temp.newFolder("replaced");
        Video video=Video.from("abcdefghijk");
        PhoneDownloads.persist(dir,video,"A",720,true);
        Video old=PhoneDownloads.paused(dir,"A").get(0);
        assertTrue(PhoneDownloads.discardPaused(dir,"A",old));
        PhoneDownloads.persist(dir,video,"A",720,true);
        assertFalse(PhoneDownloads.discardPaused(dir,"A",old));
        Video current=PhoneDownloads.paused(dir,"A").get(0);
        assertTrue(PhoneDownloads.discardPaused(dir,"A",current));
    }

    @Test public void adaptiveBudgetReservesBothTracksOutputAndMuxMargin()throws Exception{
        long mb=1024L*1024;
        try{PhoneDownloads.checkAdaptiveSpace(266*mb,100*mb);fail();}
        catch(PhoneDownloads.StorageFull expected){}
        PhoneDownloads.checkAdaptiveSpace(268*mb,100*mb);
        try{PhoneDownloads.checkAdaptiveSpace(1073*mb,500*mb);fail();}
        catch(PhoneDownloads.StorageFull expected){}
        PhoneDownloads.checkAdaptiveSpace(1074*mb,500*mb);
    }
    @Test public void meteredLimitIsStrictEvenForMissingQuality(){
        assertTrue(DownloadNetwork.allowed(0,1080));
        assertTrue(DownloadNetwork.allowed(360,360));
        assertFalse(DownloadNetwork.allowed(360,720));
        assertFalse(DownloadNetwork.allowed(360,0));
        assertFalse(DownloadNetwork.allowed(-1,144));
    }
    @Test public void fallbackCountsDistinctEligibleQualities(){
        HashSet<Integer> found=new HashSet<>(Arrays.asList(720,720));
        assertTrue(DownloadFormats.discoverMore(found,360,0));
        assertTrue(DownloadFormats.discoverMore(found,0,360));
        found.add(360);
        assertFalse(DownloadFormats.discoverMore(found,0,360));
        assertFalse(DownloadFormats.discoverMore(found,0,0));
    }
    @Test public void fixedQualityKeepsLookingPastTwoHigherResolutions(){
        HashSet<Integer> found=new HashSet<>(Arrays.asList(1080,720));
        assertFalse(DownloadFormats.discoverMore(found,0,0,false));
        assertTrue(DownloadFormats.discoverMore(found,0,144,false));
        assertTrue(DownloadFormats.discoverMore(found,1080,144,false));
        found.add(144);
        assertFalse(DownloadFormats.discoverMore(found,0,144,false));
    }
    @Test public void meteredCapAllowsLowerAutomaticQualityButPausesExactChoice(){
        HashSet<Integer> found=new HashSet<>(Arrays.asList(1080,720));
        assertTrue(DownloadFormats.discoverMore(found,360,720,false));
        assertFalse(DownloadFormats.discoverMore(found,360,720,true));
        assertFalse(DownloadFormats.discoverMore(found,-1,720,false));
        found.add(360);
        assertFalse(DownloadFormats.discoverMore(found,360,720,false));
    }
    @Test public void portraitUsesProviderResolutionOrShortSide(){
        assertEquals(720,DownloadFormats.quality("720p60",720,1280));
        assertEquals(720,DownloadFormats.quality("720p",1280,720));
        assertEquals(720,DownloadFormats.quality(null,720,1280));
        assertEquals(360,DownloadFormats.quality("360p",720,1280));
        assertEquals(0,DownloadFormats.quality(null,-1,-1));
    }
    @Test public void muxPreservesReserveAndContainerMargin() throws Exception {
        long mb=1024L*1024;
        DownloadMux.checkSpace(80*mb,10*mb,10*mb);
        try{DownloadMux.checkSpace(70*mb,5*mb,10*mb);fail();}
        catch(PhoneDownloads.StorageFull expected){}
    }
    @Rule public final TemporaryFolder temp=new TemporaryFolder();

    @Test public void chapterIdentitySurvivesOfflineIndexRoundTrip() throws Exception {
        JSONObject entry=new JSONObject().put("category","chapter").put("action","chapter")
            .put("start",15000).put("end",32000).put("duration",60000);
        SponsorSegment legacy=PhoneDownloads.readSegment(entry);
        assertNull(legacy.getDescription());
        assertNull(legacy.getUuid());
        assertEquals(15000,legacy.getStartMs());
        assertEquals(32000,legacy.getEndMs());
        entry.put("description","Opening").put("uuid","sample");
        String saved=PhoneDownloads.writeSegment(PhoneDownloads.readSegment(entry)).toString();
        SponsorSegment restored=PhoneDownloads.readSegment(new JSONObject(saved));
        assertEquals("Opening",restored.getDescription());
        assertEquals("sample",restored.getUuid());
        assertEquals("chapter",restored.getCategory());
        assertEquals("chapter",restored.getAction());
        assertEquals(60000,restored.getVideoDurationMs());
    }

    @Test public void transferProgressWaitsForFileCommitAndHandlesUnknownSizes(){
        assertEquals(-2,PhoneDownloads.transferPercent(123,-1));
        assertEquals(-2,PhoneDownloads.transferPercent(123,0));
        assertEquals(0,PhoneDownloads.transferPercent(0,256));
        assertEquals(37,PhoneDownloads.transferPercent(3,8));
        assertEquals(99,PhoneDownloads.transferPercent(256,256));
        assertEquals(99,PhoneDownloads.transferPercent(Long.MAX_VALUE,Long.MAX_VALUE));
        assertEquals(-3,PhoneDownloads.percent(null));
        assertTrue(PhoneDownloads.pending().isEmpty());
    }

    @Test public void unknownLengthTransferCannotSpendReserve(){
        long mib=1024L*1024;
        assertEquals(36*mib,PhoneDownloads.budget(100*mib));
        assertEquals(0,PhoneDownloads.budget(64*mib));
        assertEquals(0,PhoneDownloads.budget(8*mib));
    }

    @Test public void rejectsMismatchedOrLiveDownload(){
        assertFalse(PhoneDownloads.matchingVideo("original","trailer",false));
        assertFalse(PhoneDownloads.matchingVideo("original","original",true));
        assertTrue(PhoneDownloads.matchingVideo("original","original",false));
    }

    @Test public void removesOnlyUnpairedFilesInCurrentDirectory() throws Exception {
        File dir=temp.newFolder("current");
        File other=temp.newFolder("other");
        File keep=new File(dir,"abcdefghijk.mp4"),index=new File(dir,"abcdefghijk.json");
        File[] saved={keep,index,new File(dir,"misc.txt"),new File(other,"abcdefghijk.part")};
        File[] abandoned={new File(dir,"abcdefghijk.request.tmp"),new File(dir,"abcdefghi12.part"),new File(dir,"abcdefghijk.tmp"),
            new File(dir,"abcdefghij1.mp4"),new File(dir,"abcdefghij2.json")};
        for(File f:saved)assertTrue(f.createNewFile());
        for(File f:abandoned)assertTrue(f.createNewFile());
        PhoneDownloads.reconcile(dir,"test");
        for(File f:saved)assertTrue(f.exists());
        for(File f:abandoned)assertFalse(f.exists());
    }

    private static void saved(File dir,String id,String owner) throws Exception {
        File video=new File(dir,id+".mp4");
        assertTrue(video.createNewFile());
        assertTrue(video.setLastModified(1700000000000L));
        try(FileOutputStream output=new FileOutputStream(new File(dir,id+".json"))){
            output.write(new JSONObject().put("scope",owner).toString().getBytes("UTF-8"));
        }
    }

    @Test public void movesPersistInBothDirectionsAndNewDownloadsComeFirst() throws Exception {
        String a="aaaaaaaaaaa",b="bbbbbbbbbbb",c="ccccccccccc",d="ddddddddddd";
        File dir=temp.newFolder("downloads");
        for(String id:Arrays.asList(a,b,c))saved(dir,id,"test");
        PhoneDownloads.reorder(dir,a,c);
        assertEquals(Arrays.asList(b,c,a),PhoneDownloads.orderedIds(dir));
        PhoneDownloads.reorder(dir,c,b);
        saved(dir,d,"test");
        PhoneDownloads.reconcile(dir,"test");
        assertEquals(Arrays.asList(d,c,b,a),PhoneDownloads.orderedIds(dir));
        try{
            PhoneDownloads.reorder(dir,b,"missing0000");
            fail("stale target");
        }catch(java.io.IOException expected){
            assertEquals(Arrays.asList(d,c,b,a),PhoneDownloads.orderedIds(dir));
        }
    }

    @Test public void unreadableLibraryIsNotReportedAsEmpty()throws Exception{
        File dir=temp.newFolder("empty-library");
        assertTrue(PhoneDownloads.orderedIds(dir).isEmpty());
        File unavailable=new File(dir.getPath()){
            @Override public File[] listFiles(java.io.FileFilter filter){return null;}
        };
        try{
            PhoneDownloads.orderedIds(unavailable);
            fail("The UI needs a failure to offer retry");
        }catch(java.io.IOException expected){assertNotNull(expected.getMessage());}
    }

    @Test public void sortingCompletedDownloadsPreservesDragOrderAndExcludesPartialFiles()throws Exception{
        File dir=temp.newFolder("download-library");
        Video a=Video.from("aaaaaaaaaaa"),b=Video.from("bbbbbbbbbbb");
        a.title="zebra";b.title="Alpha";
        a.playDownload=b.playDownload=true;
        a.restoreDownloadDuration(24000);b.restoreDownloadDuration(48000);
        for(Video v:Arrays.asList(a,b)){
            saved(dir,v.videoId,"test");
            File media=new File(dir,v.videoId+".mp4");
            try(FileOutputStream out=new FileOutputStream(media)){out.write(new byte[v==a?20:50]);}
            assertTrue(media.setLastModified(v==a?1700000000000L:1700000100000L));
        }
        try(FileOutputStream out=new FileOutputStream(new File(dir,"ccccccccccc.part"))){out.write(new byte[99]);}
        PhoneDownloads.reorder(dir,b.videoId,a.videoId);
        java.util.List<Video> custom=Arrays.asList(a,b);
        PhoneDownloads.Page page=new PhoneDownloads.Page(dir,custom,PhoneDownloads.Order.MANUAL);
        assertEquals(70L,page.used);
        assertEquals(new File(dir,a.videoId+".mp4"),page.thumbnailSource(a));
        assertNull(page.thumbnailSource(Video.from("ccccccccccc")));
        assertEquals(Long.valueOf(20L),page.sizes.get(a.videoId));
        assertEquals(custom,page.rows);
        assertEquals(custom,new PhoneDownloads.Page(dir,Arrays.asList(b,a),PhoneDownloads.Order.OLDEST).rows);
        for(PhoneDownloads.Order order:Arrays.asList(PhoneDownloads.Order.NEWEST,PhoneDownloads.Order.TITLE,
                PhoneDownloads.Order.DURATION,PhoneDownloads.Order.SIZE)){
            assertEquals(Arrays.asList(b,a),new PhoneDownloads.Page(dir,custom,order).rows);
        }
        assertEquals(Arrays.asList(a.videoId,b.videoId),PhoneDownloads.orderedIds(dir));
        assertEquals(PhoneDownloads.Order.MANUAL,PhoneDownloads.Order.from("unsupported"));
    }

    @Test public void batchDeleteProtectsOtherProfilesAndKeepsUnselectedOrder() throws Exception {
        String a="aaaaaaaaaaa",b="bbbbbbbbbbb",c="ccccccccccc",d="ddddddddddd";
        File dir=temp.newFolder("downloads"), other=temp.newFolder("other");
        saved(dir,a,"test");
        saved(dir,b,"test_yt_scope");
        saved(dir,c,"test");
        saved(dir,d,"other");
        saved(other,a,"other");
        PhoneDownloads.reorder(dir,d,a);
        HashSet<String> deleted=new HashSet<>();
        assertEquals(2,PhoneDownloads.deleteFiles(dir,"test",new HashSet<>(Arrays.asList(a,b,d,"../other/"+a)),deleted));
        assertEquals(new HashSet<>(Arrays.asList(a,b)),deleted);
        assertEquals(Arrays.asList(d,c),PhoneDownloads.orderedIds(dir));
        assertEquals(Arrays.asList(a),PhoneDownloads.orderedIds(other));
        assertFalse(new File(dir,a+".json").exists());
        assertFalse(new File(dir,b+".mp4").exists());
        saved(dir,b,"test");
        assertEquals(Arrays.asList(b,d,c),PhoneDownloads.orderedIds(dir));
    }

    @Test public void oldIndexesNeedNoMetadataAndSavedDatesStayRelative() throws Exception {
        JSONObject data=new JSONObject();
        assertEquals("",PhoneDownloads.downloadStats(data,1700000000000L));
        data.put("views","10K views").put("published",1700000000000L);
        assertEquals("10K views ∙ 2 hours ago",PhoneDownloads.downloadStats(data,1700007200000L));
    }
    @Test public void backfillsLegacyCardWithoutOverwritingOfflineData() throws Exception {
        JSONObject data=new JSONObject().put("scope","test").put("title","Original").put("segments",new org.json.JSONArray());
        assertTrue(PhoneDownloads.needsDetails(data));
        assertTrue(PhoneDownloads.mergeDetails(data,"aaaaaaaaaaa",65000,null));
        assertEquals(65000,data.getLong("duration"));
        Class<com.liskovsoft.mediaserviceinterfaces.data.MediaItemMetadata> type=
                com.liskovsoft.mediaserviceinterfaces.data.MediaItemMetadata.class;
        com.liskovsoft.mediaserviceinterfaces.data.MediaItemMetadata metadata=type.cast(
                java.lang.reflect.Proxy.newProxyInstance(type.getClassLoader(),new Class[]{type},(p,m,args)->{
                    switch(m.getName()){
                        case "getVideoId":return "aaaaaaaaaaa";
                        case "getChannelId":return "UC1";
                        case "getAuthor":return "Creator";
                        case "isAuthorVerified":return true;
                        case "getViewCount":return "300";
                        case "getPublishedDate":return "2025-07-01";
                        default:return null;
                    }
                }));
        assertFalse(PhoneDownloads.mergeDetails(data,"bbbbbbbbbbb",0,metadata));
        assertFalse(PhoneDownloads.mergeDetails(data.put("channel","UC2"),"aaaaaaaaaaa",0,metadata));
        assertTrue(PhoneDownloads.mergeDetails(data.put("channel","UC1"),"aaaaaaaaaaa",0,metadata));
        assertFalse(PhoneDownloads.needsDetails(data));
        assertEquals("Creator",data.getString("author"));
        assertEquals("300 views",data.getString("views"));
        assertTrue(data.getBoolean("verified"));
        assertEquals("Original",data.getString("title"));
        assertEquals(0,data.getJSONArray("segments").length());
        assertFalse(PhoneDownloads.mergeDetails(data,"aaaaaaaaaaa",100,metadata));
    }

    @Test public void queueRemovalDependsOnMediaDeletionEvenIfMetadataCleanupFails() throws Exception {
        File video=temp.newFile("saved.mp4"), missing=new File(temp.getRoot(),"missing.json");
        HashSet<String> deleted=new HashSet<>();
        assertFalse(PhoneDownloads.deletePair(video,missing,"a",deleted));
        assertFalse(PhoneDownloads.deletePair(video,missing,"b",deleted));
        assertEquals(java.util.Collections.singleton("a"),deleted);
    }

    @Test public void redownloadAfterInterruptedOrderReplacementComesFirst() throws Exception {
        String a="aaaaaaaaaaa",b="bbbbbbbbbbb";
        File dir=temp.newFolder("backup");
        saved(dir,a,"test");
        saved(dir,b,"test");
        PhoneDownloads.reorder(dir,a,b);
        assertTrue(new File(dir,"order.json").renameTo(new File(dir,"order.bak")));
        assertEquals(Arrays.asList(b,a),PhoneDownloads.orderedIds(dir));
        assertEquals(1,PhoneDownloads.deleteFiles(dir,"test",java.util.Collections.singleton(a)));
        saved(dir,a,"test");
        assertEquals(Arrays.asList(a,b),PhoneDownloads.orderedIds(dir));
    }

    @Test public void repairedIndexCanRecoverTitleFromMatchingMetadata() throws Exception {
            String id="aaaaaaaaaaa";
            Class<com.liskovsoft.mediaserviceinterfaces.data.MediaItemMetadata> type=
                    com.liskovsoft.mediaserviceinterfaces.data.MediaItemMetadata.class;
            com.liskovsoft.mediaserviceinterfaces.data.MediaItemMetadata metadata=type.cast(
                    java.lang.reflect.Proxy.newProxyInstance(type.getClassLoader(),new Class[]{type},(p,m,args)->{
                        switch(m.getName()){
                            case "getVideoId":return id;
                            case "getChannelId":return "UC1";
                            case "getTitle":return "Recovered title";
                            case "isAuthorVerified":return false;
                            case "getDurationMs":return 65000L;
                            default:return null;
                        }
                    }));
            JSONObject repaired=new JSONObject().put("title",id).put("scope","test");
            assertFalse(PhoneDownloads.mergeDetails(repaired,"bbbbbbbbbbb",0,metadata));
            assertEquals(id,repaired.getString("title"));
            assertTrue(PhoneDownloads.mergeDetails(repaired,id,0,metadata));
            assertEquals("Recovered title",repaired.getString("title"));
            repaired.put("title","Personal title");
            PhoneDownloads.mergeDetails(repaired,id,0,metadata);
            assertEquals("Personal title",repaired.getString("title"));
        }
}
