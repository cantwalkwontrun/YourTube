$ErrorActionPreference="Stop"
Set-Location $PSScriptRoot
$b='smarttubetv/src/main/java/com/liskovsoft/smartyoutubetv2/tv/ui/browse'
$l='common/src/main/java/com/liskovsoft/smartyoutubetv2/common/app/models/data/Playlist.java'
$test=$b.Replace('/main/','/test/');$cp=(Get-ChildItem "$HOME/.gradle/caches/modules-2/files-2.1/junit/junit/4.13.2/*/*.jar","$HOME/.gradle/caches/modules-2/files-2.1/org.hamcrest/hamcrest-core/*/*/*.jar").FullName -join ';';$out=New-Item -ItemType Directory -Force smarttubetv/build/feed-tests; javac -encoding UTF-8 -cp "$cp" -d $out "$b/FeedFilter.java" "$test/FeedFilterTest.java"; if($LASTEXITCODE -eq 0){java -cp "$out;$cp" org.junit.runner.JUnitCore com.liskovsoft.smartyoutubetv2.tv.ui.browse.FeedFilterTest}
if($LASTEXITCODE){throw "Feed tests failed"}
$out=New-Item -ItemType Directory -Force smarttubetv/build/suite-check
$cp=(Get-ChildItem "$HOME/.gradle/caches/modules-2/files-2.1/org.json/json/*/*/*.jar" |Select-Object -First 1).FullName
@"
package com.liskovsoft.smartyoutubetv2.common.app.models.data;
public class Video {
 public String videoId, playlistId, remotePlaylistId, playlistParams;
 public int playlistIndex=-1;
 public boolean fromQueue, playDownload, insertedDownload;
 public String downloadOwner;
 public java.util.List<?> offlineSegments;
 public static Video from(Video v){
  Video copy=new Video(v.videoId);copy.playlistId=v.playlistId;copy.playlistIndex=v.playlistIndex;
  copy.remotePlaylistId=v.remotePlaylistId;copy.playlistParams=v.playlistParams;copy.fromQueue=v.fromQueue;
  copy.insertedDownload=v.insertedDownload;copy.playDownload=v.playDownload;copy.downloadOwner=v.downloadOwner;copy.offlineSegments=v.offlineSegments;
  return copy;
 }
 public static Video from(String id){return new Video(id);}
 // Real Video equality compares hashes and mix status. These fixtures are all non-mix IDs.
 @Override public int hashCode(){return videoId.hashCode();}
 @Override public boolean equals(Object other){return other instanceof Video && hashCode()==other.hashCode();}
 Object nextMediaItem,shuffleMediaItem;
 public Video(String id){videoId=id;}
 public static boolean isEmpty(Video v){return v==null||v.videoId==null;}
 void sync(Video v){}
}
"@ | Set-Content "$out/Video.java"
'package com.liskovsoft.smartyoutubetv2.common.utils; public class Utils {public static boolean isEnoughRam(){return !Boolean.getBoolean("lowRam");}}'|Set-Content "$out/Utils.java"
$projection=$l.Replace('data/Playlist.java','playback/controllers/CastQueueProjection.java')
@"
package com.liskovsoft.smartyoutubetv2.common.app.models.playback.controllers;
import java.util.*;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.*;
import com.liskovsoft.youtubeapi.lounge.SenderQueue;
public class QueueCheck {
 private static void exerciseSender(){
  Random random=new Random(81083);
  SenderQueue sender=new SenderQueue();
  Playlist p=Playlist.instance();
  int steps=0;
  for(int trial=0;trial<120;trial++){
   String[] ids=new String[20+random.nextInt(160)];
   for(int i=0;i<ids.length;i++)ids[i]=new String[]{"Aa","BB","c","d"}[random.nextInt(4)];
   sender.replace(ids,0);
   Video current=Video.from(ids[0]);current.playlistIndex=0;current.remotePlaylistId="list";
   p.clear();p.setCurrent(current);
   for(int i=0;i<ids.length;i++){
    assert p.getCurrent()==current && current.playlistIndex==i && current.videoId.equals(ids[i]);
    String[] tail=sender.from(current.videoId,current.playlistIndex);
    assert tail.length==ids.length-i;
    List<Video> metadata=Arrays.asList(Video.from("BB"),Video.from("Aa"),Video.from("Aa"));
    List<Video> next=CastQueueProjection.project(current,tail,metadata,p.getAllAfterCurrent());
    p.replaceUpcoming(current,next);
    Set<Video> entries=Collections.newSetFromMap(new IdentityHashMap<>());
    entries.add(current);
    for(int j=0;j<next.size();j++){
     Video v=next.get(j);
     assert entries.add(v) && v.videoId.equals(ids[i+j+1]) && v.playlistIndex==i+j+1;
    }
    assert p.hasNext()==(i+1<ids.length);
    if(p.hasNext()){current=p.getNext();p.setCurrent(current);}
    steps++;
   }
  }
  System.out.println(steps+" sender transitions with repeats and hash collisions passed.");
 }
 private static void exerciseModel(){
  Random random=new Random(1786);
  Playlist p=Playlist.instance();p.clear();
  Video current=Video.from("start");
  p.setCurrent(current);
  ArrayList<Video> next=new ArrayList<>();
  for(int n=0;n<50000;n++) {
   int command=random.nextInt(8);
   int i=next.size()==0?-1:random.nextInt(next.size());
   if(command<4 || i<0){
    String id="id"+random.nextInt(100);Video v=Video.from(id);
    boolean ok=p.schedule(v,command<2);
    assert ok==!id.equals(current.videoId);
    if(ok) {next.removeIf(q->id.equals(q.videoId)); next.add(command<2?0:next.size(),v);}
   } else if(command==4) {
    current=next.remove(0);p.setCurrent(p.getNext());
   } else if(command==5){
    Video v=next.remove(i);assert p.editUpcoming(v,0);
    if(random.nextBoolean()) {assert p.restoreUpcoming(current,v,i);next.add(i,v);}
   } else {
    int delta=command==6?1:-1;
    boolean valid=i+delta>=0 && i+delta<next.size();
    assert valid==p.editUpcoming(next.get(i),delta);
    if(valid) Collections.swap(next,i,i+delta);
   }
   assert p.getCurrent()==current;
   List<Video> observed=p.getAllAfterCurrent();
   if(next.isEmpty())assert observed==null;
   else {assert observed.size()==next.size();for(int j=0;j<next.size();j++)assert next.get(j)==observed.get(j);}
  }
  System.out.println("50,000 model-based operations passed. Low RAM="+Boolean.getBoolean("lowRam"));
 }
 public static void main(String[] args){
  Playlist p=Playlist.instance();
  Video a=Video.from("a"),b=Video.from("b"),c=Video.from("c");
  for(Video again:new Video[]{a,Video.from("a")}) {
   p.clear();p.setCurrent(a);p.setCurrent(b);
   p.schedule(again,false);p.schedule(c,false);
   assert p.getNext()==again;
   p.setCurrent(p.getNext());assert p.getNext()==c;
   p.selectPrevious(p.getPrevious());assert p.getCurrent()==b;
   p.selectPrevious(p.getPrevious());assert p.getNext()==b;
  }
  p.clear();p.setCurrent(a);p.schedule(b,false);p.schedule(c,false);
  long revision=p.revision();List<Video> old=p.getAllAfterCurrent();
  assert p.removeUpcoming(Video.from("b"));assert old.size()==2;
  assert p.revision()>revision && p.getNext()==c;
  assert !p.removeUpcoming(a) && !p.editUpcoming(c,Integer.MAX_VALUE);
  assert p.restoreUpcoming(a,b,0);assert p.getNext()==b;
  assert !p.restoreUpcoming(a,b,0);
  Video otherB=Video.from("b");
  p.replaceUpcoming(a,Arrays.asList(b,c,otherB));
  assert p.upcomingIndex(otherB)==2 && p.editUpcoming(otherB,0);
  assert p.restoreUpcoming(a,otherB,2) && p.upcomingIndex(otherB)==2 && p.upcomingIndex(b)==0;
  try {old.clear();throw new AssertionError();} catch(UnsupportedOperationException ok){}
  p.clear();p.setCurrent(a);
  for(int i=0;i<340;i++) assert p.schedule(Video.from("n"+i),false);
  p.add(Video.from("more"));assert p.getCurrent()==a;
  assert p.schedule(c,true);assert p.getNext()==c;
  while(p.hasNext())p.setCurrent(p.getNext());
  assert p.getCurrent().videoId.equals("more");
  assert p.getAll().size()==(Boolean.getBoolean("lowRam")?50:300);
  a.remotePlaylistId="list";a.playlistIndex=3;
  Video prior=Video.from("a");prior.playlistIndex=0;
  Video now=Video.from("a");now.playlistIndex=3;
  List<Video> row=Arrays.asList(prior,b,now,c);
  assert CastQueueProjection.position(a,row)==2;
  List<Video> upcoming=CastQueueProjection.project(a,new String[]{"a","c","d","b","c"},row,null);
  assert upcoming.get(0)==c && upcoming.get(1).videoId.equals("d") && upcoming.get(2)==b;
  assert upcoming.get(3)!=c && upcoming.get(3).playlistIndex==7;
  assert upcoming.get(1).remotePlaylistId.equals("list");
  p.replaceUpcoming(a,upcoming);assert p.getCurrent()==a && p.getNext()==c;
  p.replaceUpcoming(a,Collections.emptyList());assert !p.hasNext();
  exerciseModel();
  exerciseSender();
  System.out.println("Queue recurrence, snapshots, large tails, sender order passed. Low RAM = "+Boolean.getBoolean("lowRam"));
 }
}
"@|Set-Content "$out/QueueCheck.java"
$sender='MediaServiceCore/youtubeapi/src/main/java/com/liskovsoft/youtubeapi/lounge/SenderQueue.java'
javac -d $out $l $projection $sender "$out/QueueCheck.java" "$out/Utils.java" "$out/Video.java"
if($LASTEXITCODE){throw "Queue test compilation failed"}
foreach ($ram in @('true','false')) {
 java -ea "-DlowRam=$ram" -cp $out com.liskovsoft.smartyoutubetv2.common.app.models.playback.controllers.QueueCheck
 if($LASTEXITCODE){throw "Queue test failed"}
}
$data=Get-Content "$b/SuiteFiles.java" -Raw
$codec=$data.Substring($data.IndexOf('private static final String NATIVE'),$data.IndexOf('private void export')-$data.IndexOf('private static final String NATIVE'))
@"
package com.liskovsoft.smartyoutubetv2.tv.ui.browse;
import java.util.*; import org.json.*; import com.liskovsoft.smartyoutubetv2.common.app.models.data.*;
public class Check {
 static final String FORMAT="youtube-master-suite-channel-filters";
 $codec
 public static void main(String[] args)throws Exception{
 Playlist p=Playlist.instance();
 Video a=new Video("a"), b=new Video("b"), c=new Video("c"), d=new Video("d");
 p.setCurrent(a);assert p.schedule(b,false);assert p.schedule(c,true);assert p.getNext()==c;
 assert p.schedule(new Video("b"),true);assert p.getAll().size()==3;assert !p.schedule(a,true);
 assert p.editUpcoming(c,-1);assert p.getNext()==c;assert !p.editUpcoming(c,-1);assert p.editUpcoming(c,1);
 assert p.editUpcoming(c,0);assert !p.editUpcoming(a,0);assert p.getCurrent()==a;assert p.getNext().videoId.equals("b");
 assert p.restoreUpcoming(a,c,1);assert !p.restoreUpcoming(a,c,1);assert !p.restoreUpcoming(c,d,0);assert p.getCurrent()==a;
 p.clear(); p.schedule(d,true); assert p.getAllAfterCurrent().size()==1;assert p.editUpcoming(d,0);
 System.out.println("Playlist checks passed (fixture videos)");
 String id="UCabcdefghijklmnopqrstuv"; JSONObject rules=new JSONObject();
 for(int h:new int[]{-1,24,168,720,8760,8760000}){
 rules.put(id,new JSONObject().put("age",h).put("name","Example").put("enabled",false));
 JSONObject data=encode(rules);
 JSONObject result=decode(data,new JSONObject()).getJSONObject(id);
 assert result.getInt("age")==h;assert !result.getBoolean("enabled");
 JSONArray r=data.getJSONArray("channelFilters");r.put(r.getJSONObject(0));
 try{decode(data,new JSONObject());throw new AssertionError();}catch(JSONException ok){}
 }
 for(int h:new int[]{720,8760}){
   JSONObject local=new JSONObject().put(id,new JSONObject().put("age",h).put("name","Fixed days"));
   JSONObject item=encode(local).getJSONArray("channelFilters").getJSONObject(0);
   assert item.getString("unit").equals("days") && item.getInt("maxAge")==h/24;
 }
 for(String unit:new String[]{"days","weeks","months","years"}){
   int factor=unit.equals("days")?24:unit.equals("weeks")?168:unit.equals("months")?720:8760;
   for(int amount:new int[]{1,7,30,365,1000}) for(boolean blocked:new boolean[]{false,true}){
     JSONObject item=new JSONObject().put("channelId",id).put("name","Example").put("enabled",false)
       .put("blocked",blocked).put("maxAge",amount).put("unit",unit);
     JSONObject data=new JSONObject().put("format",FORMAT).put("language","en-GB").put("version",1)
       .put("channelFilters",new JSONArray().put(item));
     JSONObject local=decode(data,new JSONObject());
     JSONObject entry=local.getJSONObject(id);
     assert entry.getInt(blocked?"blockedAge":"age")==factor*amount;
     assert entry.getString("sourceUnit").equals(unit);
     JSONObject round=encode(local).getJSONArray("channelFilters").getJSONObject(0);
     assert round.getInt("maxAge")==amount && unit.equals(round.getString("unit"));
     assert round.getBoolean("blocked")==blocked && !round.getBoolean("enabled");
     for(int invalid:new int[]{factor==24?24*1001:24,factor*1001}){
       entry.put(blocked?"blockedAge":"age",invalid);
       try{encode(local);throw new AssertionError("Invalid unit scale accepted");}catch(JSONException ok){}
     }
   }
 }
 assert unitCount(24,"bogus")==-1 && unitCount(24,null)==-1 && unitCount(0,"days")==-1;
 assert !suiteName(String.valueOf((char)0xd83d));
 assert suiteName(new String(Character.toChars(0x1f499)));
 System.out.println("Channel round trip, fixed days, source units and duplicate rejection passed");
 }}
"@|Set-Content "$out/Check.java"
@"
package com.liskovsoft.smartyoutubetv2.tv.ui.browse;
import java.util.*; import org.json.*;
class SuiteFiles {
 static final String FORMAT="youtube-master-suite-channel-filters";
 $codec
}
"@ | Set-Content "$out/SuiteFiles.java" -Encoding Ascii
javac -encoding UTF-8 -cp "$cp" -d "$out" $l "$out/Check.java" "$out/Utils.java" "$out/Video.java" "$out/SuiteFiles.java" "$b/SettingsSearch.java" "$b/FeedFilter.java" "$b/HomeFilters.java" "$b/SettingsSchema.java" "$test/SettingsChecks.java"
if($LASTEXITCODE){throw "Settings checks failed to compile"}
java -ea -cp "$out;$cp" com.liskovsoft.smartyoutubetv2.tv.ui.browse.Check
if($LASTEXITCODE){throw "Suite tests failed"}
java -ea -cp "$out;$cp" com.liskovsoft.smartyoutubetv2.tv.ui.browse.SettingsChecks
if($LASTEXITCODE){throw "Settings checks failed"}
