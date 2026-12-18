package androidx.leanback.widget;

import android.view.inputmethod.EditorInfo;
import java.util.List;

final class SearchInput {
    enum Action { SUBMIT, DISMISS, VOICE, UNHANDLED }

    private SearchInput() {}

    static Action action(int action, boolean voiceVisible) {
        switch (action) {
            case EditorInfo.IME_ACTION_SEARCH:
            case EditorInfo.IME_ACTION_DONE:
            case EditorInfo.IME_NULL:
                return Action.SUBMIT;
            case EditorInfo.IME_ACTION_GO:
                // Leanback's voiceDismiss keyboards use Go for the microphone.
                return voiceVisible ? Action.VOICE : Action.SUBMIT;
            case EditorInfo.IME_ACTION_NONE:
                return Action.DISMISS;
            default:
                return Action.UNHANDLED;
        }
    }

    static String transcript(List<String> matches) {
        if (matches == null || matches.isEmpty()) return null;
        String first = matches.get(0);
        return first == null || first.trim().isEmpty() ? null : first;
    }
}
