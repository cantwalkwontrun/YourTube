package com.liskovsoft.smartyoutubetv2.tv.ui.playback;

/** Timeline and remote policy, independent of Android views. */
final class CinemaPolicy {
    static int horizontalStep(boolean right, boolean rtl, boolean seek) {
        return right == (rtl && !seek) ? -1 : 1;
    }

    private CinemaPolicy() {}
    static boolean ownsPreviewPause(long pausedAt, long current, boolean casting, boolean finishing) {
        return pausedAt == current && !casting && !finishing;
    }
    static boolean expire(long idle, int seconds, boolean playing, boolean editing, boolean hasFocus) {
        return expireMillis(idle,seconds*1000L,playing,editing,hasFocus);
    }
    static boolean expireMillis(long idle,long timeout,boolean playing,boolean editing,boolean hasFocus) {
        return timeout>0 && idle>=timeout && playing && !editing && hasFocus;
    }
    static long step(int interval, int repeats, int direction) {
        long ms=interval>0?interval:10000;
        return ms*(repeats>6?3:1)*direction;
    }
    static long seek(long current,long delta,long duration) {
        current=Math.max(0,Math.min(duration,current));
        if (delta>0 && delta>duration-current) return Math.max(0,duration);
        return Math.max(0,current+delta);
    }

    static long remainingMillis(long total,long position,long queue,float speed) {
        double playing=Math.max(0,Math.max(0,total)-Math.max(0,position));
        return Math.round((playing+Math.max(0,queue))/(speed>0?speed:1f));
    }

    static int speedStart(int rate) {
        return Math.min(6,Math.max(1,rate-3));
    }

    static int queueStart(int cursor,int count,int visible) {
        return Math.max(0,Math.min(cursor-1,count-visible));
    }

    static boolean pendingSpeed(float requested,float actual,boolean sameVideo,long elapsed) {
        return requested>0 && sameVideo && Math.abs(requested-actual)>=.001f && elapsed<1500;
    }

    static int timeoutMillis(int seconds,int recommended,boolean exploring) {
        if (seconds<=0 || exploring) return 0;
        return (int)Math.min(Integer.MAX_VALUE,Math.max(seconds*1000L,recommended));
    }
    static int move(int current,int direction,boolean[] allowed) {
        for (int i=current+direction;i>=0 && i<allowed.length;i+=direction) {
            if (allowed[i]) return i;
            if (direction==0) break;
        }
        return current;
    }
    static int queueCursor(int exact,int previous,java.util.List<String> ids,String selectedId,int occurrence) {
        if (exact>=0 && exact<ids.size()) return exact;
        int match=indexForOccurrence(ids,selectedId,occurrence);
        return match>=0?match:Math.max(0,Math.min(previous,ids.size()-1));
    }

    static int indexForOccurrence(java.util.List<String> ids,String id,int occurrence) {
        if (id==null) return -1;
        for (int i=0;i<ids.size();i++) if (id.equals(ids.get(i)) && occurrence--==0) return i;
        return -1;
    }
}
