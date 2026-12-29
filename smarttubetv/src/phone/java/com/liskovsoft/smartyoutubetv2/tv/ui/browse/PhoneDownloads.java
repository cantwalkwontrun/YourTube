package com.liskovsoft.smartyoutubetv2.tv.ui.browse;
import android.content.Context;
import com.liskovsoft.smartyoutubetv2.tv.R;
import android.media.MediaExtractor;
import android.media.MediaMetadataRetriever;
import com.liskovsoft.mediaserviceinterfaces.data.MediaItemMetadata;
import com.liskovsoft.mediaserviceinterfaces.data.MediaFormat;
import com.liskovsoft.youtubeapi.formatbuilders.utils.MediaFormatUtils;
import com.liskovsoft.youtubeapi.service.internal.MediaServicePrefs;
import android.os.*;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.service.DownloadStore;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.controllers.SponsorBlockController;
import com.liskovsoft.mediaserviceinterfaces.MediaItemService;
import com.liskovsoft.mediaserviceinterfaces.data.MediaItemFormatInfo;
import com.liskovsoft.mediaserviceinterfaces.data.SponsorSegment;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Playlist;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.prefs.*;
import com.liskovsoft.youtubeapi.service.YouTubeServiceManager;
import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;
import org.json.*;

final class PhoneDownloads {
    static volatile long revision;
    private static final ExecutorService WORK=Executors.newSingleThreadExecutor();
    // File-only edits must not wait behind a network transfer.
    private static final ExecutorService EDITS=Executors.newSingleThreadExecutor();
    // UI polling must never wait for the file operations guarded by PhoneDownloads.class.
    private static void changed(){synchronized(transfers){revision++;}}
    // Display priority runs from left to right. Downloads have per-video overlays,
    // and automatic metadata writes only need the file lock.
    enum Job {
        SPONSOR(R.string.yt_offline_refreshing_skips), REPAIR(R.string.yt_offline_repairing),
        DELETE(R.string.yt_offline_deleting), CANCEL(R.string.yt_offline_cancelling),
        DOWNLOAD(0), DETAILS(0);
        final int message;
        Job(int message){this.message=message;}
    }
    private static final ConcurrentMap<String,Job> active=new ConcurrentHashMap<>();
    enum Stage { DOWNLOAD, COMBINE, SAVE }
    static final class Progress {
        final Stage stage;
        final int percent;
        Progress(Stage stage,int percent){this.stage=stage;this.percent=percent;}
    }
    static final class Transfer {
        final Context app;
        final Video video;
        final long generation;
        volatile Progress status=new Progress(Stage.DOWNLOAD,-1);
        volatile DownloadNotice notice;
        void tell(String text){
            new Handler(Looper.getMainLooper()).post(()->{if(current())PhoneNotice.show(app,text);});
        }
        int height;
        long nextCheck;
        boolean temporaryFailure;
        void checkResponse(int status)throws IOException{
            if(status==200)return;
            // Keep trying other formats. Pause only if none of them succeeds.
            if(status==408 || status==429 || status>=500 && status<600)temporaryFailure=true;
            throw new IOException("HTTP "+status);
        }
        boolean pauseOrClearRequest(boolean deferred,boolean downloaded){
            if(deferred || temporaryFailure && !downloaded)return true;
            file(DownloadStore.directory(app,video.downloadOwner),video.videoId,".request").delete();
            return false;
        }
        void checkOwner() throws StaleTransfer {
            if(!current())throw new StaleTransfer();
        }
        void checkNetwork() throws IOException {
            checkOwner();
            if(!DownloadNetwork.allowed(DownloadNetwork.limit(app),height))throw new NetworkLimit();
            nextCheck=SystemClock.elapsedRealtime()+250;
        }
        void progress(int value){
            progress(Stage.DOWNLOAD,value);
        }
        void progress(Stage stage,int value){
            if(status.stage!=stage || status.percent!=value)status=new Progress(stage,value);
            if(notice!=null && current())notice.update(stage,value);
        }

        Transfer(Context app,Video source,String owner,long generation){
            this.app=app;
            this.generation=generation;
            video=Video.from(source);
            video.downloadOwner=owner;
            video.playDownload=false;
        }

        boolean current(){
            return generation==MediaServicePrefs.INSTANCE.getGeneration()
                && video.downloadOwner.equals(DownloadStore.owner()) && AccountsData.instance(app).isPasswordAccepted();
        }
    }
    private static final Map<String,Transfer> transfers=new LinkedHashMap<>();
    static List<Video> pending(){
        List<Video> rows=new ArrayList<>();
        List<Transfer> snapshot;
        synchronized(transfers){snapshot=new ArrayList<>(transfers.values());}
        for(Transfer transfer:snapshot){
            if(transfer.current())rows.add(Video.from(transfer.video));
        }
        return rows;
    }
    // -3 absent, -2 indeterminate, -1 queued. The file is not ready at end of network I/O.
    static int percent(Video video){return status(video).percent;}
    static Progress status(Video video){
        if(video==null || video.downloadOwner==null || video.playDownload)return new Progress(Stage.DOWNLOAD,-3);
        Transfer transfer;
        synchronized(transfers){transfer=transfers.get(video.downloadOwner+":"+video.videoId);}
        return transfer!=null && transfer.current()?transfer.status:new Progress(Stage.DOWNLOAD,-3);
    }
    static int transferPercent(long count,long total){
        return total<=0?-2:(int)Math.min(99d,100d*Math.max(0L,count)/total);
    }
    private static void enqueue(String key,Transfer transfer){
        synchronized(transfers){transfers.put(key,transfer);revision++;}
    }
    private static void finish(String key){
        synchronized(transfers){transfers.remove(key);active.remove(key);revision++;}
    }
    private static void message(Context c,String s) {
        new Handler(Looper.getMainLooper()).post(()->PhoneNotice.show(c,s));
    }
    private static final MediaServicePrefs.ProfileChangeListener noticeGuard=new MediaServicePrefs.ProfileChangeListener(){
        @Override public void beforeProfileChange(){}
        @Override public void onProfileChanged(){
            List<Transfer> snapshot;
            synchronized(transfers){snapshot=new ArrayList<>(transfers.values());}
            for(Transfer transfer:snapshot){
                DownloadNotice notice=transfer.notice;
                if(notice!=null && transfer.generation!=MediaServicePrefs.INSTANCE.getGeneration())notice.finish();
            }
        }
    };
    private static final java.util.concurrent.atomic.AtomicBoolean registered=new java.util.concurrent.atomic.AtomicBoolean();
    private static final Set<String> prepared=Collections.newSetFromMap(new ConcurrentHashMap<String,Boolean>());
    static void initialise(Context context) {
        Context app=context.getApplicationContext();
        String owner=DownloadStore.owner();
        if(registered.compareAndSet(false,true)){
            MediaServicePrefs.INSTANCE.addListener(noticeGuard);
            DownloadNotice.clearPrevious(app);
        }
        revokeStaleNotices();
        if(!AccountsData.instance(app).isPasswordAccepted() || !prepared.add(owner))return;
        long generation=MediaServicePrefs.INSTANCE.getGeneration();
        // Run ahead of newly submitted requests, even when the transfer worker is busy.
        EDITS.execute(()->{
            File dir=prepare(app,owner);
            boolean offline=false,retry=false;
            List<File> pending=requests(dir);
            if(pending==null){prepared.remove(owner);return;}
            for(File request:pending){
                if(!owner.equals(DownloadStore.owner()) || generation!=MediaServicePrefs.INSTANCE.getGeneration()
                        || !AccountsData.instance(app).isPasswordAccepted()){prepared.remove(owner);return;}
                try{
                    JSONObject record=readForRecovery(request);
                    if(record==null){retry=true;continue;}
                    String id=request.getName().substring(0,11);
                    if(!owner.equals(record.optString("scope")))continue;
                    if(file(dir,id,".mp4").exists() && file(dir,id,".json").exists()){request.delete();continue;}
                    // Keep scanning for completed pairs even when another job needs a connection.
                    if(offline || PhoneOffline.disconnected(app)){offline=true;continue;}
                    Video v=requestVideo(record,id,owner);
                    submit(app,v,record.getInt("height"),record.getBoolean("exact"),owner,generation,true);
                }catch(JSONException invalid){request.delete();}
            }
            if(offline || retry)prepared.remove(owner);
        });
    }
    static void revokeStaleNotices(){
        List<Transfer> snapshot;
        synchronized(transfers){snapshot=new ArrayList<>(transfers.values());}
        for(Transfer transfer:snapshot){
            DownloadNotice notice=transfer.notice;
            if(notice!=null && !transfer.current())notice.finish();
        }
    }
    // A failed directory listing must not mark recovery complete.
    @androidx.annotation.Nullable static List<File> requests(File dir){
        File[] files=dir.listFiles((parent,name)->name.matches("[a-zA-Z0-9_-]{11}[.]request"));
        if(files==null)return null;
        Arrays.sort(files,(a,b)->{
            int byTime=Long.compare(a.lastModified(),b.lastModified());
            return byTime!=0?byTime:a.getName().compareTo(b.getName());
        });
        return Arrays.asList(files);
    }
    private static Video requestVideo(JSONObject record,String id,String owner){
        Video v=Video.from(id);
        v.downloadOwner=owner;
        // Older request files have no ID. A subsequent replacement always gets a new one.
        v.downloadRequestId=record.optString("requestId","");
        v.playDownload=false;
        v.title=record.optString("title",id);
        v.author=record.optString("author",null);
        v.channelId=record.optString("channel",null);
        v.cardImageUrl=record.optString("thumbnail",null);
        v.isAuthorVerified=record.optBoolean("verified");
        return v;
    }
    enum Order {
        MANUAL("Custom order"), NEWEST("Newest first"), OLDEST("Oldest first"),
        TITLE("Title A–Z"), SIZE("Largest first"), DURATION("Longest first");

