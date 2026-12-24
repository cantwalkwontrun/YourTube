package com.liskovsoft.smartyoutubetv2.common.app.models.playback.controllers;

import android.content.Context;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.List;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/** Device-only cast troubleshooting. Do not pass titles, command bodies or credentials. */
public final class CastJournal {
    static final int FILE_COUNT = 4;
    static final int LIMIT = 256 * 1024; // Per file, including the trailing newline.
    private static final long DAY = 86400000L;
    private static final String PREF = "local_cast_journal";
    private static final AtomicInteger dropped = new AtomicInteger();
    private static final ThreadPoolExecutor writer = new ThreadPoolExecutor(1,1,30,TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(128), r -> new Thread(r,"CastJournal"),
            (task,executor) -> dropped.incrementAndGet());
    private static volatile android.app.Application app;
    private static volatile boolean enabled, pendingRemoval;
    private static volatile boolean privatePlayback;
    static void privatePlayback(boolean active) { privatePlayback = active; }
    public static boolean isPrivatePlayback() { return privatePlayback; }
    private static volatile String status = "Waiting";
    private static volatile long epoch;

    private CastJournal() {}

    static synchronized void init(Context context) {
        if (app != null || context == null) return;
        app = (android.app.Application) context.getApplicationContext();
        enabled = enabled(app);
        writer.allowCoreThreadTimeOut(true);
        android.content.SharedPreferences prefs=app.getSharedPreferences(PREF,0);
        if (prefs.getBoolean("pendingRemoval",!enabled && prefs.contains("enabled"))) clear();
        else if (enabled) event("start",null,-1,"");
    }

    public static boolean enabled(Context context) {
        return context.getSharedPreferences(PREF,0).getBoolean("enabled",false);
    }

    public static synchronized void enable(Context context, boolean on) {
        init(context);
        app.getSharedPreferences(PREF,0).edit().putBoolean("enabled",on).putBoolean("pendingRemoval",!on || pendingRemoval).apply();
        enabled = on;
        if (!on || pendingRemoval) clear();
        else event("enabled",null,-1,"");
    }

    private static synchronized void clear() {
        pendingRemoval=true;
        status="Clearing logs";
        long token=++epoch;
        writer.getQueue().clear();
        writer.execute(() -> {
            try {
                File dir = directory();
                for (int i=0;i<FILE_COUNT;i++) {
                    File f = file(dir,i);
                    if (f.exists() && !f.delete()) throw new IOException();
                }
                synchronized (CastJournal.class) {
                    if (token!=epoch) return;
                    app.getSharedPreferences(PREF,0).edit().putBoolean("pendingRemoval",false).apply();
                    dropped.set(0);
                    status = enabled?"Recording":"Cleared";
                    pendingRemoval=false;
                }
            } catch (IOException | RuntimeException e) {
                if (token==epoch) status = "Clear failed. Recording paused";
            }
        });
    }

    public static String status() {
        if (pendingRemoval) return status;
        return enabled ? status + " (dropped " + dropped.get() + ")" : "Off";
    }

    private static File directory() throws IOException {
        File dir = app.getExternalFilesDir("cast-queue");
        if (dir == null || (!dir.isDirectory() && !dir.mkdirs())) throw new IOException();
        return dir;
    }

    private static File file(File dir,int i) { return new File(dir,"queue-"+i+".log"); }

    private static byte[] boundedLine(String line) {
        // Rotation alone cannot contain an event that exceeds an entire file.
        byte[] text=line.substring(0,Math.min(line.length(),LIMIT)).getBytes(java.nio.charset.Charset.forName("UTF-8"));
        if (text.length<LIMIT) {
            byte[] result=java.util.Arrays.copyOf(text,text.length+1);
            result[text.length]='\n';
            return result;
        }
        byte[] suffix=" [truncated]\n".getBytes(java.nio.charset.Charset.forName("UTF-8"));
        int end=LIMIT-suffix.length;
        while (end>0 && (text[end]&0xc0)==0x80) end--;
        byte[] result=java.util.Arrays.copyOf(text,end+suffix.length);
        System.arraycopy(suffix,0,result,end,suffix.length);
        return result;
    }

    static void write(File dir, long now, String line) throws IOException {
        File current=file(dir,0);
        for (int i=0;i<FILE_COUNT;i++) {
            File old=file(dir,i);
            if (old.exists() && (old.length()>LIMIT || now-old.lastModified()>=7*DAY)
                    && !old.delete()) throw new IOException();
        }
        byte[] bytes=boundedLine(line);
        if (current.length()+bytes.length>LIMIT || current.lastModified()/DAY!=now/DAY && current.exists()) {
            for (int i=FILE_COUNT-1;i>=1;i--) {
                File to=file(dir,i), from=file(dir,i-1);
                if (to.exists() && !to.delete()) throw new IOException();
                if (from.exists() && !from.renameTo(to)) throw new IOException();
            }
        }
        try (FileOutputStream out=new FileOutputStream(current,true)) { out.write(bytes); }
    }

    static String id(String s) {
        return s == null ? "-" : s.matches("[A-Za-z0-9_-]{11}") ? s : "?";
    }

    static String order(String[] ids) {
        if (ids==null) return "absent";
        StringBuilder result=new StringBuilder().append(ids.length).append(':');
        for (int i=0;i<Math.min(ids.length,256);i++) result.append(id(ids[i])).append(',');
        if (ids.length>256) result.append("...");
        return result.toString();
    }

    static String videos(List<Video> list) {
        if (list==null) return "0:";
        StringBuilder result=new StringBuilder().append(list.size()).append(':');
        for (int i=0;i<Math.min(list.size(),256);i++) {
            Video v=list.get(i);
            result.append(v==null || v.incognito ? "-" : id(v.videoId)).append(',');
        }
        if (list.size()>256) result.append("...");
        return result.toString();
    }

    static boolean recording() { return enabled && !pendingRemoval && !privatePlayback; }

    static synchronized void event(String action,Video v,long position,String detail) {
        if (!recording() || (v!=null && (v.incognito || !v.isRemote))) return;
        long now=System.currentTimeMillis(), token=epoch;
        String line=now+" elapsed="+android.os.SystemClock.elapsedRealtime()+" "+action+
                " video="+(v==null?"-":id(v.videoId))+" index="+(v==null?-1:v.playlistIndex)+
                " posMs="+position+" "+detail;
        writer.execute(() -> {
            if (token!=epoch || !enabled) return;
            try {
                write(directory(),now,line);
                status="Recording";
            } catch (IOException | RuntimeException e) {
                dropped.incrementAndGet();
                status="Storage unavailable";
            }
        });
    }
}
