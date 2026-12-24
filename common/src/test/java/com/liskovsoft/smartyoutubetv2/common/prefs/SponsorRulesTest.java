package com.liskovsoft.smartyoutubetv2.common.prefs;

import com.liskovsoft.mediaserviceinterfaces.data.SponsorSegment;
import org.json.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28,manifest=Config.NONE)
public class SponsorRulesTest {
    private SponsorSegment segment(String action){
        return new SponsorSegment(){
            public long getStartMs(){return 90000;}
            public long getEndMs(){return 100000;}
            public String getCategory(){return "chapter".equals(action)?"chapter":"sponsor";}
            public String getAction(){return action;}
            public String getDescription(){return "Ad Break";}
        };
    }
    private JSONObject check(String key,String op,Object value)throws Exception{
        return new JSONObject().put("kind","check").put("attribute",key).put("operator",op).put("value",value);
    }
    private JSONObject rule(JSONObject condition,int option)throws Exception{
        return new JSONObject().put("predicate",condition).put("skipOption",option);
    }
    @Test public void metadataDependenciesAndClassificationDoNotEnableOrdinaryCategories() throws Exception {
        SponsorRules rules=new SponsorRules(new JSONArray()
                .put(rule(check("video.title","*=","review"),1))
                .put(rule(check("channel.name","==","News"),1)).toString());
        assertTrue(rules.needsTitle());
        assertTrue(rules.needsAuthor());
        assertEquals(2,rules.evaluate(segment("skip"),"UC",null,"Review",100000,0));
        assertEquals(2,rules.evaluate(segment("skip"),"UC","News",null,100000,0));
        java.util.Set<String> enabled=java.util.Collections.singleton("intro");
        assertEquals(3,SponsorProfiles.lookupCategories(enabled,true).size());
        assertEquals(enabled,SponsorProfiles.lookupCategories(enabled,false));
        assertTrue(SponsorProfiles.previewable(segment("chapter")));
        assertFalse(SponsorProfiles.previewable(segment("full")));
    }
    @Test public void checksFirstMatchAndSeconds()throws Exception{
        JSONObject compound=new JSONObject().put("kind","operator").put("operator","and")
            .put("left",check("time.startPercent",">=",90)).put("right",check("time.duration",">=",10));
        JSONArray rows=new JSONArray().put(rule(compound,2)).put(rule(check("channel.id","==","UCa"),1));
        SponsorRules r=new SponsorRules(new JSONObject().put("skipRules",rows).toString());
        assertTrue(r.needsChannel());
        assertEquals(0,r.evaluate(segment("skip"),"UCa",null,null,100000,3));
        assertEquals(2,r.evaluate(segment("skip"),"UCa",null,null,100001,3));
        assertEquals(3,r.evaluate(segment("skip"),null,null,null,0,3));
        assertEquals(4,r.evaluate(segment("mute"),"UCa",null,null,100000,3));
        assertEquals(3,r.evaluate(segment("chapter"),"UCa",null,null,100000,3));
        assertEquals(3,r.evaluate(segment("full"),"UCa",null,null,100000,3));
        assertEquals(5,r.evaluate(segment("skip"),"UCa",null,null,100000,5));
    }
    @Test public void chaptersRequireExplicitMatch()throws Exception{
        SponsorRules r=new SponsorRules(new JSONArray().put(rule(check("chapter.name","*=","ad break"),2)).toString());
        assertEquals(0,r.evaluate(segment("chapter"),null,null,null,100000,3));
        assertEquals(3,r.evaluate(segment("skip"),null,null,null,100000,3));
    }
    @Test public void rejectsUnsupportedRulesWithoutPartialImport()throws Exception{
        JSONArray rows=new JSONArray().put(rule(check("category","==","sponsor"),1))
            .put(rule(check("video.title","~=","anything"),2));
        try{SponsorRules.parse(rows.toString());fail();}catch(JSONException expected){}
    }
}
