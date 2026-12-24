package com.liskovsoft.smartyoutubetv2.common.prefs;

import android.app.Application;
import com.liskovsoft.mediaserviceinterfaces.oauth.Account;
import com.liskovsoft.smartyoutubetv2.common.utils.LocalPassword;
import java.io.File;
import com.liskovsoft.googlecommon.service.oauth.YouTubeAccount;
import com.liskovsoft.sharedutils.helpers.Helpers;
import com.liskovsoft.smartyoutubetv2.common.utils.GlideIconFetcher;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.settings.AccountSettingsPresenter;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, application = Application.class)
public class AccountsDataTest {
    @Before public void resetPreferences() throws Exception {
        // Each Robolectric application owns a new files directory.
        for (Class<?> type : new Class<?>[]{AppPrefs.class, GeneralData.class, PlayerData.class}) {
            java.lang.reflect.Field singleton = type.getDeclaredField("sInstance");
            singleton.setAccessible(true);
            singleton.set(null, null);
        }
    }

    private static YouTubeAccount channel(String page) {
        return YouTubeAccount.from(Helpers.mergeData(0, "Shared", null, false, "test", "example", true, page, "handle"));
    }

    @Test public void sameDisplayChannelsSplitWithoutLosingAnExistingLock() {
        YouTubeAccount first = channel("page1"), second = channel("page2");
        assertNotEquals(first, second);
        assertNotEquals(first.getProfileKey(), second.getProfileKey());
        YouTubeAccount previous = channel("page1");
        YouTubeAccount.preserveUniqueScopes(java.util.Collections.singletonList(previous));
        assertEquals(Account.profileHash("Shared" + (char) 0 + "example" + (char) 0 + 0), previous.getProfileKey());
        AppPrefs prefs = AppPrefs.instance(RuntimeEnvironment.getApplication());
        AccountsData data = new AccountsData(prefs);
        assertTrue(data.savePassword(previous, "2345"));
        YouTubeAccount.preserveUniqueScopes(java.util.Arrays.asList(first, second));
        assertNotEquals(first.getProfileKey(), second.getProfileKey());
        assertEquals(previous.getProfileKey(), first.getLegacyPinKey());
        assertTrue(LocalPassword.matches(data.passwordFor(first), "2345"));
        assertTrue(data.savePassword(first, "9876"));
        assertTrue(LocalPassword.matches(data.passwordFor(first), "9876"));
        assertTrue(LocalPassword.matches(data.passwordFor(YouTubeAccount.from(second.toString())), "2345"));
        assertTrue(data.savePassword(second, null));
        assertNull(new AccountsData(prefs).passwordFor(second));
    }

    @Test public void failedReadKeepsPinAndBlocksStartupWritesUntilRetry() {
        Application app = RuntimeEnvironment.getApplication();
        AppPrefs prefs = AppPrefs.instance(app);
        AccountsData clean = new AccountsData(prefs);
        assertTrue(clean.available());
        assertTrue(clean.savePassword(profile(1), "2345"));
        File file = new File(app.getFilesDir(), "app_prefs/accounts_data");
        File saved = new File(file.getPath() + ".saved");
        assertTrue(file.renameTo(saved));
        assertTrue(file.mkdir());
        AccountsData broken = new AccountsData(prefs);
        assertFalse(broken.available());
        assertFalse(broken.isPasswordAccepted());
        assertTrue(file.delete());
        assertTrue(saved.renameTo(file));
        assertFalse(broken.selectAccountOnBoot(true));
        assertFalse(broken.savePassword(profile(1), null));
        assertTrue(broken.retryRead());
        assertTrue(LocalPassword.matches(broken.passwordFor(profile(1)), "2345"));
    }

    @Test public void malformedPinRecordsDoNotBecomeAnEmptyMap() {
        AppPrefs prefs = AppPrefs.instance(RuntimeEnvironment.getApplication());
        for (String bad : new String[]{"", "truncated", Helpers.mergeData(true, null, null, "invalid"),
                Helpers.mergeData(false, null, null, Helpers.mergeObj("owner", "yt-pin-v1:bad"))}) {
            assertTrue(prefs.writeAppData("accounts_data", bad));
            AccountsData data = new AccountsData(prefs);
            assertFalse(data.available());
            assertFalse(data.selectAccountOnBoot(true));
            assertEquals(bad, prefs.readAppData("accounts_data"));
        }
    }

    @Test public void missingAvatarsCompleteOnceInOrder() {
        int[] calls = {0};
        GlideIconFetcher.fetchDrawables(RuntimeEnvironment.getApplication(), java.util.Arrays.asList(null, ""), result -> {
            assertEquals(java.util.Arrays.asList(null, null), result);
            calls[0]++;
        });
        assertEquals(1, calls[0]);
        assertEquals("Shared name", AccountSettingsPresenter.accountLabel(profile(1), null));
    }