        final String label;
        Order(String label){this.label=label;}
        static Order from(String value){
            for(Order order:values())if(order.name().equals(value))return order;
            return MANUAL;
        }
    }

    // Only the I/O worker touches files. Filtering, progress updates and layout
    // use the same snapshot. Sorting never overwrites the user's drag order.
    static final class Page {
        final List<Video> rows=new ArrayList<>();
        final Map<String,Long> sizes=new HashMap<>();
        long used,free=-1;

        private final File directory;

        Page(){directory=null;}
        File thumbnailSource(Video video){
            // Only completed, indexed downloads contributed a size in this snapshot.
            return directory!=null && sizes.containsKey(video.videoId)?new File(directory,video.videoId+".mp4"):null;
        }
        Page(File dir,List<Video> completed,Order order){
            directory=dir;
            rows.addAll(completed);
            Map<String,Long> dates=new HashMap<>();
            for(Video video:rows){
                File media=file(dir,video.videoId,".mp4");
                long bytes=media.length();
                sizes.put(video.videoId,bytes);
                used+=bytes;
                if(order==Order.NEWEST || order==Order.OLDEST)dates.put(video.videoId,media.lastModified());
            }
            switch(order){
                case NEWEST:Collections.sort(rows,(a,b)->Long.compare(dates.get(b.videoId),dates.get(a.videoId)));break;
                case OLDEST:Collections.sort(rows,(a,b)->Long.compare(dates.get(a.videoId),dates.get(b.videoId)));break;
                case SIZE:Collections.sort(rows,(a,b)->Long.compare(sizes.get(b.videoId),sizes.get(a.videoId)));break;
                case DURATION:Collections.sort(rows,(a,b)->Long.compare(b.getDurationMs(),a.getDurationMs()));break;
                case TITLE:
                    java.text.Collator names=java.text.Collator.getInstance();
                    names.setStrength(java.text.Collator.SECONDARY);
                    Collections.sort(rows,(a,b)->names.compare(Objects.toString(a.title,""),Objects.toString(b.title,"")));
                    break;
                case MANUAL:break;
            }
        }
    }

