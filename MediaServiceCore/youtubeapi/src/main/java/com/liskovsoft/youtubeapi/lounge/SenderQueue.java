package com.liskovsoft.youtubeapi.lounge;

import java.util.Arrays;

/** Session-scoped queue, owned on the main thread. An absent list is not an empty list. */
public final class SenderQueue {
    private long revision;
    private int index = -1;
    private String[] ids;

    public boolean hasOrder() { return ids != null && ids.length > 0; }

    public void replace(String[] snapshot, int selected) {
        revision++;
        ids = snapshot == null ? null : snapshot.clone();
        index = selected;
        if (ids != null) {
            for (String id : ids) {
                if (id == null || id.isEmpty() || id.length() > 128 || !id.matches("[a-zA-Z0-9_-]+")) {
                    ids = null;
                    break;
                }
            }
        }
    }

    /** Only keep an old position for a partial update of the same list without a new order. */
    public int updatePosition(String id, int previous, boolean listChanged, String[] snapshot,
                              int selected, String selectedId) {
        replace(snapshot, selectedId == null || selectedId.equals(id) ? selected : -1);
        if (snapshot != null) return indexOf(id);
        if (selected >= 0 && (selectedId == null || selectedId.equals(id))) return selected;
        return listChanged ? -1 : previous;
    }

    /** With no list ID, a position-only update must refer to the existing order. */
    public boolean selectOccurrence(String current, int selected, String selectedId) {
        if (ids == null || selected < 0 || selected >= ids.length || !ids[selected].equals(current) ||
                (selectedId != null && !selectedId.equals(current))) return false;
        index = selected;
        revision++;
        return true;
    }

    // IDs are validated in replace(), so a comma is an unambiguous separator.
    public String snapshot(String current, int occurrence) {
        if (occurrence < 0 || indexOf(current, occurrence) != occurrence || ids.length > 10000) return null;
        StringBuilder out = new StringBuilder();
        for (String id : ids) {
            if (out.length() > 0) out.append(',');
            out.append(id);
            if (out.length() > 262144) return null;
        }
        return out.toString();
    }

    public boolean restore(String saved, String current, int occurrence) {
        if (saved == null || saved.length() > 262144 || occurrence < 0) return false;
        String[] order = saved.split(",", 10001);
        if (order.length > 10000 || occurrence >= order.length || !order[occurrence].equals(current)) return false;
        SenderQueue candidate = new SenderQueue();
        candidate.replace(order, occurrence);
        if (candidate.ids == null) return false;
        replace(order, occurrence);
        return true;
    }

    public long revision() {
        return revision;
    }

    public int indexOf(String id) {
        return indexOf(id, -1);
    }

    public int indexOf(String id, int occurrence) {
        if (ids == null || id == null) return -1;
        if (occurrence >= 0 && occurrence < ids.length && id.equals(ids[occurrence])) return occurrence;
        if (index >= 0 && index < ids.length && id.equals(ids[index])) return index;
        int found = -1;
        for (int i = 0; i < ids.length; i++) {
            if (!id.equals(ids[i])) continue;
            if (found >= 0) return -1; // Wait for an unambiguous sender position.
            found = i;
        }
        return found;
    }

    public String[] from(String id) {
        return from(id, -1);
    }

    public String[] from(String id, int occurrence) {
        int i = indexOf(id, occurrence);
        return i < 0 ? null : Arrays.copyOfRange(ids, i, ids.length);
    }
}
