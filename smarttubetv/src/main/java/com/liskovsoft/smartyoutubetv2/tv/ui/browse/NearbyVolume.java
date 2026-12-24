package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import java.util.ArrayDeque;

/** Ephemeral keypresses never enter the durable queue command stream. */
final class NearbyVolume {
    static final int LOCAL=0, CONSUMED=2;
    private final long[] pressed={-1,-1};
    private final long[] last={-1,-1};
    private final ArrayDeque<Step> pending=new ArrayDeque<>();
    private static class Step {
        final int direction;
        final long at;
        Step(int direction,long at){this.direction=direction;this.at=at;}
    }
    static boolean fresh(long now,long reply){
        return reply>0 && now>=reply && now-reply<=2500;
    }
    // A local press must not change target halfway through a hold (and vice versa).
    synchronized int key(int direction,boolean down,long start,long now,int repeats,boolean active,boolean hold){
        int i=direction>0?1:0;
        if(!down){
            if(pressed[i]!=start)return LOCAL;
            pressed[i]=-1;
            return CONSUMED;
        }
        if(repeats==0){
            pressed[i]=active?start:-1;
            if(!active)return LOCAL;
        }else{
            if(pressed[i]!=start)return LOCAL;
            if(!active || !hold || now-last[i]<110)return CONSUMED;
        }
        last[i]=now;
        if(pending.size()<(repeats==0?4:1))pending.addLast(new Step(direction,now));
        return direction;
    }
    interface Target {void remoteStep(int direction);}
    private long lastRemote=-1;
    private int lastDirection;
    // VolumeProvider supplies relative steps without KeyEvent down/up or repeat counts.
    synchronized void remote(int direction,long now,boolean hold){
        if(direction!=1 && direction!=-1)return;
        long gap=now-lastRemote;
        boolean repeat=lastRemote>=0 && direction==lastDirection && gap>=0 && gap<250;
        if(repeat && !hold){lastRemote=now;return;}
        if(repeat && gap<110)return;
        lastRemote=now;
        lastDirection=direction;
        if(pending.size()<4)pending.addLast(new Step(direction,now));
    }
    synchronized boolean ready(){return !pending.isEmpty();}
    synchronized int poll(long now){
        while(!pending.isEmpty()){
            Step step=pending.removeFirst();
            if(now>=step.at && now-step.at<=400)return step.direction;
        }
        return 0;
    }
    synchronized void clear(){pending.clear();lastRemote=-1;}
}
