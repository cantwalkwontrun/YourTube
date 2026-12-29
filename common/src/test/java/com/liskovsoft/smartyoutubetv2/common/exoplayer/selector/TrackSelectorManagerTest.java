package com.liskovsoft.smartyoutubetv2.common.exoplayer.selector;

import android.content.Context;
import android.util.Pair;

import com.google.android.exoplayer2.Format;
import com.google.android.exoplayer2.source.TrackGroup;
import com.google.android.exoplayer2.source.TrackGroupArray;
import com.google.android.exoplayer2.trackselection.DefaultTrackSelector;
import com.google.android.exoplayer2.trackselection.TrackSelection;
import com.liskovsoft.smartyoutubetv2.common.exoplayer.selector.track.AudioTrack;
import com.liskovsoft.smartyoutubetv2.common.exoplayer.selector.track.MediaTrack;
import com.liskovsoft.smartyoutubetv2.common.prefs.PlayerData;
import com.liskovsoft.smartyoutubetv2.common.prefs.PlayerTweaksData;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.LooperMode;

import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertSame;

@RunWith(RobolectricTestRunner.class)
@LooperMode(LooperMode.Mode.PAUSED)
@Config(sdk = 28, manifest = Config.NONE)
public class TrackSelectorManagerTest {
    private final Context context = RuntimeEnvironment.getApplication();
    private final Format original = audio("en (original)");
    private final Format dub = audio("es (dubbed)");

    private static Format audio(String language) {
        // A DASH representation ID can be the same itag in each language group.
        return Format.createAudioSampleFormat("140", "audio/mp4a-latm", "mp4a.40.2",
                128_000, Format.NO_VALUE, 2, 44_100, null, null, 0, language);
    }

    @Test public void explicitTrackWinsOverSavedLanguage() {
        checkSelection("en", dub, false, dub);
        checkSelection("es", original, false, original);
    }

    @Test public void savedFormatUsesPreferredLanguageAndFallsBackToOriginal() {
        checkSelection("es", original, true, dub);
        checkSelection("", dub, true, original);
        checkSelection("fr", dub, true, original);
    }

    private void checkSelection(String language, Format requested, boolean saved, Format expected) {
        PlayerTweaksData.instance(context).setAllFormatsUnlocked(true);
        PlayerData.instance(context).setAudioLanguage(language);
        for (Format first : new Format[]{original, dub}) {
            Format second = first == original ? dub : original;
            TrackGroupArray groups = new TrackGroupArray(new TrackGroup(first), new TrackGroup(second));
            TrackSelectorManager manager = new TrackSelectorManager(context);
            AudioTrack track = new AudioTrack(TrackSelectorManager.RENDERER_INDEX_AUDIO);
            track.format = requested;
            track.isSaved = saved;
            manager.selectTrack(track);
            Pair<TrackSelection.Definition, MediaTrack> selection =
                    manager.onSelectAudioTrack(groups, DefaultTrackSelector.Parameters.DEFAULT);
            assertNotNull(selection);
            assertSame(expected, selection.first.group.getFormat(selection.first.tracks[0]));
            assertSame(expected, selection.second.format);
        }
    }
}
