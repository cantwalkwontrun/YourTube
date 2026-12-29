package com.liskovsoft.smartyoutubetv2.common.exoplayer.selector;

import android.content.Context;
import android.util.Pair;

import com.google.android.exoplayer2.Format;
import com.google.android.exoplayer2.source.TrackGroup;
import com.google.android.exoplayer2.source.TrackGroupArray;
import com.google.android.exoplayer2.trackselection.DefaultTrackSelector;
import com.google.android.exoplayer2.trackselection.TrackSelection;
import com.google.android.exoplayer2.util.MimeTypes;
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

import static org.junit.Assert.assertEquals;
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

    @Test public void mergedSourceKeepsHlsWebVttSelectableWithoutCodecOrBitrate() {
        TrackSelectorManager manager = new TrackSelectorManager(context);
        manager.setMergedSource(true);
        Format captions = Format.createTextContainerFormat("subs:fr", "French", MimeTypes.APPLICATION_M3U8,
                MimeTypes.TEXT_VTT, null, Format.NO_VALUE, 0, 0, "fr");
        MediaTrack requested = MediaTrack.forRendererIndex(TrackSelectorManager.RENDERER_INDEX_SUBTITLE);
        requested.format = captions;
        manager.selectTrack(requested);
        Pair<TrackSelection.Definition, MediaTrack> selection = manager.onSelectSubtitleTrack(
                new TrackGroupArray(new TrackGroup(captions)), DefaultTrackSelector.Parameters.DEFAULT);
        assertNotNull(selection);
        assertSame(captions, selection.first.group.getFormat(selection.first.tracks[0]));
        assertEquals(2, manager.getSubtitleTracks().size()); // Off and French
    }

    @Test public void mergedSourceStillFiltersIncompleteAudioAndVideo() {
        TrackSelectorManager manager = new TrackSelectorManager(context);
        manager.setMergedSource(true);
        TrackGroup audioGroup = new TrackGroup(Format.createAudioSampleFormat("audio", "audio/mp4a-latm",
                null, 128_000, Format.NO_VALUE, 2, 44_100, null, null, 0, "en"));
        TrackGroup videoGroup = new TrackGroup(Format.createVideoSampleFormat("video", "video/avc",
                "avc1.640028", Format.NO_VALUE, Format.NO_VALUE, 1920, 1080, 30, null, null));
        manager.updateAudioTrackSelection(new TrackGroupArray(audioGroup), DefaultTrackSelector.Parameters.DEFAULT,
                new TrackSelection.Definition(audioGroup, 0));
        manager.updateVideoTrackSelection(new TrackGroupArray(videoGroup), DefaultTrackSelector.Parameters.DEFAULT,
                new TrackSelection.Definition(videoGroup, 0));
        // Only the automatic option remains for each renderer.
        assertEquals(1, manager.getAudioTracks().size());
        assertEquals(1, manager.getVideoTracks().size());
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
