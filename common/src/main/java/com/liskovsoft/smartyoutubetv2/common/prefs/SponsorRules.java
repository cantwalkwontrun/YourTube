package com.liskovsoft.smartyoutubetv2.common.prefs;

import android.content.Context;
import com.liskovsoft.mediaserviceinterfaces.data.SponsorSegment;
import org.json.*;
import java.util.*;
import static com.liskovsoft.smartyoutubetv2.common.prefs.SponsorBlockData.*;

/** Ordered, data-only SponsorBlock predicates. Never evaluate imported expressions or regex. */
public final class SponsorRules {
    public static final String KEY="yourtube_sponsor_rules_v1", PRESETS="yourtube_sponsor_presets_v1";
    private final JSONArray rules;
    private final boolean channel;
    private final boolean title, author;
    private static boolean uses(JSONArray rows, String key) {
        for(int i=0;i<rows.length();i++)
            if(uses(rows.optJSONObject(i).optJSONObject("predicate"),key)) return true;
        return false;
    }
    private static boolean uses(JSONObject p,String key) {
        return p!=null && (key.equals(p.optString("attribute")) || uses(p.optJSONObject("left"),key) ||
                uses(p.optJSONObject("right"),key));
    }
    public boolean needsTitle(){return title;}
    public boolean needsAuthor(){return author;}
    public SponsorRules(Context context) {
        String data=AppPrefs.instance(context).getProfileData(KEY);
        JSONArray loaded;
        try { loaded=data==null?new JSONArray():parse(data); }
        catch(JSONException e){ loaded=new JSONArray(); }
        rules=loaded;
        title=uses(rules,"video.title"); author=uses(rules,"channel.name");
        channel=uses(rules,"channel.id");
    }
    SponsorRules(String data) throws JSONException {
        rules=parse(data);
        title=uses(rules,"video.title"); author=uses(rules,"channel.name");
        channel=uses(rules,"channel.id");
    }
    public boolean needsChannel(){return channel;}
    public static boolean numeric(String key){return key.startsWith("time.") || key.equals("video.duration");}
    public static JSONArray parse(String data) throws JSONException {
        if(data==null || data.length()>65536)throw new JSONException("Maximum size is 64 KB");
        // Bound nesting before Android's recursive JSON parser touches pasted text.
        int depth=0; boolean quoted=false;
        for(int i=0;i<data.length();i++){
            char c=data.charAt(i);
            if(quoted && c==92){i++;continue;}
            if(c=='"')quoted=!quoted;
            else if(!quoted && (c=='{' || c=='[') && ++depth>20)throw new JSONException("Too many nested conditions");
            else if(!quoted && (c=='}' || c==']'))depth--;
            else if(!quoted && (c==39 || c=='/' || c=='#'))throw new JSONException("Use standard JSON");
        }
        JSONTokener parser=new JSONTokener(data);
        Object input=parser.nextValue();
        if(parser.nextClean()!=0)throw new JSONException("Unexpected content after rules");
        if(input instanceof JSONObject) input=((JSONObject)input).getJSONArray("skipRules");
        if(!(input instanceof JSONArray)) throw new JSONException("Paste a skipRules array");
        JSONArray original=(JSONArray)input, result=new JSONArray();
        if(original.length()>64)throw new JSONException("Up to 64 rules");
        for(int i=0;i<original.length();i++){
            JSONObject row=original.getJSONObject(i);
            int action;
            if(row.has("skipOption")){
                double option=row.getDouble("skipOption");
                if(option<-1 || option>2 || option!=(int)option)throw new JSONException("Unknown skip option");
                action=new int[]{SponsorProfiles.IGNORE,ACTION_DO_NOTHING,ACTION_SHOW_DIALOG,ACTION_SKIP_ONLY}[(int)option+1];
            }else{
                action=row.getInt("yourTubeAction");
                if(action<0 || action>SponsorProfiles.IGNORE || row.getDouble("yourTubeAction")!=action)throw new JSONException("Invalid action");
            }
            result.put(new JSONObject().put("predicate",validate(row.getJSONObject("predicate"),0)).put("yourTubeAction",action));
        }
        return result;
    }
    private static JSONObject validate(JSONObject p,int depth) throws JSONException {
        String op=p.getString("operator");
        if(depth>8)throw new JSONException("Too many conditions");
        if("operator".equals(p.getString("kind")) && ("and".equals(op)||"or".equals(op))){
            return new JSONObject().put("kind","operator").put("operator",op)
                .put("left",validate(p.getJSONObject("left"),depth+1)).put("right",validate(p.getJSONObject("right"),depth+1));
        }
        String key=p.getString("attribute");
        if(!"check".equals(p.getString("kind")) || !Arrays.asList("category","actionType","time.start","time.end","time.duration",
            "time.startPercent","time.endPercent","time.durationPercent","chapter.name","chapter.source",
            "channel.id","channel.name","video.duration","video.title").contains(key))throw new JSONException("Unknown condition");
        Object value=p.get("value");
        if(numeric(key)){
            if(!(value instanceof Number) || !(p.getDouble("value")>=0 && p.getDouble("value")<=1e9) ||
                !Arrays.asList("==","!=",">","<",">=","<=").contains(op))throw new JSONException("Invalid time comparison");
        }else if(!(value instanceof String) || value.toString().trim().isEmpty() || value.toString().length()>160 ||
            !Arrays.asList("==","!=","*=","!*=").contains(op))throw new JSONException("Use equals or contains with 1–160 characters");
        return new JSONObject().put("kind","check").put("attribute",key).put("operator",op).put("value",value);
    }
    public int evaluate(SponsorSegment s,String id,String author,String title,long length,int fallback){
        if(fallback==SponsorProfiles.IGNORE || rules.length()==0 || s.getEndMs()<=s.getStartMs())return fallback;
        boolean chapter="chapter".equals(s.getAction());
        if(!chapter && !SponsorProfiles.seekable(s))return fallback;
        for(int i=0;i<rules.length();i++){
            JSONObject row=rules.optJSONObject(i);
            int match=match(row.optJSONObject("predicate"),s,id,author,title,length);
            if(match==0 || chapter && match!=2)continue;
            int action=row.optInt("yourTubeAction",fallback);
            if(SponsorSegment.ACTION_MUTE.equals(s.getAction()) && (action==ACTION_SKIP_ONLY || action==ACTION_SKIP_WITH_TOAST))return SponsorProfiles.MUTE;
            return action;
        }
        return fallback;
    }
    // 2 means an explicit chapter condition matched. Generic rules must never skip whole chapters.
    private static int match(JSONObject p,SponsorSegment s,String id,String author,String title,long length){
        String op=p.optString("operator");
        if("operator".equals(p.optString("kind"))){
            int a=match(p.optJSONObject("left"),s,id,author,title,length);
            int b=match(p.optJSONObject("right"),s,id,author,title,length);
            return "and".equals(op) && (a==0 || b==0)?0:Math.max(a,b);
        }
        String k=p.optString("attribute"), actual=null;
        long ms=0;
        switch(k){
            case "time.start":case "time.startPercent":ms=s.getStartMs();break;
            case "time.end":case "time.endPercent":ms=s.getEndMs();break;
            case "time.duration":case "time.durationPercent":ms=s.getEndMs()-s.getStartMs();break;
            case "video.duration":if(length<=0)return 0;ms=length;break;
            case "category":actual=s.getCategory();break;
            case "actionType":actual=s.getAction();break;
            case "chapter.name":if(!"chapter".equals(s.getAction()))return 0;actual=s.getDescription();break;
            case "chapter.source":if(!"chapter".equals(s.getAction()))return 0;actual="server";break;
            case "channel.id":actual=id;break;
            case "channel.name":actual=author;break;
            case "video.title":actual=title;break;
            default:return 0;
        }
        if(numeric(k)){
            if(k.endsWith("Percent") && length<=0)return 0;
            double n=k.endsWith("Percent")?100.0*ms/length:ms/1000.0,v=p.optDouble("value");
            switch(op){
                case ">":return n>v?1:0;
                case "<":return n<v?1:0;
                case ">=":return n>=v?1:0;
                case "<=":return n<=v?1:0;
                case "==":return n==v?1:0;
                default:return n!=v?1:0;
            }
        }
        if(actual==null || actual.isEmpty())return 0;
        String v=p.optString("value");
        boolean yes=op.contains("*")?actual.toLowerCase(Locale.ROOT).contains(v.toLowerCase(Locale.ROOT)):actual.equals(v);
        if(yes==op.startsWith("!"))return 0;
        return k.startsWith("chapter.") || ("chapter".equals(v) && "==".equals(op) && ("category".equals(k)||"actionType".equals(k)))?2:1;
    }
}
