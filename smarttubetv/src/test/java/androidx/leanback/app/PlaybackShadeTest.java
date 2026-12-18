package androidx.leanback.app;

import android.app.Application;
import android.graphics.drawable.GradientDrawable;
import android.view.View;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import static org.junit.Assert.assertEquals;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28, application=Application.class)
public class PlaybackShadeTest {
    @Test public void changingGradientsCannotRevealHiddenOrFadingControls() {
        PlaybackSupportFragment player = new PlaybackSupportFragment();
        View shade = new View(RuntimeEnvironment.getApplication());
        player.mBackgroundView = shade;
        shade.setBackground(new GradientDrawable());
        for (int alpha : new int[]{0, 128, 255, 0}) {
            player.setBgAlpha(alpha);
            shade.setBackground(new GradientDrawable());
            assertEquals(alpha / 255f, shade.getAlpha(), 0.001f);
        }
    }
}
