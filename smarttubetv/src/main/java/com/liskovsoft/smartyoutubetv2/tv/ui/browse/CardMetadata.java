package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Formats author, view count and upload age consistently across card layouts. */
public final class CardMetadata {
    public static final int CHANNEL = 0xffdedfe4, VIEWS = 0xffb4b6bf;
    private static final Pattern NUMBER = Pattern.compile("(?i)[0-9][0-9., ]*[KMB]?");
    private static final Pattern VIEW_COUNT = Pattern.compile("(?i)[0-9][0-9, .]* views?");
    private static final Pattern COUNT = Pattern.compile(
        "(?i)(?:^|[•·∙⋅|])\\s*((?:no|[0-9][0-9., ]*[KMB]?)\\s+(?:views?|watching))\\b");
    public final String channel, views, stats, channelId;
    private final String age;
    public final boolean verified;
    public CardMetadata(Video video) {
        this(video.getAuthor(), video.mediaItem == null ? null : video.mediaItem.getCardViews(), video.getSecondTitle(),
            video.isUpcoming || video.isLive ? "" : upload(video.mediaItem == null ? -1 : video.mediaItem.getPublishedDate(),
                FeedOptions.uploadText(video), System.currentTimeMillis()), video.isAuthorVerified);
    }

    static String upload(long timestamp, String source, long now) {
        if (timestamp > 1_000_000_000L && timestamp < 10_000_000_000L) timestamp *= 1000;
        if (timestamp <= 1_000_000_000_000L) {
            String text = FeedFilter.ageText(source);
            if (text == null) return "";
            timestamp = FeedFilter.absolute(text);
            if (timestamp < 0) return text;
            if (now == 0) return "";
            if (!text.endsWith("Z")) {
                long days = now / 86400000L - timestamp / 86400000L;
                if (days <= 0) return days == 0 ? "Today" : "";
                timestamp = now - days * 86400000L;
            }
        }
        if (timestamp > now) return "";
        long seconds = (now - timestamp) / 1000;
        if (seconds < 60) return "Just now";
        if (seconds < 3600) return ago(seconds / 60, "minute");
        if (seconds < 86400) return ago(seconds / 3600, "hour");
        long days = seconds / 86400;
        if (days < 7) return ago(days, "day");
        if (days < 30) return ago(days / 7, "week");
        if (days < 365) return ago(Math.min(11, days / 30), "month");
        return ago(days / 365, "year");
    }
    private static String ago(long count, String unit) {
        return count + " " + unit + (count == 1 ? " ago" : "s ago");
    }
    private static String clean(CharSequence text) {
        return text == null ? "" : text.toString().replace('\u00a0',' ').replace('\u202f',' ')
                .replace("\u200e","").replace("\u200f","").trim();
    }
    CardMetadata(String name, CharSequence count, CharSequence subtitle) {
        this(name,count,subtitle,"");
    }
    CardMetadata(String name, CharSequence count, CharSequence subtitle, String age) {
        this(name,count,subtitle,age,false);
    }
    CardMetadata(String name, CharSequence count, CharSequence subtitle, String age, boolean verified) {
        this(name,count,subtitle,age,verified,null);
    }
    public CardMetadata(String name, CharSequence count, CharSequence subtitle, String age, boolean verified, String channelId) {
        this.channelId=channelId;
        this.verified=verified;
        String author = clean(name);
        String details = clean(subtitle);
        Matcher m = COUNT.matcher(details);
        String value = clean(count);
        if (m.find()) {
            if (value.isEmpty() || COUNT.matcher(value).find()) value = m.group(1);
            if (author.isEmpty() || author.equals(details) || COUNT.matcher(author).find())
                author = details.substring(0,m.start()).trim();
        }
        if (COUNT.matcher(author).find() || author.equals(value)) author = "";
        channel = author;
        if(NUMBER.matcher(value).matches())value+=value.equals("1")?" view":" views";
        value=shortViews(value);
        views = value;
        this.age=age==null?"":age;
        stats = value.isEmpty() ? this.age : this.age.isEmpty() ? value : value + " ∙ " + this.age;
    }
    String watchStats(String likeCount) {
        String likes=clean(likeCount);
        if(NUMBER.matcher(likes).matches())likes+=likes.equals("1")?" like":" likes";
        StringBuilder result=new StringBuilder();
        for(String part:new String[]{views,likes,age}){
            if(part.isEmpty())continue;
            if(result.length()>0)result.append("  ");
            result.append(part);
        }
        return result.toString();
    }
    private static String shortViews(String value){
        if(!VIEW_COUNT.matcher(value).matches())return value;
        String digits=value.substring(0,value.lastIndexOf(' ')).replace(",","").replace(" ","").replace(".","");
        if(digits.length()<4)return value;
        if(digits.length()>18)return value;
        double number=Long.parseLong(digits);
        int unit=-1;
        while(number>=999.5 && unit<2){number/=1000;unit++;}
        if(unit<0)return value;
        long tenths=number<10?Math.round(number*10):Math.round(number)*10;
        return (tenths/10)+(tenths%10==0?"":"."+tenths%10)+"KMB".charAt(unit)+" views";
    }
    String bylineStats(boolean compact,boolean shortest){
        String count=views;
        String time=age;
        if(compact && age.endsWith(" ago")){
            String stem=age.substring(0,age.length()-4);
            int split=stem.lastIndexOf(' ');
            if(split>=0){
                String unit=stem.substring(split+1);
                if(unit.endsWith("s"))unit=unit.substring(0,unit.length()-1);
                switch(unit){
                    case "minute": stem=stem.substring(0,split)+"m";break;
                    case "hour": stem=stem.substring(0,split)+"h";break;
                    case "day": stem=stem.substring(0,split)+"d";break;
                    case "week": stem=stem.substring(0,split)+"w";break;
                    case "month": stem=stem.substring(0,split)+"mo";break;
                    case "year": stem=stem.substring(0,split)+"y";break;
                }
            }
            time=shortest?stem:stem+" ago";
        }
        String suffix=count.isEmpty()?time:time.isEmpty()?count:count+" ∙ "+time;
        return channel.isEmpty() || suffix.isEmpty()?suffix:"∙ "+suffix;
    }
    public String description() {
        return channel.isEmpty() ? stats : stats.isEmpty() ? channel : channel + " ∙ " + stats;
    }
}
