package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import com.liskovsoft.mediaserviceinterfaces.data.PlaylistInfo;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Objects;

/**
 * Reopening the picker can hit an older replica just after a confirmed save.
 * Keep only recent successful edits for the displayed account. Never feed this
 * back into the service that confirms a write or checks playlist ownership.
 */
final class PlaylistChecks {
    private static final int LIMIT = 256;
    private static final long WINDOW_MS = 15_000;
    private String account;
    private long generation;
    private final LinkedHashMap<String, Edit> recent = new LinkedHashMap<>();

    private static final class Edit {
        final long order, time;
        final boolean selected;

        Edit(long order, long time, boolean selected) {
            this.order = order;
            this.time = time;
            this.selected = selected;
        }
    }

    private void scope(String owner, long revision) {
        if (generation != revision || !Objects.equals(account, owner)) {
            recent.clear();
            account = owner;
            generation = revision;
        }
    }

    void confirmed(String owner, long revision, String video, String playlist, boolean selected, long order, long now) {
        scope(owner, revision);
        String key = video + "/" + playlist;
        Edit previous = recent.get(key);
        if (previous != null && previous.order > order) return;
        recent.remove(key);
        recent.put(key, new Edit(order, now, selected));
        if (recent.size() > LIMIT) recent.remove(recent.keySet().iterator().next());
    }

    List<PlaylistInfo> forPicker(String owner, long revision, String video, List<PlaylistInfo> items, long now) {
        scope(owner, revision);
        if (recent.isEmpty()) return items;
        List<PlaylistInfo> rows = new ArrayList<>(items.size());
        for (PlaylistInfo item : items) {
            String key = video + "/" + item.getPlaylistId();
            Edit edit = recent.get(key);
            if (edit != null && now - edit.time >= WINDOW_MS) {
                recent.remove(key);
                edit = null;
            }
            rows.add(edit == null || edit.selected == item.isSelected() ? item : checked(item, edit.selected));
        }
        return rows;
    }

    // Snapshot the displayed baseline so Done applies only actual toggles.
    private static PlaylistInfo checked(PlaylistInfo item, boolean selected) {
        return new PlaylistInfo() {
            public String getPlaylistId() { return item.getPlaylistId(); }
            public String getTitle() { return item.getTitle(); }
            public boolean isSelected() { return selected; }
            public int getSize() { return item.getSize(); }
            public int getCurrentIndex() { return item.getCurrentIndex(); }
        };
    }
}
