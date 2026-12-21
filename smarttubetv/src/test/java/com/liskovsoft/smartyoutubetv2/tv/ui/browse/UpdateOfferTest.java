package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Activity;
import android.app.Dialog;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28, application=android.app.Application.class)
public class UpdateOfferTest {
    private View find(View root,String label){
        if(root instanceof TextView && label.contentEquals(((TextView)root).getText()))return root;
        if(root instanceof ViewGroup){
            ViewGroup group=(ViewGroup)root;
            for(int i=0;i<group.getChildCount();i++){
                View result=find(group.getChildAt(i),label);
                if(result!=null)return result;
            }
        }
        return null;
    }
    @Test @Config(qualifiers="w360dp-h780dp-port")
    public void laterKeepsCurrentBuild(){check(false);}
    @Test @Config(qualifiers="w960dp-h540dp-land")
    public void installRequiresExplicitChoice(){check(true);}
    private void check(boolean install){
        Activity host=Robolectric.buildActivity(Activity.class).setup().get();
        boolean[] called={false};
        String notes="Updated playback controls."+new String(new char[1000]).replace((char)0,'x');
        Dialog d=UpdateOffer.show(host,"1.2.0","v1.3.0",notes,()->called[0]=true);
        View view=d.getWindow().getDecorView();
        assertNotNull(find(view,"v1.2.0 installed  →  v1.3.0 available"));
        assertNotNull(find(view,notes));
        assertFalse(called[0]);
        find(view,install?"Install update":"Later").performClick();
        assertEquals(install,called[0]);
        assertFalse(d.isShowing());
    }
}
