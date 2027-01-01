package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import java.util.Set;
import java.util.HashSet;

// VideoGroup continuations replay earlier pages. Keep explicit dismissals until refresh.
final class HomeDismissals {
    private final Set<String> videos=new HashSet<>(), channels=new HashSet<>();
    void video(String id) { videos.add(id); }
    void channel(String id) { channels.add(id); }
    boolean contains(String video,String channel) {
        return videos.contains(video) || channels.contains(channel);
    }
    void clear() {
        videos.clear();
        channels.clear();
    }
}