    // Paused requests are separate from completed files for sort, storage and playback.
    static Page page(Context c,Order order)throws IOException{
        String owner=DownloadStore.owner();
        long generation=MediaServicePrefs.INSTANCE.getGeneration();
        if(!AccountsData.instance(c).isPasswordAccepted())return new Page();
        File dir=DownloadStore.directory(c,owner);
        Page page=new Page(dir,list(c),order);
        // The profile folder may not exist yet. Its parent is on the same volume.
        try{page.free=new StatFs(dir.getParent()).getAvailableBytes();}
        catch(IllegalArgumentException unavailable){ /* Keep the library usable without a space estimate. */ }
        page.rows.addAll(paused(dir,owner));
        return owner.equals(DownloadStore.owner()) && generation==MediaServicePrefs.INSTANCE.getGeneration()
                && AccountsData.instance(c).isPasswordAccepted()?page:new Page();
    }
    static List<Video> paused(File dir,String owner){
        List<Video> paused=new ArrayList<>();
        List<File> pending=requests(dir);
        if(pending==null)return paused;
        for(File request:pending){
            String id=request.getName().substring(0,11);
            if(active.containsKey(owner+":"+id) || file(dir,id,".mp4").isFile() && file(dir,id,".json").isFile())continue;
            try{
                JSONObject record=read(request);
                if(owner.equals(record.optString("scope")) && record.has("height") && record.has("exact"))
                    paused.add(requestVideo(record,id,owner));
            }catch(Exception unavailable){/* A transfer may have finished while reading. */}
        }
        return paused;
    }
    static void discardPaused(Context context,Video row){
        Context app=context.getApplicationContext();
        String owner=DownloadStore.owner();
        long generation=MediaServicePrefs.INSTANCE.getGeneration();
        if(row.playDownload || !owner.equals(row.downloadOwner) || !AccountsData.instance(app).isPasswordAccepted())return;
        EDITS.execute(()->{
            if(generation!=MediaServicePrefs.INSTANCE.getGeneration() || !owner.equals(DownloadStore.owner())
                    || !AccountsData.instance(app).isPasswordAccepted())return;
            boolean removed=discardPaused(DownloadStore.directory(app,owner),owner,row);
            changed();
            if(!removed)message(app,"Download changed or could not be cancelled");
        });
    }
    private static boolean matchesRequest(JSONObject record,String owner,Video row){
        return !row.playDownload && owner.equals(row.downloadOwner) && owner.equals(record.optString("scope"))
            && record.optString("requestId","").equals(row.downloadRequestId);
    }
    static boolean discardPaused(File dir,String owner,Video row){
        String id=row.videoId;
        if(id==null || !id.matches("[a-zA-Z0-9_-]{11}"))return false;
        String key=owner+":"+id;
        if(active.putIfAbsent(key,Job.CANCEL)!=null)return false;
        try{
            File request=file(dir,id,".request");
            return matchesRequest(read(request),owner,row) && request.delete();
        }catch(Exception unavailable){return false;}
        finally{active.remove(key);}
    }
    static void retry(Context context,Video row){
        Context app=context.getApplicationContext();
        String owner=DownloadStore.owner(),id=row.videoId;
        if(row.playDownload || !owner.equals(row.downloadOwner) || !AccountsData.instance(app).isPasswordAccepted())return;
        long generation=MediaServicePrefs.INSTANCE.getGeneration();
        EDITS.execute(()->{
            try{
                if(active.containsKey(owner+":"+id))return;
                JSONObject record=read(file(DownloadStore.directory(app,owner),id,".request"));
                if(generation!=MediaServicePrefs.INSTANCE.getGeneration() || !owner.equals(DownloadStore.owner())
                        || !AccountsData.instance(app).isPasswordAccepted())return;
                if(!matchesRequest(record,owner,row)){changed();return;}
                if(PhoneOffline.disconnected(app)){message(app,"Connect to the internet to retry");return;}
                submit(app,requestVideo(record,id,owner),record.getInt("height"),record.getBoolean("exact"),owner,generation,true);
            }catch(Exception unavailable){changed();}
        });
    }
    static void persist(File dir,Video v,String owner,int height,boolean exact)throws IOException,JSONException{
        JSONObject record=new JSONObject().put("scope",owner).put("requestId",UUID.randomUUID().toString())
            .put("height",height).put("exact",exact)
            .put("title",v.title).put("channel",v.channelId).put("author",v.author)
            .put("thumbnail",v.cardImageUrl).put("verified",v.isAuthorVerified);
        File staging=file(dir,v.videoId,".request.tmp");
        try{
            write(staging,record);
            if(!staging.renameTo(file(dir,v.videoId,".request")))throw new IOException();
        }finally{staging.delete();}
    }
    private static File file(File dir,String id,String suffix) {
        if(id==null || !id.matches("[a-zA-Z0-9_-]{11}")) throw new IllegalArgumentException();
        return new File(dir,id+suffix);
    }
    static JSONObject readForRecovery(File request)throws JSONException{
        try{return read(request);}
        catch(IOException unavailable){return null;} // Retry on the next initialisation.
    }
    private static JSONObject read(File f)throws IOException,JSONException{
        try(FileInputStream stream=new FileInputStream(f);DataInputStream in=new DataInputStream(stream)){
            long size=stream.getChannel().size();
            if(size>2097152)throw new JSONException("Record too large");
            byte[] bytes=new byte[(int)size];
            in.readFully(bytes);
            return new JSONObject(new String(bytes,"UTF-8"));
        }
    }
    private static void write(File f,JSONObject record)throws IOException{
        byte[] bytes=record.toString().getBytes("UTF-8");
        if(bytes.length>2097152)throw new IOException();
        try(FileOutputStream out=new FileOutputStream(f)){out.write(bytes);out.getFD().sync();}
    }
    // Clean only recognised names in the private account directory and never touch an active job.
    static synchronized void reconcile(File dir,String owner){
        File[] files=dir.listFiles();
        if(files==null)return;
        for(File f:files){
            String name=f.getName();
            if(!name.matches("[a-zA-Z0-9_-]{11}[.](mp4|part|part[.]audio|part[.]video|request[.]tmp|tmp|json)"))continue;
            String id=name.substring(0,11);
            if(active.containsKey(owner+":"+id))continue;
            File video=file(dir,id,".mp4"),meta=file(dir,id,".json");
            if(name.contains(".part") || name.endsWith(".tmp") ||
                (name.endsWith(".mp4") && !meta.isFile()) || (name.endsWith(".json") && !video.isFile())) f.delete();
        }
    }
    private static synchronized File prepare(Context c,String owner){
        File dir=DownloadStore.directory(c,owner);
        if(!dir.isDirectory() && !dir.mkdirs())return dir;
        File base=c.getNoBackupFilesDir();
        File[] old=base.listFiles();
        if(old!=null)for(File f:old){
            String name=f.getName();
            if(!name.matches("[a-zA-Z0-9_-]{11}[.](json|part|tmp|mp4)"))continue;
            String id=name.substring(0,11);
            File original=file(base,id,".mp4"),target=file(dir,id,".mp4");
            if(name.endsWith(".tmp") || name.endsWith(".part")){f.delete();continue;}
            if(name.endsWith(".mp4") && !file(base,id,".json").exists()){f.delete();continue;}
            if(!name.endsWith(".json") || file(dir,id,".json").exists())continue;
            try{
                // Unattributed legacy shared files cannot be assigned to an arbitrary signed-in account.
                if(!(owner+"_yt_scope").equals(read(f).optString("scope")))continue;
                if(!target.isFile() && !original.renameTo(target))continue;
                if(!f.renameTo(file(dir,id,".json")))target.renameTo(original);
            }catch(Exception ignored){}
        }
        reconcile(dir,owner);
        return dir;
    }
    private static JSONArray fetch(MediaItemService api,String id,Set<String> categories)throws Exception{
        List<SponsorSegment> result=api.getSponsorSegments(id,categories);
        if(result==null)throw new IOException("No segment response");
        JSONArray segments=new JSONArray();
        for(SponsorSegment s:result)segments.put(writeSegment(s));
        return segments;
    }
    static JSONObject writeSegment(SponsorSegment s)throws JSONException{
        return new JSONObject().put("start",s.getStartMs()).put("end",s.getEndMs())
            .put("category",s.getCategory()).put("action",s.getAction()).put("duration",s.getVideoDurationMs())
            .put("uuid",s.getUuid()).put("description",s.getDescription());
    }
    static SponsorSegment readSegment(JSONObject entry){
        return new SponsorSegment() {
            public String getCategory(){return entry.optString("category");}
            public String getAction(){return entry.optString("action","skip");}
            public long getStartMs(){return entry.optLong("start");}
            public long getEndMs(){return entry.optLong("end");}
            public long getVideoDurationMs(){return entry.optLong("duration");}
            public String getUuid(){return entry.optString("uuid",null);}
            public String getDescription(){return entry.optString("description",null);}
        };
    }
    static void repair(Context context,Video v){
        Context c=context.getApplicationContext();
        if(!DownloadStore.allowed(c,v) || v.offlineSegments!=null)return;
        String owner=v.downloadOwner,id=v.videoId,key=owner+":"+id;
        if(active.putIfAbsent(key,Job.REPAIR)!=null){message(c,"Download busy");return;}
        WORK.execute(()->{
            File dir=DownloadStore.directory(c,owner),tmp=file(dir,id,".tmp"),saved=file(dir,id,".json");
            try {
                if(!DownloadStore.allowed(c,v) || !file(dir,id,".mp4").isFile())return;
                JSONObject record;
                try{record=read(saved);}
                catch(Exception invalid){record=new JSONObject().put("scope",owner);}
                String scope=record.optString("scope");
                if(!owner.equals(scope) && !(owner+"_yt_scope").equals(scope))return;
                if(record.optString("title").isEmpty())record.put("title",id);
                write(tmp,record.put("available",false).put("segments",new JSONArray()));
                if(!DownloadStore.allowed(c,v) || !tmp.renameTo(saved))throw new IOException();
                message(c,"Download index repaired. Refresh SponsorBlock to restore skips.");
            }catch(Exception e){message(c,"Could not repair index. Video retained.");}
            finally{tmp.delete();active.remove(key);changed();}
        });
    }
    static void refresh(Context context,Video v,SponsorBlockController controller,Runnable onFinished){
        refresh(context,v,controller,onFinished,()->YouTubeServiceManager.instance().getMediaItemService());
    }
    static void refresh(Context context,Video v,SponsorBlockController controller,Runnable onFinished,Callable<MediaItemService> service){
        Context c=context.getApplicationContext();
        if(!DownloadStore.allowed(c,v))return;
        String owner=v.downloadOwner,id=v.videoId,key=owner+":"+id;
        Transfer scope=new Transfer(c,v,owner,MediaServicePrefs.INSTANCE.getGeneration());
        Set<String> categories=new HashSet<>(SponsorBlockData.instance(c).getAllCategories());
        categories.add("chapter");
        categories.add("exclusive_access");
        categories.addAll(SponsorCatalog.extraCategories(c));
        if(active.putIfAbsent(key,Job.SPONSOR)!=null){message(c,"Download busy");return;}
        WORK.execute(()->{
            File dir=DownloadStore.directory(c,owner),tmp=file(dir,id,".tmp"),meta=file(dir,id,".json");
            List<SponsorSegment> result;
            try{
                scope.checkOwner();
                JSONObject record=read(meta);
                scope.checkOwner();
                JSONArray segments=fetch(service.call(),id,categories);
                scope.checkOwner();
                List<SponsorSegment> updated=readSegments(segments);
                write(tmp,record.put("available",true).put("segments",segments));
                scope.checkOwner();
                // A refresh always replaces an existing index. Some file systems reject renameTo over a file.
                if(Build.VERSION.SDK_INT>=26){
                    java.nio.file.Files.move(tmp.toPath(),meta.toPath(),java.nio.file.StandardCopyOption.ATOMIC_MOVE,
                            java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                }else if(!tmp.renameTo(meta))throw new IOException();
                result=updated;
            }catch(Exception e){result=null;}
            finally{tmp.delete();active.remove(key);changed();}
            List<SponsorSegment> saved=result;
            new Handler(Looper.getMainLooper()).post(()->{
                if(!scope.current())return;
                if(saved!=null){
                    Playlist.DownloadUpdate update=row->{
                        row.offlineSegments=saved;
                        row.offlineSkipsAvailable=true;
                    };
                    Playlist.instance().forEachDownload(owner,id,update);
                    // Playback may have switched videos or retained a separate copy during the fetch.
                    Video playing=controller!=null?controller.getVideo():null;
                    if(playing!=null && playing.playDownload && owner.equals(playing.downloadOwner) && id.equals(playing.videoId)){
                        update.apply(playing);
                        controller.refresh();
                    }
                }
                onFinished.run();
                PhoneNotice.show(c,c.getText(saved!=null?R.string.yt_offline_skips_updated:R.string.yt_offline_skips_failed));
            });
        });
    }
    interface QualityCallback {void accept(Map<Integer,Long> choices);}

    static int quality(String label,int width,int height){
        if(label!=null){
            java.util.regex.Matcher match=RESOLUTION.matcher(label);
            if(match.find())return Integer.parseInt(match.group(1));
        }
        return width>0 && width<height?width:Math.max(0,height);
    }
    private static final java.util.regex.Pattern RESOLUTION=java.util.regex.Pattern.compile("^([1-9][0-9]{1,4})[pP]");
    private static final class Variant {
        final MediaItemFormatInfo source;
        final MediaFormat video,audio;
        Variant(MediaItemFormatInfo source,MediaFormat video,MediaFormat audio){
            this.source=source;this.video=video;this.audio=audio;
        }
        int getHeight(){return quality(video.getQualityLabel(),video.getWidth(),video.getHeight());}
        long size(){
            long v=sizeOf(video);
            if(audio==null)return v;
            long a=sizeOf(audio);
            return a>0 && v>0 && v<Long.MAX_VALUE-a?v+a:-1;
        }
        void save(File output,Transfer transfer)throws IOException{
            if(audio==null)copy(video.getUrl(),output,transfer,0,0);
            else{
                File v=new File(output+".video"),a=new File(output+".audio");
                try{
                    long bytes=size();
                    if(bytes>0)checkAdaptiveSpace(new android.os.StatFs(output.getParent()).getAvailableBytes(),bytes);
                    copy(video.getUrl(),v,transfer,0,bytes);
                    transfer.checkOwner();
                    copy(audio.getUrl(),a,transfer,v.length(),bytes);
                    if(v.length()+a.length()>budget(new android.os.StatFs(output.getParent()).getAvailableBytes()))throw new StorageFull();
                    if(output.exists() && !output.delete())throw new IOException();
                    transfer.progress(Stage.COMBINE,0);
                    DownloadMux.join(v,a,output,transfer::checkOwner,value->transfer.progress(Stage.COMBINE,value));
                }finally{v.delete();a.delete();}
            }
            transfer.progress(Stage.SAVE,-2);
            validate(output);
        }
    }
    private static boolean direct(MediaFormat f){
        return f!=null && !f.isOtf() && f.getFormatType()!=MediaFormat.FORMAT_TYPE_SABR &&
            f.getUrl()!=null && f.getUrl().startsWith("https://");
    }
    // The service appends the track role to the BCP 47 language, e.g. de-DE (original).
    static int audioRank(String preferred,String language,String trackId,String itag){
        String tag=language==null?"":language.trim().toLowerCase(Locale.ROOT);
        boolean original=tag.contains("(original)") || trackId!=null && trackId.endsWith(".4");
        boolean descriptive=tag.contains("(descriptive)") || trackId!=null && trackId.endsWith(".2");
        String code=tag.split(" ",2)[0];
        if(code.isEmpty() && trackId!=null)code=trackId.split("[.]",2)[0];
        code=code.replace('_','-').toLowerCase(Locale.ROOT);
        String wanted=preferred==null?"":preferred.trim().replace('_','-').toLowerCase(Locale.ROOT);
        int match=0;
        if(!wanted.isEmpty() && !descriptive){
            if(wanted.equals(code))match=2;
            else if(wanted.split("-",2)[0].equals(code.split("-",2)[0]))match=1;
        }
        int role=original?4:descriptive?0:tag.contains("(dubbed-auto)")?1:tag.contains("(dubbed)")?2:3;
        return match*10+role*2+("140".equals(itag)?1:0);
    }
    private static int audioRank(String preferred,MediaFormat f){
        return f==null?-1:audioRank(preferred,f.getLanguage(),f.getAudioTrackId(),f.getITag());
    }
    private static List<Variant> formats(MediaItemFormatInfo info,String preferred){
        List<Variant> list=new ArrayList<>();
        if(info==null)return list;
        if(info.containsUrlFormats()){
            for(MediaFormat f:info.getUrlFormats())
                if(direct(f) && !MediaFormatUtils.isDash(f))list.add(new Variant(info,f,null));
        }
        List<MediaFormat> tracks=info.getAdaptiveFormats();
        if(tracks!=null){
            MediaFormat audio=null;
            List<MediaFormat> videos=new ArrayList<>();
            for(MediaFormat f:tracks){
                if(f==null || f.getMimeType()==null)continue;
                String mime=f.getMimeType();
                if(mime.startsWith("audio/mp4") && mime.contains("mp4a") && direct(f)){
                    if(audioRank(preferred,f)>audioRank(preferred,audio))audio=f;
                }else if(mime.startsWith("video/mp4") && mime.contains("avc1") && direct(f))videos.add(f);
            }
            if(audio!=null)for(MediaFormat f:videos)list.add(new Variant(info,f,audio));
        }
        return list;
    }
    static boolean discoverMore(Set<Integer> qualities,int cap,int exact){
        if(cap<0)return false;
        if(exact>0)return DownloadNetwork.allowed(cap,exact) && !qualities.contains(exact);
        int count=0;
        for(int h:qualities)if(h>0 && DownloadNetwork.allowed(cap,h))count++;
        return count<2;
    }
    static boolean discoverMore(Set<Integer> qualities,int cap,int height,boolean exact){
        int target=!exact && cap>0 ? Math.min(height,cap) : height;
        return discoverMore(qualities,cap,target);
    }
    private static List<Variant> resolve(String id,Transfer request,int height,boolean exact) throws StaleTransfer {
        String preferred=PlayerData.instance(request.app).getAudioLanguage();
        List<Variant> result=new ArrayList<>();
        Set<Integer> qualities=new HashSet<>();
        for(int attempt=0;attempt<3;attempt++){
            request.checkOwner();
            if(!discoverMore(qualities,DownloadNetwork.limit(request.app),height,exact))break;
            try{
                MediaItemFormatInfo info=attempt==0?
                    YouTubeServiceManager.instance().getMediaItemService().getFormatInfo(id):
                    com.liskovsoft.youtubeapi.service.internal.FormatInfoWrapper.getDownloadFormat(id,attempt==2);
                if(info==null || !matchingVideo(id,info.getVideoId(),info.isLive()))continue;
                for(Variant variant:formats(info,preferred)){
                    qualities.add(variant.getHeight());
                    result.add(variant);
                }
            }catch(RuntimeException unavailable){/* Retain working formats from other clients. */}
        }
        request.checkOwner();
        Collections.sort(result,(a,b)->{
            int order=Integer.compare(b.getHeight(),a.getHeight());
            if(order!=0)return order;
            // Ignore the AAC bitrate tie-break here so direct files still win equal-language ties.
            return Integer.compare(audioRank(preferred,b.audio!=null?b.audio:b.video)/2,
                    audioRank(preferred,a.audio!=null?a.audio:a.video)/2);
        });
        return result;
    }
    private static long sizeOf(MediaFormat format){
        String length=format.getClen();
        if(length==null || length.isEmpty())length=android.net.Uri.parse(format.getUrl()).getQueryParameter("clen");
        try{
            long size=Long.parseLong(length);
            return size>0?size:-1;
        }catch(NumberFormatException ignored){return -1;}
    }
    static void qualities(Context context,Video v,QualityCallback callback){
        Context app=context.getApplicationContext();
        String id=v.videoId;
        Transfer request=new Transfer(app,v,DownloadStore.owner(),MediaServicePrefs.INSTANCE.getGeneration());
        io.reactivex.schedulers.Schedulers.io().scheduleDirect(()->{
            Map<Integer,Long> choices=new LinkedHashMap<>();
            try{
                if(id!=null && id.matches("[a-zA-Z0-9_-]{11}") && !v.isLive && !v.isUpcoming && request.current()){
                    for(Variant format:resolve(id,request,0,false)){
                        int height=format.getHeight();
                        if(height>0 && !choices.containsKey(height))choices.put(height,format.size());
                    }
                }
            }catch(StaleTransfer | RuntimeException ignored){choices.clear();}
            new Handler(Looper.getMainLooper()).post(()->{
                callback.accept(request.current()?choices:null);
            });
        });
    }
    static void start(Context context,Video v,int height){start(context,v,height,false);}
    static void startExact(Context context,Video v,int height){start(context,v,height,true);}
    private static void start(Context context,Video v,int height,boolean exact) {
        Context c=context.getApplicationContext();
        String id=v.videoId;
        if(id==null || !id.matches("[a-zA-Z0-9_-]{11}") || v.isLive || v.isUpcoming) {
            message(c,"Only published videos can be downloaded");return;
        }
        if(!AccountsData.instance(c).isPasswordAccepted())return;
        long generation=MediaServicePrefs.INSTANCE.getGeneration();
        submit(c,v,height,exact,DownloadStore.owner(),generation,false);
    }
    private static void submit(Context c,Video v,int height,boolean exact,String owner,long generation,boolean recovered){
        String id=v.videoId,key=owner+":"+id;
        Transfer transfer=new Transfer(c,v,owner,generation);
        if(!transfer.current()){if(recovered)prepared.remove(owner);return;}
        if(active.putIfAbsent(key,Job.DOWNLOAD)!=null){if(!recovered)transfer.tell("Already in Downloads");return;}
        enqueue(key,transfer);
        Runnable download=()->{
            File tmp=null,meta=null;
            MediaItemFormatInfo info=null;
            boolean deferred=false;
            boolean limited=false,storageFull=false;
            try {
                transfer.checkOwner();
                File dir=prepare(c,owner);
                tmp=file(dir,id,".part");meta=file(dir,id,".tmp");
                File video=file(dir,id,".mp4"),saved=file(dir,id,".json");
                if(saved.isFile() && video.isFile()){transfer.tell("Already in Downloads");return;}
                // The route may have disappeared while another queued video was saving.
                if(PhoneOffline.disconnected(c)){deferred=true;return;}
                if(DownloadNetwork.limit(c)<0)throw new NetworkLimit();
                transfer.notice=new DownloadNotice(c,Objects.toString(v.title,"Video"));
                transfer.checkOwner();
                transfer.notice.update(Stage.DOWNLOAD,-1);
                transfer.tell("Downloading video");
                MediaItemService api=YouTubeServiceManager.instance().getMediaItemService();
                List<Variant> available=resolve(id,transfer,height,exact);
                if(PhoneOffline.disconnected(c)){deferred=true;return;}
                int cap=DownloadNetwork.limit(c);
                if(cap!=0){
                    for(Iterator<Variant> it=available.iterator();it.hasNext();)
                        if(!DownloadNetwork.allowed(cap,it.next().getHeight()))it.remove();
                    if(available.isEmpty() || exact && !DownloadNetwork.allowed(cap,height)){
                        throw new NetworkLimit();
                    }
                }
                int lowest=Integer.MAX_VALUE;
                for(Variant format:available)if(format.getHeight()>0)lowest=Math.min(lowest,format.getHeight());
                int limit=height<=0?Integer.MAX_VALUE:Math.max(height,lowest);

                for(Variant format:available) {
                    if(exact?format.getHeight()!=height:format.getHeight()>limit)continue;
                    transfer.height=format.getHeight();
                    transfer.checkOwner();
                    try {format.save(tmp,transfer);info=format.source;break;}
                    catch(StaleTransfer | NetworkLimit paused){throw paused;}
                    catch(StorageFull full){deferred=true;storageFull=true;return;}
                    catch(IOException | RuntimeException ignored) {
                        transfer.checkOwner();
                        if(PhoneOffline.disconnected(c)){deferred=true;return;}
                        // A route change can interrupt the final read before its next periodic check.
                        transfer.checkNetwork();
                    }
                }
                transfer.checkOwner();
                if(info==null){
                    if(!transfer.temporaryFailure)transfer.tell("No compatible audio and video download available for this video");
                    return;
                }
                JSONArray segments=new JSONArray();
                SponsorProfiles profile=new SponsorProfiles(c,info.getChannelId()!=null?info.getChannelId():v.channelId,info.getAuthor());
                Set<String> enabledCategories=profile.categories();
                enabledCategories.addAll(SponsorCatalog.extraCategories(c));
                Set<String> categories=SponsorProfiles.lookupCategories(enabledCategories,new SponsorOptions(c).on("manualFull"));
                boolean enabled=profile.enabled() && !profile.needsChannel() && !categories.isEmpty();
                boolean failed=false;
                if(enabled)try{segments=fetch(api,id,categories);}catch(Exception unavailable){failed=true;}
                JSONObject record=new JSONObject().put("scope",owner).put("title",info.getTitle()!=null?info.getTitle():v.title)
                    .put("channel",info.getChannelId()!=null?info.getChannelId():v.channelId).put("author",info.getAuthor()!=null?info.getAuthor():v.author)
                    .put("segments",segments).put("available",enabled && !failed);
                transfer.checkOwner();
                CardMetadata details=new CardMetadata(v);
                String count=details.views.isEmpty()?info.getViewCount():details.views;
                if(count!=null && count.matches("[0-9]+"))count+=" views";
                long duration=v.getDurationMs()>0?v.getDurationMs():info.getMediaDurationMs();
                record.put("verified",v.isAuthorVerified && (info.getChannelId()==null || info.getChannelId().equals(v.channelId)))
                    .put("thumbnail",v.cardImageUrl).put("duration",duration).put("badge",v.badge)
                    .put("views",count).put("published",v.mediaItem==null?-1:v.mediaItem.getPublishedDate())
                    .put("date",info.getUploadDate()!=null?info.getUploadDate():FeedOptions.uploadText(v));
                transfer.checkOwner();
                String handle=lookupHandle(record.optString("channel"));
                if(handle!=null && !handle.isEmpty())record.put("handle",handle);
                transfer.checkOwner();
                write(meta,record);
                transfer.checkOwner();
                if(!tmp.renameTo(video))throw new IOException();
                if(!meta.renameTo(saved)){video.delete();throw new IOException();}
                transfer.progress(Stage.SAVE,100);
                transfer.tell(failed?"Downloaded without skips. Refresh SponsorBlock in Downloads.":"Saved in Downloads");
            } catch(StaleTransfer cancelled){deferred=true;}
            catch(NetworkLimit blocked){deferred=true;limited=true;}
            catch(Exception e){
                deferred=!transfer.current() || PhoneOffline.disconnected(c);
                if(!deferred)transfer.tell("Download failed. Check your connection and free space.");
            }
            finally {
                try{if(tmp!=null)tmp.delete();if(meta!=null)meta.delete();}
                finally{
                    if(transfer.notice!=null)transfer.notice.finish();
                    deferred=transfer.pauseOrClearRequest(deferred,info!=null);
                    finish(key);
                    // A retry must be able to acquire the key as soon as it can start a new scan.
                    if(deferred){
                        prepared.remove(owner);
                        if(storageFull)transfer.tell("Download paused. Free up space, then retry in Downloads. Keep 64 MiB free.");
                        else if(limited)transfer.tell("Download paused by your mobile data limit. Reopen Downloads on unmetered Wi-Fi to retry.");
                        else if(transfer.temporaryFailure)transfer.tell("Download paused. Try again later in Downloads.");
                        else if(!recovered)transfer.tell("Download paused. Reopen Downloads when connected to retry.");
                    }
                }
            }
        };
        if(recovered)WORK.execute(download);
        else EDITS.execute(()->{
            try{
                transfer.checkOwner();
                File dir=DownloadStore.directory(c,owner);
                if(!dir.isDirectory() && !dir.mkdirs())throw new IOException();
                persist(dir,transfer.video,owner,height,exact);
                WORK.execute(download);
            }catch(Exception failed){
                finish(key);
                transfer.tell("Could not save the download request");
            }
        });
    }
    static boolean matchingVideo(String requested,String resolved,boolean live){
        return !live && requested!=null && requested.equals(resolved);
    }
    private static final class StaleTransfer extends IOException {}
    private static final class NetworkLimit extends IOException {}
    static final class StorageFull extends IOException {}
    static void checkAdaptiveSpace(long available,long bytes)throws StorageFull{
        DownloadMux.checkSpace(available-bytes,bytes,bytes);
    }
    static long budget(long usable){return Math.max(0L,usable-64L*1024*1024);}
    private static void copy(String url,File tmp,Transfer transfer,long offset,long total) throws IOException {
        transfer.checkNetwork();
        if(tmp.exists() && !tmp.delete())throw new StorageFull();
        HttpURLConnection conn=(HttpURLConnection)new URL(url).openConnection();
        conn.setConnectTimeout(12000);conn.setReadTimeout(18000);
        try {
            transfer.checkResponse(conn.getResponseCode());
            long size=-1;
            try {size=Long.parseLong(conn.getHeaderField("Content-Length"));} catch(NumberFormatException ignored) {}
            if(total==0)total=size;
            transfer.progress(transferPercent(offset,total));
            android.os.StatFs storage=new android.os.StatFs(tmp.getParent());
            long remaining=budget(storage.getAvailableBytes());
            if(remaining==0 || size>remaining)throw new StorageFull();
            try(InputStream input=conn.getInputStream(); FileOutputStream out=new FileOutputStream(tmp)) {
                byte[] buf=new byte[65536];int n;long count=0;
                while((n=input.read(buf))!=-1) {
                    if(SystemClock.elapsedRealtime()>=transfer.nextCheck)transfer.checkNetwork();
                    storage.restat(tmp.getParent());
                    if(n>remaining || n>budget(storage.getAvailableBytes()))throw new StorageFull();
                    remaining-=n;
                    out.write(buf,0,n);count+=n;
                    transfer.progress(transferPercent(offset+count,total));
                }
                if(size>0 && count!=size) throw new IOException();
            }
        } finally {conn.disconnect();}
    }
    private static void validate(File tmp)throws IOException{
        MediaExtractor extractor=new MediaExtractor();
        try {
            extractor.setDataSource(tmp.getPath());
            boolean video=false,audio=false;
            for(int i=0;i<extractor.getTrackCount();i++) {
                String mime=extractor.getTrackFormat(i).getString("mime");
                video|=mime.startsWith("video/");audio|=mime.startsWith("audio/");
            }
            if(!video || !audio) throw new IOException();
        } finally {extractor.release();}
    }
    static int statusMessage() {
        if(active.isEmpty())return 0;
        String prefix=DownloadStore.owner()+":";
        Job selected=null;
        for(Map.Entry<String,Job> entry:active.entrySet()){
            Job job=entry.getValue();
            if(job.message!=0 && entry.getKey().startsWith(prefix) &&
                    (selected==null || job.ordinal()<selected.ordinal()))selected=job;
        }
        return selected==null?0:selected.message;
    }
    private static String lookupHandle(String channel){
        if(channel==null || !channel.startsWith("UC"))return null;
        try{
            return com.liskovsoft.googleapi.service.YouTubeDataService.getChannelMetadata(channel)
                .subscribeOn(io.reactivex.schedulers.Schedulers.io())
                .timeout(4,TimeUnit.SECONDS).firstOrError().map(items->{
                    String handle=items.size()==1?items.get(0).getChannelHandle():null;
                    return handle!=null && handle.startsWith("@")?handle:"";
                }).blockingGet();
        }catch(RuntimeException offline){return null;}
    }
    private static List<SponsorSegment> readSegments(JSONArray segments)throws JSONException{
        List<SponsorSegment> result=new ArrayList<>();
        for(int j=0;j<segments.length();j++)result.add(readSegment(segments.getJSONObject(j)));
        return result;
    }
    static Video restoreVideo(String id,String owner,JSONObject data)throws JSONException{
        Video v=Video.from(id);v.title=data.optString("title",id);v.channelId=data.optString("channel",null);
        if(data.optString("handle").startsWith("@"))v.downloadHandle=data.getString("handle");
        v.downloadOwner=owner;v.offlineSkipsAvailable=data.optBoolean("available");
        v.author=data.optString("author");v.playDownload=true;v.offlineSegments=readSegments(data.getJSONArray("segments"));
        v.isAuthorVerified=data.optBoolean("verified");
        String url=data.optString("thumbnail");
        v.cardImageUrl=url.startsWith("https://")?url:"https://i.ytimg.com/vi/"+id+"/hqdefault.jpg";
        v.badge=HomeLayoutPolicy.runtimeBadge(data.optString("badge"),data.optLong("duration"));
        v.secondTitle=downloadStats(data,System.currentTimeMillis());
        long duration=data.optLong("duration");
        v.restoreDownloadDuration(duration>0?duration:
                com.liskovsoft.googlecommon.common.helpers.VideoDurationParser.clockMs(v.badge));
        return v;
    }

    static synchronized List<Video> list(Context c)throws IOException {
        List<Video> list=new ArrayList<>();
        if(!AccountsData.instance(c).isPasswordAccepted())return list;
        String owner=DownloadStore.owner();
        File dir=prepare(c,owner);
        for(String id:orderedIds(dir)) {
            File f=file(dir,id,".json");
            try {
                JSONObject data=read(f);
                if(!owner.equals(data.optString("scope")) && !(owner+"_yt_scope").equals(data.optString("scope")))continue;
                Video v=restoreVideo(id,owner,data);
                list.add(v);
                boolean missing=needsDetails(data) || id.equals(v.title) || v.title==null || v.title.trim().isEmpty();
                if(missing || v.downloadHandle==null)scheduleDetails(c,v,f,missing);
            } catch(Exception unreadable) {
                // Retain the private video. The owner can refresh its metadata or remove it.
                Video broken=Video.from(id);
                broken.title="Download needs repair · "+id;
                broken.downloadOwner=owner;broken.playDownload=true;
                broken.offlineSegments=null; // Never pass an unreadable index to the player.
                list.add(broken);
            }
        }
        return owner.equals(DownloadStore.owner()) && AccountsData.instance(c).isPasswordAccepted()?list:Collections.emptyList();
    }
    // Keep legacy downloads playable immediately. Fetch missing details serially, never
    // reserving the file while waiting for YouTube or blocking downloads and deletions.
    private static final ExecutorService DETAILS=Executors.newSingleThreadExecutor();
    private static final Set<String> pendingDetails=new HashSet<>();
    private static final Map<String,Long> retryAfter=new LinkedHashMap<String,Long>(){
        @Override protected boolean removeEldestEntry(Map.Entry<String,Long> entry){return size()>512;}
    };
    static boolean needsDetails(JSONObject data){
        return data.optString("author").trim().isEmpty() || data.optString("views").trim().isEmpty()
            || !data.has("verified") || data.optLong("duration")<=0 && data.optString("badge").isEmpty()
            || data.optLong("published")<=0 && data.optString("date").isEmpty();
    }
    private static long localDuration(File video){
        MediaMetadataRetriever probe=new MediaMetadataRetriever();
        try{
            probe.setDataSource(video.getAbsolutePath());
            return Long.parseLong(probe.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION));
        }catch(RuntimeException unavailable){return 0;}
        finally{try{probe.release();}catch(Exception ignored){}}
    }
    static boolean mergeDetails(JSONObject data,String id,long duration,MediaItemMetadata details)throws JSONException{
        String before=data.toString();
        if(duration>0 && data.optLong("duration")<=0)data.put("duration",duration);
        if(details!=null && id.equals(details.getVideoId())){
            String channel=data.optString("channel");
            if(channel.isEmpty() || channel.equals(details.getChannelId())){
                String title=data.optString("title");
                if(id.equals(title) || title.trim().isEmpty()){
                    String recovered=details.getTitle();
                    if(recovered!=null && !recovered.trim().isEmpty())data.put("title",recovered);
                }
                if(channel.isEmpty())data.put("channel",details.getChannelId());
                if(data.optString("author").trim().isEmpty())data.put("author",details.getAuthor());
                data.put("verified",data.optBoolean("verified") || details.isAuthorVerified());
                if(data.optLong("duration")<=0 && details.getDurationMs()>0)data.put("duration",details.getDurationMs());
                if(data.optString("views").trim().isEmpty()){
                    String count=details.getViewCount();
                    if(count!=null && count.matches("[0-9, .]+[KMB]?"))count+=" views";
                    data.put("views",count);
                }
                if(data.optLong("published")<=0 && data.optString("date").isEmpty()){
                    String date=FeedFilter.ageText(details.getPublishedDate());
                    data.put("date",date!=null?date:details.getRelativeUploadTime());
                }
            }
        }
        return !before.equals(data.toString());
    }
    private static synchronized void scheduleDetails(Context c,Video v,File index,boolean missing){
        String id=v.videoId,key=v.downloadOwner+":"+id;
        long stamp=index.lastModified(),generation=MediaServicePrefs.INSTANCE.getGeneration();
        Long next=retryAfter.get(key);
        if(pendingDetails.size()>=12 || next!=null && next>SystemClock.elapsedRealtime() || !pendingDetails.add(key))return;
        DETAILS.execute(()->{
            try{
                if(!DownloadStore.allowed(c,v) || generation!=MediaServicePrefs.INSTANCE.getGeneration())return;
                File media=file(index.getParentFile(),id,".mp4");
                if(!media.isFile() || index.lastModified()!=stamp)return;
                long duration=v.badge.isEmpty()?localDuration(media):0;
                MediaItemMetadata details=null;
                try{if(missing || v.channelId==null)details=com.liskovsoft.youtubeapi.service.YouTubeMediaItemService.getCardMetadata(id);}
                catch(RuntimeException offline){/* Still save the duration from the file. */}
                String channel=v.channelId==null && details!=null?details.getChannelId():v.channelId;
                String handle=v.downloadHandle==null?lookupHandle(channel):null;
                if(active.putIfAbsent(key,Job.DETAILS)!=null)return;
                File tmp=file(index.getParentFile(),id,".tmp");
                try{
                    if(!media.isFile() || index.lastModified()!=stamp || generation!=MediaServicePrefs.INSTANCE.getGeneration()
                            || !DownloadStore.allowed(c,v))return;
                    JSONObject data=read(index);
                    String scope=data.optString("scope");
                    if(!scope.equals(v.downloadOwner) && !scope.equals(v.downloadOwner+"_yt_scope"))return;
                    boolean modified=mergeDetails(data,id,duration,details);
                    if(handle!=null && !handle.isEmpty() && channel.equals(data.optString("channel"))){
                        data.put("handle",handle);modified=true;
                    }
                    if(modified){
                        write(tmp,data);
                        if(DownloadStore.allowed(c,v) && generation==MediaServicePrefs.INSTANCE.getGeneration()
                                && tmp.renameTo(index))changed();
                    }
                }finally{tmp.delete();active.remove(key);}
            }catch(Exception ignored){/* Keep the original index and allow retry on a later visit. */}
            finally{
                synchronized(PhoneDownloads.class){
                    pendingDetails.remove(key);
                    retryAfter.put(key,SystemClock.elapsedRealtime()+300000L);
                }
            }
        });
    }

