package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import com.liskovsoft.smartyoutubetv2.common.utils.PlaybackTime;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;

/** Grid navigation, pagination thresholds and formatting shared by TV cards and transport. */
final class HomeLayoutPolicy {
    static int nextRow(int first,int visible,int columns,int total){
        if(first<0 || visible<=0 || columns<=0)return -1;
        int next=((first+visible+columns-1)/columns)*columns;
        return next<total?next:-1;
    }

    private HomeLayoutPolicy() {}
    interface CardFilter { boolean matches(Video card,long now); }
    static boolean acceptAppend(Video existing,Video incoming,CardFilter filter) {
        if (existing==null) return true;
        // Continuations replay earlier cards. Only a different copy can improve a match.
        if (existing==incoming) return false;
        long now=System.currentTimeMillis();
        return !filter.matches(existing,now) && filter.matches(incoming,now);
    }
    private static final java.util.regex.Pattern MINUTES=java.util.regex.Pattern.compile("[0-9]{2,6}:[0-5][0-9]");
    static String runtimeBadge(String badge,long duration) {
        if (duration>0 && (badge==null || badge.trim().isEmpty())) return PlaybackTime.padded(duration);
        if(badge!=null && MINUTES.matcher(badge).matches()){
            int minutes=Integer.parseInt(badge.substring(0,badge.length()-3));
            if(minutes>=60)return PlaybackTime.padded(minutes*60000L+Long.parseLong(badge.substring(badge.length()-2))*1000L);
        }
        return badge==null ? "" : badge;
    }
    static boolean firstColumn(int index,int columns) {
        return index<0 || index%Math.max(1,columns)==0;
    }
    static int columns(float width,float font,int choice) {
        if (choice<=0 || choice>4) return columns(width,font);
        // Leave enough space for titles at large text sizes and when casting.
        int readable=Math.max(1,(int)(width/(210*Math.max(1f,font))));
        return Math.min(readable,choice+1);
    }
    static int columns(float width,float font) {
        return Math.min(3,Math.max(1,(int)(width/(270*Math.max(1f,font)))));
    }
    // size is the pagination sentinel. Invalid selection leaves key handling to Android.
    static int appendDelay(boolean append,int columns,int lastVisible,int size) {
        // Keep at least two more rows available while the next shelves accumulate.
        return append && columns>0 && lastVisible>=0 && size-lastVisible-1>=2*columns ? 600 : 90;
    }
    static boolean retryOnDown(int target,int columns,int size,int requestedAt,int repeats) {
        return repeats==0 && requestedAt==size && (target==size || down(target,columns,size)==size);
    }
    static int down(int index,int columns,int size) {
        if (index<0 || index>=size || columns<=0) return -1;
        if (index/columns==(size-1)/columns) return size;
        return index+Math.min(columns,size-1-index);
    }
    static boolean currentCard(Object card,Object source,Object bound) {
        return card!=null && card==source && card==bound;
    }
    static String describe(CharSequence title,CharSequence sub,CharSequence badge,int watched) {
        StringBuilder result=new StringBuilder(title==null || title.length()==0 ? "Video" : title);
        if (sub!=null && sub.length()>0) result.append(". ").append(sub);
        if (badge!=null && badge.length()>0) result.append(". ").append(badge);
        if (watched>0) result.append(". ").append(Math.min(watched,100)).append("% watched");
        return result.toString();
    }
    static int progress(long ms,long duration) {
        return duration<=0 ? 0 : (int)Math.min(100,100d*Math.max(0L,ms)/duration);
    }
    static String position(long ms,long duration,boolean live) {
        if (duration<=0) return live ? "Live" : ms<0 ? "—" : PlaybackTime.padded(ms);
        return PlaybackTime.padded(ms)+" / "+PlaybackTime.padded(duration);
    }
}
