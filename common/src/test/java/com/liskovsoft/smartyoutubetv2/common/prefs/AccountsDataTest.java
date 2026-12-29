package com.liskovsoft.smartyoutubetv2.common.prefs;

import android.app.Application;
import com.liskovsoft.mediaserviceinterfaces.data.MediaItem;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.service.VideoStateService;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.service.VideoStateService.State;
import org.robolectric.annotation.LooperMode;
import org.robolectric.shadows.ShadowLooper;
import java.time.Duration;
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
        for (Class<?> type : new Class<?>[]{AppPrefs.class, VideoStateService.class, GeneralData.class, PlayerData.class}) {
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

    @Test public void duplicateAccountLabelsStayDistinctWithMaskedEmailAndNoAvatar() {
        Account first = YouTubeAccount.from(Helpers.mergeData(1, "Alex", null, false, "test", "alex@example.org"));
        Account second = YouTubeAccount.from(Helpers.mergeData(2, "Alex", null, true, "test", "alexa@example.org"));
        Account other = YouTubeAccount.from(Helpers.mergeData(3, "1 · Alex", null, false, "test", "a@example.org"));
        java.util.List<String> labels = AccountSettingsPresenter.accountNames(java.util.Arrays.asList(first, second, other));
        assertEquals(java.util.Arrays.asList("2 · Alex (a•••)", "3 · Alex (a•••)", "1 · Alex (a•••)"), labels);
        assertEquals(labels.get(1), AccountSettingsPresenter.accountLabel(labels.get(1), null));
        assertEquals("Alex (a•••)", AccountSettingsPresenter.accountNames(java.util.Collections.singletonList(first)).get(0));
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

    @Test @LooperMode(LooperMode.Mode.PAUSED)
    public void failedPlayerFlushRetriesOriginalFileWhileAnotherProfileIsActive() throws Exception {
        Application app = RuntimeEnvironment.getApplication();
        AppPrefs prefs = AppPrefs.instance(app);
        prefs.enableMultiProfiles(true);
        prefs.onAccountChanged(profile(1));
        PlayerData player = PlayerData.instance(app);
        String target = prefs.profileStorageKey("video_player_data");
        File blocked = new File(app.getFilesDir(), "app_prefs/" + target + ".tmp");
        File keep = new File(blocked, "occupied");
        assertTrue(blocked.mkdirs());
        try {
            assertTrue(keep.createNewFile());
            player.setSeekIncrementMs(30_000);
            prefs.onAccountChanged(profile(2));
            assertNull(prefs.readAppData(target));
            assertEquals(10_000, player.getSeekIncrementMs());
            player.setSeekIncrementMs(5_000);
        } finally {
            keep.delete();
            blocked.delete();
        }
        ShadowLooper.shadowMainLooper().idleFor(Duration.ofSeconds(3));
        assertNotNull(prefs.readAppData(target));
        assertEquals(5_000, player.getSeekIncrementMs());
        prefs.onAccountChanged(profile(1));
        assertEquals(30_000, player.getSeekIncrementMs());
        prefs.onAccountChanged(profile(2));
        assertEquals(5_000, player.getSeekIncrementMs());
    }

    @Test @LooperMode(LooperMode.Mode.PAUSED)
    public void returningBeforeRecoveryPreservesEditsAndNewerSaveWins() throws Exception {
        Application app = RuntimeEnvironment.getApplication();
        AppPrefs prefs = AppPrefs.instance(app);
        prefs.enableMultiProfiles(true);
        prefs.onAccountChanged(profile(1));
        PlayerData player = PlayerData.instance(app);
        String target = prefs.profileStorageKey("video_player_data");
        File blocked = new File(app.getFilesDir(), "app_prefs/" + target + ".tmp");
        File keep = new File(blocked, "occupied");
        assertTrue(blocked.mkdirs());
        try {
            assertTrue(keep.createNewFile());
            player.setSeekIncrementMs(30_000);
            prefs.onAccountChanged(profile(2));
            prefs.onAccountChanged(profile(1));
            assertEquals(30_000, player.getSeekIncrementMs());
            player.setSeekIncrementMs(15_000);
        } finally {
            keep.delete();
            blocked.delete();
        }
        player.persistNow();
        ShadowLooper.shadowMainLooper().idleFor(Duration.ofSeconds(3));
        player.onProfileChanged();
        assertEquals(15_000, player.getSeekIncrementMs());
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

    @Test @LooperMode(LooperMode.Mode.PAUSED)
    public void resumeByIdUsesLatestCardOrLinkEvenAfterSeekingBackwards() {
        VideoStateService states = VideoStateService.instance(RuntimeEnvironment.getApplication());
        Video card = Video.from("abcdefghijk");
        card.itemType = MediaItem.TYPE_VIDEO;
        Video link = Video.from(card.videoId);
        assertNotEquals(card, link);
        states.save(new State(card, 120_000, 600_000));
        states.save(new State(link, 240_000, 600_000));
        assertEquals(240_000, states.getByVideoId(card.videoId).positionMs);
        states.save(new State(card, 180_000, 600_000));
        assertEquals(180_000, states.getByVideoId(link.videoId).positionMs);
        ShadowLooper.shadowMainLooper().idleFor(Duration.ofSeconds(11));
        states.onProfileChanged();
        assertEquals(180_000, states.getByVideoId(link.videoId).positionMs);
    }

    @Test @LooperMode(LooperMode.Mode.PAUSED)
    public void progressAndClearSurviveImmediateSwitchesBetweenAccountsSharingSettings() {
        AppPrefs profiles = AppPrefs.instance(RuntimeEnvironment.getApplication());
        profiles.enableMultiProfiles(false);
        profiles.onAccountChanged(profile(1));
        VideoStateService states = VideoStateService.instance(RuntimeEnvironment.getApplication());
        Video card = Video.from("abcdefghijk");
        states.save(new State(card, 120_000, 600_000));
        profiles.onAccountChanged(profile(2));
        assertNull(states.getByVideoId(card.videoId));
        ShadowLooper.shadowMainLooper().idleFor(Duration.ofSeconds(11));
        assertTrue(android.text.TextUtils.isEmpty(profiles.getStateUpdaterData()));
        states.save(new State(card, 240_000, 600_000));
        states.persistNow();
        profiles.onAccountChanged(profile(1));
        assertEquals(120_000, states.getByVideoId(card.videoId).positionMs);
        states.clear();
        profiles.onAccountChanged(profile(2));
        assertEquals(240_000, states.getByVideoId(card.videoId).positionMs);
        profiles.onAccountChanged(profile(1));
        assertNull(states.getByVideoId(card.videoId));
    }

    @Test @LooperMode(LooperMode.Mode.PAUSED)
    public void manualBackupIncludesPendingPlayerEditsAndRestoreHasNoLateOverwrite() {
        Application app = RuntimeEnvironment.getApplication();
        AppPrefs prefs = AppPrefs.instance(app);
        PlayerData player = PlayerData.instance(app);
        String key = "video_player_data";
        player.setClockEnabled(false);
        prefs.flushPendingProfileEdits();
        String initial = prefs.getProfileData(key);
        player.setClockEnabled(true);
        assertEquals(initial, prefs.getProfileData(key));
        prefs.flushPendingProfileEdits();
        assertNotEquals(initial, prefs.getProfileData(key));
        assertTrue(prefs.setProfileData(key, initial));
        ShadowLooper.shadowMainLooper().idleFor(Duration.ofSeconds(11));
        assertEquals(initial, prefs.getProfileData(key));
    }

    @Test public void disablingCaptionsClearsRepeatedSelectionsAndLegacyDuplicates() {
        Application app = RuntimeEnvironment.getApplication();
        AppPrefs prefs = AppPrefs.instance(app);
        PlayerData player = PlayerData.instance(app);
        player.setSubtitlesPerChannelEnabled(true);
        player.enableSubtitlesPerChannel("A");
        player.enableSubtitlesPerChannel("A");
        player.enableSubtitlesPerChannel("B");
        player.disableSubtitlesPerChannel("A");
        assertFalse(player.isSubtitlesPerChannelEnabled("A"));
        assertTrue(player.isSubtitlesPerChannelEnabled("B"));
        player.beforeProfileChange();
        String key = "video_player_data";
        String[] saved = Helpers.splitData(prefs.getProfileData(key));
        saved[54] = Helpers.mergeArray("A", "A", "B");
        assertTrue(prefs.setProfileData(key, Helpers.mergeData((Object[]) saved)));
        player.onProfileChanged();
        assertTrue(player.isSubtitlesPerChannelEnabled("A"));
        player.disableSubtitlesPerChannel("A");
        player.beforeProfileChange();
        player.onProfileChanged();
        assertFalse(player.isSubtitlesPerChannelEnabled("A"));
        assertTrue(player.isSubtitlesPerChannelEnabled("B"));
    }
}