    static String downloadStats(JSONObject data,long now){
        String age=CardMetadata.upload(data.optLong("published"),data.optString("date"),now);
        return new CardMetadata("",data.optString("views"),null,age).stats;
    }

    // IDs outside a saved order are new downloads. Use the media timestamp so refreshing
    // SponsorBlock metadata never rearranges the user's list.
    private static final java.util.regex.Pattern SAVED_VIDEO=java.util.regex.Pattern.compile("[a-zA-Z0-9_-]{11}[.]mp4");
    static List<String> orderedIds(File dir)throws IOException{
        List<String> ids=new ArrayList<>();
        File[] media=dir.listFiles(f->SAVED_VIDEO.matcher(f.getName()).matches() && f.isFile());
        if(media==null)throw new IOException("Could not read downloads");
        Map<String,Integer> rank=new HashMap<>();
        try{
            File saved=new File(dir,"order.json");
            if(!saved.exists())saved=new File(dir,"order.bak");
            JSONArray order=read(saved).getJSONArray("ids");
            for(int i=0;i<order.length();i++)rank.put(order.optString(i),i);
        }catch(Exception ignored){/* Missing or damaged order never hides playable downloads. */}
        Map<String,Long> dates=new HashMap<>();
        for(File video:media){
            String id=video.getName().substring(0,11);
            if(!file(dir,id,".json").isFile())continue;
            ids.add(id);
            dates.put(id,video.lastModified());
        }
        Collections.sort(ids,(a,b)->{
            Integer x=rank.get(a),y=rank.get(b);
            if(x!=null || y!=null)return x==null?-1:y==null?1:x.compareTo(y);
            int byDate=Long.compare(dates.get(b),dates.get(a));
            return byDate!=0?byDate:a.compareTo(b);
        });
        return ids;
    }
    private static void saveOrder(File dir,List<String> ids)throws IOException,JSONException {
        File tmp=new File(dir,"order.tmp");
        try{
            write(tmp,new JSONObject().put("ids",new JSONArray(ids)));
            File order=new File(dir,"order.json");
            if(!tmp.renameTo(order)){
                // Some file systems refuse to rename over an existing file.
                File backup=new File(dir,"order.bak");
                if(!order.renameTo(backup))throw new IOException();
                if(!tmp.renameTo(order)){
                    backup.renameTo(order);
                    throw new IOException();
                }
                backup.delete();
            }
        }finally{tmp.delete();}
    }
    static synchronized void reorder(File dir,String from,String target)throws IOException,JSONException {
        List<String> ids=orderedIds(dir);
        int index=ids.indexOf(target);
        if(index<0 || !ids.remove(from))throw new IOException();
        ids.add(index,from);
        saveOrder(dir,ids);
    }
    static void move(Context context,Video from,Video target){
        Context c=context.getApplicationContext();
        if(!DownloadStore.allowed(c,from) || !DownloadStore.allowed(c,target) || !from.downloadOwner.equals(target.downloadOwner))return;
        EDITS.execute(()->{
            try{
                if(DownloadStore.allowed(c,from) && DownloadStore.allowed(c,target))
                    reorder(DownloadStore.directory(c,from.downloadOwner),from.videoId,target.videoId);
            }catch(IOException | JSONException e){message(c,"Could not save download order");}
            finally{changed();}
        });
    }
    interface Deleted { void accept(String owner,Set<String> ids); }
    static void removeAll(Context context,Collection<Video> selected,Deleted onDeleted){
        Context c=context.getApplicationContext();
        String owner=DownloadStore.owner();
        List<Video> snapshot=new ArrayList<>(selected);
        EDITS.execute(()->{
            Set<String> ids=new LinkedHashSet<>();
            for(Video v:snapshot){
                if(!DownloadStore.allowed(c,v) || !owner.equals(v.downloadOwner)){changed();return;}
                ids.add(v.videoId);
            }
            Set<String> deleted=new HashSet<>();
            int removed=deleteFiles(DownloadStore.directory(c,owner),owner,ids,deleted);
            if(!deleted.isEmpty())new Handler(Looper.getMainLooper()).post(()->onDeleted.accept(owner,deleted));
            if(removed<ids.size())message(c,"Some downloads were busy or could not be deleted");
            changed();
        });
    }
    static int deleteFiles(File dir,String owner,Set<String> ids){
        return deleteFiles(dir,owner,ids,new HashSet<>());
    }
    static boolean deletePair(File video,File meta,String id,Set<String> deleted){
        if(!video.delete())return false;
        deleted.add(id); // The video is gone even if its metadata could not be cleaned up.
        return meta.delete();
    }
    static synchronized int deleteFiles(File dir,String owner,Set<String> ids,Set<String> deleted){
        int removed=0;
        for(String id:ids){
            if(id==null || !id.matches("[a-zA-Z0-9_-]{11}"))continue;
            String key=owner+":"+id;
            if(active.putIfAbsent(key,Job.DELETE)!=null)continue;
            try{
                File video=file(dir,id,".mp4"),meta=file(dir,id,".json");
                if(!video.isFile() || !meta.isFile())continue;
                try{
                    String scope=read(meta).optString("scope");
                    if(!owner.equals(scope) && !(owner+"_yt_scope").equals(scope))continue;
                }catch(Exception unreadable){/* A broken index in this account directory can still be removed. */}
                if(deletePair(video,meta,id,deleted))removed++;
            }finally{active.remove(key);}
        }
        if(!deleted.isEmpty() && (new File(dir,"order.json").exists() || new File(dir,"order.bak").exists())){
            try{saveOrder(dir,orderedIds(dir));}
            catch(IOException | JSONException ignored){/* Stale IDs are ignored on load. */}
        }
        return removed;
    }
}
