package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.*;
import com.liskovsoft.smartyoutubetv2.common.utils.SponsorCategoryIcons;
import com.liskovsoft.mediaserviceinterfaces.data.SponsorSegment;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.controllers.SponsorBlockController;
import com.liskovsoft.smartyoutubetv2.common.app.views.PlaybackView;
import com.liskovsoft.smartyoutubetv2.common.prefs.AppPrefs;
import com.liskovsoft.smartyoutubetv2.common.prefs.GeneralData;
import com.liskovsoft.smartyoutubetv2.common.prefs.SponsorBlockData;
import com.liskovsoft.smartyoutubetv2.common.prefs.SponsorRules;
import com.liskovsoft.smartyoutubetv2.common.utils.YourTubeDialog;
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
    private MobileSettingsPages openSettings() throws Exception {
        Activity host=Robolectric.buildActivity(Activity.class).setup().get();
        com.liskovsoft.sharedutils.prefs.GlobalPreferences.instance(host);
        Constructor<PhoneScreen> ctor=PhoneScreen.class.getDeclaredConstructor(Activity.class);
        ctor.setAccessible(true);
        PhoneScreen screen=ctor.newInstance(host);
        screen.settingsUi.settings();
        return (MobileSettingsPages)org.robolectric.shadows.ShadowDialog.getLatestDialog();
    }
    private TextView settingText(View root,String name){
        java.util.ArrayList<View> matches=new java.util.ArrayList<>();
        root.findViewsWithText(matches,name,View.FIND_VIEWS_WITH_TEXT);
        for(View item:matches)if(item instanceof TextView && name.contentEquals(((TextView)item).getText()))
            return (TextView)item;
        throw new AssertionError("Missing setting "+name);
    }
    @Test public void videoMenuEntryOpensActionsWithoutAnnouncingASwitch() throws Exception {
        MobileSettingsPages pages=openSettings();
        try{
            View root=pages.getWindow().getDecorView();
            root.findViewWithTag("Video menu").performClick();
            View row=(View)settingText(root,"Play next").getParent();
            assertFalse(row.createAccessibilityNodeInfo().isCheckable());
            assertTrue(row.performClick());
            Dialog actions=org.robolectric.shadows.ShadowDialog.getLatestDialog();
            assertNotSame(pages,actions);
            try{
                settingText(actions.getWindow().getDecorView(),"Choose submenu");
            }finally{actions.dismiss();}
        }finally{pages.dismiss();}
    }
    @Test public void childModeWarningAppearsInTheSettingsWindow() throws Exception {
        MobileSettingsPages pages=openSettings();
        GeneralData general=GeneralData.instance(pages.getContext());
        try{
            assertTrue(general.setSettingsPassword("mock"));
            assertTrue(general.setChildModeEnabled(true));
            View root=pages.getWindow().getDecorView();
            root.findViewWithTag("Nearby link").performClick();
            Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
            assertTrue(((View)settingText(root,RemoteSetup.SCAN).getParent()).performClick());
            TextView notice=root.findViewWithTag("phone.notice");
            assertNotNull(notice);
            assertEquals("Linking is unavailable in child mode",notice.getText().toString());
        }finally{
            general.setChildModeEnabled(false);
            general.setSettingsPassword(null);
            pages.dismiss();
        }
    }
    @Test public void invalidSubmenuFeedbackAppearsOnTheVideoMenu() throws Exception {
        MobileSettingsPages pages=openSettings();
        try{
            View root=pages.getWindow().getDecorView();
            root.findViewWithTag("Video menu").performClick();
            ((View)settingText(root,"Play next").getParent()).performClick();
            Dialog actions=org.robolectric.shadows.ShadowDialog.getLatestDialog();
            try{
                settingText(actions.getWindow().getDecorView(),"Choose submenu").performClick();
                YourTubeDialog editor=(YourTubeDialog)org.robolectric.shadows.ShadowDialog.getLatestDialog();
                try{
                    Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
                    search(editor.getWindow().getDecorView()).setText("a/b/c/d");
                    editor.getButton(android.content.DialogInterface.BUTTON_POSITIVE).performClick();
                    TextView notice=root.findViewWithTag("phone.notice");
                    assertNotNull(notice);
                    assertEquals("Choose up to three levels",notice.getText().toString());
                }finally{editor.dismiss();}
            }finally{actions.dismiss();}
        }finally{pages.dismiss();}
    }
    @Test public void appearanceUpdatesSettingsTextAndHintImmediately() throws Exception {
        MobileSettingsPages pages=openSettings();
        try{
            View root=pages.getWindow().getDecorView();
            TextView launch=root.findViewWithTag("Appearance and accessibility");
            float rowSize=launch.getTextSize();
            EditText filter=search(root);
            int hintColor=filter.getCurrentHintTextColor();
            filter.setText("larg");
            float suggestionSize=settingText(root,"Larger text").getTextSize();
            filter.setText("appearance");
            launch.performClick();
            String hint="Compact feed, text size, contrast and motion";
            int initialColor=settingText(root,hint).getCurrentTextColor();
            float initialSize=settingText(root,"Larger text").getTextSize();
            ((View)settingText(root,"Larger text").getParent()).performClick();
            assertTrue(settingText(root,"Larger text").getTextSize()>initialSize);
            assertEquals(initialColor,settingText(root,hint).getCurrentTextColor());
            ((View)settingText(root,"High contrast").getParent()).performClick();
            assertNotEquals(initialColor,settingText(root,hint).getCurrentTextColor());
            assertEquals(android.graphics.Color.WHITE,settingText(root,hint).getCurrentTextColor());
            assertTrue(settingText(root,"Larger text").getTextSize()>initialSize);
            pages.onBackPressed();
            assertSame(launch,root.findViewWithTag("Appearance and accessibility"));
            assertEquals("appearance",search(root).getText().toString());
            assertTrue(launch.getTextSize()>rowSize);
            assertEquals(android.graphics.Color.WHITE,filter.getCurrentHintTextColor());
            filter.setText("zzzzzz");
            assertEquals(android.graphics.Color.WHITE,settingText(root,"No matching settings").getCurrentTextColor());
            filter.setText("larg");
            assertTrue(settingText(root,"Larger text").getTextSize()>suggestionSize);
            launch.performClick();
            ((View)settingText(root,"High contrast").getParent()).performClick();
            ((View)settingText(root,"Larger text").getParent()).performClick();
            pages.onBackPressed();
            assertEquals(rowSize,launch.getTextSize(),.01f);
            assertEquals(suggestionSize,settingText(root,"Larger text").getTextSize(),.01f);
            assertEquals(hintColor,filter.getCurrentHintTextColor());
            filter.setText("zzzzzz");
            assertNotEquals(android.graphics.Color.WHITE,settingText(root,"No matching settings").getCurrentTextColor());
        }finally{pages.dismiss();}
    }
    @Test public void keyboardFocusFollowsToggleAndReturnsToLaunchingRow() throws Exception {
        MobileSettingsPages pages=openSettings();
        try{
            View root=pages.getWindow().getDecorView();
            View launch=root.findViewWithTag("Appearance and accessibility");
            assertTrue(launch.requestFocusFromTouch());
            launch.performClick();
            View row=(View)settingText(root,"Show watch progress").getParent();
            assertTrue(row.requestFocusFromTouch());
            assertTrue(row.createAccessibilityNodeInfo().isCheckable());
            boolean checked=row.createAccessibilityNodeInfo().isChecked();
            row.performClick();
            Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
            View updated=(View)settingText(root,"Show watch progress").getParent();
            assertNotEquals(checked,updated.createAccessibilityNodeInfo().isChecked());
            assertSame(updated,root.findFocus());
            pages.onBackPressed();
            Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
            assertSame(launch,root.findFocus());
        }finally{pages.dismiss();}
    }
    @Test public void groupsSearchAndBack() throws Exception {
        MobileSettingsPages pages=openSettings();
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
    @Test public void editingNavigationOnlyCommitsTheSavedDraft(){
        Activity host=Robolectric.buildActivity(Activity.class).setup().get();
        com.liskovsoft.sharedutils.prefs.GlobalPreferences.instance(host);
        MobileSettingsPages pages=new MobileSettingsPages(host);
        PhoneTabs original=new PhoneTabs("0,1,3");
        PhoneTabs[] result={null};
        try{
            pages.root(new LinearLayout(host));
            PhoneTabEditor editor=new PhoneTabEditor(host,false,false);
            for(String action:new String[]{"Cancel","Save"}){
                editor.show(original,pages,draft->result[0]=draft);
                View root=pages.getWindow().getDecorView();
                java.util.ArrayList<View> moves=new java.util.ArrayList<>();
                root.findViewsWithText(moves,"Move Home later",View.FIND_VIEWS_WITH_CONTENT_DESCRIPTION);
                assertEquals(1,moves.size());
                assertTrue(moves.get(0).performClick());
                assertNull(result[0]);
                assertTrue(settingText(root,action).performClick());
                if(action.equals("Cancel"))assertNull(result[0]);
                assertEquals("0,1,3",original.save());
            }
            assertEquals("1,0,3",result[0].save());
        }finally{pages.dismiss();}
    }

    @Test public void searchHintsStayWithTheirDestination() throws Exception {
        MobileSettingsPages pages=openSettings();
        try{
            View root=pages.getWindow().getDecorView();
            search(root).setText("metered");
            assertEquals(View.VISIBLE,root.findViewWithTag("Downloads").getVisibility());
            assertEquals(View.GONE,root.findViewWithTag("Video menu").getVisibility());
            search(root).setText("contributor");
            assertEquals(View.VISIBLE,root.findViewWithTag("SponsorBlock").getVisibility());
            assertEquals(View.GONE,root.findViewWithTag("Downloads").getVisibility());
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

    @Test public void advancedMarkerOnlyOverridesHiddenCategoryMarker() throws Exception {
        Application app = RuntimeEnvironment.getApplication();
        AppPrefs prefs = AppPrefs.instance(app);
        SponsorBlockData sb = SponsorBlockData.instance(app);
        Video video = Video.from("abcdefghijk");
        video.playDownload = true;
        video.offlineSegments = java.util.Collections.singletonList(new SponsorSegment() {
            public long getStartMs() { return 10_000; }
            public long getEndMs() { return 20_000; }
            public String getCategory() { return "sponsor"; }
            public String getAction() { return "skip"; }
        });
        int[] markers = {-1};
        PlaybackView view = (PlaybackView) Proxy.newProxyInstance(PlaybackView.class.getClassLoader(),
                new Class<?>[]{PlaybackView.class}, (proxy, method, args) -> {
            switch (method.getName()) {
                case "isEngineInitialized": return true;
                case "getDurationMs": return 90_000L;
                case "getPositionMs": return 0L;
                case "isPlaying": return false;
                case "setSponsorMarkers":
                    markers[0] = args[0] == null ? -1 : ((java.util.List<?>) args[0]).size();
                    break;
            }
            return null;
        });
        SponsorBlockController controller = new SponsorBlockController() {
            @Override public android.content.Context getContext() { return app; }
            @Override public Video getVideo() { return video; }
            @Override public PlaybackView getPlayer() { return view; }
        };
        try {
            sb.setSponsorBlockEnabled(true);
            sb.setAction("sponsor", SponsorBlockData.ACTION_SKIP_ONLY);
            sb.disableColorMarker("sponsor");
            for (String category : new String[]{"intro", "sponsor"}) {
                JSONObject predicate = new JSONObject().put("kind", "check").put("attribute", "category")
                        .put("operator", "==").put("value", category);
                JSONObject rule = new JSONObject().put("predicate", predicate)
                        .put("yourTubeAction", SponsorBlockData.ACTION_DO_NOTHING);
                assertTrue(prefs.setProfileData(SponsorRules.KEY, new JSONArray().put(rule).toString()));
                controller.onVideoLoaded(video);
                Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
                assertEquals("sponsor".equals(category) ? 1 : 0, markers[0]);
            }
            // A segment below the minimum stays hidden even when the predicate would match.
            sb.setIgnoredDurationMs(15_000);
            controller.refresh();
            Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
            assertEquals(0, markers[0]);
        } finally {
            controller.onEngineReleased();
            prefs.setProfileData(SponsorRules.KEY, "[]");
            sb.resetPlaybackDefaults();
        }
    }
}
