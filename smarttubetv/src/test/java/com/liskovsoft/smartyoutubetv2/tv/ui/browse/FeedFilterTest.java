package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import org.junit.Test;
import static org.junit.Assert.*;

public class FeedFilterTest {
    final FeedFilter f = new FeedFilter();

    @Test public void sharedProgressNeverOverridesTheProfileThreshold() {
        f.hideWatched = true;
        f.freshOnly = false;
        f.threshold = 95;
        assertFalse(f.hiddenBySharedProgress(true,90,false));
        assertTrue(f.accepts(1,0,90,60000,false,false,false));
        assertFalse(f.accepts(1,0,95,60000,false,false,false));
        f.hideWatched = false;
        assertTrue(f.hiddenBySharedProgress(true,90,false));
        assertFalse(f.hiddenBySharedProgress(false,90,false));
    }
    private boolean normal(int hours, int rule, float progress, long duration) {
        return f.accepts(hours,rule,progress,duration,false,false,false);
    }
    @Test public void uploadAge() {
        assertTrue(normal(167,-2,0,1000));
        assertFalse(normal(168,-2,0,1000));
        assertTrue(normal(-1,-2,-1,-1));
        assertEquals(168,FeedFilter.hours("Alex • 50K views • 1 week ago",-1,0));
        assertEquals(2,FeedFilter.hours("Premiered 2 hours ago",-1,0));
        assertEquals(1,FeedFilter.hours("an hour ago",-1,0));
        assertEquals(0,FeedFilter.hours("12 minutes ago",-1,0));
        assertEquals(720,FeedFilter.hours("1 month ago",-1,0));
        assertEquals(24,FeedFilter.hours(null,1700000000L,1700086400000L));
        assertEquals(-1,FeedFilter.hours("Live now",-1,0));
    }
    @Test public void publishedMetadata() {
        String subtitle="Yesterday TV \u2022 50K views \u2022 Streamed 3\u00a0hrs. ago";
        assertEquals(3,FeedFilter.hours(subtitle,-1,0));
        assertEquals("3 hrs. ago",FeedFilter.ageText(subtitle));
        assertEquals(-1,FeedFilter.hours("Yesterday TV \u2022 50K views",-1,0));
        assertEquals(-1,FeedFilter.hours("10 years ago today \u2022 1 view",-1,0));
        assertEquals(2,FeedFilter.hours("120 mins ago",-1,0));
        assertEquals(336,FeedFilter.hours("Creator \u2022 50K views 2 weeks ago",-1,0));
        assertEquals(3,FeedFilter.hours(FeedFilter.uploadText("1 day ago",subtitle),-1,0));
        assertEquals("2 hours ago",FeedFilter.uploadText("3 weeks ago","2 hours ago"));
        assertEquals("2 hours ago",FeedFilter.uploadText("2 hours ago","3 weeks ago"));
        assertEquals(3,FeedFilter.hours(FeedFilter.uploadText("",subtitle),-1,0));
    }
    private static long noon(int year, int month, int day) {
        java.util.Calendar c=java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC"), java.util.Locale.US);
        c.clear();
        c.set(year,month-1,day,12,0);
        return c.getTimeInMillis();
    }
    private boolean keep(String text, long now, int hours, String unit) {
        return f.acceptsUpload(text,-1,now,hours,unit,0,90000,false,false,false);
    }
    @Test public void importedRuleUsesStrictCutoffAndPreciseMilliseconds() {
        long now=noon(2026,3,31);
        assertTrue(keep("7 days ago",now,168,"weeks"));
        assertTrue(keep("1 wk ago",now,168,"weeks"));
        assertFalse(keep("1 wk ago",now,168,null));
        assertFalse(keep("1 wk ago",now,-2,"weeks"));
        assertFalse(keep("8 days ago",now,168,"weeks"));
        assertTrue(keep("2026-03-24T12:00:00Z",now,168,"weeks"));
        assertFalse(keep("2026-03-24T11:59:59.999Z",now,168,"weeks"));
        assertTrue(keep("2026-03-24T12:00:00.1Z",now,168,"weeks"));
        assertFalse(keep("2026-03-24T12:00:00Z",now,-2,null));
        assertTrue(keep("2026-03-24T12:00:00.001Z",now,-2,null));
        assertTrue(f.acceptsUpload(null,now-86400000L,now,24,"days",0,90000,false,false,false));
        assertFalse(f.acceptsUpload(null,now-86400001L,now,24,"days",0,90000,false,false,false));
    }
    @Test public void calendarUnitsHandleShortMonthsAndLeapYears() {
        long march=noon(2026,3,31);
        assertTrue(keep("2026-02-28",march,720,"months"));
        assertFalse(keep("2026-02-27",march,720,"months"));
        assertFalse(keep("2026-02-28",march,720,"days"));
        assertTrue(keep("1 mo ago",march,720,"months"));
        assertFalse(keep("Streamed 2 mos. ago",march,720,"months"));
        assertTrue(keep("2026-02-01",noon(2026,3,1),720,"months"));
        assertFalse(keep("2026-01-31",noon(2026,3,1),720,"months"));
        long leap=noon(2024,2,29);
        assertTrue(keep("2023-02-28",leap,8760,"years"));
        assertFalse(keep("2023-02-27",leap,8760,"years"));
        assertTrue(keep("1 year ago",leap,8760,"years"));
        assertFalse(keep("2 yrs ago",leap,8760,"years"));
    }
    @Test public void englishAndIsoDatesAndInvalidLabels() {
        long now=noon(2026,3,31);
        for (String text:new String[]{"2025-01-01","2025-01-01T10:00:00Z","1 Jan 2025","Jan 1, 2025",
                "Premiered on January 1, 2025","Streamed 2 weeks ago","Alex • 45K views • 2 years ago"}) {
            assertFalse(text,keep(text,now,168,"weeks"));
            assertFalse(text,keep(text,now,-2,null));
        }
        for (String text:new String[]{"","News from 10 years ago","35K views","vor 2 Jahren",
                "2026-02-31","2028-01-01","Feb 31, 2025","1 yr ago tomorrow","2 w ago",
                "2001-01-01","2025-01-01T25:00:00Z","20 years ago • 1 view","2 m ago","1001 years ago"}) {
            assertEquals(text,-1,FeedFilter.hours(text,-1,now));
            assertTrue(text,keep(text,now,168,"weeks"));
        }
        assertEquals("2 wk ago",FeedFilter.uploadText("No date","2 wk ago"));
        assertEquals("2 wk ago",FeedFilter.uploadText("Feb 31, 2025","2 wk ago"));
        assertEquals("2026-03-30",FeedFilter.uploadText("2026-03-30","2 wk ago"));
        assertEquals("Yesterday",FeedFilter.ageText("35K views yesterday"));
        assertEquals(336,FeedFilter.hours("50K views • 2 weeks ago • 4K • CC",-1,now));
        assertEquals(-1,FeedFilter.hours("Yesterday TV • 50K views • 4K",-1,now));
        assertFalse(keep("1 Sept 2022",now,168,"weeks"));
        assertFalse(keep("Sept 1, 2022",now,168,"weeks"));
        assertEquals("1 wk ago",FeedFilter.uploadText("1001 years ago","1 wk ago"));
        assertEquals(168,FeedFilter.hours("Creator • \u200f\u202a1 wk ago\u202c\u200f",-1,now));
    }
    @Test public void importedDatesCannotBypassPlaybackFilters() {
        long now=noon(2026,3,31);
        f.upcoming=false;
        assertTrue(f.acceptsUpload("2 years ago",-1,now,24,"days",0,-1,false,true,false));
        assertTrue(f.acceptsUpload("2 years ago",-1,now,24,"days",0,-1,false,false,true));
        assertFalse(keep("1 day ago",now,-1,"days"));
        assertFalse(f.acceptsUpload("1 day ago",-1,now,24,"days",20,90000,false,false,false));
        f.max=1;
        assertFalse(keep("1 day ago",now,24,"days"));
        assertFalse(f.acceptsUpload("1 day ago",-1,now,24,"days",0,-1,false,true,false));
    }
    @Test public void undatedUploadsCanBeExcludedOnlyWhenAnAgeLimitApplies() {
        long now=noon(2026,3,31);
        assertTrue(keep("No date",now,-2,null));
        f.hideUndated=true;
        assertFalse(keep("No date",now,-2,null));
        assertFalse(keep("No date",now,720,"months"));
        for (String date : new String[]{"2026-03-31","31 March 2026","Mar 31, 2026"}) {
            assertTrue(keep(date,now,720,"months"));
            assertTrue(keep(date,now,-2,null));
        }
        assertFalse(keep("2026-04-01",now,-2,null));
        assertFalse(keep("2026-03-31T13:00:00Z",now,-2,null));
        assertTrue(keep("No date",now,0,null));
        assertTrue(keep("1 hour ago",now,-2,null));
        f.age=0;
        assertTrue(keep("No date",now,-2,null));
        assertFalse(keep("No date",now,24,null));
    }

