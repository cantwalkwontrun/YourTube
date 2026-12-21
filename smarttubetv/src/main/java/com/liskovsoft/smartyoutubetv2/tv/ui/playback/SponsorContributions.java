package com.liskovsoft.smartyoutubetv2.tv.ui.playback;

import android.content.Context;
import com.liskovsoft.smartyoutubetv2.common.prefs.SponsorServiceOptions;
import com.liskovsoft.youtubeapi.block.SponsorBlockService;
import android.util.AtomicFile;
import com.liskovsoft.mediaserviceinterfaces.oauth.Account;
import com.liskovsoft.smartyoutubetv2.common.misc.MediaServiceManager;
import com.liskovsoft.smartyoutubetv2.common.prefs.AppPrefs;
import org.json.JSONObject;
import java.io.*;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.concurrent.atomic.AtomicBoolean;
import javax.net.ssl.HttpsURLConnection;

/** Private, per-account manual contribution storage. Never copy credentials into profile exports. */
final class SponsorContributions {
    private static final AtomicBoolean pending = new AtomicBoolean();
    private final AtomicFile draft, identity;
    private final String video, profile, agent,server;
    private final Context app;
    private final File dir;
    java.util.List<String> drafts(){
        java.util.Set<String> ids=new java.util.TreeSet<>();
        String[] files=dir.list();
        if(files!=null && sameProfile())for(String name:files)
            if(name.matches("[A-Za-z0-9_-]{11}[.]json([.]bak)?"))ids.add(name.substring(0,11));
        return new java.util.ArrayList<>(ids);
    }

    SponsorContributions(Context context) { this(context,null); }

    SponsorContributions(Context context,String video) {
        if (video!=null && !video.matches("[A-Za-z0-9_-]{11}")) throw new IllegalArgumentException();
        this.video=video;
        profile=owner();
        app=context.getApplicationContext();
        server=SponsorServiceOptions.base(app);
        dir=new File(context.getNoBackupFilesDir(),(SponsorServiceOptions.beta(app)?"test-segments/":"segments/")+profile);
        identity=new AtomicFile(new File(dir,"contributor"));
        draft=video==null?null:new AtomicFile(new File(dir,video+".json"));
        String version="1";
        try { version=context.getPackageManager().getPackageInfo(context.getPackageName(),0).versionName; }
        catch (android.content.pm.PackageManager.NameNotFoundException ignored) {}
        agent="YourTube/"+version;
    }

    private static String owner() {
        Account a=MediaServiceManager.instance().getSelectedAccount();
        return a==null || a.isEmpty()?"guest":AppPrefs.accountKey(a);
    }

    boolean sameProfile() { return profile.equals(owner()) && server.equals(SponsorServiceOptions.base(app)); }

    private static void write(AtomicFile file,String value) throws IOException {
        File dir=file.getBaseFile().getParentFile();
        if (!dir.isDirectory() && !dir.mkdirs() && !dir.isDirectory()) throw new IOException();
        FileOutputStream out=file.startWrite();
        try {
            out.write(value.getBytes(StandardCharsets.UTF_8));
            file.finishWrite(out);
        } catch (IOException e) {
            file.failWrite(out);
            throw e;
        }
    }

    private static String read(AtomicFile file) throws IOException {
        return new String(file.readFully(),StandardCharsets.UTF_8);
    }

    private String user() throws IOException {
        try {
            String id=read(identity);
            if (!id.matches("[a-zA-Z0-9_-]{30,128}")) throw new IOException();
            return id;
        } catch (FileNotFoundException missing) {
            if (identity.getBaseFile().exists()) throw missing;
            byte[] bytes=new byte[32];
            new SecureRandom().nextBytes(bytes);
            StringBuilder id=new StringBuilder();
            for (byte b:bytes) id.append(Character.forDigit((b>>4)&15,16)).append(Character.forDigit(b&15,16));
            write(identity,id.toString());
            if (!id.toString().equals(read(identity))) throw new IOException();
            return id.toString();
        }
    }

    boolean linked() { return identity.getBaseFile().exists(); }

    boolean link(String id) {
        if (!sameProfile() || busy() || !id.matches("[a-zA-Z0-9_-]{30,128}")) return false;
        try {
            write(identity,id);
            return id.equals(read(identity));
        } catch (IOException failure) {return false;}
    }

    boolean createIdentity() {
        try { return sameProfile() && !busy() && !linked() && user()!=null; }
        catch (IOException failure) {return false;}
    }

