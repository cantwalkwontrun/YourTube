package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import com.liskovsoft.mediaserviceinterfaces.data.ChapterItem;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.SeekBarSegment;
import java.lang.ref.WeakReference;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Optional current-video data. Chapters and SponsorBlock can arrive after the queue. */
final class NearbyTimeline {
    // A 256 KiB control frame can already contain 240 KiB of synchronized filters.
    private static final int MAX_BYTES=10*1024, MAX_ROWS=1024, MAX_TITLE=160;
    private static final NearbyTimeline EMPTY=new NearbyTimeline(Collections.emptyList(),Collections.emptyList());
    private static final Map<JSONObject,NearbyTimeline> decoded=new WeakHashMap<>();
    final List<SeekBarSegment> marks;
    final List<ChapterItem> chapters;

    private NearbyTimeline(List<SeekBarSegment> marks,List<ChapterItem> chapters){
        this.marks=Collections.unmodifiableList(marks);
        this.chapters=Collections.unmodifiableList(chapters);
    }

    static long known(JSONObject state){
        return state.optJSONObject("timeline")==null?-1:state.optLong("timelineRev",-1);
    }

    // Share the same payload across status polls. Missing data on any other occurrence
    // clears the phone's timeline and asks for a fresh copy on its next request.
    static void accept(JSONObject previous,JSONObject reply) throws JSONException {
        long revision=reply.optLong("timelineRev",-1);
        if(revision>=0 && !reply.has("timeline") && revision==known(previous) &&
                NearbyQueue.sameOccurrence(previous,reply))
            reply.put("timeline",previous.getJSONObject("timeline"));
    }

    static final class Sender {
        private long revision,markRevision,order;
        private int position;
        private String videoId;
        private WeakReference<List<ChapterItem>> source=new WeakReference<>(null);

        void append(JSONObject request,JSONObject reply,long marksVersion,List<SeekBarSegment> marks,
                    List<ChapterItem> chapters) throws JSONException {
            if(!request.has("knownTimeline") || marks.isEmpty() && chapters.isEmpty())return;
            JSONObject current=reply.optJSONObject("current");
            if(current==null || current.optString("id").isEmpty())return;
            String id=current.optString("id");
            int at=reply.optInt("queuePosition");
            long queueRevision=reply.optLong("revision");
            if(!id.equals(videoId) || at!=position || queueRevision!=order ||
                    marksVersion!=markRevision || chapters!=source.get()){
                videoId=id;
                position=at;
                order=queueRevision;
                markRevision=marksVersion;
                source=new WeakReference<>(chapters);
                revision++;
            }
            reply.put("timelineRev",revision);
            if(request.optLong("knownTimeline",-1)!=revision ||
                    !reply.optString("receiver").equals(request.optString("receiver")))
                reply.put("timeline",encode(marks,chapters));
        }
    }

    private static String title(String value){
        if(value==null)return "";
        if(value.length()<=MAX_TITLE)return value;
        return value.substring(0,Character.isHighSurrogate(value.charAt(MAX_TITLE-1))?MAX_TITLE-1:MAX_TITLE);
    }

    private static JSONObject encode(List<SeekBarSegment> marks,List<ChapterItem> chapters) throws JSONException {
        JSONArray segments=new JSONArray(),entries=new JSONArray();
        JSONObject payload=new JSONObject().put("marks",segments).put("chapters",entries);
        int available=MAX_BYTES-payload.toString().getBytes(StandardCharsets.UTF_8).length;
        // Reserve a comma for each row. Count JSON escaping and UTF-8, including multibyte titles.
        for(SeekBarSegment mark:marks){
            if(mark==null || !(mark.startProgress>=0 && mark.startProgress<=1))continue;
            float end=mark.endProgress>mark.startProgress?Math.min(1f,mark.endProgress):mark.startProgress;
            JSONArray row=new JSONArray().put(Float.valueOf(mark.startProgress)).put(Float.valueOf(end)).put(mark.color);
            int cost=1+row.toString().getBytes(StandardCharsets.UTF_8).length;
            if(cost>available || segments.length()>=MAX_ROWS)break;
            available-=cost;
            segments.put(row);
        }
        for(ChapterItem chapter:chapters){
            if(chapter==null || chapter.getStartTimeMs()<0)continue;
            JSONArray row=new JSONArray().put(chapter.getStartTimeMs()).put(title(chapter.getTitle()));
            int cost=1+row.toString().getBytes(StandardCharsets.UTF_8).length;
            if(cost>available || entries.length()>=MAX_ROWS)break;
            available-=cost;
            entries.put(row);
        }
        return payload;
    }

    static synchronized NearbyTimeline from(JSONObject state){
        if(state==null || known(state)<0)return EMPTY;
        JSONObject payload=state.optJSONObject("timeline");
        NearbyTimeline cached=decoded.get(payload);
        if(cached!=null)return cached;
        List<SeekBarSegment> marks=new ArrayList<>();
        List<ChapterItem> chapters=new ArrayList<>();
        JSONArray segments=payload.optJSONArray("marks"),entries=payload.optJSONArray("chapters");
        if(segments!=null)for(int i=0;i<Math.min(MAX_ROWS,segments.length());i++){
            JSONArray row=segments.optJSONArray(i);
            if(row==null || !(row.opt(2) instanceof Number))continue;
            double start=row.optDouble(0,-1),end=row.optDouble(1,-1);
            if(!(start>=0 && end>=start && end<=1))continue;
            SeekBarSegment mark=new SeekBarSegment();
            mark.startProgress=(float)start;
            mark.endProgress=(float)end;
            mark.color=row.optInt(2);
            marks.add(mark);
        }
        long last=-1;
        if(entries!=null)for(int i=0;i<Math.min(MAX_ROWS,entries.length());i++){
            JSONArray row=entries.optJSONArray(i);
            if(row==null || !(row.opt(1) instanceof String))continue;
            long at=row.optLong(0,-1);
            if(at<=last)continue;
            last=at;
            String text=title(row.optString(1));
            chapters.add(new ChapterItem(){
                @Override public String getTitle(){return text;}
                @Override public long getStartTimeMs(){return at;}
                @Override public String getCardImageUrl(){return null;}
            });
        }
        NearbyTimeline result=new NearbyTimeline(marks,chapters);
        decoded.put(payload,result);
        return result;
    }
}
