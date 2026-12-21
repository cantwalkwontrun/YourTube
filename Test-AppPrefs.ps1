# JVM fixtures for the real AppPrefs and SharedPreferencesBase. No Android device or account required.
$ErrorActionPreference = 'Stop'
Set-Location $PSScriptRoot
$out = New-Item -Force -ItemType Directory build/h2profiles
$common = 'common/src/main/java/com/liskovsoft/smartyoutubetv2/common'
$shared = 'SharedModules/sharedutils/src/main/java/com/liskovsoft/sharedutils'
$prefix = 'com.liskovsoft.smartyoutubetv2.common'
$fixtures = @{
    SuppressLint = 'package android.annotation; public @interface SuppressLint { String value(); }'
    Build = 'package android.os; public class Build { public static class VERSION { public static int SDK_INT=34; } }'
    Nullable = 'package androidx.annotation; public @interface Nullable {}'
    TextUtils = 'package android.text; public class TextUtils { public static boolean equals(String a,String b){return java.util.Objects.equals(a,b);} public static boolean isEmpty(String s){return s==null||s.isEmpty();} }'
    Context = @"
package android.content;
import java.io.File;
public class Context {
    public static final int MODE_PRIVATE=0;
    public String dataDir;
    public Context getApplicationInfo(){return this;}
    public Context getApplicationContext(){return this;}
    public File getFilesDir(){return new File(dataDir);}
    public String getPackageName(){return "test";}
    public final SharedPreferences xml=new SharedPreferences();
    public final SharedPreferences serviceXml=new SharedPreferences();
    public SharedPreferences getSharedPreferences(String key,int mode){return serviceXml;}
}
"@
    SharedPreferences = @"
package android.content;
import java.util.HashMap;
public class SharedPreferences {
    private final HashMap<String,Object> map=new HashMap<>();
    public void put(String k,Object v){map.put(k,v);}
    public Object get(String k){return map.get(k);}
    public boolean containsKey(String k){return map.containsKey(k);}
    public boolean contains(String k){return map.containsKey(k);}
    public void remove(String k){map.remove(k);}
    public Object getOrDefault(String k,Object d){return map.getOrDefault(k,d);}
    public SharedPreferences clear(){map.clear();return this;}
    public SharedPreferences edit(){return this;}
    public SharedPreferences putBoolean(String k,boolean v){put(k,v);return this;}
    public SharedPreferences putInt(String k,int v){put(k,v);return this;}
    public SharedPreferences putLong(String k,long v){put(k,v);return this;}
    public SharedPreferences putString(String k,String v){if(v==null)remove(k);else put(k,v);return this;}
    public String getString(String k,String d){return (String)getOrDefault(k,d);}
    public boolean getBoolean(String k,boolean d){return (Boolean)getOrDefault(k,d);}
    public int getInt(String k,int d){return (Integer)getOrDefault(k,d);}
    public long getLong(String k,long d){return (Long)getOrDefault(k,d);}
    public void apply(){}
}
"@
    PreferenceManager = 'package androidx.preference; import android.content.*; public class PreferenceManager { public static SharedPreferences getDefaultSharedPreferences(Context c){return c.xml;} }'
    FileHelpers = @"
package com.liskovsoft.sharedutils.helpers;
import java.io.*;
import java.nio.file.Files;
public class FileHelpers {
    public static File getFilesDir(android.content.Context c){return c.getFilesDir();}
    public static String getFileContents(File f){try{return Files.readString(f.toPath());} catch(IOException e){return null;}}
    public static boolean stringToFile(String s,File f){
        if(s!=null)try{f.getParentFile().mkdirs();Files.writeString(f.toPath(),s);return true;}catch(IOException ignored){}
        return false;
    }
}
"@
    Log = 'package com.liskovsoft.sharedutils.mylogger; public class Log { public static void e(String tag,String message,Object... args){} }'
    WeakHashSet = 'package com.liskovsoft.sharedutils.misc; public class WeakHashSet<T> extends java.util.ArrayList<T>{}'
    Account = @"
package com.liskovsoft.mediaserviceinterfaces.oauth;
public class Account {
    private final String name,key;
    public Account(String name,String key){this.name=name;this.key=key;}
    public String getProfileKey(){return key;}
    public String getName(){return name;}
    public boolean isEmpty(){return false;}
}
"@
    MediaServiceManager = @"
package $prefix.misc;
import com.liskovsoft.mediaserviceinterfaces.oauth.Account;
import java.util.*;
public class MediaServiceManager {
    public interface AccountChangeListener { void onAccountChanged(Account a); }
    public interface OnAccountList { void onAccountList(List<Account> accounts); }
    public List<Account> accounts=new ArrayList<>();
    public Account current;
    public void loadAccounts(OnAccountList callback){callback.onAccountList(accounts);}
    public Account getSelectedAccount(){return current;}
    public void addAccountListener(AccountChangeListener l){}
    static final MediaServiceManager INSTANCE=new MediaServiceManager();
    public static MediaServiceManager instance(){return INSTANCE;}
}
"@
    BackupAndRestoreManager = "package $prefix.misc; import android.content.Context; public class BackupAndRestoreManager {public static Context recoverBeforePreferences(Context c){return c;}}"
    GeneralData = "package $prefix.prefs; public abstract class GeneralData implements AppPrefs.ProfileChangeListener {}"
    SidebarService = "package $prefix.app.presenters.service; public abstract class SidebarService implements $prefix.prefs.AppPrefs.ProfileChangeListener {}"
    YourTubeAppearance = "package $prefix.prefs; class YourTubeAppearance { static final String KEY=`"appearance`"; YourTubeAppearance(String data){} }"
    ProfileChecks = @"
package $prefix.prefs;
import android.content.Context;
import com.liskovsoft.mediaserviceinterfaces.oauth.Account;
import $prefix.misc.MediaServiceManager;
import java.nio.file.*;
public class ProfileChecks {
    static int errors;
    static void check(boolean result,String description){
        if(!result){System.err.println(description); errors++;}
    }
    public static void main(String[] args) throws Exception {
        Context c=new Context();
        Path root=Files.createTempDirectory(Paths.get(args[0]),"case");
        c.dataDir=root.toString();
        Account a=new Account("My TV","yt2_"+"1".repeat(64));
        Account b=new Account("My_TV","yt2_"+"2".repeat(64));
        MediaServiceManager service=MediaServiceManager.instance();
        if (args.length > 1) {
            c.xml.put("last_profile_name",a.getProfileKey());
            c.xml.put("multi_profiles",true);
            AppPrefs p=AppPrefs.instance(c);
            check((a.getProfileKey()+"_yt_scope").equals(p.activeScope()),"Delayed account restore reset scope");
            p.onAccountChanged(null);
            check("anonymous_yt_scope".equals(p.activeScope()),"Explicit sign out did not select guest");
            if(errors>0)throw new AssertionError(errors+" startup failures");
            System.out.println("Pending account restore and explicit sign out passed");
            return;
        }
        service.current=a;
        service.accounts.add(a);
        service.accounts.add(b);
        c.xml.put("multi_profiles",true);
        c.xml.put("last_profile_name","wrong");
        c.xml.put("My_TV_history","private");
        AppPrefs p=AppPrefs.instance(c);
        check((a.getProfileKey()+"_yt_scope").equals(p.activeScope()),"Selected account ignored on cold start");
        p.onAccountChanged(a);
        check(p.getProfileData("history")==null,"Shared display name claimed another account's data");
        service.accounts.remove(b);
        p.onAccountChanged(a);
        check(p.getProfileData("history")==null,"Removing a namesake released ambiguous data");
        p.enableMultiProfiles(false);
        Path dir=root.resolve("app_prefs");
        if(!Files.exists(dir)) Files.createDirectories(dir);
        Path blocker=Files.createDirectory(dir.resolve("migrate"));
        c.xml.put("migrate","original");
        check("original".equals(p.getProfileData("migrate")),"XML fallback unavailable");
        check("original".equals(c.xml.get("migrate")),"XML removed before successful migration");
        Files.delete(blocker);
        check("original".equals(p.getProfileData("migrate")) && !c.xml.containsKey("migrate"),"XML retry failed");
        p.setProfileData("collision","Aa");
        p.setProfileData("collision","BB");
        check("BB".equals(p.getProfileData("collision")),"Java hash collision lost a save");
        blocker=Files.createDirectory(dir.resolve("retry"));
        check(!p.setProfileData("retry","same"),"Unwritable preference was reported saved");
        Files.delete(blocker);
        check(p.setProfileData("retry","same"),"Valid retry was reported as failed");
        check("same".equals(p.getProfileData("retry")),"Failed save prevented retry");
        p.setProfileData("preserve","existing");
        Path busy=Files.createDirectory(dir.resolve("preserve.tmp"));
        Files.writeString(busy.resolve("block"),"fixture");
        check(!p.setProfileData("preserve","replacement"),"Failed replacement looked successful");
        check("existing".equals(p.getProfileData("preserve")),"Interrupted write destroyed the previous file");
        p.enableMultiProfiles(true);
        p.setProfileData("history","alpha");
        p.onAccountChanged(b);
        check(p.getProfileData("history")==null,"Other account inherited scoped data");
        p.onAccountChanged(a);
        check("alpha".equals(p.getProfileData("history")),"Returning account lost data");
        Account unique=new Account("Other","yt2_"+"3".repeat(64));
        service.accounts.add(unique);
        c.xml.put("Other_history","owned");
        p.onAccountChanged(unique);
        check("owned".equals(p.getProfileData("history")),"Unique legacy owner failed migration");
        Path unreadable=Files.createDirectory(dir.resolve(unique.getProfileKey()+"_guard"));
        c.xml.put("Other_guard","stale");
        check(p.getProfileData("guard")==null,"Unavailable target exposed stale legacy data");
        check(c.xml.containsKey("Other_guard"),"Failed read triggered migration");
        Files.delete(unreadable);
        check("stale".equals(p.getProfileData("guard")),"Missing target no longer migrates");
        p.writeAppData(unique.getProfileKey()+"_channel_group_data","old groups");
        check("old groups".equals(p.getChannelGroupData()),"First group migration was skipped");
        check("old groups".equals(p.getChannelGroupData()),"Failed group import lost its fallback");
        Path serviceDir=Files.createDirectories(root.resolve("yt_service_prefs"));
        Path groups=serviceDir.resolve(unique.getProfileKey()+"_channel_group_data");
        Path legacy=serviceDir.resolve("Other_channel_group_data");
        Files.writeString(legacy,"newer service groups");
        check(p.getChannelGroupData()==null,"Stale app copy can overwrite legacy service groups");
        Files.delete(legacy);
        c.serviceXml.put("Other_channel_group_data","newer service XML");
        check(p.getChannelGroupData()==null,"Stale app copy can overwrite legacy service XML");
        c.serviceXml.remove("Other_channel_group_data");
        String migrated="yt_migrated_"+groups.getFileName();
        c.serviceXml.put(migrated,true);
        check(p.getChannelGroupData()==null,"Service migration tombstone ignored");
        c.serviceXml.remove(migrated);
        check("old groups".equals(p.getChannelGroupData()),"Checking service state consumed source");
        Files.writeString(groups,"edited groups");
        check(p.getChannelGroupData()==null,"Stale group import can overwrite newer service groups");
        Files.writeString(groups,"");
        check(p.getChannelGroupData()==null,"Cleared service groups can be resurrected");
        Files.delete(groups);
        c.serviceXml.put(unique.getProfileKey()+"_channel_group_data","service XML");
        check(p.getChannelGroupData()==null,"Service XML groups can be overwritten");
        if(errors>0)throw new AssertionError(errors+" profile failures");
        System.out.println("Profile isolation, startup, migration, hash collision and retry checks passed");
    }
}
"@
}
$files = foreach ($entry in $fixtures.GetEnumerator()) {
    $path = Join-Path $out "$($entry.Key).java"
    Set-Content -LiteralPath $path -Value $entry.Value -Encoding ascii
    $path
}
javac -encoding UTF-8 -d $out "$shared/prefs/SharedPreferencesBase.java" "$common/prefs/AppPrefs.java" @files
if ($LASTEXITCODE) {throw 'Profile fixture compilation failed'}
java -cp $out "$prefix.prefs.ProfileChecks" $out
if ($LASTEXITCODE) {throw 'Profile fixture failed'}
java -cp $out "$prefix.prefs.ProfileChecks" $out pending
if ($LASTEXITCODE) {throw 'Pending account restore fixture failed'}
