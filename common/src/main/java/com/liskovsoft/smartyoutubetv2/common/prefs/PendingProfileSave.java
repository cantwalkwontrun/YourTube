package com.liskovsoft.smartyoutubetv2.common.prefs;

import com.liskovsoft.smartyoutubetv2.common.utils.Utils;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/** Flush edits before switching profiles. Only immutable snapshots survive a failed flush. */
final class PendingProfileSave implements Runnable {
    interface Snapshot { String serialize(); }

    private final AppPrefs prefs;
    private final String key;
    private final Snapshot snapshot;
    private final Map<String, String> failed = new HashMap<>();
    private final Runnable retry = this::retryFailed;
    private boolean pending;

    PendingProfileSave(AppPrefs prefs, String key, Snapshot snapshot) {
        this.prefs = prefs;
        this.key = key;
        this.snapshot = snapshot;
    }

    String read() {
        String unsaved = failed.get(prefs.profileStorageKey(key));
        return unsaved != null ? unsaved : prefs.getProfileData(key);
    }

    // PIN and child-mode changes roll back on failure and must never be retried.
    boolean commitNow() {
        String target = prefs.profileStorageKey(key);
        if (!prefs.writeAppData(target, snapshot.serialize())) return false;
        failed.remove(target);
        return true;
    }

    void schedule(long delayMs) {
        pending = true;
        Utils.postDelayed(this, delayMs);
    }

    void flush() {
        Utils.removeCallbacks(this);
        retryFailed();
        run();
    }

    @Override public void run() {
        if (!pending) return;
        pending = false;
        String target = prefs.profileStorageKey(key);
        String data = snapshot.serialize();
        if (prefs.writeAppData(target, data)) {
            failed.remove(target);
        } else {
            failed.put(target, data);
            // One timed attempt. Subsequent profile changes and backups also retry.
            Utils.postDelayed(retry, 2_000);
        }
    }

    private void retryFailed() {
        if (failed.isEmpty()) return;
        String newer = pending ? prefs.profileStorageKey(key) : null;
        Iterator<Map.Entry<String, String>> entries = failed.entrySet().iterator();
        while (entries.hasNext()) {
            Map.Entry<String, String> entry = entries.next();
            if (entry.getKey().equals(newer)) continue;
            if (prefs.writeAppData(entry.getKey(), entry.getValue())) entries.remove();
        }
    }
}
