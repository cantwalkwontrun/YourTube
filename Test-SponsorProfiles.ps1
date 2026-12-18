# Offline JVM checks. Only generated sources and class files go under build/.
param([string]$JsonJar)
$ErrorActionPreference = 'Stop'
if (-not $JsonJar) {
    $cache = if ($env:GRADLE_USER_HOME) { $env:GRADLE_USER_HOME } else { "$HOME/.gradle" }
    $JsonJar = Get-ChildItem "$cache/caches/modules-2/files-2.1/org.json/json/*/*/json-*.jar" |
        Where-Object Name -Match '^json-\d+\.jar$' | Sort-Object Name -Descending |
        Select-Object -First 1 -ExpandProperty FullName
}
if (-not $JsonJar) { throw 'No cached org.json found. Supply -JsonJar with a local JSON-java jar.' }
$JsonJar = (Resolve-Path -LiteralPath $JsonJar).Path
$out = (New-Item -ItemType Directory -Force "$PSScriptRoot/build/sponsor-profile-tests").FullName
$prefs = "$PSScriptRoot/common/src/main/java/com/liskovsoft/smartyoutubetv2/common/prefs"
$segment = "$PSScriptRoot/MediaServiceCore/mediaserviceinterfaces/src/main/java/com/liskovsoft/mediaserviceinterfaces/data/SponsorSegment.java"

@'
package android.content;
public class Context {}
'@ | Set-Content "$out/Context.java" -Encoding ASCII
@'
package android.text;
public class TextUtils {
    public static boolean isEmpty(CharSequence s) { return s == null || s.length() == 0; }
    public static boolean equals(CharSequence a, CharSequence b) { return java.util.Objects.equals(a,b); }
}
'@ | Set-Content "$out/TextUtils.java" -Encoding ASCII

@'
package com.liskovsoft.smartyoutubetv2.common.prefs;

import android.content.Context;
import com.liskovsoft.mediaserviceinterfaces.data.SponsorSegment;
import java.util.*;
import static com.liskovsoft.mediaserviceinterfaces.data.SponsorSegment.*;
import static com.liskovsoft.smartyoutubetv2.common.prefs.SponsorBlockData.*;
import static com.liskovsoft.smartyoutubetv2.common.prefs.SponsorProfiles.*;

class AppPrefs {
    static final AppPrefs prefs = new AppPrefs();
    static AppPrefs instance(Context context) { return prefs; }
    final Map<String,String> store = new HashMap<>();
    String profile = "A";
    String activeScope() { return profile; }
    String getProfileData(String key) { return store.get(profile + "/" + key); }
    boolean rejectWrite;
    boolean setProfileData(String key, String value) {
        if (rejectWrite) return false;
        store.put(profile + "/" + key, value);
        return true;
    }
}

class SponsorBlockData {
    static final int ACTION_SKIP_ONLY=0, ACTION_SKIP_WITH_TOAST=1, ACTION_SHOW_DIALOG=2, ACTION_DO_NOTHING=3;
    static final SponsorBlockData data = new SponsorBlockData();
    static SponsorBlockData instance(Context context) { return data; }
    boolean master = true, excluded, once, markers;
    long minimum = 750;
    int action = ACTION_SKIP_WITH_TOAST;
    boolean isSponsorBlockEnabled() { return master; }
    boolean isChannelExcluded(String id) { return excluded && "one".equals(id); }
    boolean hasExcludedChannels() { return excluded; }
    long getIgnoredDurationMs() { return minimum; }
    boolean isDontSkipSegmentAgainEnabled() { return once; }
    boolean isColorMarkerEnabled(String category) { return markers; }
    int getAction(String category) { return action; }
    Set<String> getAllCategories() {
        return new LinkedHashSet<>(Arrays.asList(CATEGORY_SPONSOR, CATEGORY_INTRO, CATEGORY_OUTRO,
            CATEGORY_INTERACTION, CATEGORY_SELF_PROMO, CATEGORY_MUSIC_OFF_TOPIC, CATEGORY_PREVIEW_RECAP,
            CATEGORY_POI_HIGHLIGHT, CATEGORY_FILLER, CATEGORY_HOOK));
    }
}

