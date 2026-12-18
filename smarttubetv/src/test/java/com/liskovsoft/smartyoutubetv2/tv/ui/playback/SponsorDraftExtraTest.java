package com.liskovsoft.smartyoutubetv2.tv.ui.playback;

import org.json.JSONException;
import org.json.JSONObject;
import org.junit.Test;
import static org.junit.Assert.*;

public class SponsorDraftExtraTest {
    private static final String VIDEO = "_-012345678";
    private static final String USER = "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef";

    @Test public void communityRangesShowSubmittedBoundariesOnly() {
        assertEquals("Full video",SponsorDraft.segmentTime("full",0,0));
        assertEquals("1:03.001",SponsorDraft.segmentTime("poi",63001,69000));
        assertEquals("14:21.096 – 14:29.757",SponsorDraft.segmentTime("skip",861096,869757));
        assertEquals("59:59.990 – 1:00:00.123",SponsorDraft.segmentTime("mute",3599990,3600123));
    }

    @Test public void duplicateDetectionIgnoresUnusedBoundariesOnly() {
        SponsorDraft draft=new SponsorDraft();
        draft.start=1000;
        draft.end=5000;
        assertTrue(draft.matches("sponsor","skip",1000,5000));
        assertFalse(draft.matches("sponsor","skip",1000,5001));
        assertFalse(draft.matches("sponsor","mute",1000,5000));
        draft.action="full";
        assertTrue(draft.matches("sponsor","full",0,60000));
        assertFalse(draft.matches("selfpromo","full",0,60000));
        draft.category="poi_highlight";
        draft.action="poi";
        assertTrue(draft.matches("poi_highlight","poi",1000,1200));
        assertFalse(draft.matches("poi_highlight","poi",1001,1200));
    }

    @Test public void everyMillisecondAcrossHourRollover() {
        for (long ms = 3599000; ms <= 3601000; ms++)
            assertEquals(ms, SponsorDraft.parse(SponsorDraft.time(ms)));
        assertEquals(3600000, SponsorDraft.parse("60:00"));
        assertEquals(3600100, SponsorDraft.parse(" 1:00:00,1 "));
    }

    @Test public void rejectMalformedSecondsWithoutBreakingAbsoluteSeconds() {
        assertEquals(5000,SponsorDraft.parse("0005"));
        assertEquals(62000,SponsorDraft.parse("1:2"));
        for (String bad : new String[]{null,"1:0005","1:02:0001.002","0:000"})
            assertEquals(-1,SponsorDraft.parse(bad));
    }

    @Test public void rejectCorruptLocalFieldsButKeepIncompleteDrafts() throws Exception {
        SponsorDraft draft = new SponsorDraft();
        draft.start=2345;
        assertEquals(-1,SponsorDraft.read(new JSONObject(draft.local().toString())).end);
        for (String field : new String[]{"start","end"}) {
            for (Object bad : new Object[]{-2,12.75,"12345",JSONObject.NULL}) {
                try {
                    SponsorDraft.read(draft.local().put(field,bad));
                    fail("Coerced invalid local timestamp");
                } catch (JSONException expected) {}
            }
        }
        try {
            SponsorDraft.read(draft.local().put("description",new JSONObject()));
            fail("Converted an object to a chapter title");
        } catch (JSONException expected) {}
    }

    @Test public void chapterTitleIsEscapedAndExcludedFromOtherActions() throws Exception {
        SponsorDraft draft = new SponsorDraft();
        draft.start = 1200;
        draft.end = 3400;
        draft.category = draft.action = "chapter";
        draft.description = "  \u65e5\u672c\u8a9e \"quote\" \\ path  ";
        String local = draft.local().toString();
        assertFalse(local.contains(USER));
        SponsorDraft restored = SponsorDraft.read(new JSONObject(local));
        assertEquals(draft.description, restored.description);
        JSONObject body = new JSONObject(restored.submission(VIDEO, USER, 3400, "Unit").toString());
        assertEquals(draft.description.trim(), body.getJSONArray("segments").getJSONObject(0).getString("description"));
        restored.category = "intro";
        restored.action = "skip";
        assertFalse(restored.submission(VIDEO, USER, 3400, "Unit").toString().contains("quote"));
    }

    @Test public void invalidRangesAndUntrustedIdentifiersCannotBeSubmitted() throws Exception {
        SponsorDraft draft = new SponsorDraft();
        draft.start = 0;
        draft.end = 1000;
        assertNull(draft.error(1000));
        for (String video : new String[]{"", "1234567890&", VIDEO + "X"}) {
            try {
                draft.submission(video, USER, 1000, "Unit");
                fail("Accepted malformed video identifier");
            } catch (JSONException expected) {}
        }
        for (long end : new long[]{Long.MIN_VALUE, -1, 0, 999, 1001, Long.MAX_VALUE}) {
            draft.end = end;
            assertNotNull(draft.error(1000));
        }
    }

    @Test public void rejectsInvalidVotesAndCorruptDrafts() throws Exception {
        for (int type : new int[]{-1, 2, 19, 21, Integer.MAX_VALUE}) {
            try {
                SponsorDraft.voteQuery("mock-uuid", VIDEO, USER, type, null);
                fail("Accepted unexpected vote type");
            } catch (IllegalArgumentException expected) {}
        }
        try {
            SponsorDraft.voteQuery("mock-uuid", VIDEO, USER, 0, "intro&type=1");
            fail("Accepted malformed category");
        } catch (IllegalArgumentException expected) {}
        try {
            SponsorDraft.read(new SponsorDraft().local().put("category", "chapter"));
            fail("Accepted a skip action on a chapter");
        } catch (JSONException expected) {}
    }
}
