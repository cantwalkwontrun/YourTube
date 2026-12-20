package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

final class PhoneCardInfo {
    private PhoneCardInfo() {}

    static String describe(Video video,CardMetadata meta,boolean compact){
        String date=video.isUpcoming || video.isLive ? "" : upload(
            video.mediaItem==null?-1:video.mediaItem.getPublishedDate(),
            FeedOptions.uploadText(video),System.currentTimeMillis());
        return combine(compact?"":meta.channel,meta.views,date.replace(' ','\u00a0'));
    }

    static String combine(String channel,String views,String date){
        StringBuilder text=new StringBuilder();
        for(String field:new String[]{channel,views,date}){
            if(field==null || field.isEmpty() || text.toString().equals(field))continue;
            if(text.length()>0)text.append("  \u00b7  ");
            text.append(field);
        }
        return text.toString();
    }

    static String upload(long timestamp,String source,long now){
        if(timestamp>1_000_000_000L && timestamp<10_000_000_000L)timestamp*=1000;
        if(timestamp>1_000_000_000_000L && timestamp<=now)
            return new SimpleDateFormat("d MMM yyyy",Locale.UK).format(new Date(timestamp));
        String text=FeedFilter.ageText(source);
        if(text==null)return "";
        if(text.matches("\\d{4}-\\d{2}-\\d{2}.*")){
            SimpleDateFormat format=new SimpleDateFormat("d MMM yyyy",Locale.UK);
            SimpleDateFormat iso=new SimpleDateFormat("yyyy-MM-dd",Locale.US);
            TimeZone utc=TimeZone.getTimeZone("UTC");
            iso.setTimeZone(utc);
            format.setTimeZone(utc);
            try{return format.format(iso.parse(text.substring(0,10)));}
            catch(java.text.ParseException ignored){return "";}
        }
        return text;
    }
}
