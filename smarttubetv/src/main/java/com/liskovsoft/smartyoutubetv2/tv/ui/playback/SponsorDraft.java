package com.liskovsoft.smartyoutubetv2.tv.ui.playback;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Local millisecond precision. Wire timestamps are decimal seconds. No I/O here. */
final class SponsorDraft {
    static final String[] CATEGORIES = {"sponsor","selfpromo","exclusive_access","interaction","poi_highlight",
            "intro","outro","preview","hook","filler","chapter","music_offtopic"};
    static final String[] LABELS = {"Sponsor","Unpaid/Self Promotion","Exclusive Access","Interaction Reminder (Subscribe)",
            "Highlight","Intermission/Intro Animation","Endcards/Credits","Preview/Recap","Hook/Greetings",
            "Tangents/Jokes","Chapter","Music: Non-Music Section"};
    private static final Pattern TIME = Pattern.compile("(?:(\\d{1,4}):)?(?:(\\d{1,2}):)?(\\d{1,7})(?:[.,](\\d{1,3}))?");
    long start = -1, end = -1;
    String category = "sponsor", action = "skip", description = "";

    static String[] actions(String category) {
        switch (category) {
            case "sponsor": case "selfpromo": return new String[]{"skip","mute","full"};
            case "exclusive_access": return new String[]{"full"};
            case "poi_highlight": return new String[]{"poi"};
            case "chapter": return new String[]{"chapter"};
            case "music_offtopic": return new String[]{"skip"};
            case "interaction": case "intro": case "outro": case "preview": case "hook": case "filler":
                return new String[]{"skip","mute"};
            default: return new String[0];
        }
    }

    static String label(String category) {
        for (int i=0;i<CATEGORIES.length;i++) if (CATEGORIES[i].equals(category)) return LABELS[i];
        return category;
    }

    static String actionLabel(String action) {
        switch (action) {
            case "full": return "Whole video label";
            case "poi": return "Point of interest";
            case "mute": return "Mute audio";
            case "chapter": return "Chapter";
            case "skip": return "Skip";
            default: return action;
        }
    }

    static boolean compatible(String category, String action) {
        for (String a : actions(category)) if (a.equals(action)) return true;
        return false;
    }

    static String compactTime(long ms) {
        return ms<0 || ms>=3_600_000 ? time(ms) :
                String.format(Locale.UK,"%d:%02d.%03d",ms/60000,ms/1000%60,ms%1000);
    }

    static String segmentTime(String action,long start,long end) {
        if ("full".equals(action)) return "Full video";
        if ("poi".equals(action) || end<=start) return compactTime(start);
        return compactTime(start)+" – "+compactTime(end);
    }

    static String time(long ms) {
        return ms<0 ? "Not set" : String.format(Locale.UK,"%d:%02d:%02d.%03d",
                ms/3600000,ms/60000%60,ms/1000%60,ms%1000);
    }

    static long parse(String input) {
        if (input==null) return -1;
        Matcher m = TIME.matcher(input.trim());
        if (!m.matches() || (m.group(1)!=null && m.group(3).length()>2)) return -1;
        long major = m.group(1)==null ? 0 : Long.parseLong(m.group(1));
        long middle = m.group(2)==null ? 0 : Long.parseLong(m.group(2));
        long seconds = Long.parseLong(m.group(3));
        long ms = m.group(4)==null ? 0 : Long.parseLong((m.group(4)+"00").substring(0,3));
        if ((m.group(1)!=null && seconds>=60) || middle>=60) return -1;
        return (major*(m.group(2)==null ? 60 : 3600) + middle*60 + seconds)*1000 + ms;
    }

    String previewKey(long duration) {
        return category+"|"+action+"|"+from()+"|"+to()+"|"+duration+"|"+description;
    }

    boolean full() { return action.equals("full"); }
    boolean point() { return action.equals("poi"); }
    long from() { return full() ? 0 : start; }
    long to() { return full() ? 0 : point() ? start : end; }

    boolean matches(String otherCategory,String otherAction,long otherStart,long otherEnd) {
        if (!category.equals(otherCategory) || !action.equals(otherAction)) return false;
        return full() || (start==otherStart && (point() || end==otherEnd));
    }

    String range() {
        return full() ? "Whole video" : point() ? time(start) : time(start)+" – "+time(end);
    }

    String error(long duration) {
        if (duration<=0) return "Wait for the duration to load.";
        if (!compatible(category,action)) return "Choose a compatible category and action.";
        if (full()) return null;
        if (start<0 || start>=duration) return "Choose a start before the end of this video.";
        if (point()) return null;
        if (end<=start || end>duration) return "Set the end after the start and within this video.";
        if ("sponsor".equals(category) && "skip".equals(action) && end-start<1000)
            return "A sponsor skip must last at least one second.";
        if ("chapter".equals(category) && (description.trim().isEmpty() || description.length()>200))
            return "Enter a chapter title of up to 200 characters.";
        return null;
    }

    JSONObject local() throws JSONException {
        return new JSONObject().put("start",start).put("end",end).put("category",category)
                .put("action",action).put("description",description);
    }

    // getLong silently truncates fractional values and coerces numeric strings.
    private static long localTime(JSONObject json,String key) throws JSONException {
        Object value=json.get(key);
        if (!(value instanceof Integer || value instanceof Long) || ((Number)value).longValue() < -1)
            throw new JSONException("Invalid draft timestamp");
        return ((Number)value).longValue();
    }

    static SponsorDraft read(JSONObject json) throws JSONException {
        SponsorDraft draft = new SponsorDraft();
        draft.start=localTime(json,"start");
        draft.end=localTime(json,"end");
        draft.action=json.getString("action");
        draft.category=json.getString("category");
        if (json.has("description") && !(json.get("description") instanceof String))
            throw new JSONException("Invalid chapter title");
        draft.description=json.optString("description","");
        if (!compatible(draft.category,draft.action)) throw new JSONException("Invalid category");
        return draft;
    }

    JSONObject submission(String video, String user, long duration, String agent) throws JSONException {
        if (!video.matches("[A-Za-z0-9_-]{11}") || !user.matches("[a-zA-Z0-9_-]{30,128}") || error(duration)!=null)
            throw new JSONException("Invalid submission");
        JSONObject record = new JSONObject().put("category",category).put("actionType",action)
                .put("segment",new JSONArray().put(from()/1000d).put(to()/1000d))
                .put("description","chapter".equals(action)?description.trim():"");
        return new JSONObject().put("videoID",video).put("userID",user).put("videoDuration",duration/1000d)
                .put("service","YouTube").put("userAgent",agent).put("segments",new JSONArray().put(record));
    }

    // The vote endpoint accepts query parameters only. Strictly limit all fields.
    static String voteQuery(String id, String video, String user, int vote, String category) {
        if (id==null || !id.matches("[A-Za-z0-9_-]{4,128}") || !video.matches("[A-Za-z0-9_-]{11}")
                || !user.matches("[a-zA-Z0-9_-]{30,128}")) throw new IllegalArgumentException();
        if (category!=null ? actions(category).length==0 : vote!=0 && vote!=1 && vote!=20)
            throw new IllegalArgumentException();
        return "?UUID="+id+"&videoID="+video+"&userID="+user+(category==null?"&type="+vote:"&category="+category);
    }
}
