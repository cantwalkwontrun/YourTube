package com.liskovsoft.smartyoutubetv2.tv.ui.playback;

import org.junit.Test;
import static org.junit.Assert.*;
import org.json.JSONObject;
import org.json.JSONArray;
import org.json.JSONException;

/** JVM checks only. No real video, network requests, or account access. */
public class SponsorDraftTest {
    private static final String VIDEO="test-000001";
    private static final String USER="0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef";
    private JSONObject record(SponsorDraft d) throws JSONException {
        return d.submission(VIDEO,USER,7654321,"YourTube/test").getJSONArray("segments").getJSONObject(0);
    }

    @Test public void timestamps() {
        assertEquals(83560,SponsorDraft.parse("1:23.56"));
        assertEquals(83456,SponsorDraft.parse("83.456"));
        assertEquals(83456,SponsorDraft.parse("83,456"));
        assertEquals(3723001,SponsorDraft.parse("1:02:03.001"));
        for (long ms:new long[]{0,1,999,1000,12345,59999,60000,3600000,98072536})
            assertEquals(ms,SponsorDraft.parse(SponsorDraft.time(ms)));
        for (String bad:new String[]{"","1:60","00:61:00","2:3:4:5","1e12","NaN","4.1234","-3","00:","6+"})
            assertEquals(-1,SponsorDraft.parse(bad));
    }

    @Test public void preciseRange() throws Exception {
        SponsorDraft d=new SponsorDraft();
        assertNotNull(d.error(0));
        assertNotNull(d.error(5000));
        d.start=1100; d.end=2099;
        assertNotNull(d.error(5000));
        d.end=2100;
        assertNull(d.error(2100));
        assertNotNull(d.error(2099));
        d.description="private text";
        JSONObject body=d.submission(VIDEO,USER,60001,"YourTube/test");
        assertEquals(60.001,body.getDouble("videoDuration"),0.000001);
        assertFalse(body.toString().contains(d.description));
        JSONArray range=record(d).getJSONArray("segment");
        assertEquals(1.100,range.getDouble(0),0.000001);
        assertEquals(2.100,range.getDouble(1),0.000001);
        assertEquals(d.start,SponsorDraft.read(d.local()).start);
    }

    @Test public void actionTimes() throws Exception {
        SponsorDraft d=new SponsorDraft();
        d.category="poi_highlight"; d.action="poi"; d.start=20101; d.end=22222;
        JSONArray times=record(d).getJSONArray("segment");
        assertEquals(20.101,times.getDouble(0),0.00001);
        assertEquals(times.getDouble(0),times.getDouble(1),0);
        d.category="exclusive_access"; d.action="full";
        assertEquals("[0,0]",record(d).getJSONArray("segment").toString());
        d.category="chapter"; d.action="chapter";
        assertNotNull(d.error(30000));d.description="Example";
        assertEquals("Example",record(d).getString("description"));
        d.category="music_offtopic";d.action="mute";
        assertNotNull(d.error(30000));
        d.category="selfpromo";
        assertNull(d.error(30000));
    }

    @Test public void supportedActions() throws Exception {
        for(String category:SponsorDraft.CATEGORIES) {
            SponsorDraft d=new SponsorDraft();
            d.category=category;d.description="Chapter";d.start=17312;d.end=21111;
            for(String action:SponsorDraft.actions(category)) {
                d.action=action;
                JSONObject submitted=record(d);
                assertEquals(action,submitted.getString("actionType"));
                assertEquals(category,submitted.getString("category"));
            }
        }
    }

    @Test public void vote() {
        for(int type:new int[]{1,0,20}) assertTrue(SponsorDraft.voteQuery("demo",VIDEO,USER,type,null).endsWith("&type="+type));
        assertTrue(SponsorDraft.voteQuery("demo",VIDEO,USER,0,"intro").endsWith("&category=intro"));
        for(String bad:new String[]{"a&b=1","a","+0001","/%42",null}) {
            try { SponsorDraft.voteQuery(bad,VIDEO,USER,1,null); fail(); }
            catch (IllegalArgumentException expected) {}
        }
    }

    @Test(expected=JSONException.class) public void unsendable() throws Exception {
        SponsorDraft d=new SponsorDraft();
        d.start=3000;d.end=1000;
        record(d);
    }
}
