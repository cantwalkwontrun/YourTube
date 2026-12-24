package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import com.liskovsoft.smartyoutubetv2.common.utils.YourTubeDialog;
import android.util.AtomicFile;
import org.json.*;
import java.io.*;
import java.util.*;

/** Local files only. No account backup, receiver credentials or private key material. */
final class SuiteFiles {
    static final String FORMAT="youtube-master-suite-channel-filters";
    final YourTubeSurface ui;
    final FeedOptions o;
    final Runnable refresh;
    private static final String ROLLBACK=FeedOptions.KEY+"_undo";
    private final Object account;
    private final boolean scoped;
    private final String profile, savedPreferences, savedUndo;
    final File dir;
    SuiteFiles(YourTubeSurface ui,Runnable refresh) {
        this.ui=ui; o=ui.options; this.refresh=refresh;
        account=com.liskovsoft.smartyoutubetv2.common.misc.MediaServiceManager.instance().getSelectedAccount();
        scoped=o.prefs.isMultiProfilesEnabled();
        profile=o.prefs.activeScope();
        savedPreferences=o.prefs.getProfileData(FeedOptions.KEY);
        savedUndo=o.prefs.getProfileData(ROLLBACK);
        dir=ui.host.getExternalFilesDir("YourTube");
    }
    private boolean unchanged() {
        return scoped==o.prefs.isMultiProfilesEnabled() && Objects.equals(profile,o.prefs.activeScope())
            && Objects.equals(savedPreferences,o.prefs.getProfileData(FeedOptions.KEY))
            && Objects.equals(savedUndo,o.prefs.getProfileData(ROLLBACK));
    }
    private boolean active() {
        boolean same=ui.host.surface==ui && ui.presenter.isSettingsSection() && ui.authorisedSettings()
            && account==com.liskovsoft.smartyoutubetv2.common.misc.MediaServiceManager.instance().getSelectedAccount()
            && unchanged();
        if (!same) ui.tools.toast("Settings session changed. Reopen Settings.");
        return same;
    }
    private String scope() { return scoped?"Current profile":"Shared by all profiles"; }
    void menu(boolean channels) {
        if (!active()) return;
        String name=channels?"channels.json":"preferences.json";
        File file=dir==null?null:new File(dir,name);
        List<String> choices=new ArrayList<>(channels?Arrays.asList("Export channel rules","Preview merge","Preview replacement"):
            Arrays.asList("Back up preferences","Preview restore","Reset preferences…"));
        if (savedUndo!=null) choices.add("Preview undo of last import or reset");
        new YourTubeDialog.Builder(ui.host).setItemIcon(SettingsIcons::attach).setTitle(name+" · "+scope())
            .setMessage(dir==null?"TV storage unavailable. Local undo and reset still work.":
                "All profiles use this file. Only use files you trust.\n"+dir.getAbsolutePath())
            .setItems(choices.toArray(new String[0]),(d,i)->{
                if (!active()) return;
                if (i==3) {
                    try { review("Undo last import or reset",SettingsSchema.normalise(new JSONObject(savedUndo))); }
                    catch(Exception error) {ui.tools.toast("Rollback is invalid. Nothing changed.");}
                } else if (!channels && i==2) {
                    confirm("Reset YourTube preferences and channel rules? "+scope()+". The player timeout will reset to 5 seconds. Undo is available here.",()->apply("{}",5));
                } else if (file==null) ui.tools.toast("TV storage unavailable");
                else if (i==0) {
                    if (!hasExistingExport(file)) export(file,channels);
                    else confirm("Replace "+file.getName()+"? The file may belong to a different profile.",()->export(file,channels));
                } else preview(file,channels,i==1);
            }).setNegativeButton("Cancel",null).show();
    }
    private void confirm(String msg,Runnable action) {
        new YourTubeDialog.Builder(ui.host).setMessage(msg).setNegativeButton("Cancel",null)
                .setPositiveButton("Confirm",(d,i)->{if (active()) action.run();}).show();
    }
    private void apply(String json,int timeout) {
        String old;
        try { old=SettingsSchema.normalise(o.snapshot()).toString(); }
        catch (JSONException e) {ui.tools.toast("Current preferences cannot be backed up. Nothing changed.");return;}
        synchronized(o.prefs) {
            // Keep account selection and other preference writes out of this two-file update.
            if (!unchanged()) {
                ui.tools.toast("Preferences changed. Preview again.");
                return;
            }
            if (!o.prefs.setProfileData(ROLLBACK,old) || !old.equals(o.prefs.getProfileData(ROLLBACK))) {
                ui.tools.toast("Undo unavailable. Nothing changed.");
                return;
            }
            if (!o.prefs.setProfileData(FeedOptions.KEY,json) || !json.equals(o.prefs.getProfileData(FeedOptions.KEY))) {
                if (savedUndo!=null && Objects.equals(savedPreferences,o.prefs.getProfileData(FeedOptions.KEY)))
                    o.prefs.setProfileData(ROLLBACK,savedUndo);
                ui.tools.toast("Could not save changes");
                return;
            }
        }
        if (o.player.getUiHideTimeoutSec()!=timeout) o.player.setUiHideTimeoutSec(timeout);
        o.read();
        refresh.run();
        ui.tools.toast("Preferences updated. Undo is available in Data.");
    }
    private String translate(String key,String value) {
        if (key.equals("gridSize")) {
            if ("Grid size".equals(value)) return ui.host.getString(com.liskovsoft.smartyoutubetv2.tv.R.string.yt_grid);
            for (int i=0;i<SettingsSchema.GRIDS.length;i++) if (SettingsSchema.GRIDS[i].equals(value))
                return ui.host.getResources().getStringArray(com.liskovsoft.smartyoutubetv2.tv.R.array.yt_grids)[i];
        }
        if ("Auto-hide sidebar".equals(value)) return ui.host.getString(com.liskovsoft.smartyoutubetv2.tv.R.string.yt_sidebar);
        for (HomeFilters.Rule rule:HomeFilters.Rule.values()) if (rule.title.equals(value))
            return ui.host.getResources().getStringArray(com.liskovsoft.smartyoutubetv2.tv.R.array.yt_rules)[rule.ordinal()];
        return value;
    }
    private void review(String title,JSONObject value) throws JSONException {
        JSONObject before=o.snapshot();
        String delta=SettingsSchema.diff(before,value,this::translate);
        if (delta.isEmpty()) {ui.tools.toast("No settings would change");return;}
        String version=before.toString();
        String json=value.toString();
        if (!java.nio.charset.StandardCharsets.UTF_8.newEncoder().canEncode(json))
            throw new JSONException("Invalid text in backup");
        int timeout=value.getInt("timeoutSeconds");
        confirm(title+" · "+scope()+"\nThe file may come from a different profile. This replaces the previous undo point.\n\n"+delta,()->{
            if (!version.equals(o.snapshot().toString())) {ui.tools.toast("Preferences changed. Preview again.");return;}
            apply(json,timeout);
        });
    }
    private static final String NATIVE="yourtube-channel-filters";
    static JSONObject encode(JSONObject rules) throws JSONException {
        SettingsSchema.validateChannels(rules);
        JSONObject browser=compatibleRules(rules);
        if(browser.getJSONArray("channelFilters").length()==rules.length())return browser;
        // Never disguise sub-day limits or name-only keys as desktop-compatible rules.
        JSONArray all=new JSONArray();
        for(Iterator<String> keys=rules.keys();keys.hasNext();){
            String key=keys.next();
            all.put(new JSONObject().put("key",key).put("rule",new JSONObject(rules.getJSONObject(key).toString())));
        }
        return new JSONObject().put("format",NATIVE).put("version",1).put("channelFilters",all);
    }
    static JSONObject compatibleRules(JSONObject rules) throws JSONException {
        if(rules.length()>100)throw new JSONException("Too many rules");
        JSONArray list=new JSONArray();
        for (Iterator<String> keys=rules.keys();keys.hasNext();) {
            String id=keys.next();
            JSONObject r=rules.getJSONObject(id);
            int h=r.getInt("age");
            if (!id.matches("UC[A-Za-z0-9_-]{22}") || h==0 || h%24!=0 && h!=-1) continue;
            int hours=h<0?r.optInt("blockedAge",24):h;
            if (hours<=0 || hours%24!=0 || !suiteName(r.getString("name")))
                throw new JSONException("Rule cannot be represented by Master Suite");
            // The browser treats calendar months and years differently from fixed day counts.
            // Never silently reinterpret an inconsistent imported source unit.
            String unit=r.has("sourceUnit") ? r.getString("sourceUnit") : nativeUnit(hours);
            int count=unitCount(hours,unit);
            if (count<1) throw new JSONException("Invalid rule age or source unit");
            list.put(new JSONObject().put("channelId",id).put("name",r.getString("name"))
                .put("maxAge",count).put("unit",unit).put("enabled",r.optBoolean("enabled",true)).put("blocked",h==-1));
        }
        if (list.length()>100) throw new JSONException("Too many rules");
        return new JSONObject().put("format",FORMAT).put("version",1).put("language","en-GB").put("channelFilters",list);
    }
    private static int unitHours(String unit) {
        if ("days".equals(unit)) return 24;
        if ("weeks".equals(unit)) return 168;
        if ("months".equals(unit)) return 720;
        if ("years".equals(unit)) return 8760;
        return -1;
    }
    static int unitCount(int hours,String unit) {
        int factor=unitHours(unit);
        if (hours<=0 || factor<=0 || hours%factor!=0 || hours/factor>1000) return -1;
        return hours/factor;
    }
    private static String nativeUnit(int hours) {
        if (unitCount(hours,"weeks")>0) return "weeks";
        if (unitCount(hours,"days")>0) return "days";
        // Legacy large imports predate sourceUnit. Recover their original scale
        // only where a fixed day or week count would exceed the browser limit.
        return hours%8760==0 ? "years" : "months";
    }
    // Master Suite validates a re-normalised name against the exact exported string.
    // Reject lossy exports instead of silently changing or truncating saved names.
    private static boolean suiteName(String name) {
        return name.length()<=100 && name.equals(name.trim()) && !name.contains("  ") &&
                java.nio.charset.StandardCharsets.UTF_8.newEncoder().canEncode(name) &&
                name.matches("[^\\x00-\\x1f\\x7f<>\\u00a0\\u1680\\u2000-\\u200a\\u2028\\u2029\\u202f\\u205f\\u3000\\ufeff]*");
    }
    static JSONObject decode(JSONObject json, JSONObject base) throws JSONException {
        if(NATIVE.equals(json.optString("format"))){
            if(json.length()!=3 || !Integer.valueOf(1).equals(json.get("version")))
                throw new JSONException("Unknown channel backup version");
            JSONObject result=new JSONObject(base.toString());
            JSONArray entries=json.getJSONArray("channelFilters");
            Set<String> seen=new HashSet<>();
            if(entries.length()>100)throw new JSONException("Too many rules");
            for(int i=0;i<entries.length();i++){
                JSONObject item=entries.getJSONObject(i);
                if(item.length()!=2 || !(item.get("key") instanceof String) || !seen.add(item.getString("key")))
                    throw new JSONException("Invalid or duplicate rule key");
                result.put(item.getString("key"),item.getJSONObject("rule"));
            }
            if(result.length()>100)throw new JSONException("Too many rules");
            SettingsSchema.validateChannels(result);
            return result;
        }
        if (json.length()!=4 || !FORMAT.equals(json.getString("format")) || !(json.get("version") instanceof Integer) || json.getInt("version")!=1 ||
                !"en-GB".equals(json.getString("language"))) throw new JSONException("Unknown format");
        JSONObject result=new JSONObject(base.toString());
        JSONArray rules=json.getJSONArray("channelFilters");
        if (rules.length()>100) throw new JSONException("Too many rules");
        Set<String> seen=new HashSet<>();
        for(int i=0;i<rules.length();i++) {
            JSONObject r=rules.getJSONObject(i);
            String id=r.getString("channelId"), name=r.getString("name");
            int age=r.getInt("maxAge");
            int factor=unitHours(r.getString("unit"));
            if (factor<0 || age<1 || age>1000 || !(r.get("maxAge") instanceof Integer) ||
                    !(r.get("unit") instanceof String) ||
                    !id.matches("UC[A-Za-z0-9_-]{22}") || !seen.add(id) || !suiteName(name))
                throw new JSONException("Invalid rule");
            if (r.length()!=6 || !(r.get("enabled") instanceof Boolean) || !(r.get("blocked") instanceof Boolean)
                    || !(r.get("name") instanceof String) || !(r.get("channelId") instanceof String))
                throw new JSONException("Invalid rule");
            int hours=age*factor;
            boolean blocked=r.optBoolean("blocked");
            JSONObject local=new JSONObject().put("name",name).put("age",blocked?-1:hours)
                    .put("sourceUnit",r.getString("unit")).put("enabled",r.getBoolean("enabled"));
            if (blocked) local.put("blockedAge",hours);
            result.put(id,local);
        }
        if (result.length()>100) throw new JSONException("Too many rules");
        return result;
    }
    static boolean hasExistingExport(java.io.File file) {
        // AtomicFile can recover an interrupted export from the backup alone.
        return file.exists() || new java.io.File(file.getPath()+".bak").exists();
    }
    private void export(File file,boolean channels) {
        try {
            JSONObject data=channels?encode(o.rules):new JSONObject().put("format","YourTube-1")
                .put("preferences",SettingsSchema.normalise(o.snapshot()));
            if(channels && NATIVE.equals(data.getString("format"))){
                confirm("Some rules cannot be used in Master Suite. Save all "+o.rules.length()+
                        " channel rules in YourTube format instead?",()->write(file,data));
                return;
            }
            write(file,data);
        }catch(JSONException invalid){
            ui.tools.toast("Check channel names, age limits and rule count, or use preferences backup.");
        }
    }
    private void write(File file,JSONObject data){
        AtomicFile atomic=new AtomicFile(file);
        FileOutputStream stream=null;
        try {
            byte[] bytes=data.toString(2).getBytes("UTF-8");
            if (bytes.length>FILE_LIMIT) throw new IOException();
            stream=atomic.startWrite();
            stream.write(bytes);
            atomic.finishWrite(stream);
            stream=null;
            if (!Arrays.equals(bytes,readFile(atomic))) throw new IOException("Saved data differs");
            ui.tools.toast("Saved "+file.getName());
        } catch(Exception e) {
            if (stream!=null) atomic.failWrite(stream);
            if (e instanceof IOException) {ui.tools.toast("Could not verify "+file.getName()+". Check TV storage and file size (128 KiB).");return;}
            ui.tools.toast("Could not save this file");
        }
    }
    private static final int FILE_LIMIT=128*1024;
    private static byte[] readFile(AtomicFile file) throws IOException {
        // Bound the actual stream, including a backup restored by AtomicFile.openRead().
        try (FileInputStream input=file.openRead()) {
            ByteArrayOutputStream bytes=new ByteArrayOutputStream();
            byte[] buffer=new byte[4096];
            int n;
            while ((n=input.read(buffer))!=-1) {
                if (bytes.size()+n>FILE_LIMIT) throw new IOException("File too large");
                bytes.write(buffer,0,n);
            }
            return bytes.toByteArray();
        }
    }
    private void preview(File file,boolean channels,boolean merge) {
        try {
            byte[] bytes=readFile(new AtomicFile(file));
            String text=java.nio.charset.Charset.forName("UTF-8").newDecoder()
                    .decode(java.nio.ByteBuffer.wrap(bytes)).toString();
            JSONTokener reader=new JSONTokener(text);
            JSONObject data=new JSONObject(reader);
            if (reader.nextClean()!=0 || text.indexOf('\0')>=0) throw new IOException("Trailing data");
            if (channels) {
                JSONObject imported=decode(data,merge?o.rules:new JSONObject());
                review((merge?"Merge":"Replace")+" channel rules",o.snapshot().put("channels",imported));
            } else {
                if (data.length()!=2 || !"YourTube-1".equals(data.getString("format"))) throw new IOException();
                review("Restore YourTube preferences",SettingsSchema.normalise(data.getJSONObject("preferences")));
            }
        } catch (Exception e) {ui.tools.toast("Missing or invalid "+file.getName()+". Nothing changed.");}
    }
}
