package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import com.liskovsoft.mediaserviceinterfaces.data.MediaFormat;
import com.liskovsoft.youtubeapi.formatbuilders.utils.MediaFormatUtils;
import com.liskovsoft.mediaserviceinterfaces.data.MediaItemFormatInfo;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Selects playable file variants without starting a transfer or consulting an activity. */
final class DownloadFormats {
    private DownloadFormats(){}

    static int quality(String label,int width,int height){
        if(label!=null){
            java.util.regex.Matcher match=RESOLUTION.matcher(label);
            if(match.find())return Integer.parseInt(match.group(1));
        }
        return width>0 && width<height?width:Math.max(0,height);
    }
    private static final java.util.regex.Pattern RESOLUTION=java.util.regex.Pattern.compile("^([1-9][0-9]{1,4})[pP]");
    static final class Variant {
        final MediaItemFormatInfo source;
        final MediaFormat video,audio;
        Variant(MediaItemFormatInfo source,MediaFormat video,MediaFormat audio){
            this.source=source;this.video=video;this.audio=audio;
        }
        int getHeight(){return quality(video.getQualityLabel(),video.getWidth(),video.getHeight());}
        long size(){
            long v=sizeOf(video);
            if(audio==null)return v;
            long a=sizeOf(audio);
            return a>0 && v>0 && v<Long.MAX_VALUE-a?v+a:-1;
        }
    }
    private static boolean direct(MediaFormat f){
        return f!=null && !f.isOtf() && f.getFormatType()!=MediaFormat.FORMAT_TYPE_SABR &&
            f.getUrl()!=null && f.getUrl().startsWith("https://");
    }
    // The service appends the track role to the BCP 47 language, e.g. de-DE (original).
    static int audioRank(String preferred,String language,String trackId,String itag){
        String tag=language==null?"":language.trim().toLowerCase(Locale.ROOT);
        boolean original=tag.contains("(original)") || trackId!=null && trackId.endsWith(".4");
        boolean descriptive=tag.contains("(descriptive)") || trackId!=null && trackId.endsWith(".2");
        String code=tag.split(" ",2)[0];
        if(code.isEmpty() && trackId!=null)code=trackId.split("[.]",2)[0];
        code=code.replace('_','-').toLowerCase(Locale.ROOT);
        String wanted=preferred==null?"":preferred.trim().replace('_','-').toLowerCase(Locale.ROOT);
        int match=0;
        if(!wanted.isEmpty() && !descriptive){
            if(wanted.equals(code))match=2;
            else if(wanted.split("-",2)[0].equals(code.split("-",2)[0]))match=1;
        }
        int role=original?4:descriptive?0:tag.contains("(dubbed-auto)")?1:tag.contains("(dubbed)")?2:3;
        return match*10+role*2+("140".equals(itag)?1:0);
    }
    private static int audioRank(String preferred,MediaFormat f){
        return f==null?-1:audioRank(preferred,f.getLanguage(),f.getAudioTrackId(),f.getITag());
    }
    static List<Variant> formats(MediaItemFormatInfo info,String preferred){
        List<Variant> list=new ArrayList<>();
        if(info==null)return list;
        if(info.containsUrlFormats()){
            for(MediaFormat f:info.getUrlFormats())
                if(direct(f) && !MediaFormatUtils.isDash(f))list.add(new Variant(info,f,null));
        }
        List<MediaFormat> tracks=info.getAdaptiveFormats();
        if(tracks!=null){
            MediaFormat audio=null;
            List<MediaFormat> videos=new ArrayList<>();
            for(MediaFormat f:tracks){
                if(f==null || f.getMimeType()==null)continue;
                String mime=f.getMimeType();
                if(mime.startsWith("audio/mp4") && mime.contains("mp4a") && direct(f)){
                    if(audioRank(preferred,f)>audioRank(preferred,audio))audio=f;
                }else if(mime.startsWith("video/mp4") && mime.contains("avc1") && direct(f))videos.add(f);
            }
            if(audio!=null)for(MediaFormat f:videos)list.add(new Variant(info,f,audio));
        }
        return list;
    }
    static boolean discoverMore(Set<Integer> qualities,int cap,int exact){
        if(cap<0)return false;
        if(exact>0)return DownloadNetwork.allowed(cap,exact) && !qualities.contains(exact);
        int count=0;
        for(int h:qualities)if(h>0 && DownloadNetwork.allowed(cap,h))count++;
        return count<2;
    }
    static boolean discoverMore(Set<Integer> qualities,int cap,int height,boolean exact){
        int target=!exact && cap>0 ? Math.min(height,cap) : height;
        return discoverMore(qualities,cap,target);
    }
    static void sort(List<Variant> result,String preferred){
        Collections.sort(result,(a,b)->{
            int order=Integer.compare(b.getHeight(),a.getHeight());
            if(order!=0)return order;
            // Ignore the AAC bitrate tie-break here so direct files still win equal-language ties.
            return Integer.compare(audioRank(preferred,b.audio!=null?b.audio:b.video)/2,
                    audioRank(preferred,a.audio!=null?a.audio:a.video)/2);
        });
    }
    private static long sizeOf(MediaFormat format){
        String length=format.getClen();
        if(length==null || length.isEmpty())length=android.net.Uri.parse(format.getUrl()).getQueryParameter("clen");
        try{
            long size=Long.parseLong(length);
            return size>0?size:-1;
        }catch(NumberFormatException ignored){return -1;}
    }
}