    @Test public void changingProfileFlushesDelayedPlayerPreferencesToOriginalScope() {
        AppPrefs prefs = AppPrefs.instance(RuntimeEnvironment.getApplication());
        prefs.onAccountChanged(profile(1));
        prefs.enableMultiProfiles(false);
        PlayerData player = PlayerData.instance(RuntimeEnvironment.getApplication());
        player.setUiHideTimeoutSec(12);
        prefs.enableMultiProfiles(true);
        player.setUiHideTimeoutSec(7);
        prefs.enableMultiProfiles(false);
        assertEquals(12, player.getUiHideTimeoutSec());
        prefs.enableMultiProfiles(true);
        assertEquals(7, player.getUiHideTimeoutSec());
    }

    private static Account profile(int id) {
        return new Account() {
            public int getId() { return id; }
            public String getName() { return "Shared name"; }
            public String getEmail() { return null; }
            public String getAvatarImageUrl() { return null; }
            public boolean isSelected() { return true; }
            public boolean isEmpty() { return false; }
        };
    }

    @Test public void childSidebarsStaySeparateWhenProfilesShareSettings() {
        AppPrefs prefs = AppPrefs.instance(RuntimeEnvironment.getApplication());
        prefs.enableMultiProfiles(false);
        prefs.onAccountChanged(profile(1));
        prefs.setSidebarData(false, "first");
        prefs.setSidebarData(true, "first-child");
        prefs.onAccountChanged(profile(2));
        assertNull(prefs.getSidebarData(true));
        prefs.setSidebarData(false, "second");
        prefs.setSidebarData(true, "second-child");
        prefs.onAccountChanged(profile(1));
        assertEquals("first", prefs.getSidebarData(false));
        assertEquals("first-child", prefs.getSidebarData(true));
        prefs.onAccountChanged(profile(2));
        assertEquals("second", prefs.getSidebarData(false));
        assertEquals("second-child", prefs.getSidebarData(true));
    }

    @Test public void profileReloadAndDiskFailurePreserveSettingsLocks() throws Exception {
        Application context=RuntimeEnvironment.getApplication();
        GeneralData general=GeneralData.instance(context);
        assertTrue(general.setSettingsPassword("1234"));
        assertTrue(general.setMasterPassword("4321"));
        String settings = general.getSettingsPassword(), master = general.getMasterPassword();
        assertTrue(general.setChildModeEnabled(true));
        assertFalse(general.setSettingsPassword(null));
        general.onProfileChanged();
        assertTrue(general.isChildModeEnabled());
        assertEquals(settings,general.getSettingsPassword());
        assertEquals(master,general.getMasterPassword());
        File blocked=new File(context.getFilesDir(),"app_prefs/general_data.tmp");
        assertTrue(blocked.mkdirs());
        File child=new File(blocked,"sentinel");
        assertTrue(child.createNewFile());
        try {
            assertFalse(general.setSettingsPassword(null));
            assertFalse(general.setSettingsPassword("9999"));
            assertFalse(general.setMasterPassword(null));
            assertFalse(general.setChildModeEnabled(false));
            assertTrue(general.isChildModeEnabled());
            assertEquals(settings,general.getSettingsPassword());
            assertEquals(master,general.getMasterPassword());
        } finally {
            assertTrue(child.delete());
            assertTrue(blocked.delete());
        }
        assertTrue(general.setChildModeEnabled(false));
        assertTrue(general.setSettingsPassword(null));
        assertFalse(general.setChildModeEnabled(true));
        assertTrue(general.setMasterPassword(null));
    }

    @Test public void failedPinAndStartupChangesNeverReplaceTheLastSavedState() throws Exception {
        Application context=RuntimeEnvironment.getApplication();
        AppPrefs prefs=AppPrefs.instance(context);
        AccountsData data=new AccountsData(prefs);
        Account first=profile(1), second=profile(2);
        assertTrue(data.savePassword(first,"1357"));
        assertTrue(data.selectAccountOnBoot(true));
        String record=data.passwordFor(first);
        assertTrue(LocalPassword.matches(record,"1357"));
        assertNull(data.passwordFor(second));
        File blocked=new File(context.getFilesDir(),"app_prefs/accounts_data.tmp");
        assertTrue(blocked.mkdirs());
        File child=new File(blocked,"sentinel");
        assertTrue(child.createNewFile());
        try {
            assertFalse(data.savePassword(first,null));
            assertFalse(data.savePassword(second,"2468"));
            assertFalse(data.selectAccountOnBoot(false));
            assertTrue(data.isSelectAccountOnBootEnabled());
            assertEquals(record,data.passwordFor(first));
            assertNull(data.passwordFor(second));
            AccountsData restart=new AccountsData(prefs);
            assertTrue(restart.isSelectAccountOnBootEnabled());
            assertEquals(record,restart.passwordFor(first));
            assertNull(restart.passwordFor(second));
        } finally {
            assertTrue(child.delete());
            assertTrue(blocked.delete());
        }
        assertTrue(data.savePassword(first,null));
        assertNull(new AccountsData(prefs).passwordFor(first));
    }
}
