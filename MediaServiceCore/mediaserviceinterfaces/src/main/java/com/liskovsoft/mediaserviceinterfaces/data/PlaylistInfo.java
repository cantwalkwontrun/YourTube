package com.liskovsoft.mediaserviceinterfaces.data;

/** Use membership when distinguishing an unchecked playlist from an unknown result. */
public interface PlaylistInfo {
    String getTitle();
    String getPlaylistId();
    boolean isSelected();
    /** Null when the response did not establish membership. Legacy rows have explicit checkbox states. */
    @androidx.annotation.Nullable
    default Boolean getMembership() { return isSelected(); }
    int getSize();
    int getCurrentIndex();
}
