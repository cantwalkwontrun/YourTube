package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.Calendar;
import java.util.IdentityHashMap;

/** Main-thread counter shared by the player and the browser during mini-player handoff.
 * Stores at most 14 active dates, never a video identifier or a playback position. */
final class WatchTime {
    private static final long MINUTE = 60_000L;
    private static final int DAYS = 14;
    private static WatchTime current;
    // Keep unfinished break timers in this process only. A switch is a pause,
    // so sample() still checks the time since this profile last played.
    private static final IdentityHashMap<SharedPreferences, WatchTime> paused = new IdentityHashMap<>();
    private final SharedPreferences prefs;
    private long lastTick = -1, lastPlay = -1, sinceBreak, pending;
    private int pendingDay;
    private int interval, bedtime;

    static WatchTime forAccount(Context context, String key) {
        SharedPreferences store = context.getSharedPreferences("watch_time_" + key, Context.MODE_PRIVATE);
        if (current == null || current.prefs != store) {
            if (current != null) {
                current.stop();
                if (current.interval > 0 && current.sinceBreak > 0) {
                    paused.put(current.prefs, current);
                }
            }
            current = paused.remove(store);
            if (current == null) current = new WatchTime(store);
        }
        return current;
    }

    WatchTime(SharedPreferences store) {
        prefs = store;
        interval = prefs.getInt("break", 0);
        bedtime = prefs.getInt("bedtime", -1);
    }

    // A date key is independent of the actual length of a day across clock changes.
    private static int day(Calendar date) {
        return date.get(Calendar.YEAR) * 1000 + date.get(Calendar.DAY_OF_YEAR);
    }

    void stop() {
        lastTick = -1;
        flush();
    }

    void sample(long elapsed, long wall) {
        long delta = elapsed - lastTick;
        if (lastPlay >= 0 && elapsed - lastPlay >= 30 * MINUTE) sinceBreak = 0;
        lastPlay = elapsed;
        boolean continuous = lastTick >= 0 && delta > 0 && delta <= 3000;
        lastTick = elapsed;
        if (!continuous) return;
        sinceBreak += delta;
        Calendar local = Calendar.getInstance();
        local.setTimeInMillis(wall);
        int end = day(local);
        local.setTimeInMillis(wall - delta);
        int start = day(local);
        if (start != end) {
            // Some time zones change offset precisely at midnight. Find the
            // first millisecond of the new date inside this short sample.
            long low = wall - delta, high = wall;
            while (high - low > 1) {
                long mid = low + (high - low) / 2;
                local.setTimeInMillis(mid);
                if (day(local) == end) high = mid;
                else low = mid;
            }
            add(start, delta - (wall - high));
            delta = wall - high;
        }
        if (delta > 0) add(end, delta);
    }

    private void add(int date, long delta) {
        if (date != pendingDay) {
            flush();
            pendingDay = date;
        }
        pending += delta;
        if (pending >= 15_000) flush();
    }

    private void flush() {
        if (pending == 0) return;
        // Travel can take the clock back to an earlier date. Reuse its bucket.
        int index = 0, oldest = Integer.MAX_VALUE;
        long total = pending;
        for (int i = 0; i < DAYS; i++) {
            int date = prefs.getInt("day" + i, 0);
            if (date == pendingDay) {
                index = i;
                total += prefs.getLong("ms" + i, 0);
                break;
            }
            if (date < oldest) {
                oldest = date;
                index = i;
            }
        }
        prefs.edit().putInt("day" + index, pendingDay)
                .putLong("ms" + index, total).apply();
        pending = 0;
    }

    long[] totals(Calendar now) {
        Calendar date = (Calendar) now.clone();
        long[] days = new long[DAYS];
        for (int i = DAYS - 1; i >= 0; i--, date.add(Calendar.DATE, -1)) {
            int key = day(date);
            if (key == pendingDay) days[i] = pending;
            for (int slot = 0; slot < DAYS; slot++) {
                if (prefs.getInt("day" + slot, 0) == key) days[i] += prefs.getLong("ms" + slot, 0);
            }
        }
        return days;
    }

    void clear() {
        pending = sinceBreak = 0;
        stop();
        SharedPreferences.Editor editor = prefs.edit();
        for (int i = 0; i < DAYS; i++) editor.remove("day" + i).remove("ms" + i);
        editor.apply();
    }

    int interval() { return interval; }
    int bedtime() { return bedtime; }

    void setInterval(int minutes) {
        interval = minutes;
        sinceBreak = 0;
        prefs.edit().putInt("break", minutes).apply();
    }

    void setBedtime(int minutes) {
        bedtime = minutes;
        prefs.edit().putInt("bedtime", minutes).remove("lastBed").apply();
    }

    String reminder(long wall) {
        if (bedtime >= 0) {
            Calendar date = Calendar.getInstance();
            date.setTimeInMillis(wall);
            int now = date.get(Calendar.HOUR_OF_DAY) * 60 + date.get(Calendar.MINUTE);
            if ((now - bedtime + 1440) % 1440 < 360) {
                if (now < bedtime) date.add(Calendar.DATE, -1);
                int tonight = day(date);
                if (prefs.getInt("lastBed", 0) != tonight) {
                    prefs.edit().putInt("lastBed", tonight).apply();
                    sinceBreak = 0;
                    return "It’s bedtime";
                }
            }
        }
        if (interval > 0 && sinceBreak >= interval * MINUTE) {
            sinceBreak = 0;
            return "Time to take a break";
        }
        return null;
    }

    static String duration(long ms) {
        long minutes = ms / MINUTE;
        if (minutes == 0 && ms > 0) return "<1 min";
        if (minutes < 60) return minutes + " min";
        return minutes / 60 + " hr" + (minutes % 60 == 0 ? "" : " " + minutes % 60 + " min");
    }
}
