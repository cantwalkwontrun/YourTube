package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Application;
import android.content.Context;

import com.liskovsoft.smartyoutubetv2.common.R;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.OptionCategory;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.OptionItem;
import com.liskovsoft.smartyoutubetv2.common.exoplayer.selector.FormatItem;
import com.liskovsoft.smartyoutubetv2.common.prefs.PlayerData;
import com.liskovsoft.smartyoutubetv2.common.utils.AppDialogUtil;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28, application=Application.class)
public class VideoPresetSettingsTest {
    private static OptionItem option(OptionCategory category, String title) {
        for (OptionItem item : category.options) {
            if (item.getTitle().toString().replaceAll("\\s+", " ").equals(title)) return item;
        }
        throw new AssertionError("Missing video preset " + title);
    }

    @Test public void selectingOrDisablingPresetSupersedesTemporaryTrackBeforePlaybackCallback() {
        Context context = RuntimeEnvironment.getApplication();
        PlayerData data = PlayerData.instance(context);
        FormatItem original = data.getFormat(FormatItem.TYPE_VIDEO);
        FormatItem temporary = data.getTempVideoFormat();
        boolean legacy = data.isLegacyCodecsForced();
        try {
            String disabled = context.getString(R.string.option_disabled);
            for (String title : new String[]{"1080p 30fps avc", disabled}) {
                data.setTempVideoFormat(FormatItem.VIDEO_SD_AVC_30);
                int[] calls = {0};
                OptionCategory presets = AppDialogUtil.createVideoPresetsCategory(context, () -> {
                    assertNull(data.getTempVideoFormat());
                    FormatItem selected = data.getFormat(FormatItem.TYPE_VIDEO);
                    if (title.equals(disabled)) {
                        assertSame(data.getDefaultVideoFormat(), selected);
                    } else {
                        assertTrue(selected.isPreset());
                        assertEquals(1080, selected.getHeight());
                    }
                    calls[0]++;
                });
                option(presets, title).onSelect(true);
                assertEquals(1, calls[0]);
                assertTrue(option(AppDialogUtil.createVideoPresetsCategory(context), title).isSelected());
            }
        } finally {
            data.setFormat(original);
            data.setTempVideoFormat(temporary);
            data.setLegacyCodecsForced(legacy);
        }
    }
}
