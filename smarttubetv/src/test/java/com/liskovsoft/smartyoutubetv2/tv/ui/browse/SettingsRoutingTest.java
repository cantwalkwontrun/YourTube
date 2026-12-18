package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Application;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.OptionCategory;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.UiOptionItem;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.AppDialogPresenter;
import com.liskovsoft.smartyoutubetv2.common.app.views.AppDialogView;
import com.liskovsoft.smartyoutubetv2.common.misc.AppDataSourceManager;
import java.util.List;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28, application=Application.class)
public class SettingsRoutingTest implements AppDialogView {
    private List<OptionCategory> page;
    private boolean active=true;
    private long revision;
    @Override public long pageRevision() { return revision; }
    private int closed;
    @Override public void show(List<OptionCategory> groups,CharSequence title,boolean expandable,boolean transparent,boolean overlay,int id) { page=groups; }
    @Override public void finish() { active=false; }
    @Override public void goBack() {}
    @Override public void clearBackstack() {}
    @Override public boolean canGoBack() { return false; }
    @Override public boolean isShown() { return active; }
    @Override public boolean isTransparent() { return false; }
    @Override public boolean isOverlay() { return false; }
    @Override public boolean isPaused() { return !active; }
    @Override public int getViewId() { return 1; }

    @Test public void nestedOptionsStayInsideSettingsWithoutTakingOverPlayback() {
        Application app=RuntimeEnvironment.getApplication();
        AppDialogPresenter player=AppDialogPresenter.instance(app);
        AppDialogPresenter session=AppDialogPresenter.forSettings(app,this);
        session.runSettingsAction(()->{
            AppDialogPresenter root=AppDialogPresenter.instance(app);
            root.appendSingleButton(UiOptionItem.from("Advanced",item->{
                AppDialogPresenter child=AppDialogPresenter.instance(app);
                child.appendSingleSwitch(UiOptionItem.from("Switch",o->{},true));
                child.showDialog("More");
            }));
            root.showDialog("Settings",()->closed++);
        });
        assertSame(player,AppDialogPresenter.instance(app));
        assertEquals(OptionCategory.TYPE_SINGLE_BUTTON,page.get(0).type);
        session.runSettingsAction(()->page.get(0).options.get(0).onSelect(true));
        assertEquals(OptionCategory.TYPE_SINGLE_SWITCH,page.get(0).type);
        assertTrue(page.get(0).options.get(0).isSelected());
        session.closeDialog();
        assertFalse(active);
        session.releaseSettings();
        session.releaseSettings();
        assertEquals(1,closed);
        session.runSettingsAction(()->fail("Stale async callback after dismissal"));
        assertSame(player,AppDialogPresenter.instance(app));
    }

    @Test public void scopeIsRestoredOnFailureAndWhenLocked() {
        Application app=RuntimeEnvironment.getApplication();
        AppDialogPresenter player=AppDialogPresenter.instance(app);
        AppDialogPresenter session=AppDialogPresenter.forSettings(app,this);
        try {
            session.runSettingsAction(()->{ throw new IllegalStateException("test"); });
            fail();
        } catch (IllegalStateException expected) { assertEquals("test",expected.getMessage()); }
        assertSame(player,AppDialogPresenter.instance(app));
        active=false;
        session.runSettingsAction(()->fail("Action on locked panel"));
        session.releaseSettings();
    }

    @Test public void latePickerResultCannotResurrectAClosedPage() {
        Application app=RuntimeEnvironment.getApplication();
        AppDialogPresenter session=AppDialogPresenter.forSettings(app,this);
        int[] calls={0};
        int[] expired={0};
        Runnable result=session.onCurrentPage(()->{
            assertSame(session,AppDialogPresenter.instance(app));
            calls[0]++;
        },()->expired[0]++);
        result.run();
        revision++;
        result.run();
        session.releaseSettings();
        result.run();
        assertEquals(2,expired[0]);
        assertEquals(1,calls[0]);
    }

    @Test public void confirmationUsesSavedValueAfterBack() {
        boolean[] state={false};
        com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.OptionItem item=
                UiOptionItem.confirmedSwitch("Child mode","",option->assertTrue(option.isSelected()),()->state[0]);
        item.onSelect(true);
        assertFalse(item.isSelected());
        state[0]=true;
        assertTrue(item.isSelected());
    }

    @Test public void selectedAccountIsNotShadowedByNone() throws Exception {
        Application app=RuntimeEnvironment.getApplication();
        AppDialogPresenter session=AppDialogPresenter.forSettings(app,this);
        com.liskovsoft.smartyoutubetv2.common.app.presenters.settings.AccountSettingsPresenter accounts=
            com.liskovsoft.smartyoutubetv2.common.app.presenters.settings.AccountSettingsPresenter.instance(app);
        java.lang.reflect.Method protect=accounts.getClass().getDeclaredMethod("appendProtectAccountWithPassword",AppDialogPresenter.class);
        protect.setAccessible(true);
        protect.invoke(accounts,session);
        assertTrue(session.isEmpty());
        java.lang.reflect.Method append=accounts.getClass().getDeclaredMethod("appendSelectAccountSection",
                List.class,List.class,AppDialogPresenter.class);
        append.setAccessible(true);
        for (int activeIndex:new int[]{-1,1}) {
            List<com.liskovsoft.mediaserviceinterfaces.oauth.Account> items=new java.util.ArrayList<>();
            for (int i=0;i<2;i++) {
                final int id=i;
                items.add(new com.liskovsoft.mediaserviceinterfaces.oauth.Account() {
                    public int getId(){return id;}
                    public String getName(){return "Profile "+id;}
                    public String getEmail(){return null;}
                    public String getAvatarImageUrl(){return null;}
                    public boolean isSelected(){return id==activeIndex;}
                    public boolean isEmpty(){return false;}
                });
            }
            append.invoke(accounts,items,java.util.Collections.emptyList(),session);
            session.showDialog("Accounts");
            assertEquals(3,page.get(0).options.size());
            for (int i=0;i<3;i++) assertEquals(activeIndex+1==i,page.get(0).options.get(i).isSelected());
        }
        session.releaseSettings();
    }

    @Test public void realSearchSettingsProduceAnEmbeddedPage() {
        Application app=RuntimeEnvironment.getApplication();
        AppDialogPresenter session=AppDialogPresenter.forSettings(app,this);
        boolean found=false;
        for (com.liskovsoft.smartyoutubetv2.common.app.models.data.SettingsItem item:
                AppDataSourceManager.instance().getSettingItems(app)) {
            if (item.imageResId!=com.liskovsoft.smartyoutubetv2.common.R.drawable.settings_search) continue;
            session.runSettingsAction(item.onClick);
            assertNotNull(page);
            assertFalse(page.isEmpty());
            found=true;
        }
        assertTrue(found);
        session.releaseSettings();
    }
}
