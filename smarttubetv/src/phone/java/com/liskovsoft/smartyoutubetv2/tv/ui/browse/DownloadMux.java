package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.media.MediaCodec;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.media.MediaMuxer;
import android.os.Build;
import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;

/** Copy compressed AVC and AAC samples into a local MP4 without re-encoding. */
final class DownloadMux {
    private static final int MAX_SAMPLE=32*1024*1024;
    private DownloadMux(){}

    interface Owner { void check() throws IOException; }
    interface Progress { void report(int percent); }
    static void join(File video,File audio,File output,Owner owner,Progress progress) throws IOException {
        if(output.getCanonicalFile().equals(video.getCanonicalFile()) ||
                output.getCanonicalFile().equals(audio.getCanonicalFile()))throw new IOException("Invalid output");
        long total=video.length()+audio.length();
        Guard guard=new Guard(owner,output,total);
        guard.check(total);
        boolean complete=false;
        try{
            MediaExtractor picture=new MediaExtractor();
            try{
                MediaExtractor sound=new MediaExtractor();
                try{
                    MediaFormat vf=select(picture,video,"video/avc");
                    MediaFormat af=select(sound,audio,"audio/mp4a-latm");
                    MediaMuxer mux=new MediaMuxer(output.getAbsolutePath(),MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
                    try{
                        if(vf.containsKey("rotation-degrees"))mux.setOrientationHint(vf.getInteger("rotation-degrees"));
                        int vi=mux.addTrack(vf),ai=mux.addTrack(af);
                        mux.start();
                        interleave(mux,picture,vi,sound,ai,vf,total,progress,guard);
                        guard.check(0);
                        mux.stop();
                    }finally{
                        // A failed stop during release must not mask cancellation or low space.
                        try{mux.release();}catch(RuntimeException ignored){}
                    }
                }finally{sound.release();}
            }finally{picture.release();}
            guard.check(0);
            complete=true;
        }catch(RuntimeException error){
            guard.check(0);
            throw new IOException("Could not combine video and audio",error);
        }finally{
            if(!complete)output.delete();
        }
    }

    static void checkSpace(long available,long remaining,long total) throws PhoneDownloads.StorageFull {
        long margin=Math.max(4L*1024*1024,total/50);
        if(PhoneDownloads.budget(available)-margin<remaining)throw new PhoneDownloads.StorageFull();
    }
    private static final class Guard {
        final Owner owner;
        final File output;
        final long total;
        Guard(Owner owner,File output,long total){this.owner=owner;this.output=output;this.total=total;}
        void check(long remaining) throws IOException {
            owner.check();
            checkSpace(new android.os.StatFs(output.getParent()).getAvailableBytes(),remaining,total);
        }
    }

    private static MediaFormat select(MediaExtractor source,File file,String mime) throws IOException {
        source.setDataSource(file.getAbsolutePath());
        for(int i=0;i<source.getTrackCount();i++){
            MediaFormat format=source.getTrackFormat(i);
            if(!mime.equals(format.getString(MediaFormat.KEY_MIME)))continue;
            source.selectTrack(i);
            if(source.getSampleTime()>=0)return format;
            source.unselectTrack(i);
        }
        throw new IOException("Missing track "+mime);
    }

    private static void interleave(MediaMuxer mux,MediaExtractor video,int vi,MediaExtractor audio,int ai,
                                   MediaFormat vf,long total,Progress progress,Guard guard) throws IOException {
        long written=0,nextCheck=0,nextTime=0;
        int last=0;
        int capacity=Build.VERSION.SDK_INT>=28?1024*1024:4*1024*1024;
        if(vf.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE))
            capacity=Math.max(capacity,Math.min(MAX_SAMPLE,vf.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE)));
        ByteBuffer data=ByteBuffer.allocateDirect(capacity);
        MediaCodec.BufferInfo info=new MediaCodec.BufferInfo();
        long vt=video.getSampleTime(),at=audio.getSampleTime();
        while(vt>=0 || at>=0){
            if(Thread.currentThread().isInterrupted())throw new IOException("Cancelled");
            boolean picture=at<0 || (vt>=0 && vt<=at);
            MediaExtractor input=picture?video:audio;
            int flags=input.getSampleFlags();
            if((flags&MediaExtractor.SAMPLE_FLAG_ENCRYPTED)!=0)throw new IOException("Encrypted sample");
            if(Build.VERSION.SDK_INT>=28){
                long size=input.getSampleSize();
                if(size>MAX_SAMPLE)throw new IOException("Oversized sample");
                if(size>data.capacity())data=ByteBuffer.allocateDirect((int)size);
            }
            data.clear();
            int bytes=input.readSampleData(data,0);
            if(bytes<=0)throw new IOException("Invalid sample");
            int key=(flags&MediaExtractor.SAMPLE_FLAG_SYNC)!=0?MediaCodec.BUFFER_FLAG_KEY_FRAME:0;
            info.set(0,bytes,picture?vt:at,key);
            long now=android.os.SystemClock.elapsedRealtime();
            if(written+bytes>=nextCheck || now>=nextTime){
                guard.check(Math.max(bytes,total-written));
                nextCheck=written+bytes+1024*1024;
                nextTime=now+250;
            }
            mux.writeSampleData(picture?vi:ai,data,info);
            written+=bytes;
            int percent=PhoneDownloads.transferPercent(written,total);
            if(percent>last){last=percent;progress.report(percent);}
            long next=input.advance()?input.getSampleTime():-1;
            if(picture)vt=next;else at=next;
        }
    }
}
