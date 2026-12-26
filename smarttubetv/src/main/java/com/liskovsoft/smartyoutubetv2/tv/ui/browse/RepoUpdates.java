package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Activity;
import com.liskovsoft.smartyoutubetv2.common.app.views.PlaybackView;
import com.liskovsoft.smartyoutubetv2.tv.BuildConfig;
import android.content.*;
import android.content.pm.*;
import android.net.*;
import android.os.*;
import android.provider.Settings;
import android.widget.Toast;
import androidx.core.content.FileProvider;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.PlaybackPresenter;
import com.liskovsoft.smartyoutubetv2.common.prefs.GeneralData;
import android.view.View;
import java.io.*;
import java.net.*;
import java.security.MessageDigest;
import java.util.concurrent.atomic.AtomicBoolean;
import javax.net.ssl.HttpsURLConnection;
import org.json.*;

/** Fetch a release asset only from the project's own latest stable release. */
public final class RepoUpdates {
    public static final class ApkProvider extends FileProvider {}
    static final String REPO="cantwalkwontrun/YourTube";
    private static final String API="https://api.github.com/repos/"+REPO+"/releases/latest";
    private static final AtomicBoolean checking=new AtomicBoolean();
    private static final long DAY=86400000L;
    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("yourtube_updates",Context.MODE_PRIVATE);
    }
    static boolean enabled(Context c) {return prefs(c).getBoolean("auto",true);}
    static void enable(Context c,boolean value) {
        if (!value) deferredFile=null;
        prefs(c).edit().putBoolean("auto",value).apply();
    }
    static String name(String[] supported) {
        for (String abi:supported) {
            if ("arm64-v8a".equals(abi)) return "YourTube-arm64.apk";
            if ("armeabi-v7a".equals(abi)) return "YourTube-armv7.apk";
        }
        return null;
    }
    static String mobileName(String[] supported) {
        String tv=name(supported);
        return tv==null?null:tv.replace("YourTube-","YourTube-Mobile-");
    }
    static boolean newerTag(String current,String tag) {
        if (!tag.matches("v[0-9]{1,8}(\\.[0-9]{1,8}){1,2}") ||
                !current.matches("[0-9]{1,8}(\\.[0-9]{1,8}){1,2}")) return false;
        String[] a=current.split("\\."), b=tag.substring(1).split("\\.");
        for(int i=0;i<3;i++){
            int diff=(i<b.length?Integer.parseInt(b[i]):0)-(i<a.length?Integer.parseInt(a[i]):0);
            if(diff!=0)return diff>0;
        }
        return false;
    }
    static String available(Context c) {
        String tag=prefs(c).getString("available","");
        return !tag.isEmpty() && newerTag(BuildConfig.VERSION_NAME,tag)?tag:"";
    }
    private static File pendingFile(Context ctx,String digest) {
        if(digest==null || !digest.matches("sha256:[0-9a-f]{64}"))return null;
        return new File(new File(ctx.getCacheDir(),"signed-updates"),digest.substring(7)+".apk");
    }
    static String ready(Context ctx){
        SharedPreferences p=prefs(ctx);
        if(p.getInt("readyCode",0)<=BuildConfig.VERSION_CODE)return "";
        File file=pendingFile(ctx,p.getString("readyDigest",""));
        return file!=null && file.isFile()?p.getString("readyVersion",""):"";
    }
    static JSONObject asset(JSONObject release,String name) throws JSONException {
        if (name==null || release.optBoolean("draft",true) || release.optBoolean("prerelease",true)) return null;
        JSONArray assets=release.getJSONArray("assets");
        for (int i=0;i<assets.length();i++) {
            JSONObject a=assets.getJSONObject(i);
            if (name.equals(a.getString("name")) && "uploaded".equals(a.optString("state")) &&
                    a.optString("digest").matches("sha256:[a-f0-9]{64}") &&
                    a.optString("browser_download_url").equals("https://github.com/"+REPO+"/releases/download/"+
                            release.getString("tag_name")+"/"+name)) return a;
        }
        return null;
    }
    private static void fetch(String url,OutputStream out,long limit) throws IOException {
        URL target=new URL(url);
        for (int i=0;i<5;i++) {
            String h=target.getHost();
            if (!"https".equals(target.getProtocol()) || !(h.equals("api.github.com") || h.equals("github.com") ||
                    h.endsWith(".githubusercontent.com"))) throw new IOException();
            HttpsURLConnection conn=(HttpsURLConnection)target.openConnection();
            try {
                conn.setInstanceFollowRedirects(false);
                conn.setConnectTimeout(10000);
                conn.setReadTimeout(20000);
                conn.setUseCaches(false);
                conn.setRequestProperty("User-Agent","YourTube-Android");
                int status=conn.getResponseCode();
                if (status>=300 && status<400) {
                    target=new URL(target,conn.getHeaderField("Location"));
                    continue;
                }
                if (status!=200) throw new IOException();
                try (InputStream in=conn.getInputStream()) {
                    byte[] buf=new byte[32768];
                    for(int n;(n=in.read(buf))!=-1;) {
                        if ((limit-=n)<0) throw new IOException();
                        out.write(buf,0,n);
                    }
                }
                return;
            } finally {conn.disconnect();}
        }
        throw new IOException();
    }
    private static String hash(File file) throws Exception {
        MessageDigest md=MessageDigest.getInstance("SHA-256");
        try (InputStream in=new FileInputStream(file)) {
            byte[] buf=new byte[32768];
            for(int n;(n=in.read(buf))!=-1;) md.update(buf,0,n);
        }
        StringBuilder s=new StringBuilder("sha256:");
        for(byte b:md.digest()) s.append(Integer.toHexString(256+(b&255)).substring(1));
        return s.toString();
    }
    @SuppressWarnings("deprecation")
    private static int signatureFlags(){
        return Build.VERSION.SDK_INT>=28?PackageManager.GET_SIGNING_CERTIFICATES:PackageManager.GET_SIGNATURES;
    }
    @SuppressWarnings("deprecation")
    private static android.content.pm.Signature[] signers(PackageInfo info){
        if(Build.VERSION.SDK_INT>=28 && info.signingInfo!=null)return info.signingInfo.getApkContentsSigners();
        return info.signatures;
    }
    static boolean signedByInstalled(PackageInfo app,PackageInfo apk) {
        if(app==null || apk==null)return false;
        android.content.pm.Signature[] installed=signers(app), candidate=signers(apk);
        return ("app.yourtube.tv".equals(apk.packageName) || "app.yourtube.mobile".equals(apk.packageName)) && apk.packageName.equals(app.packageName) &&
                installed!=null && installed.length==1 && candidate!=null && candidate.length==1 &&
                installed[0]!=null && installed[0].equals(candidate[0]);
    }
    static boolean newer(PackageInfo app,PackageInfo next) {
        return signedByInstalled(app,next) && next.versionCode>app.versionCode;
    }
    static boolean backedOff(long now,long attempt,int failures) {
        long elapsed=now-attempt;
        long delay=Math.min(6*3600000L, 60000L << Math.min(9,Math.max(0,failures-1)));
        return failures>0 && elapsed>=0 && elapsed<delay;
    }
    private static void verifiedApk(File apk,JSONObject asset,String digest) throws Exception {
        if (apk.isFile() && digest.equals(hash(apk))) return;
        if (apk.exists() && !apk.delete()) throw new IOException();
        File tmp=File.createTempFile("release-", ".part",apk.getParentFile());
        try {
            try(OutputStream out=new FileOutputStream(tmp)) {
                fetch(asset.getString("browser_download_url"),out,150000000);
            }
            if(!digest.equals(hash(tmp)) || !tmp.renameTo(apk))throw new IOException();
        } finally {
            if(tmp.exists())tmp.delete();
        }
    }
    static void check(Activity host,boolean manual) {
        boolean mobile="app.yourtube.mobile".equals(host.getPackageName());
        if (!mobile && !"app.yourtube.tv".equals(host.getPackageName())) return;
        Context ctx=host.getApplicationContext();
        SharedPreferences p=prefs(ctx);
        long now=System.currentTimeMillis();
        if (!manual) {
            long age=now-p.getLong("last",0);
            ConnectivityManager net=(ConnectivityManager)ctx.getSystemService(Context.CONNECTIVITY_SERVICE);
            if (backedOff(now,p.getLong("attempt",0),p.getInt("failures",0)) || !enabled(ctx) || age>=0 && age<DAY || net==null || net.isActiveNetworkMetered() ||
                    GeneralData.instance(ctx).isChildModeEnabled()) return;
        }
        if (!checking.compareAndSet(false,true)) {
            if (manual) Toast.makeText(ctx,"An update check is already running.",Toast.LENGTH_SHORT).show();
            return;
        }
        deferredFile=null;
        p.edit().putLong("attempt",now).apply();
        if (manual) Toast.makeText(ctx,"Checking GitHub for updates…",Toast.LENGTH_SHORT).show();
        new Thread(()->{
            try {
                PackageManager pm=ctx.getPackageManager();
                PackageInfo app=pm.getPackageInfo(ctx.getPackageName(),signatureFlags());
                ByteArrayOutputStream body=new ByteArrayOutputStream();
                fetch(API,body,1048576);
                JSONObject release=new JSONObject(body.toString("UTF-8"));
                JSONObject a=asset(release,mobile?mobileName(Build.SUPPORTED_ABIS):name(Build.SUPPORTED_ABIS));
                if (a==null) throw new IOException();
                String digest=a.getString("digest");
                if(!digest.equals(p.getString("readyDigest","")) ||
                        mobile && !newerTag(app.versionName,release.getString("tag_name"))){
                    p.edit().remove("readyDigest").remove("readyCode").remove("readyVersion").remove("readyNotes").apply();
                }
                String key=app.versionCode+digest;
                if (mobile) {
                    String tag=release.getString("tag_name");
                    boolean newer=newerTag(app.versionName,tag) && !key.equals(p.getString("seen",""));
                    p.edit().putString("available",newer?tag:"").remove("failures").putLong("last",now).apply();
                    if (!newer || !manual) {
                        if (manual)host.runOnUiThread(()->Toast.makeText(ctx,"YourTube is up to date",Toast.LENGTH_LONG).show());
                        return;
                    }
                    host.runOnUiThread(()->Toast.makeText(ctx,"Downloading YourTube "+tag,Toast.LENGTH_LONG).show());
                }
                if (!key.equals(p.getString("seen",""))) {
                    File dir=new File(ctx.getCacheDir(),"signed-updates");
                    if (!dir.isDirectory() && !dir.mkdirs()) throw new IOException();
                    File apk=new File(dir,digest.substring(7)+".apk");
                    File[] cached=dir.listFiles();
                    if (cached!=null) for(File old:cached)
                        if (!old.equals(apk)) old.delete();
                    verifiedApk(apk,a,digest);
                    PackageInfo next=pm.getPackageArchiveInfo(apk.getPath(),signatureFlags());
                    if (!signedByInstalled(app,next)) {
                        apk.delete();
                        throw new IOException();
                    }
                    if (newer(app,next)) {
                        p.edit().putString("readyDigest",digest).putInt("readyCode",next.versionCode)
                            .putString("readyVersion",next.versionName)
                            .putString("readyNotes",ReleaseNotes.summary(release.optString("body",""),mobile)).remove("failures").putLong("last",now).apply();
                        host.runOnUiThread(()->offer(host,manual,apk,next.versionCode));
                        return;
                    }
                    apk.delete();
                    p.edit().remove("available").putString("seen",key).apply();
                }
                p.edit().remove("failures").putLong("last",now).apply();
                if (manual) host.runOnUiThread(()->Toast.makeText(ctx,"No newer signed build available",Toast.LENGTH_LONG).show());
            } catch (Exception error) {
                p.edit().putInt("failures",Math.min(10,p.getInt("failures",0)+1)).apply();
                if (manual) host.runOnUiThread(()->Toast.makeText(ctx,"Could not verify the release. Try again later.",Toast.LENGTH_LONG).show());
            } finally {checking.set(false);}
        },"YourTube release check").start();
    }
    // Main thread only. Retain the verified file, never an Activity or a prompt across restarts.
    private static File deferredFile;
    private static int deferredCode;

    static void retryOffer(Activity host) {
        if (deferredFile==null || !host.hasWindowFocus()) return;
        long age=System.currentTimeMillis()-prefs(host).getLong("last",0);
        if (age<0 || age>=DAY) {
            deferredFile=null;
            return;
        }
        offer(host,false,deferredFile,deferredCode);
    }

    private static boolean playbackActive(Activity host) {
        PlaybackView player=PlaybackPresenter.instance(host).getPlayer();
        return player!=null && player.isEngineInitialized() &&
                (player.isPlaying() || (player.getPlayWhenReady() && player.isBuffering()));
    }

    static void offer(Activity host,boolean manual,File file,int code) {
        SharedPreferences p=prefs(host);
        deferredFile=null;
        if ((!manual && !enabled(host)) || GeneralData.instance(host.getApplicationContext()).isChildModeEnabled()) return;
        if (host.isDestroyed() || host.isFinishing() || host.getWindow().getDecorView().getWindowVisibility()!=View.VISIBLE ||
                (!manual && (!host.hasWindowFocus() || playbackActive(host)))) {
            // Only automatic TV checks download an APK without an explicit request.
            if (!manual) {
                deferredFile=file;
                deferredCode=code;
            }
            return;
        }
        String version=ready(host);
        if(version.isEmpty() || p.getInt("readyCode",0)!=code || !file.equals(pendingFile(host,p.getString("readyDigest",""))))return;
        p.edit().putLong("last",System.currentTimeMillis()).apply();
        UpdateOffer.show(host,BuildConfig.VERSION_NAME,version,p.getString("readyNotes",""),
                ()->com.liskovsoft.smartyoutubetv2.tv.ui.browse.settings.SettingsGridFragment
                        .requestUnlock(host,()->install(host,file)));
    }
    // Stock pre-N installers cannot open a private FileProvider content URI.
    @android.annotation.SuppressLint({"UnspecifiedImmutableFlag","MutableImplicitPendingIntent"})
    private static void installLegacy(Context app,File apk) {
        PackageInstaller installer=app.getPackageManager().getPackageInstaller();
        int id=-1;
        try {
            String expected=prefs(app).getString("readyDigest","");
            if(!apk.equals(pendingFile(app,expected)) || !expected.equals(hash(apk)))throw new IOException();
            PackageInstaller.SessionParams params=new PackageInstaller.SessionParams(
                    PackageInstaller.SessionParams.MODE_FULL_INSTALL);
            params.setAppPackageName(app.getPackageName());
            id=installer.createSession(params);
            try(PackageInstaller.Session session=installer.openSession(id)) {
                try(InputStream in=new FileInputStream(apk);OutputStream out=session.openWrite("base.apk",0,apk.length())) {
                    byte[] buffer=new byte[65536];
                    int n;
                    while((n=in.read(buffer))!=-1)out.write(buffer,0,n);
                    session.fsync(out);
                }
                Intent result=new Intent(app,InstallResult.class);
                session.commit(android.app.PendingIntent.getBroadcast(app,id,result,
                        android.app.PendingIntent.FLAG_UPDATE_CURRENT).getIntentSender());
            }
        } catch(Exception failure) {
            if(id>=0)try {installer.abandonSession(id);} catch(RuntimeException ignored) {}
            new Handler(Looper.getMainLooper()).post(()->installFailed(app));
        }
    }
    private static void installFailed(Context app) {
        Toast.makeText(app,"Update cancelled or unavailable. Return to Settings and choose Verify online and install to retry.",Toast.LENGTH_LONG).show();
    }
    public static final class InstallResult extends BroadcastReceiver {
        @Override public void onReceive(Context context,Intent result) {
            int status=result.getIntExtra(PackageInstaller.EXTRA_STATUS,PackageInstaller.STATUS_FAILURE);
            if(status==PackageInstaller.STATUS_SUCCESS)return;
            if(status==PackageInstaller.STATUS_PENDING_USER_ACTION) {
                Intent confirm=result.getParcelableExtra(Intent.EXTRA_INTENT);
                if(confirm!=null)try {
                    context.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                    return;
                } catch(RuntimeException ignored) {}
            }
            installFailed(context);
        }
    }
    private static void install(Activity host,File file) {
        if(!file.equals(pendingFile(host,prefs(host).getString("readyDigest",""))))return;
        if(Build.VERSION.SDK_INT<24) {
            Context app=host.getApplicationContext();
            new Thread(()->installLegacy(app,file),"Legacy update").start();
            return;
        }
        try {
            if (Build.VERSION.SDK_INT>=26 && !host.getPackageManager().canRequestPackageInstalls()) {
                Toast.makeText(host,"Allow YourTube, then choose Verify online and install again.",Toast.LENGTH_LONG).show();
                host.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,Uri.parse("package:"+host.getPackageName())),new android.os.Bundle());
                return;
            }
            Uri uri=FileProvider.getUriForFile(host,host.getPackageName()+".yourtube_updates",file);
            host.startActivity(new Intent(Intent.ACTION_VIEW).setDataAndType(uri,"application/vnd.android.package-archive")
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),new android.os.Bundle());
        } catch (RuntimeException ex) {
            Toast.makeText(host,"Installer unavailable. Update from the GitHub release page.",Toast.LENGTH_LONG).show();
        }
    }
}
