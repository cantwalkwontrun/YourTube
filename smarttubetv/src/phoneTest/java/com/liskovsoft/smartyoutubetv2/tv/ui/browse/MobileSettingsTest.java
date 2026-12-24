package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.*;
import com.liskovsoft.smartyoutubetv2.common.utils.SponsorCategoryIcons;
import com.liskovsoft.smartyoutubetv2.common.prefs.SponsorBlockData;
import android.view.*;
import android.widget.*;
import java.lang.reflect.*;
import org.json.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28,application=Application.class)
public class MobileSettingsTest {
    @Test public void labelsMatchOnlyWholeVideoAndCorrectId() throws Exception {
        assertEquals("abcd",SponsorBadge.prefix("Fvk0E0DSY7w"));
        JSONObject item=new JSONObject().put("category","sponsor").put("actionType","skip");
        JSONArray entries=new JSONArray().put(new JSONObject().put("videoID","abcdefghijk")
            .put("segments",new JSONArray().put(item)));
        assertEquals("",SponsorBadge.parse("abcdefghijk",entries));
        item.put("actionType","full");
        assertEquals("",SponsorBadge.parse("abcdefghij0",entries));
        assertEquals("sponsor",SponsorBadge.parse("abcdefghijk",entries));
        item.put("category","selfpromo");
        assertEquals("selfpromo",SponsorBadge.parse("abcdefghijk",entries));
        item.put("category","exclusive_access");
        assertEquals("exclusive_access",SponsorBadge.parse("abcdefghijk",entries));
        item.put("category","intro");
        assertEquals("",SponsorBadge.parse("abcdefghijk",entries));
    }
    @Test public void recyclingDropsOldLabel() throws Exception {
        ImageView thumb=new ImageView(RuntimeEnvironment.getApplication());
        SponsorBadge.bind(thumb,"abcdefghijk");
        Field field=SponsorBadge.class.getDeclaredField("views");
        field.setAccessible(true);
        java.util.Map<?,?> views=(java.util.Map<?,?>)field.get(null);
        Object first=views.get(thumb);
        assertNotNull(first);
        SponsorBadge.bind(thumb,"12345678901");
        assertNotSame(first,views.get(thumb));
        SponsorBadge.bind(thumb,null);
        assertNull(views.get(thumb));
    }
    @Test public void highlightsAndDefaults(){
        Application app=RuntimeEnvironment.getApplication();
        com.liskovsoft.smartyoutubetv2.common.prefs.SponsorOptions prefs=new com.liskovsoft.smartyoutubetv2.common.prefs.SponsorOptions(app);
        SponsorBlockData sb=SponsorBlockData.instance(app);
        for(int mode:new int[]{0,1,2,3}){
            prefs.highlight(mode,sb);
            assertEquals(mode,prefs.highlight(sb));
        }
        sb.setIgnoredDurationMs(18000);
        sb.setAction("sponsor",3);
        sb.resetPlaybackDefaults();
        assertEquals(5000,sb.getIgnoredDurationMs());
        assertEquals(1,sb.getAction("sponsor"));
        assertTrue(com.liskovsoft.smartyoutubetv2.common.prefs.SponsorOptions.canJump(200,30000,60000,false));
        assertFalse(com.liskovsoft.smartyoutubetv2.common.prefs.SponsorOptions.canJump(200,30000,60000,true));
        assertFalse(com.liskovsoft.smartyoutubetv2.common.prefs.SponsorOptions.canJump(18000,30000,60000,false));
        assertFalse(com.liskovsoft.smartyoutubetv2.common.prefs.SponsorOptions.canJump(500,200,60000,false));
        prefs.put("colour.sponsor",0xff225599);
        try{assertEquals(0xff225599,SponsorCategoryIcons.color(app,"sponsor"));}
        finally{prefs.put("colour.sponsor",null);prefs.highlight(1,sb);}
    }
    @Test public void categoryIconsMatchTimeline(){
        Application app=RuntimeEnvironment.getApplication();
        SponsorBlockData sb=SponsorBlockData.instance(app);
        java.util.Set<Integer> icons=new java.util.HashSet<>();
        for(String key:sb.getAllCategories()){
            assertTrue(key,icons.add(SponsorCategoryIcons.resource(key)));
            assertEquals(key,androidx.core.content.ContextCompat.getColor(app,sb.getColorRes(key)),SponsorCategoryIcons.color(app,key));
        }
        for(String key:new String[]{"chapter","exclusive_access"}){
            assertTrue(icons.add(SponsorCategoryIcons.resource(key)));
            assertTrue(SponsorCategoryIcons.label(app,key,key) instanceof android.text.Spanned);
        }
        assertEquals(12,icons.size());
    }
    @Test public void groupsSearchAndBack() throws Exception {
        Activity host=Robolectric.buildActivity(Activity.class).setup().get();
        Constructor<PhoneScreen> ctor=PhoneScreen.class.getDeclaredConstructor(Activity.class);
        ctor.setAccessible(true);
        PhoneScreen screen=ctor.newInstance(host);
        Method open=PhoneScreen.class.getDeclaredMethod("settings");
        open.setAccessible(true);open.invoke(screen);
        MobileSettingsPages pages=(MobileSettingsPages)org.robolectric.shadows.ShadowDialog.getLatestDialog();
        try{
            View root=pages.getWindow().getDecorView();
            for(String[] group:MobileSettingsPages.GROUPS)for(int i=1;i<group.length;i++){
                TextView row=root.findViewWithTag(group[i]);
                assertNotNull(group[i],row);
                assertNotNull(group[i],row.getCompoundDrawablesRelative()[0]);
            }
            EditText search=search(root);assertNotNull(search);search.setText("badges");
            assertEquals(View.GONE,root.findViewWithTag("Home filters").getVisibility());
            View sponsor=root.findViewWithTag("SponsorBlock");
            assertEquals(View.VISIBLE,sponsor.getVisibility());sponsor.performClick();
            assertNotNull(root.findViewWithTag("settings-scroll"));
            java.util.ArrayList<View> matches=new java.util.ArrayList<>();
            for(String name:new String[]{"Enable SponsorBlock","Skip only once","Minimum length","Service and drafts","Highlight","Thumbnail labels"}){
                matches.clear();root.findViewsWithText(matches,name,View.FIND_VIEWS_WITH_TEXT);
                int exact=0;
                for(View v:matches)if(v instanceof TextView && name.contentEquals(((TextView)v).getText())){
                    assertNotNull(name,((TextView)v).getCompoundDrawablesRelative()[0]);
                    exact++;
                }
                assertEquals(name,1,exact);
            }
            pages.onBackPressed();assertEquals("badges",search(root).getText().toString());
            search.setText("");root.findViewWithTag("Bottom navigation").performClick();
            assertNotNull(root.findViewWithTag("settings-scroll"));
            pages.onBackPressed();assertSame(search,search(root));
        }finally{pages.dismiss();}
    }
    private EditText search(View view){
        if(view instanceof EditText)return (EditText)view;
        if(view instanceof ViewGroup){
            ViewGroup parent=(ViewGroup)view;
            for(int i=0;i<parent.getChildCount();i++){
                EditText text=search(parent.getChildAt(i));if(text!=null)return text;
            }
        }
        return null;
    }
}