    @Test public void watchedSources() {
        assertEquals(90f,FeedFilter.progress(10,900,-1,1000),0f);
        assertEquals(96f,FeedFilter.progress(96,100,1000,2000),0f);
        assertEquals(100f,FeedFilter.progress(-1,1001,1000,2000),0f);
        assertEquals(0f,FeedFilter.progress(-1,1001,-1,-1),0f);
        assertEquals(10f,FeedFilter.progress(Float.NaN,100,1000,-1),0f);
    }
    @Test public void channelOverrides() {
        assertTrue(normal(720,0,0,0));
        assertTrue(normal(170,336,0,0));
        assertFalse(normal(25,24,0,0));
        assertFalse(normal(-1,-1,0,0));
        assertFalse(f.accepts(0,-1,0,0,false,true,false));
    }
    @Test public void progress() {
        assertFalse(normal(1,-2,0.1f,0));
        f.freshOnly=false;
        assertTrue(normal(1,-2,89.9f,0));
        assertFalse(normal(1,-2,90,0));
        f.hideWatched=false;
        assertTrue(normal(1,-2,100,0));
    }
    @Test public void formatAndDuration() {
        f.min=5; f.max=10;
        assertTrue(normal(1,-2,0,300000));
        assertTrue(normal(1,-2,0,600000));
        assertFalse(normal(1,-2,0,299999));
        assertFalse(normal(1,-2,0,600001));
        assertFalse(normal(1,-2,0,-1));
        assertFalse(f.accepts(0,-2,0,0,true,false,false));
        assertFalse(f.accepts(500,-2,0,100,false,true,false));
        assertFalse(f.accepts(0,-2,0,0,false,false,true));
    }
    @Test public void durationLimitsRequireKnownRuntime() {
        f.upcoming=false;
        f.shorts=false;
        for (int mode=0;mode<4;mode++) {
            f.min=(mode & 1)==0 ? 0 : 5;
            f.max=(mode & 2)==0 ? 0 : 10;
            for (long unknown : new long[]{0, -1, Long.MIN_VALUE + 1}) {
                assertEquals(mode==0,normal(1,0,0,unknown));
                assertEquals(mode==0,f.accepts(1,-2,0,unknown,true,false,false));
            }
            assertEquals(mode==0,f.accepts(500,-2,0,360000,false,true,false));
            assertEquals(mode==0,f.accepts(1,-2,0,360000,false,false,true));
            assertTrue(normal(1,-2,0,360000));
        }
    }
    @Test public void lessThanDoesNotRoundDownToMinutes() {
        f.max=10;
        f.strictMaxDuration=true;
        assertTrue(normal(1,-2,0,1));
        assertTrue(normal(1,-2,0,599000));
        assertTrue(normal(1,-2,0,599999));
        assertFalse(normal(1,-2,0,600000));
        assertFalse(normal(1,-2,0,600001));
        assertFalse(normal(1,-2,0,601000));
        assertFalse(normal(1,-2,0,14400000));
    }
    @Test public void moreThanDoesNotRoundUpOrTruncate() {
        f.min=60;
        f.strictMinDuration=true;
        assertFalse(normal(1,-2,0,3599000));
        assertFalse(normal(1,-2,0,3599999));
        assertFalse(normal(1,-2,0,3600000));
        assertTrue(normal(1,-2,0,3600001));
        assertTrue(normal(1,-2,0,3601000));
        assertTrue(normal(1,-2,0,14400000));
    }
    @Test public void rangeEndpointsAreIndependent() {
        f.min=5;
        f.max=240;
        for (int mode=0;mode<4;mode++) {
            f.strictMinDuration=(mode & 1)!=0;
            f.strictMaxDuration=(mode & 2)!=0;
            assertEquals(!f.strictMinDuration,normal(1,-2,0,300000));
            assertTrue(normal(1,-2,0,300001));
            assertTrue(normal(1,-2,0,14399999));
            assertEquals(!f.strictMaxDuration,normal(1,-2,0,14400000));
            assertFalse(normal(1,-2,0,14400001));
            assertFalse(normal(1,-1,0,360000));
            assertFalse(normal(1,-2,1,360000));
        }
        f.min=f.max=0;
        assertTrue(normal(1,-2,0,-1));
        assertTrue(normal(1,-2,0,14400001));
    }
    @Test public void equalInclusiveLimitsMatchOnlyExactLength() {
        f.min=f.max=15;
        assertFalse(normal(1,-2,0,899999));
        assertTrue(normal(1,-2,0,900000));
        assertFalse(normal(1,-2,0,900001));
    }
}
