package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import java.text.ParsePosition;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Upload ages use hours. Length settings use minutes and media durations use milliseconds. */
final class FeedFilter {
    private static final long HOUR = 3_600_000L;
    private static final long DAY = 24 * HOUR;
    private static final TimeZone UTC = TimeZone.getTimeZone("UTC");
    private static final Pattern AGE = Pattern.compile(
            "(1000|[1-9]\\d{0,2}|an?|one)\\s+(second|sec|minute|min|hour|hr|day|week|wk|month|mo|year|yr)s?\\.?\\s+ago",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern PREFIX = Pattern.compile(
            "^(?:(?:[\\d,.]+[KMB]?|no) views? )?(?:(?:streamed|premiered) (?:on )?)?", Pattern.CASE_INSENSITIVE);
    private static final Pattern SPACES = Pattern.compile("[\\s\\u00a0\\u202f\\u200e\\u200f\\u202a-\\u202e\\u2066-\\u2069]+");
    private static final Pattern ISO = Pattern.compile(
            "(\\d{4}-\\d{2}-\\d{2})(?:T(\\d{2}:\\d{2}:\\d{2})(?:\\.(\\d+))?Z)?");
    private static final Pattern BRITISH = Pattern.compile("\\d{1,2} [A-Za-z]{3,9} \\d{4}");
    private static final Pattern AMERICAN = Pattern.compile("[A-Za-z]{3,9} \\d{1,2}, \\d{4}");
    private static final Pattern TRAILING_BADGE = Pattern.compile(
            "(?:\\s*[|\\u2022\\u00b7]\\s*(?:4K|8K|UHD|HD|HDR|CC|Subtitles|Dolby Vision|360°))+$",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern SEPTEMBER = Pattern.compile("\\bSept\\b",Pattern.CASE_INSENSITIVE);

    static String uploadText(String published, String subtitle) {
        String primary = ageText(published);
        if (primary == null) return subtitle;
        // Prefer a dated publication record. For two rounded labels use the
        // more recent estimate so stale shelf metadata cannot hide a new upload.
        if (absolute(primary) >= 0 || subtitle == null) return published;
        long a = elapsed(primary,-1,0,false);
        long b = elapsed(subtitle,-1,0,false);
        return b >= 0 && b < a ? subtitle : published;
    }

    // The TV subtitle normally ends with the date. A creator name can contain
    // an age, so never scan arbitrary substrings or the start of a compound title.
    private static String dateField(String subtitle) {
        subtitle = TRAILING_BADGE.matcher(subtitle.trim()).replaceFirst("");
        int split = Math.max(subtitle.lastIndexOf('|'),
                Math.max(subtitle.lastIndexOf('\u2022'), subtitle.lastIndexOf('\u00b7')));
        String value = SPACES.matcher(subtitle.substring(split+1)).replaceAll(" ").trim();
        return PREFIX.matcher(value).replaceFirst("");
    }

    static String ageText(String subtitle) {
        if (subtitle == null) return null;
        String text = dateField(subtitle);
        if (text.equalsIgnoreCase("yesterday")) return "Yesterday";
        if (text.equalsIgnoreCase("today") || text.equalsIgnoreCase("just now") ||
                AGE.matcher(text).matches() || absolute(text) >= 0) return text;
        return null;
    }

    // Date-only cards describe a whole UTC day. Use its end to avoid
    // rejecting an upload whose actual time might lie inside the limit.
    private static long absolute(String text) {
        Matcher iso = ISO.matcher(text);
        boolean timed = iso.matches() && iso.group(2) != null;
        String format;
        int millis = 0;
        if (timed) {
            String fraction = iso.group(3);
            if (fraction != null) millis = Integer.parseInt((fraction + "000").substring(0, 3));
            text = iso.group(1) + "T" + iso.group(2);
            format = "yyyy-MM-dd'T'HH:mm:ss";
        } else if (iso.matches()) format = "yyyy-MM-dd";
        else if (BRITISH.matcher(text).matches()) format = "d MMM yyyy";
        else if (AMERICAN.matcher(text).matches()) format = "MMM d, yyyy";
        else return -1;
        text = SEPTEMBER.matcher(text).replaceFirst("Sep");
        SimpleDateFormat parser = new SimpleDateFormat(format, Locale.US);
        parser.setTimeZone(UTC);
        parser.setLenient(false);
        ParsePosition pos = new ParsePosition(0);
        Date parsed = parser.parse(text, pos);
        if (parsed == null || pos.getIndex()!=text.length() || parser.getCalendar().get(Calendar.YEAR)<2005) return -1;
        return parsed.getTime() + (timed ? millis : DAY-1);
    }

    private static long elapsed(String subtitle, long published, long now, boolean imported) {
        if (published > 1_000_000_000L && published < 10_000_000_000L) published *= 1000;
        if (published > 1_000_000_000_000L) return published <= now ? now-published : -1;
        if (subtitle == null) return -1;
        String text = dateField(subtitle);
        if (text.equalsIgnoreCase("yesterday")) return imported ? 0 : DAY;
        if (text.equalsIgnoreCase("today") || text.equalsIgnoreCase("just now")) return 0;
        Matcher m = AGE.matcher(text);
        if (!m.matches()) {
            long instant = absolute(text);
            if (instant < 0) return -1;
            // A date with no clock denotes the entire day. Earlier today is a
            // valid upload even though the conservative end of day is later.
            if (instant > now) return !text.endsWith("Z") && instant - now < DAY ? 0 : -1;
            return now-instant;
        }
        String unit = m.group(2).toLowerCase(Locale.ROOT);
        long amount = Character.isDigit(m.group(1).charAt(0)) ? Long.parseLong(m.group(1)) : 1;
        // Master Suite uses the shortest possible month for rounded labels.
        long factor = unit.startsWith("s") ? 1000 : unit.startsWith("mi") ? 60_000 :
                unit.startsWith("y") ? 365*DAY : unit.startsWith("mo") ? (imported ? 28 : 30)*DAY :
                unit.startsWith("w") ? 7*DAY : unit.startsWith("d") ? DAY : HOUR;
        return amount * factor;
    }

    static long hours(String subtitle, long published, long now) {
        long ms = elapsed(subtitle, published, now, false);
        return ms < 0 ? -1 : ms/HOUR;
    }

    private static long importedWindow(long now, int rule, String unit) {
        // SuiteFiles stores months as 720 h and years as 8760 h for transport.
        // Restore the original calendar unit, clamping month ends in UTC.
        int months;
        if ("months".equals(unit) && rule%720==0) months=rule/720;
        else if ("years".equals(unit) && rule%8760==0) months=rule/8760*12;
        else return rule*HOUR;
        Calendar date = Calendar.getInstance(UTC, Locale.US);
        date.setTimeInMillis(now);
        date.add(Calendar.MONTH, -months);
        return now-date.getTimeInMillis();
    }

    boolean acceptsUpload(String subtitle, long published, long now, int rule, String sourceUnit,
                          float watched, long durationMs, boolean shortClip, boolean stream, boolean scheduled) {
        if (rule > 0 && sourceUnit != null && !sourceUnit.isEmpty() && !stream && !scheduled) {
            long elapsedMs=elapsed(subtitle,published,now,true);
            if (elapsedMs < 0 ? hideUndated : elapsedMs > importedWindow(now,rule,sourceUnit)) return false;
            // Already checked the channel rule. Do not apply Home's cutoff a second time.
            rule=0;
        }
        long ageHours = rule==0 || stream || scheduled ? -1 : hours(subtitle,published,now);
        return accepts(ageHours,rule,watched,durationMs,shortClip,stream,scheduled);
    }

    static float progress(float remote, long positionMs, long localDurationMs, long videoDurationMs) {
        long duration = localDurationMs > 0 ? localDurationMs : videoDurationMs;
        float local = duration > 0 && positionMs > 0 ? (float)(100d * positionMs / duration) : 0;
        return Math.min(100,Math.max(Float.isNaN(remote) ? 0 : remote,local));
    }

    int age = 168, threshold = 90, min, max;
    boolean strictMinDuration, strictMaxDuration, hideUndated;
    boolean hideWatched = true, shorts = true, live, upcoming = true, freshOnly = true;

    private boolean acceptsDuration(long durationMs) {
        if (min == 0 && max == 0) return true;
        if (durationMs <= 0) return false;
        long lowerMs = min * 60_000L;
        long upperMs = max * 60_000L;
        return (strictMinDuration ? durationMs > lowerMs : durationMs >= lowerMs)
                && (max == 0 || (strictMaxDuration ? durationMs < upperMs : durationMs <= upperMs));
    }

    boolean hiddenBySharedProgress(boolean shared, float watched, boolean live) {
        return !hideWatched && shared && watched > 80 && !live;
    }

    boolean accepts(long hours, int rule, float watched, long durationMs, boolean shortClip, boolean stream, boolean scheduled) {
        if (rule == -1 || (shorts && shortClip) || (live && stream) || (upcoming && scheduled)) return false;
        if (hideWatched && (freshOnly ? watched > 0 : watched >= threshold)) return false;
        // Streams can report elapsed time and premieres can report a countdown, not a runtime.
        if (stream || scheduled) return min == 0 && max == 0;
        int limit = rule >= 0 ? rule : age;
        if (limit > 0 && (hours >= limit || (hideUndated && hours < 0))) return false;
        return acceptsDuration(durationMs);
    }
}
