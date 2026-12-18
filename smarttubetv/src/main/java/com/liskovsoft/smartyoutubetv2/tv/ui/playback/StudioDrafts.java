package com.liskovsoft.smartyoutubetv2.tv.ui.playback;

import org.json.*;
import java.util.*;

/** Per-video draft list. Only a completed pass can approve the exact current edit. */
final class StudioDrafts {
    final List<SponsorDraft> items=new ArrayList<>();
    final Set<String> previews=new HashSet<>();
    int index;
    long duration;
    boolean uncertain;
    SponsorDraft current() { return items.get(index); }

    boolean ready(long length) {
        if (uncertain || items.isEmpty() || length!=duration) return false;
        for (SponsorDraft d:items)
            if (d.error(length)!=null || !previews.contains(d.previewKey(length)) || conflict(d)) return false;
        return true;
    }

    boolean conflict(SponsorDraft d) {
        for (SponsorDraft other:items) {
            if (d==other) continue;
            if (d.matches(other.category,other.action,other.from(),other.to())) return true;
            if (!d.full() && !other.full() && !d.point() && !other.point() &&
                    d.action.equals(other.action) && d.from()<other.to() && d.to()>other.from()) return true;
        }
        return false;
    }

    JSONObject local() throws JSONException {
        JSONArray list=new JSONArray();
        for (SponsorDraft d:items) list.put(d.local());
        return new JSONObject().put("drafts",list).put("index",index).put("duration",duration)
                .put("uncertain",uncertain).put("previews",new JSONArray(previews));
    }

    static StudioDrafts read(JSONObject data) throws JSONException {
        StudioDrafts out=new StudioDrafts();
        if (!data.has("drafts")) {out.items.add(SponsorDraft.read(data));return out;}
        JSONArray list=data.getJSONArray("drafts");
        for(int i=0;i<list.length();i++) out.items.add(SponsorDraft.read(list.getJSONObject(i)));
        out.index=data.getInt("index");
        if (out.index<0 || out.index>=list.length()) throw new JSONException("Invalid selection");
        out.duration=data.getLong("duration");
        out.uncertain=data.optBoolean("uncertain");
        JSONArray keys=data.optJSONArray("previews");
        if (keys!=null) for (int i=0;i<keys.length();i++) out.previews.add(keys.getString(i));
        return out;
    }

    JSONObject submission(String video,String user,long length,String agent) throws JSONException {
        if (!ready(length)) throw new JSONException("Incomplete preview");
        JSONObject body=items.get(0).submission(video,user,length,agent);
        for (int i=1;i<items.size();i++)
            body.getJSONArray("segments").put(items.get(i).submission(video,user,length,agent)
                    .getJSONArray("segments").getJSONObject(0));
        return body;
    }
}
