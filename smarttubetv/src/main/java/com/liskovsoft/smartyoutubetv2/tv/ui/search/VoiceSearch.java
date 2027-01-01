package com.liskovsoft.smartyoutubetv2.tv.ui.search;

import android.content.Context;
import android.content.Intent;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;

import com.liskovsoft.smartyoutubetv2.common.prefs.SearchData;
import com.liskovsoft.smartyoutubetv2.tv.ui.browse.FeedOptions;

/** Checks recognizer availability separately from the user's voice search preference. */
public final class VoiceSearch {
    private VoiceSearch() {}

    public static boolean enabled(Context context) {
        return FeedOptions.voiceAllowed(context) && available(context);
    }

    public static boolean available(Context context) {
        if (context == null) return false;
        try {
            switch (SearchData.instance(context).getSpeechRecognizerType()) {
                case SearchData.SPEECH_RECOGNIZER_INTENT:
                    return new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                            .resolveActivity(context.getPackageManager()) != null;
                case SearchData.SPEECH_RECOGNIZER_SYSTEM:
                case SearchData.SPEECH_RECOGNIZER_GOTEV:
                    return SpeechRecognizer.isRecognitionAvailable(context);
                default:
                    return false;
            }
        } catch (SecurityException | IllegalStateException | IllegalArgumentException | NullPointerException unavailable) {
            return false;
        }
    }
}
