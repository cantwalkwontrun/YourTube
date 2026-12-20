package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class CardMetadata {
    public static final int CHANNEL = 0xffdedfe4, VIEWS = 0xffb4b6bf;
    private static final Pattern COUNT = Pattern.compile(
        "(?i)(?:^|[•·|])\\s*((?:no|[0-9][0-9., ]*[KMB]?)\\s+(?:views?|watching))\\b");
    public final String channel, views;
    public CardMetadata(Video video) {
        this(video.getAuthor(), video.mediaItem == null ? null : video.mediaItem.getCardViews(), video.getSecondTitle());
    }
    private static String clean(CharSequence text) {
        return text == null ? "" : text.toString().replace('\u00a0',' ').replace('\u202f',' ')
                .replace("\u200e","").replace("\u200f","").trim();
    }
    CardMetadata(String name, CharSequence count, CharSequence subtitle) {
        String author = clean(name);
        String details = clean(subtitle);
        Matcher m = COUNT.matcher(details);
        String value = clean(count);
        if (m.find()) {
            if (value.isEmpty() || COUNT.matcher(value).find()) value = m.group(1);
            if (author.isEmpty() || author.equals(details)) author = details.substring(0,m.start()).trim();
        }
        if (COUNT.matcher(author).find() || author.equals(value)) author = "";
        channel = author;
        views = value;
    }
    public String description() {
        return channel.isEmpty() ? views : views.isEmpty() ? channel : channel + "\n" + views;
    }
}
