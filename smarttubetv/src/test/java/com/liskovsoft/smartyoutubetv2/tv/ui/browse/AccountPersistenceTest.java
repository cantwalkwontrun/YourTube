package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Application;

import com.liskovsoft.googlecommon.service.oauth.YouTubeAccount;
import com.liskovsoft.mediaserviceinterfaces.oauth.Account;
import com.liskovsoft.sharedutils.helpers.FileHelpers;
import com.liskovsoft.sharedutils.helpers.Helpers;
import com.liskovsoft.sharedutils.prefs.GlobalPreferences;
import com.liskovsoft.youtubeapi.service.YouTubeSignInService;
import com.liskovsoft.youtubeapi.service.internal.YouTubeAccountManager;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.Implementation;
import org.robolectric.annotation.Implements;

import java.io.File;

import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, application = Application.class, shadows = AccountPersistenceTest.NoNetwork.class)
public class AccountPersistenceTest {
    @Implements(GlobalPreferences.class)
    public static class NoNetwork {
        @Implementation public static void setOnInit(Runnable callback) {
            // Restore explicitly, without starting the background token refresh.
        }
    }

    @org.junit.Before @org.junit.After public void resetAccountInstances() {
        org.robolectric.util.ReflectionHelpers.setStaticField(YouTubeSignInService.class, "sInstance", null);
        org.robolectric.util.ReflectionHelpers.setStaticField(YouTubeAccountManager.class, "sInstance", null);
    }

    private static YouTubeAccountManager freshManager() {
        return org.robolectric.util.ReflectionHelpers.callConstructor(YouTubeAccountManager.class,
                org.robolectric.util.ReflectionHelpers.ClassParameter.from(YouTubeSignInService.class, YouTubeSignInService.instance()));
    }

    @Test public void coldListFirstRestoresSelectionAndRespectsGuest() {
        GlobalPreferences prefs = GlobalPreferences.instance(RuntimeEnvironment.getApplication());
        YouTubeAccount a = YouTubeAccount.from(Helpers.mergeData(1, "Alpha", null, true, "synthetic-a"));
        YouTubeAccount b = YouTubeAccount.from(Helpers.mergeData(2, "Bravo", null, false, "synthetic-b"));
        assertTrue(prefs.setMediaServiceAccountData(Helpers.mergeArray(a, b)));
        YouTubeSignInService service = YouTubeSignInService.instance();
        assertEquals(2, service.getAccounts().size());
        assertEquals(a, service.getSelectedAccount());
        YouTubeAccountManager manager = freshManager();
        assertTrue(manager.init());
        manager.selectAccount(b);
        manager = freshManager();
        assertTrue(manager.init());
        assertEquals(b, manager.getSelectedAccount());
        manager.selectAccount(null);
        manager = freshManager();
        assertTrue(manager.init());
        assertNull(manager.getSelectedAccount());
        assertEquals(2, manager.getAccounts().size());
    }

    @Test public void failedChangesKeepTheOriginalSelectionAndAllowRetry() {
        GlobalPreferences prefs = GlobalPreferences.instance(RuntimeEnvironment.getApplication());
        YouTubeAccountManager manager = YouTubeAccountManager.instance(YouTubeSignInService.instance());
        YouTubeAccount a = YouTubeAccount.from(Helpers.mergeData(1, "Alpha", null, true, "synthetic-a"));
        YouTubeAccount b = YouTubeAccount.from(Helpers.mergeData(2, "Bravo", null, false, "synthetic-b"));
        String original = Helpers.mergeArray(a, b);
        assertTrue(prefs.setMediaServiceAccountData(original));
        manager.init();
        Account selected = manager.getSelectedAccount();
        assertEquals(a, selected);
        File blocked = new File(FileHelpers.getFilesDir(prefs.getContext()), "global_prefs/media_service_account_data.tmp");
        assertTrue(blocked.mkdir());
        manager.selectAccount(b);
        assertSame(selected, manager.getSelectedAccount());
        manager.removeAccount(a);
        assertSame(selected, manager.getSelectedAccount());
        assertEquals(2, manager.getAccounts().size());
        assertEquals(original, prefs.getMediaServiceAccountData());
        assertTrue(blocked.delete());
        manager.removeAccount(a);
        assertNull(manager.getSelectedAccount());
        manager = freshManager();
        assertTrue(manager.init());
        assertEquals(1, manager.getAccounts().size());
        assertEquals(b, manager.getAccounts().get(0));
        manager.removeAccount(b);
        manager = freshManager();
        assertTrue(manager.init());
        assertTrue(manager.getAccounts().isEmpty());
    }
}
