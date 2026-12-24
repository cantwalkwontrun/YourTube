package com.liskovsoft.smartyoutubetv2.common.prefs;

import android.content.Context;
import android.text.TextUtils;
import com.liskovsoft.mediaserviceinterfaces.data.SponsorSegment;
import org.json.JSONException;
import org.json.JSONObject;
import java.util.*;
import static com.liskovsoft.smartyoutubetv2.common.prefs.SponsorBlockData.*;

/** Channel overrides follow the active local profile. Missing fields inherit the global defaults. */
public final class SponsorProfiles {
    public static final int INHERIT = -1, MUTE = 4, IGNORE = 5;
    private static final String KEY = "yourtube_sponsor_channels_v1";
    private static final String STATS = "yourtube_sponsor_stats_v1";
    private final AppPrefs prefs;
    private final String scope;
    private final SponsorBlockData base;
    private JSONObject channels;
    private final String id;
    private final String name;
    private JSONObject overrides;

    public SponsorProfiles(Context context, String channelId, String channelName) {
        prefs = AppPrefs.instance(context);
        scope = prefs.activeScope();
        base = SponsorBlockData.instance(context);
        channels = read(KEY);
        id = channelId;
        name = TextUtils.isEmpty(channelName) ? channelId : channelName;
        JSONObject entry = canEdit() ? channels.optJSONObject(id) : null;
        overrides = entry == null ? new JSONObject() : entry;
    }

    private JSONObject read(String key) {
        JSONObject data = readForUpdate(key);
        return data == null ? new JSONObject() : data;
    }

    private JSONObject readForUpdate(String key) {
        String raw;
        synchronized (prefs) {
            if (!current()) return new JSONObject();
            raw = prefs.getProfileData(key);
        }
        try { return raw == null || raw.trim().isEmpty() ? new JSONObject() : new JSONObject(raw); }
        catch (JSONException e) { return null; }
    }

    public boolean current() { return Objects.equals(scope,prefs.activeScope()); }
    public boolean canEdit() { return current() && !TextUtils.isEmpty(id); }
    public String channelId() { return id; }
    public String label() { return current()?overrides.optString("name", name):""; }
    public boolean custom() { return canEdit() && channels.has(id); }
    public List<String> ids() {
        List<String> result = new ArrayList<>();
        if (!current()) return result;
        for (Iterator<String> i=channels.keys(); i.hasNext();) result.add(i.next());
        return result;
    }

    public boolean put(String key, int value) {
        synchronized (prefs) {
            if (!canEdit()) return false;
            try {
                // Merge into the latest snapshot, publishing it only after the write succeeds.
                JSONObject latest = readForUpdate(KEY);
                if (latest == null) return false;
                JSONObject entry = latest.optJSONObject(id);
                if (entry == null) entry = new JSONObject();
                if (value == INHERIT) entry.remove(key);
                else entry.put(key, value);
                entry.put("name", entry.optString("name", name));
                if (entry.length() <= 1) latest.remove(id);
                else latest.put(id, entry);
                if (!current() || !prefs.setProfileData(KEY, latest.toString())) return false;
                channels = latest;
                overrides = entry;
                return true;
            } catch (JSONException e) { return false; }
        }
    }

    public boolean reset() {
        synchronized (prefs) {
            if (!canEdit()) return false;
            JSONObject latest = readForUpdate(KEY);
            if (latest == null) return false;
            latest.remove(id);
            if (!current() || !prefs.setProfileData(KEY, latest.toString())) return false;
            channels = latest;
            overrides = new JSONObject();
            return true;
        }
    }

