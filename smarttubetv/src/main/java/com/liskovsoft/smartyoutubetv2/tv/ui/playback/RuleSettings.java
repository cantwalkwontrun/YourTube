package com.liskovsoft.smartyoutubetv2.tv.ui.playback;

import android.app.Activity;
import android.widget.*;
import android.text.InputType;
import com.liskovsoft.smartyoutubetv2.common.prefs.*;
import com.liskovsoft.smartyoutubetv2.common.utils.YourTubeDialog;
import com.liskovsoft.smartyoutubetv2.tv.ui.browse.SettingsIcons;
import org.json.*;
import java.util.*;

/** Touch and D-pad share the same ordered rule builder and profile snapshots. */
public final class RuleSettings {
    private static final String[] ACTION={"Skip","Skip with notice","Ask first","Marker only","Mute","Ignore"};
    private static final String[] KEYS={"category","time.duration","time.start","time.end","time.startPercent","time.endPercent",
        "time.durationPercent","video.duration","video.title","channel.name","channel.id","chapter.name","actionType"};
    private static final String[] NAMES={"Category","Segment length (s)","Starts at (s)","Ends at (s)","Starts at (%)","Ends at (%)",
        "Segment length (%)","Video length (s)","Video title","Channel name","Channel ID","Chapter name","Action type"};
    private final Activity host;
    private final Runnable changed;
    private final AppPrefs prefs;
    private final String scope;
    private final SponsorBlockData data;
    private JSONArray rules;
    private JSONObject presets;