    String publicId() throws Exception {
        if (!linked() || !sameProfile()) throw new IOException();
        String hash=read(identity);
        java.security.MessageDigest digest=java.security.MessageDigest.getInstance("SHA-256");
        for (int i=0;i<5000;i++) {
            byte[] bytes=digest.digest(hash.getBytes(StandardCharsets.UTF_8));
            StringBuilder out=new StringBuilder(64);
            for (byte b:bytes) out.append(Character.forDigit((b>>4)&15,16)).append(Character.forDigit(b&15,16));
            hash=out.toString();
        }
        return hash;
    }

    StudioDrafts load() throws Exception {
        try { return StudioDrafts.read(new JSONObject(read(draft))); }
        catch (FileNotFoundException missing) {
            if (draft.getBaseFile().exists()) throw missing;
            return new StudioDrafts();
        }
    }

    boolean save(StudioDrafts value) {
        if (value.items.isEmpty()) return discard();
        if (pending.get() || !sameProfile()) return false;
        try {
            String json=value.local().toString();
            write(draft,json);
            return json.equals(read(draft));
        } catch (Exception failure) {return false;}
    }

    boolean discard() { return sameProfile() && !pending.get() && deleteDraft(); }

    private boolean deleteDraft() {
        try {
            draft.delete();
            // AtomicFile.delete returns void, even if a draft can still be recovered.
            try (FileInputStream ignored=draft.openRead()) { return false; }
        } catch (FileNotFoundException missing) {
            return !draft.getBaseFile().exists();
        } catch (IOException | SecurityException failed) { return false; }
    }

    static boolean busy() { return pending.get(); }

    interface Callback { void result(boolean success,String message); }

    void publish(StudioDrafts value,long duration,Callback callback) {
        try {
            if (!value.ready(duration)) throw new IllegalStateException();
            send(StudioDrafts.read(value.local()),duration,null,0,null,callback);
        } catch (Exception invalid) { callback.result(false,"Review and preview every segment first."); }
    }

    void vote(String uuid,int type,String category,Callback callback) {
        send(null,0,uuid,type,category,callback);
    }

    // Invoked only by an explicit confirmation. Never retry, follow redirects or log requests.
    private void send(StudioDrafts value,long duration,String uuid,int type,String category,Callback callback) {
        if (SponsorServiceOptions.custom(app)){callback.result(false,"Custom servers are read-only.");return;}
        if (video==null || !sameProfile() || !pending.compareAndSet(false,true)) {
            callback.result(false,"Profile changed or another contribution is in progress.");
            return;
        }
        new Thread(()->{
            HttpsURLConnection connection=null;
            int status=-1;
            boolean removed=true;
            try {
                String id=user();
                String endpoint=value!=null?"skipSegments":"voteOnSponsorTime"+
                        SponsorDraft.voteQuery(uuid,video,id,type,category);
                byte[] data=value!=null?value.submission(video,id,duration,agent).toString()
                        .getBytes(StandardCharsets.UTF_8):new byte[0];
                connection=(HttpsURLConnection)new URL((SponsorBlockService.BETA.equals(server)?server:SponsorBlockService.MAIN)+"/api/"+endpoint).openConnection();
                connection.setInstanceFollowRedirects(false);
                connection.setUseCaches(false);
                connection.setRequestMethod("POST");
                connection.setConnectTimeout(10000);
                connection.setReadTimeout(12000);
                connection.setRequestProperty("User-Agent",agent);
                connection.setRequestProperty("Content-Type","application/json");
                connection.setDoOutput(true);
                connection.setFixedLengthStreamingMode(data.length);
                try(OutputStream stream=connection.getOutputStream()) {stream.write(data);}
                status=connection.getResponseCode();
                if (status>=200 && status<300 && value!=null) removed=deleteDraft();
            } catch (Exception ignored) {
                // Exception messages can contain the private vote URL.
            } finally {
                if (connection!=null) connection.disconnect();
                pending.set(false);
            }
            boolean success=status>=200 && status<300;
            String message=success?(value==null?"Vote sent":removed?"Submission accepted":
                    "Submission accepted. Local draft remains. Do not resubmit."):
                    status==409?"Already submitted. Check existing segments.":
                    status==429?"Rate limit reached. Try again later.":
                    status==403?"SponsorBlock declined this action. Check permissions and guidelines.":
                    status==400?"SponsorBlock rejected these details. Check the category and times.":
                    "Result unknown. Check SponsorBlock before trying again.";
            if(success && value==null && category==null)new android.os.Handler(android.os.Looper.getMainLooper()).post(()->{
                if(sameProfile())SponsorServiceOptions.vote(app,uuid,type);
            });
            callback.result(success,SponsorBlockService.BETA.equals(server)?"Test server · "+message:message);
        },"SponsorBlock manual contribution").start();
    }
}