public class SponsorProfilesChecks {
    static final Context context = new Context();
    static final AppPrefs app = AppPrefs.instance(context);
    static int checks;
    static void check(boolean condition, String label) {
        if (!condition) throw new AssertionError(label);
        checks++;
    }
    static SponsorProfiles open(String id) { return new SponsorProfiles(context, id, null); }
    static void settings() {
        for (String id : new String[]{null, ""}) {
            SponsorProfiles invalid = open(id);
            invalid.put("enabled", 1);
            invalid.reset();
            check(!invalid.canEdit() && !invalid.custom() && app.store.isEmpty(), "missing channel ID");
        }
        SponsorProfiles p = new SponsorProfiles(context, "one", "Name \"A\"");
        SponsorProfiles other = open("two");
        check(p.enabled() && !p.custom() && !p.once() && p.minimum()==750, "initial defaults");
        data.excluded = true;
        check(!p.enabled() && other.enabled(), "channel exclusion");
        p.put("enabled", 1);
        check(p.enabled(), "explicit on");
        data.master = false;
        for (int mode : new int[]{INHERIT, 0, 1, 2}) {
            p.put("enabled", mode);
            check(!p.enabled(), "master disabled " + mode);
        }
        data.master = true;
        data.excluded = false;
        p.put("enabled", 0);
        check(!open("one").enabled() && !p.markersOnly(), "explicit off");
        p.put("minimum", 0);
        p.put("once", 1);
        check(open("one").minimum()==0 && open("one").once(), "persist skip settings");
        p.put("minimum", 20000);
        data.once = true;
        p.put("once", 0);
        check(p.minimum()==20000 && !p.once(), "upper limit and repeat skips");
        data.minimum = 2500;
        p.put("minimum", INHERIT);
        p.put("once", INHERIT);
        check(p.once() && p.minimum()==2500, "return to current defaults");
        other.put("once", 0);
        check(open("one").ids().size()==2 && p.label().equals(open("one").label()), "independent writes");
        p.put("enabled", INHERIT);
        check(!p.custom() && open("one").ids().equals(Collections.singletonList("two")), "last override removed");
        other.reset();
        check(!other.custom() && other.once() && open("two").ids().isEmpty(), "reset clears cached and saved overrides");
    }
    static void lateChannel() {
        check(!open(null).needsChannel(), "unconditional defaults can start immediately");
        data.excluded = true;
        check(open("").needsChannel(), "defer lookup for legacy exclusions");
        check(!open("one").enabled() && open("two").enabled(), "resolve exclusion");
        data.excluded = false;
        open("one").put(CATEGORY_INTRO, ACTION_SHOW_DIALOG);
        check(open(null).needsChannel(), "late channel must not auto-skip before Ask first resolves");
        check(!open("one").needsChannel() && open("one").action(CATEGORY_INTRO)==ACTION_SHOW_DIALOG,
              "resolved channel uses Ask first");
        open("one").put("enabled", 0);
        check(open(null).needsChannel() && !open("one").enabled(), "defer lookup for explicit off");
        check(!open("two").needsChannel() && open("two").enabled(), "unrelated channel can proceed");
        open("one").reset();
    }
    static void concurrentEditors() {
        SponsorProfiles first = new SponsorProfiles(context, "one", "Channel");
        SponsorProfiles second = open("one");
        first.put("enabled", 0);
        second.put("minimum", 500);
        check(!open("one").enabled() && second.minimum()==500 && second.label().equals("Channel"),
              "a second settings screen preserves channel behaviour and name");
        first.reset();
        second.put("once", 1);
        check(open("one").choice("minimum")==INHERIT && open("one").once(),
              "a stale editor does not resurrect reset fields");
        second.reset();
    }
    static void categories() {
        SponsorProfiles p = open("one");
        Set<String> all = data.getAllCategories();
        all.add("chapter");
        all.add("exclusive_access");
        check(all.size()==12 && p.categories().equals(all), "all categories");
        data.action = ACTION_DO_NOTHING;
        check(p.categories().equals(new HashSet<>(Arrays.asList("chapter","exclusive_access"))), "unmarked defaults");
        data.markers = true;
        check(p.categories().equals(all), "global markers");
        data.markers = false;
        for (String category : data.getAllCategories()) {
            for (int action : new int[]{ACTION_SKIP_ONLY, ACTION_SKIP_WITH_TOAST, ACTION_SHOW_DIALOG, ACTION_DO_NOTHING, MUTE}) {
                p.put(category, action);
                SponsorProfiles saved = open("one");
                check(saved.action(category)==action && saved.categories().contains(category), category + " action " + action);
                check(saved.marker(category)==(action==ACTION_DO_NOTHING), category + " marker " + action);
            }
            p.put(category, INHERIT);
            check(!p.categories().contains(category), category + " inherit");
        }
        p.put("enabled", 2);
        check(p.enabled() && p.markersOnly(), "markers mode");
        for (String category : all) {
            p.put(category, ACTION_SKIP_ONLY);
            check(p.marker(category) && p.action(category)==ACTION_DO_NOTHING, category + " markers only");
            p.put(category, IGNORE);
            check(!p.marker(category) && p.action(category)==IGNORE && !p.categories().contains(category), category + " ignore");
        }
        check(open("one").categories().isEmpty(), "all ignored");
        p.reset();
        data.action = ACTION_SKIP_WITH_TOAST;
    }
    static void filtering() {
        SponsorProfiles rules=open("one");
        rules.put("minimum",1000);
        Set<String> all = data.getAllCategories();
        all.add("chapter");
        all.add("exclusive_access");
        for (String category : all) {
            for (String action : new String[]{null,"","skip","mute","poi","chapter","full","unknown"}) {
                SponsorSegment segment = new SponsorSegment() {
                    public long getStartMs() { return 0; }
                    public long getEndMs() { return 1000; }
                    public String getAction() { return action; }
                    public String getCategory() { return category; }
                };
                boolean expected = !Arrays.asList("chapter","exclusive_access","poi_highlight").contains(category)
                    && Arrays.asList(null,"","skip","mute").contains(action);
                check(seekable(segment)==expected, category + " seekable " + action);
                for (int rule=ACTION_SKIP_ONLY; rule<=MUTE; rule++) {
                    data.action=rule;
                    int result=!expected ? ACTION_DO_NOTHING :
                            rule<=ACTION_SKIP_WITH_TOAST && ACTION_MUTE.equals(action) ? MUTE : rule;
                    check(rules.playbackAction(segment)==result, category + " playback " + action + " rule " + rule);
                }
            }
        }
        data.action=ACTION_SKIP_WITH_TOAST;
        rules.reset();
    }
    static void recovery() {
        app.profile = "damaged";
        app.setProfileData("yourtube_sponsor_channels_v1", "{invalid");
        app.setProfileData("yourtube_sponsor_stats_v1", "{invalid");
        SponsorProfiles p = open("one");
        check(!p.custom() && p.ids().isEmpty() && p.count()==0 && p.savedMs()==0, "malformed JSON fallback");
        check(!p.put("minimum",500) && !p.reset() &&
                "{invalid".equals(app.getProfileData("yourtube_sponsor_channels_v1")), "keep damaged channel profiles intact");
        app.setProfileData("yourtube_sponsor_channels_v1", "{}");
        p.record(300);
        p.put("minimum", 500);
        check(open("one").minimum()==500 && p.count()==1 && p.savedMs()==300, "recover after malformed JSON");
        for (String key : new String[]{"minimum","once","enabled","sponsor"}) {
            for (int value : new int[]{-2, Integer.MAX_VALUE}) {
                p.put(key, value);
                check(open("one").choice(key)==INHERIT, key + " invalid value " + value);
            }
        }
        for (String bad : new String[]{"4294967296","0.75","\"0\""}) {
            app.setProfileData("yourtube_sponsor_channels_v1", "{\"one\":{\"sponsor\":"+bad+"}}");
            check(open("one").choice("sponsor")==INHERIT, "malformed override must not force skip: " + bad);
        }
        app.profile = "A";
    }
    static void failedWrites() {
        app.profile = "lowSpace";
        SponsorProfiles p = open("one");
        check(p.put("minimum",1500), "initial persisted value");
        p.record(1000);
        app.rejectWrite = true;
        check(!p.put("minimum",10000) && p.minimum()==1500, "failed edit leaves local choice intact");
        check(!p.reset() && p.custom() && open("one").minimum()==1500, "failed reset keeps overrides");
        check(!p.clearStats() && p.count()==1, "failed reset keeps statistics");
        SponsorProfiles fresh = open("two");
        check(!fresh.put("enabled",0) && !fresh.custom(), "failed create does not invent a rule");
        app.rejectWrite = false;
        app.profile = "A";
    }
    static void isolation() {
        SponsorProfiles a = open("one");
        a.put("minimum", 5000);
        a.record(0);
        a.record(-100);
        check(a.count()==0 && a.savedMs()==0, "ignore nonpositive skips");
        a.record(3000000000L);
        open("two").record(100);
        check(a.count()==2 && a.savedMs()==3000000100L, "profile-wide 64-bit stats");
        app.profile = "B";
        SponsorProfiles b = open("one");
        check(!a.current() && !a.canEdit() && !a.enabled() && b.current(), "inactive scope disables skipping and edits");
        check(a.choice("minimum")==INHERIT, "stale profile cannot reveal previous settings");
        check(!b.custom() && b.ids().isEmpty() && b.count()==0 && b.savedMs()==0, "fresh profile");
        b.put("minimum", 6000);
        b.record(800);
        a.put("once", 0);
        check(open("one").minimum()==6000 && open("one").choice("once")==INHERIT, "stale write");
        a.reset();
        check(open("one").minimum()==6000, "stale reset");
        a.record(99);
        check(b.count()==1 && b.savedMs()==800, "stale record");
        a.clearStats();
        check(b.count()==1 && b.savedMs()==800, "stale clear");
        b.clearStats();
        check(b.count()==0 && b.savedMs()==0 && open("one").minimum()==6000, "clear stats alone");
        app.profile = "A";
        check(open("one").minimum()==5000 && a.count()==2 && a.savedMs()==3000000100L, "original profile intact");
    }
    public static void main(String[] args) {
        settings();
        lateChannel();
        concurrentEditors();
        categories();
        filtering();
        recovery();
        failedWrites();
        isolation();
        System.out.println("SponsorProfiles passed " + checks + " offline checks");
    }
}
'@ | Set-Content "$out/SponsorProfilesChecks.java" -Encoding ASCII

javac -encoding UTF-8 -cp $JsonJar -d $out "$out/Context.java" "$out/TextUtils.java" "$out/SponsorProfilesChecks.java" "$prefs/SponsorProfiles.java" $segment
if ($LASTEXITCODE) { throw 'SponsorProfiles compilation failed' }
java -cp "$out;$JsonJar" com.liskovsoft.smartyoutubetv2.common.prefs.SponsorProfilesChecks
if ($LASTEXITCODE) { throw 'SponsorProfiles regression' }