    private RuleSettings(Activity activity,Runnable callback){
        host=activity;
        changed=callback;
        prefs=AppPrefs.instance(host);
        scope=prefs.activeScope();
        data=SponsorBlockData.instance(host);
    }
    public static void open(Activity activity,Runnable changed){new RuleSettings(activity,changed).home();}
    private boolean active(){return !host.isFinishing() && !host.isDestroyed() && scope.equals(prefs.activeScope());}
    private void toast(String text){Toast.makeText(host,text,Toast.LENGTH_SHORT).show();}
    private interface Choose {void select(int index) throws JSONException;}
    private interface Input {void accept(String value) throws JSONException;}
    private void choose(String title,String message,String[] labels,Runnable back,Choose pick){
        showChoices(title,message,labels,back,pick,false);
    }
    private void grid(String title,String message,String[] labels,Runnable back,Choose pick){
        showChoices(title,message,labels,back,pick,true);
    }
    private void showChoices(String title,String message,String[] labels,Runnable back,Choose pick,boolean compact){
        if(!active())return;
        new YourTubeDialog.Builder(host).setItemIcon(SettingsIcons::attach).setTitle(title).setMessage(message).setBackAction(back).setCompactChoices(compact)
            .setItems(labels,(dialog,i)->{
                if(!active())return;
                try{pick.select(i);}catch(JSONException e){toast("Could not save. Check the values.");home();}
            }).show();
    }
    private void input(String title,String hint,boolean numeric,boolean json,Runnable back,Input callback){
        EditText field=new EditText(host);
        field.setHint(hint);
        if(numeric)field.setInputType(InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_FLAG_DECIMAL);
        else if(json){field.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_MULTI_LINE|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);field.setMaxLines(5);}
        else field.setSingleLine(true);
        new YourTubeDialog.Builder(host).setTitle(title).setView(field).setBackAction(back)
            .setNegativeButton("Cancel",(d,i)->back.run()).setPositiveButton("Continue",(d,i)->{
                if(!active())return;
                String value=field.getText().toString().trim();
                try{
                    if(value.isEmpty() || value.length()>(json?65536:160))throw new JSONException("Length");
                    callback.accept(value);
                }catch(JSONException|NumberFormatException error){
                    toast(json?"Unsupported rules. Paste a skipRules JSON array without regex.":"Check the value and try again.");
                    back.run();
                }
            }).show();
    }
    private static String describe(JSONObject p){
        if("operator".equals(p.optString("kind")))return "("+describe(p.optJSONObject("left"))+" "+p.optString("operator")+" "+describe(p.optJSONObject("right"))+")";
        String key=p.optString("attribute"),op=p.optString("operator"),value=p.optString("value");
        int i=Arrays.asList(KEYS).indexOf(key);
        if(op.equals("*="))op="contains";
        if(op.equals("!*="))op="excludes";
        return (i<0?key:NAMES[i])+" "+op+" "+(i==0?SponsorDraft.label(value):value);
    }
    private void home(){
        if(!active())return;
        try{
            String raw=prefs.getProfileData(SponsorRules.KEY);
            rules=raw==null || raw.isEmpty()?new JSONArray():SponsorRules.parse(raw);
            String saved=prefs.getProfileData(SponsorRules.PRESETS);
            presets=saved==null || saved.isEmpty()?new JSONObject():new JSONObject(saved);
        }catch(JSONException ex){toast("Invalid saved configuration. Restore a backup.");return;}
        String[] labels=new String[rules.length()+3];
        labels[0]="Add a rule";labels[1]="Named profiles";labels[2]="Import desktop rules";
        for(int i=0;i<rules.length();i++){
            JSONObject rule=rules.optJSONObject(i);
            labels[i+3]=(i+1)+". "+ACTION[rule.optInt("yourTubeAction")]+"  ·  "+describe(rule.optJSONObject("predicate"));
        }
        choose("Advanced skip rules","First matching rule wins. Times use seconds or percentages.",labels,null,i->{
            if(i==0)condition(null,"and");
            else if(i==1)profiles();
            else if(i==2)input("Import desktop rules","Paste only the skipRules JSON array",false,true,this::home,value->{
                JSONArray imported=SponsorRules.parse(value);
                choose("Import "+imported.length()+" rules?","Existing rules will be replaced.",new String[]{"Replace rules","Cancel"},this::home,j->{
                    if(j==0)save(imported);else home();
                });
            });
            else modify(i-3);
        });
    }
    private void save(JSONArray items) throws JSONException{
        if(!active())return;
        if(prefs.setProfileData(SponsorRules.KEY,SponsorRules.parse(items.toString()).toString()))changed.run();
        else toast("Could not save rules");
        home();
    }
    private void modify(int index){
        JSONObject rule=rules.optJSONObject(index),p=rule.optJSONObject("predicate");
        choose("Rule "+(index+1),describe(p),new String[]{"Change action or add condition","Move to top","Delete rule"},this::home,i->{
            if(i==0){rules.remove(index);review(p,index);return;}
            rules.remove(index);
            if(i==1){JSONArray sorted=new JSONArray().put(rule);for(int k=0;k<rules.length();k++)sorted.put(rules.get(k));save(sorted);}
            else choose("Delete rule?",describe(p),new String[]{"Delete","Cancel"},this::home,j->{if(j==0)save(rules);else home();});
        });
    }
    private void condition(JSONObject prior,String join){
        int position=rules.length();
        condition(prior,join,position);
    }
    private void condition(JSONObject prior,String join,int position){
        Runnable back=()->{if(prior==null)home();else review(prior,position);};
        grid("Choose condition",null,NAMES,back,i->{
            String key=KEYS[i];
            boolean number=SponsorRules.numeric(key);
            Runnable retry=()->condition(prior,join,position);
            String[] ops=number?new String[]{">",">=","<","<=","==","!="}:new String[]{"==","!=","*=","!*="};
            String[] names=number?new String[]{"Greater than","At least","Less than","At most","Equals","Does not equal"}:
                new String[]{"Equals","Does not equal","Contains","Does not contain"};
            grid(NAMES[i],null,(i==0 || i==12)?Arrays.copyOf(names,2):names,retry,j->{
                Input value=v->{
                    JSONObject check=new JSONObject().put("kind","check").put("attribute",key).put("operator",ops[j]);
                    if(number)check.put("value",Double.parseDouble(v));else check.put("value",v);
                    review(prior==null?check:new JSONObject().put("kind","operator").put("operator",join).put("left",prior).put("right",check),position);
                };
                if(i==0){
                    List<String> cats=new ArrayList<>(data.getAllCategories());cats.remove("poi_highlight");cats.add("chapter");
                    String[] labels=new String[cats.size()];for(int k=0;k<labels.length;k++)labels[k]=SponsorDraft.label(cats.get(k));
                    grid("Category",null,labels,retry,k->value.accept(cats.get(k)));
                }else if(i==12){
                    String[] types={"skip","mute","chapter"};grid("Action type",null,types,retry,k->value.accept(types[k]));
                }else input(NAMES[i],names[j],number,false,retry,value);
            });
        });
    }
    private void review(JSONObject p,int position){
        String[] choices=Arrays.copyOf(ACTION,ACTION.length+2);
        choices[ACTION.length]="Add condition · AND";choices[ACTION.length+1]="Add condition · OR";
        grid("Choose action to save",describe(p),choices,this::home,i->{
            if(i>=ACTION.length){condition(p,i==ACTION.length?"and":"or",position);return;}
            JSONObject rule=new JSONObject().put("predicate",p).put("yourTubeAction",i);
            JSONArray next=new JSONArray();
            for(int k=0;k<=rules.length();k++){
                if(k==position)next.put(rule);
                if(k<rules.length())next.put(rules.get(k));
            }
            save(next);
        });
    }
    private void profiles(){
        if(!active())return;
        List<String> names=new ArrayList<>();
        for(Iterator<String> it=presets.keys();it.hasNext();)names.add(it.next());
        Collections.sort(names);names.add(0,"Save current settings as…");
        choose("Named profiles","Stores category actions, markers, skip once, minimum length and advanced rules. Channel overrides stay separate.",
            names.toArray(new String[0]),this::home,i->{
                if(i==0){
                    input("Save profile","Unique name (up to 40 characters)",false,false,this::profiles,name->{
                        if(name.length()>40 || presets.has(name) || presets.length()>=20){toast("Use a unique short name. Up to 20 profiles.");profiles();return;}
                        JSONObject snapshot=new JSONObject().put("highlight",new SponsorOptions(host).highlight(data)).put("once",data.isDontSkipSegmentAgainEnabled()).put("min",data.getIgnoredDurationMs()).put("rules",rules);
                        for(String key:data.getAllCategories())snapshot.put(key,new JSONArray().put(data.getAction(key)).put(data.isColorMarkerEnabled(key)));
                        presets.put(name,snapshot);storeProfiles();
                    });
                }else{
                    String name=names.get(i);
                    choose(name,"Applying replaces the current skip settings.",new String[]{"Apply profile","Delete profile"},this::profiles,j->{
                        if(j==0)apply(presets.getJSONObject(name));
                        else choose("Delete profile?",name,new String[]{"Delete","Cancel"},this::profiles,k->{
                            if(k==0){presets.remove(name);storeProfiles();}else profiles();
                        });
                    });
                }
            });
    }
    private void storeProfiles(){
        if(!prefs.setProfileData(SponsorRules.PRESETS,presets.toString()))toast("Could not save profiles");
        home();
    }
    private void apply(JSONObject snapshot)throws JSONException{
        JSONArray next=SponsorRules.parse(snapshot.getJSONArray("rules").toString());
        long min=snapshot.getLong("min");
        boolean once=snapshot.getBoolean("once");
        if(min<0 || min>20000)throw new JSONException("Minimum");
        for(String key:data.getAllCategories()){
            if(!snapshot.has(key))continue;
            JSONArray row=snapshot.getJSONArray(key);
            if(row.getInt(0)<0 || row.getInt(0)>4)throw new JSONException("Action");
            row.getBoolean(1);
        }
        if(!prefs.setProfileData(SponsorRules.KEY,next.toString())){toast("Could not apply profile");home();return;}
        data.setIgnoredDurationMs(min);
        data.setDontSkipSegmentAgainEnabled(once);
        for(String key:data.getAllCategories()){
            if(!snapshot.has(key))continue;
            JSONArray row=snapshot.getJSONArray(key);
            data.setAction(key,row.getInt(0));
            if(row.getBoolean(1))data.enableColorMarker(key);else data.disableColorMarker(key);
        }
        if(snapshot.has("highlight"))new SponsorOptions(host).highlight(snapshot.optInt("highlight",-1),data);
        changed.run();home();
    }
}