    public int choice(String key) {
        // optInt can wrap a corrupt 64-bit value to 0, enabling automatic skipping.
        Object raw = overrides.opt(key);
        if (!(raw instanceof Integer || raw instanceof Long) || !current()) return INHERIT;
        long value = ((Number)raw).longValue();
        int limit = "minimum".equals(key) ? 20000 : "enabled".equals(key) ? 2 : "once".equals(key) ? 1 : IGNORE;
        return value < INHERIT || value > limit ? INHERIT : (int)value;
    }
    // Metadata may arrive after playback starts. Avoid a lookup or skip under the wrong rule.
    public boolean needsChannel() {
        return TextUtils.isEmpty(id) && (channels.length()>0 || base.hasExcludedChannels());
    }
    public boolean enabled() {
        return current() && base.isSponsorBlockEnabled() && choice("enabled") != 0 &&
            (choice("enabled") > 0 || !base.isChannelExcluded(id));
    }
    public boolean markersOnly() { return choice("enabled")==2; }
    public long minimum() { int value=choice("minimum"); return value==INHERIT?base.getIgnoredDurationMs():value; }
    public boolean once() { return choice("once")==INHERIT ? base.isDontSkipSegmentAgainEnabled() : choice("once")==1; }

    public int action(String category) {
        int pick=choice(category);
        if (pick==IGNORE) return IGNORE;
        if (markersOnly()) return ACTION_DO_NOTHING;
        return pick==INHERIT ? base.getAction(category) : pick;
    }

    public int playbackAction(SponsorSegment segment) {
        int rule=action(segment.getCategory());
        if (rule==IGNORE) return IGNORE;
        if (!seekable(segment) || segment.getEndMs()<=segment.getStartMs() ||
                segment.getEndMs()-segment.getStartMs()<minimum()) return ACTION_DO_NOTHING;
        // A mute submission limits automatic skipping, but cannot bypass confirmation.
        if ((rule==ACTION_SKIP_ONLY || rule==ACTION_SKIP_WITH_TOAST) &&
                SponsorSegment.ACTION_MUTE.equals(segment.getAction())) return MUTE;
        return rule;
    }

    public boolean marker(String category) {
        int pick=choice(category);
        if (pick==IGNORE) return false;
        if (markersOnly() || pick==ACTION_DO_NOTHING) return true;
        return base.isColorMarkerEnabled(category);
    }

    public Set<String> categories() {
        Set<String> result=new LinkedHashSet<>();
        for (String category : base.getAllCategories()) {
            int action=action(category);
            if (action!=IGNORE && (action!=ACTION_DO_NOTHING || marker(category))) result.add(category);
        }
        // Informational records never imply an automatic skip of the entire video.
        if (choice("chapter")!=IGNORE) result.add("chapter");
        if (choice("exclusive_access")!=IGNORE) result.add("exclusive_access");
        return result;
    }

    public void record(long skippedMs) {
        synchronized (prefs) {
            if (skippedMs<=0 || !current()) return;
            JSONObject stats = read(STATS);
            try {
                stats.put("count", stats.optLong("count")+1L);
                stats.put("mediaMs", stats.optLong("mediaMs")+skippedMs);
                if (current()) prefs.setProfileData(STATS,stats.toString());
            } catch (JSONException ignored) {}
        }
    }

    public long count() { return read(STATS).optLong("count"); }
    public long savedMs() { return read(STATS).optLong("mediaMs"); }
    public boolean clearStats() {
        synchronized (prefs) {
            return current() && prefs.setProfileData(STATS,"{}");
        }
    }

    public static boolean previewable(SponsorSegment segment) {
        return segment.getEndMs()>segment.getStartMs() &&
                ("chapter".equals(segment.getAction()) || seekable(segment));
    }

    public static Set<String> lookupCategories(Set<String> enabled, boolean manualFull) {
        Set<String> result=new LinkedHashSet<>(enabled);
        if (manualFull && !enabled.isEmpty()) {
            result.add("sponsor");
            result.add("selfpromo");
        }
        return result;
    }

    public static boolean seekable(SponsorSegment segment) {
        String action=segment.getAction();
        return (action == null || action.isEmpty() || SponsorSegment.ACTION_SKIP.equals(action)
                || SponsorSegment.ACTION_MUTE.equals(action))
            && !"exclusive_access".equals(segment.getCategory()) && !"chapter".equals(segment.getCategory())
            && !SponsorSegment.CATEGORY_POI_HIGHLIGHT.equals(segment.getCategory());
    }
}
