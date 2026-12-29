package com.liskovsoft.youtubeapi.playlistgroups;

import com.liskovsoft.mediaserviceinterfaces.data.MediaItem;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Parse a library total for display. Only plain integer totals can invalidate a cached size. */
public final class PlaylistCounts {
    private PlaylistCounts() {}

    private static final String NUMBER="(\\p{Nd}+(?:[,.\\u066b\\u066c\\u00a0\\u202f ]\\p{Nd}+)*(?:[KkMm])?\\+?)";
    private static final Pattern BADGE=Pattern.compile("^"+NUMBER+"$");
    // A localized videoCountText may share a subtitle with dates and view counts.
    // Only a dedicated badge can supply an unlabelled number.
    private static final String VIDEO_UNITS="v[ií]d[eé]os?|فيديو(?:هات|ً?ا)?|видео|відео|वीडियो";
    private static final String EPISODE_UNITS="[eé]pisodes?|Folgen?|حلق(?:ة|ات)";
    private static final Pattern TOTAL=Pattern.compile("(?:^|[·•|])\\s*"+NUMBER+
            "(?:\\s+(?:"+VIDEO_UNITS+"|"+EPISODE_UNITS+"|tracks?|songs?)|\\s*(?:本の動画|部影片|个视频|개 동영상))\\b",
            Pattern.CASE_INSENSITIVE|Pattern.UNICODE_CASE);
    private static final Pattern PODCAST=Pattern.compile("(?i)\\bpodcasts?\\b");

    private static final Pattern EPISODES=Pattern.compile("\\p{Nd}\\s+(?:"+EPISODE_UNITS+")\\b",
            Pattern.CASE_INSENSITIVE|Pattern.UNICODE_CASE);

    public static boolean podcast(CharSequence text){
        return text!=null && (PODCAST.matcher(text).find() || EPISODES.matcher(normalize(text)).find());
    }

    private static String normalize(CharSequence text){
        return text.toString().replace("\u200e","").replace("\u200f","").replace("\u061c","")
                .replace('\u00a0',' ').replace('\u202f',' ').trim();
    }

    public static String count(MediaItem item){
        String badge=item.getBadgeText();
        if(badge!=null){
            badge=normalize(badge);
            if(BADGE.matcher(badge).matches())return badge;
        }
        for(CharSequence field:new CharSequence[]{badge,item.getCardViews(),item.getSecondTitle()}){
            if(field==null)continue;
            Matcher match=TOTAL.matcher(normalize(field));
            if(match.find())return match.group(1);
        }
        return "";
    }
}
