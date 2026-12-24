package com.liskovsoft.smartyoutubetv2.common.misc;

import android.app.Application;
import android.view.KeyEvent;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;
import static android.view.KeyEvent.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, application = Application.class)
public class KeyTranslatorTest {
    private static final class Translator extends KeyTranslator {
        int mode, ratings;
        protected void initKeyMapping() {
            if (mode == 1) getKeyMapping().put(KEYCODE_PAGE_UP, KEYCODE_MEDIA_NEXT);
        }
        protected void initActionMapping() {
            if (mode == 0) getActionMapping().put(KEYCODE_PAGE_UP, () -> ratings++);
        }
    }

    @Test public void reapplyDropsOldActionMappingAndPress() {
        Translator translator = new Translator();
        KeyEvent down = new KeyEvent(ACTION_DOWN, KEYCODE_PAGE_UP);
        KeyEvent up = new KeyEvent(ACTION_UP, KEYCODE_PAGE_UP);
        translator.apply();
        assertNull(translator.translate(down));
        translator.mode = 1;
        translator.apply();
        assertSame(up, translator.translate(up));
        assertEquals(KEYCODE_MEDIA_NEXT, translator.translate(down).getKeyCode());
        assertEquals(KEYCODE_MEDIA_NEXT, translator.translate(up).getKeyCode());
        translator.mode = 2;
        translator.apply();
        assertSame(down, translator.translate(down));
        assertEquals(1, translator.ratings);
    }

    @Test public void speedKeysKeepTheirDirectionAfterChangingSpeedLists() {
        float[] steps = com.liskovsoft.smartyoutubetv2.common.utils.Utils.SPEED_LIST_SHORT;
        assertEquals(1.75f, PlayerKeyTranslator.stepSpeed(steps, 1.6f, true), 0f);
        assertEquals(1.5f, PlayerKeyTranslator.stepSpeed(steps, 1.6f, false), 0f);
        assertEquals(1.75f, PlayerKeyTranslator.stepSpeed(steps, 1.5f, true), 0f);
        assertEquals(1.25f, PlayerKeyTranslator.stepSpeed(steps, 1.5f, false), 0f);
        assertEquals(1.25f, PlayerKeyTranslator.stepSpeed(steps, -1f, true), 0f);
        assertEquals(0.25f, PlayerKeyTranslator.stepSpeed(steps, 0.25f, false), 0f);
        assertEquals(4f, PlayerKeyTranslator.stepSpeed(steps, 4f, true), 0f);
    }
}
