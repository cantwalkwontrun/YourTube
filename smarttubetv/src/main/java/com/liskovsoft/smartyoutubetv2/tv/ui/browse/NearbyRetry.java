package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

/** One budget per worker. A socket opening or a single reply does not prove recovery. */
final class NearbyRetry {
    private static final int[] DELAYS_MS={1000,2000,4000,8000,15000};
    private int failures;
    private long firstReply=-1;

    void exchanged(long now){
        if(firstReply<0)firstReply=now;
        if(now-firstReply>=10000)failures=0;
    }

    int failed(){
        firstReply=-1;
        return failures<DELAYS_MS.length?DELAYS_MS[failures++]:-1;
    }

    enum Recovery { INACTIVE, PERMISSION, RETRY, NONE }

    static Recovery recovery(boolean enabled,boolean permitted,boolean hasLink,boolean paused){
        if(!enabled)return Recovery.INACTIVE;
        if(!permitted)return Recovery.PERMISSION;
        return !hasLink || paused ? Recovery.RETRY : Recovery.NONE;
    }

    // Keep the prior session for an explicit retry without trapping local playback.
    static boolean routesToTv(boolean phone,boolean casting,boolean paused){
        return casting && !(phone && paused);
    }

    static boolean resumeCast(boolean casting,boolean disconnecting,String previous,String next,boolean available){
        return casting && !disconnecting && available && previous!=null && !previous.isEmpty()
                && next!=null && !next.isEmpty() && !previous.equals(next);
    }
}
