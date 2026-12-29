package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Application;
import android.view.ContextThemeWrapper;
import android.view.View;
import android.widget.ScrollView;
import com.liskovsoft.smartyoutubetv2.tv.R;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28, application=Application.class)
public class ScrollBarTest {
    @Test public void appThemesKeepLongContentScrollableWithoutBars() {
        int size=View.MeasureSpec.makeMeasureSpec(200,View.MeasureSpec.EXACTLY);
        for(int theme:new int[]{R.style.App_Theme_Leanback_Browse, R.style.App_Theme_Leanback_Player,
                R.style.App_Theme_Leanback_Preferences, R.style.App_Theme_Leanback_GuidedStep}) {
            ContextThemeWrapper context=new ContextThemeWrapper(RuntimeEnvironment.getApplication(),theme);
            ScrollView scroll=new ScrollView(context);
            View content=new View(context);
            content.setMinimumHeight(640);
            scroll.addView(content);
            scroll.measure(size,size);
            scroll.layout(0,0,200,200);
            scroll.scrollTo(0,240);
            assertEquals(240,scroll.getScrollY());
            assertFalse(scroll.isVerticalScrollBarEnabled());
            assertFalse(scroll.isHorizontalScrollBarEnabled());
        }
    }
}
