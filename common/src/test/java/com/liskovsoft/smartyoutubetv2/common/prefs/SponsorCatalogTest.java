package com.liskovsoft.smartyoutubetv2.common.prefs;

import org.json.JSONObject;
import org.json.JSONArray;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import java.io.IOException;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28,manifest=Config.NONE)
public class SponsorCatalogTest {
    private JSONObject data(String key,String type)throws Exception{
        return new JSONObject().put("categoryList",new JSONArray().put("sponsor").put(key))
            .put("categorySupport",new JSONObject().put("sponsor",new JSONArray().put("skip").put("mute").put("full"))
                .put(key,new JSONArray().put(type)))
            .put("wikiLinks",new JSONObject().put("guidelines","https://wiki.sponsor.ajay.app/w/Guidelines"));
    }
    @Test public void newCategoriesAreMarkerCandidatesOnly()throws Exception{
        SponsorCatalog.Snapshot parsed=SponsorCatalog.parse(data("my_category","skip"));
        assertTrue(parsed.extra.contains("my_category"));
        assertFalse(parsed.review.contains("sponsor"));
        assertTrue(parsed.review.contains("intro"));
        assertTrue(SponsorCatalog.parse(data("example","launch")).review.contains("example"));
        assertTrue(SponsorCatalog.parse(data("example","full")).extra.isEmpty());
        assertTrue(SponsorCatalog.parse(data("intro","skip")).review.contains("intro"));
    }
    @Test(expected=IOException.class) public void invalidNameRejected()throws Exception{
        SponsorCatalog.parse(data("abc&actionType=skip","skip"));
    }
    @Test(expected=IOException.class) public void fakeHostRejected()throws Exception{
        JSONObject config=data("abc","poi");
        config.getJSONObject("wikiLinks").put("guidelines","https://wiki.sponsor.ajay.app.example.org/w/Test");
        SponsorCatalog.parse(config);
    }
    @Test public void onlyPlainText()throws Exception{
        JSONObject source=new JSONObject().put("ok",new JSONObject().put("message","Sponsor"))
            .put("html",new JSONObject().put("message","<a>Link</a>"));
        assertEquals("Sponsor",SponsorCatalog.clean(source,"ok",20));
        assertEquals("",SponsorCatalog.clean(source,"ok",3));
        assertEquals("",SponsorCatalog.clean(source,"html",20));
    }
}