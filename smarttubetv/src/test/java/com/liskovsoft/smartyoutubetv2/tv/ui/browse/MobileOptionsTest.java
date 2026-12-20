package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Activity;
import android.app.Application;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.OptionCategory;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.UiOptionItem;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.AppDialogPresenter;
import com.liskovsoft.smartyoutubetv2.common.app.views.AppDialogView;
import java.util.Collections;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28,application=Application.class,qualifiers="w360dp-h780dp-port-mdpi")
public class MobileOptionsTest {
    private TextView find(View v,String prefix){
        if(v instanceof TextView && ((TextView)v).getText().toString().startsWith(prefix))return (TextView)v;
        if(v instanceof ViewGroup){
            ViewGroup container=(ViewGroup)v;
            for(int i=0;i<container.getChildCount();i++){
                TextView match=find(container.getChildAt(i),prefix);
                if(match!=null)return match;
            }
        }
        return null;
    }
    @Test public void mobilePresenterAcceptsTouchViewAndBackPreservesSelection(){
        Activity a=Robolectric.buildActivity(Activity.class).setup().get();
        AppDialogView view=PhoneScreen.dialog(a);
        if(view==null){assertFalse("app.yourtube.mobile".equals(a.getPackageName()));return;}
        AppDialogPresenter p=AppDialogPresenter.instance(a);
        p.setView(view);
        assertSame(view,p.getView());
        boolean[] changed={false};
        OptionCategory group=OptionCategory.radioList("Quality",Collections.singletonList(
                UiOptionItem.from("High",item->changed[0]=true,false)));
        view.show(Collections.singletonList(group),"Player",false,false,false,10);
        View root=a.findViewById(android.R.id.content);
        assertTrue(find(root,"Quality").performClick());
        assertTrue(view.canGoBack());view.goBack();assertFalse(changed[0]);
        find(root,"Quality").performClick();
        find(root,"High").performClick();
        assertTrue(changed[0]);assertFalse(view.canGoBack());
        p.onViewDestroyed();
    }
}
