package com.liskovsoft.smartyoutubetv2.tv.ui.browse;
import android.content.Context;
import android.media.MediaExtractor;
import android.os.*;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.service.DownloadStore;
import com.liskovsoft.mediaserviceinterfaces.MediaItemService;
import com.liskovsoft.mediaserviceinterfaces.data.MediaItemFormatInfo;
import com.liskovsoft.mediaserviceinterfaces.data.SponsorSegment;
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
    private static final ConcurrentMap<String,String> active=new ConcurrentHashMap<>();
    private static void message(Context c,String s) {
        new Handler(Looper.getMainLooper()).post(()->PhoneNotice.show(c,s));
    }
    private static final Set<String> prepared=Collections.newSetFromMap(new ConcurrentHashMap<String,Boolean>());
    static void initialise(Context context) {
        Context app=context.getApplicationContext();
        String owner=DownloadStore.owner();
        if(prepared.add(owner))WORK.execute(()->prepare(app,owner));
    }
    private static File file(File dir,String id,String suffix) {
        if(id==null || !id.matches("[a-zA-Z0-9_-]{11}")) throw new IllegalArgumentException();
        return new File(dir,id+suffix);
    }
    private static JSONObject read(File f)throws Exception{
        if(f.length()>2097152)throw new IOException();
        try(DataInputStream in=new DataInputStream(new FileInputStream(f))){
            byte[] bytes=new byte[(int)f.length()];in.readFully(bytes);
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
            if(!name.matches("[a-zA-Z0-9_-]{11}[.](mp4|part|tmp|json)"))continue;
            String id=name.substring(0,11);
            if(active.containsKey(owner+":"+id))continue;
            File video=file(dir,id,".mp4"),meta=file(dir,id,".json");
            if(name.endsWith(".part") || name.endsWith(".tmp") ||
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
        if(active.putIfAbsent(key,"Repairing")!=null){message(c,"Download busy");return;}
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
            finally{tmp.delete();active.remove(key);revision++;}
        });
    }
    static void refresh(Context context,Video v){
        Context c=context.getApplicationContext();
        if(!DownloadStore.allowed(c,v))return;
        String owner=v.downloadOwner,id=v.videoId,key=owner+":"+id;
        Set<String> categories=new HashSet<>(SponsorBlockData.instance(c).getAllCategories());
        categories.add("chapter");
        if(active.putIfAbsent(key,"Updating skips")!=null){message(c,"Download busy");return;}
        WORK.execute(()->{
            File dir=DownloadStore.directory(c,owner),tmp=file(dir,id,".tmp"),meta=file(dir,id,".json");
            try{
                JSONObject record=read(meta);
                JSONArray segments=fetch(YouTubeServiceManager.instance().getMediaItemService(),id,categories);
                if(!DownloadStore.allowed(c,v))return;
                write(tmp,record.put("available",true).put("segments",segments));
                if(!tmp.renameTo(meta))throw new IOException();
                message(c,"Offline SponsorBlock segments updated");
            }catch(Exception e){message(c,"Could not refresh segments. Previous skips kept.");}
            finally{tmp.delete();active.remove(key);revision++;}
        });
    }
    static void start(Context context,Video v) {
        Context c=context.getApplicationContext();
        String id=v.videoId;
        if(id==null || !id.matches("[a-zA-Z0-9_-]{11}") || v.isLive || v.isUpcoming) {
            message(c,"Only published videos can be downloaded");return;
        }
        if(!AccountsData.instance(c).isPasswordAccepted())return;
        String owner=DownloadStore.owner(),key=owner+":"+id;
        long generation=com.liskovsoft.youtubeapi.service.internal.MediaServicePrefs.INSTANCE.getGeneration();
        if(active.putIfAbsent(key,"Queued")!=null){message(c,"Already in Downloads");return;}
        WORK.execute(()->{
            File dir=prepare(c,owner);
            File tmp=file(dir,id,".part"), meta=file(dir,id,".tmp");
            File video=file(dir,id,".mp4"),saved=file(dir,id,".json");
            try {
                if(!owner.equals(DownloadStore.owner()))return;
                if(saved.isFile() && video.isFile()){message(c,"Already in Downloads");return;}
                message(c,"Downloading video");
                MediaItemService api=YouTubeServiceManager.instance().getMediaItemService();
                MediaItemFormatInfo info=api.getFormatInfo(id);
                if(info!=null && !matchingVideo(id,info.getVideoId(),info.isLive())){
                    message(c,"YouTube returned a different video or live stream. Download cancelled.");return;
                }
                List<String> urls=info==null?null:info.createUrlList();
                if(info!=null && (urls==null || urls.isEmpty())){
                    info=com.liskovsoft.youtubeapi.service.internal.FormatInfoWrapper.getDownloadFormat(id);
                    urls=info==null?null:info.createUrlList();
                }
                if(info==null || !matchingVideo(id,info.getVideoId(),info.isLive())){
                    message(c,"No matching download available");return;
                }
                if(generation!=com.liskovsoft.youtubeapi.service.internal.MediaServicePrefs.INSTANCE.getGeneration())return;
                boolean ok=false;
                if(urls!=null) for(String url:urls) {
                    if(url==null || !url.startsWith("https://"))continue;
                    try {copy(url,tmp,key);ok=true;break;}
                    catch(StorageFull full){message(c,"Not enough storage. Keep 64 MiB free.");return;}
                    catch(IOException | RuntimeException ignored) {}
                }
                if(!ok) {message(c,"No compatible audio and video download available for this video");return;}
                JSONArray segments=new JSONArray();
                if(!owner.equals(DownloadStore.owner()) || generation!=com.liskovsoft.youtubeapi.service.internal.MediaServicePrefs.INSTANCE.getGeneration())return;
                SponsorProfiles profile=new SponsorProfiles(c,info.getChannelId()!=null?info.getChannelId():v.channelId,info.getAuthor());
                Set<String> categories=profile.categories();
                boolean enabled=profile.enabled() && !profile.needsChannel() && !categories.isEmpty();
                boolean failed=false;
                if(enabled)try{segments=fetch(api,id,categories);}catch(Exception unavailable){failed=true;}
                JSONObject record=new JSONObject().put("scope",owner).put("title",info.getTitle()!=null?info.getTitle():v.title)
                    .put("channel",info.getChannelId()!=null?info.getChannelId():v.channelId).put("author",info.getAuthor())
                    .put("segments",segments).put("available",enabled && !failed);
                if(!owner.equals(DownloadStore.owner()) || generation!=com.liskovsoft.youtubeapi.service.internal.MediaServicePrefs.INSTANCE.getGeneration())return;
                write(meta,record);
                if(!tmp.renameTo(video))throw new IOException();
                if(!meta.renameTo(saved)){video.delete();throw new IOException();}
                message(c,failed?"Downloaded without skips. Refresh SponsorBlock in Downloads.":"Saved in Downloads");
            } catch(Exception e){message(c,"Download failed. Check your connection and free space.");}
            finally {tmp.delete();meta.delete();active.remove(key);revision++;}
        });
    }
    static boolean matchingVideo(String requested,String resolved,boolean live){
        return !live && requested!=null && requested.equals(resolved);
    }
    private static final class StorageFull extends IOException {}
    static long budget(long usable){return Math.max(0L,usable-64L*1024*1024);}
    private static void copy(String url,File tmp,String id) throws IOException {
        if(tmp.exists() && !tmp.delete())throw new StorageFull();
        HttpURLConnection conn=(HttpURLConnection)new URL(url).openConnection();
        conn.setConnectTimeout(12000);conn.setReadTimeout(18000);
        try {
            if(conn.getResponseCode()!=200) throw new IOException();
            long size=-1;
            try {size=Long.parseLong(conn.getHeaderField("Content-Length"));} catch(NumberFormatException ignored) {}
            android.os.StatFs storage=new android.os.StatFs(tmp.getParent());
            long remaining=budget(storage.getAvailableBytes());
            if(remaining==0 || size>remaining)throw new StorageFull();
            try(InputStream input=conn.getInputStream(); FileOutputStream out=new FileOutputStream(tmp)) {
                byte[] buf=new byte[65536];int n;long count=0;
                while((n=input.read(buf))!=-1) {
                    storage.restat(tmp.getParent());
                    if(n>remaining || n>budget(storage.getAvailableBytes()))throw new StorageFull();
                    remaining-=n;
                    out.write(buf,0,n);count+=n;
                    active.put(id,size>0?count*100/size+"%":count/1048576+" MB");
                }
                if(size>0 && count!=size) throw new IOException();
            }
        } finally {conn.disconnect();}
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
    static String progress() {
        String prefix=DownloadStore.owner()+":";
        for(Map.Entry<String,String> job:active.entrySet())if(job.getKey().startsWith(prefix))return " "+job.getValue();
        return "";
    }
    static List<Video> list(Context c) {
        List<Video> list=new ArrayList<>();
        if(!AccountsData.instance(c).isPasswordAccepted())return list;
        String owner=DownloadStore.owner();
        File dir=prepare(c,owner);
        File[] files=dir.listFiles();
        if(files==null) return list;
        Arrays.sort(files,(a,b)->Long.compare(b.lastModified(),a.lastModified()));
        for(File f:files) if(f.getName().matches("[a-zA-Z0-9_-]{11}[.]json")) {
            String id=f.getName().substring(0,11);
            if(!file(dir,id,".mp4").isFile())continue;
            try {
                JSONObject data=read(f);
                if(!owner.equals(data.optString("scope")) && !(owner+"_yt_scope").equals(data.optString("scope")))continue;
                Video v=Video.from(id);v.title=data.optString("title",id);v.channelId=data.optString("channel",null);
                v.downloadOwner=owner;v.offlineSkipsAvailable=data.optBoolean("available");
                v.author=data.optString("author");v.playDownload=true;v.offlineSegments=new ArrayList<>();
                JSONArray segments=data.getJSONArray("segments");
                for(int j=0;j<segments.length();j++) {
                    v.offlineSegments.add(readSegment(segments.getJSONObject(j)));
                }
                list.add(v);
            } catch(Exception unreadable) {
                // Retain the private video. The owner can refresh its metadata or remove it.
                Video broken=Video.from(id);
                broken.title="Download needs repair · "+id;
                broken.downloadOwner=owner;broken.playDownload=true;
                broken.offlineSegments=null; // Never pass an unreadable index to the player.
                list.add(broken);
            }
        }
        return list;
    }
    static synchronized void remove(Context c,Video v) {
        if(!DownloadStore.allowed(c,v))return;
        if(active.containsKey(v.downloadOwner+":"+v.videoId)){message(c,"Download busy");return;}
        File dir=DownloadStore.directory(c,v.downloadOwner);
        if(!file(dir,v.videoId,".mp4").delete() || !file(dir,v.videoId,".json").delete()) message(c,"Could not remove download");
        revision++;
    }
}
