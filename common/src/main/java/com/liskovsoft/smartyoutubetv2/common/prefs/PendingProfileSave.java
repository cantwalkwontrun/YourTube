package com.liskovsoft.smartyoutubetv2.common.prefs;

import com.liskovsoft.smartyoutubetv2.common.utils.Utils;

/** Coalesce settings edits, but always write them before AppPrefs changes the destination. */
final class PendingProfileSave implements Runnable {
    private final Runnable save;
    private boolean pending;

    PendingProfileSave(Runnable save) {
        this.save = save;
    }

    void schedule(long delayMs) {
        pending = true;
        Utils.postDelayed(this, delayMs);
    }

    void flush() {
        Utils.removeCallbacks(this);
        run();
    }

    @Override public void run() {
        if (!pending) return;
        pending = false;
        save.run();
    }
}
