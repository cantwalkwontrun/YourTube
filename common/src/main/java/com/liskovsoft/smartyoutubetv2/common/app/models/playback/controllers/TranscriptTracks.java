package com.liskovsoft.smartyoutubetv2.common.app.models.playback.controllers;

import com.liskovsoft.mediaserviceinterfaces.data.MediaSubtitle;
import java.util.List;
import java.util.Locale;

/** Scores candidate subtitle tracks before the transcript request starts. */
public final class TranscriptTracks {
    private TranscriptTracks() {}

    public static MediaSubtitle choose(List<MediaSubtitle> tracks, Locale locale) {
        MediaSubtitle best = null;
        int bestScore = -1;
        if (tracks != null) for (MediaSubtitle track : tracks) {
            if (track == null || track.getBaseUrl() == null || track.getBaseUrl().trim().isEmpty()) continue;
            int score = score(track.getLanguageCode(), locale);
            if (score > bestScore) {
                best = track;
                bestScore = score;
            }
        }
        return best;
    }

    static int score(String language, Locale locale) {
        if (language == null || locale.getLanguage().isEmpty()) return 0;
        String code = language.trim().replace('_', '-').toLowerCase(Locale.ROOT);
        String base = locale.getLanguage().toLowerCase(Locale.ROOT);
        if (code.equals(base + "-" + locale.getCountry().toLowerCase(Locale.ROOT))) return 3;
        if (code.equals(base)) return 2;
        return code.startsWith(base + "-") ? 1 : 0;
    }
}
