package com.liskovsoft.smartyoutubetv2.tv.ui.playback;

import java.util.TreeSet;
import com.google.android.exoplayer2.Format;
import com.liskovsoft.smartyoutubetv2.common.exoplayer.versions.renderer.DebugInfoMediaCodecVideoRenderer;

/** Presentation order, not decode order. Ignore discontinuities between distant seeks. */
final class StudioFrames implements DebugInfoMediaCodecVideoRenderer.Samples {
    private final TreeSet<Long> pts=new TreeSet<>();
    private volatile long rendered=-1;
    volatile float fps;
    StudioFrames(float rate) {fps=rate;}

    @Override public synchronized void queued(long us) {
        if (us<0) return;
        pts.add(us);
        if (pts.size()>1536) {
            if (us-pts.first()>pts.last()-us) pts.pollFirst(); else pts.pollLast();
        }
    }

    @Override public void onVideoFrameAboutToBeRendered(long us,long ns,Format format) {
        if (format!=null && format.frameRate>0) fps=format.frameRate;
        queued(us);
        rendered=us;
    }

    void reset() {rendered=-1;}
    long renderedUs() {return rendered;}
    double interval() {return 1000000d/(fps>=1 && fps<=240?fps:30);}
    synchronized long step(long us,int count) {
        long pos=us;
        for (int i=0;i<Math.abs(count);i++) {
            Long next=count>0?pts.higher(pos):pts.lower(pos);
            if (next==null || Math.abs(next-pos)>interval()*1.8)
                return pos+Math.round(Math.signum(count)*(Math.abs(count)-i)*interval());
            pos=next;
        }
        return pos;
    }
}
