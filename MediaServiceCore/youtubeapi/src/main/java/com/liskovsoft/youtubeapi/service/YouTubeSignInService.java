package com.liskovsoft.youtubeapi.service;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import com.liskovsoft.mediaserviceinterfaces.SignInService;
import com.liskovsoft.mediaserviceinterfaces.oauth.Account;
import com.liskovsoft.sharedutils.helpers.Helpers;
import com.liskovsoft.sharedutils.mylogger.Log;
import com.liskovsoft.sharedutils.prefs.GlobalPreferences;
import com.liskovsoft.youtubeapi.auth.V2.AuthService;
import com.liskovsoft.googlecommon.common.models.auth.AccessToken;
import com.liskovsoft.googlecommon.common.helpers.RetrofitOkHttpHelper;
import com.liskovsoft.googlecommon.service.oauth.YouTubeAccount;
import com.liskovsoft.youtubeapi.service.internal.YouTubeAccountManager;
import io.reactivex.Observable;

import java.util.List;
import java.util.Map;

/** A local selection can remain signed in offline. Request headers depend on the current selection. */
public class YouTubeSignInService implements SignInService {
    private static final String TAG = YouTubeSignInService.class.getSimpleName();
    private static final long TOKEN_REFRESH_PERIOD_MS = 60 * 60 * 1_000; // NOTE: auth token max lifetime is 60 min
    private static YouTubeSignInService sInstance;
    private final YouTubeAccountManager mAccountManager;
    private volatile String mCachedAuthorizationHeader;
    private final Object refreshLock = new Object();
    private volatile long revision;


    public boolean restoreLocalAccounts() { return mAccountManager.init(); }

    public long selectionRevision() { return mAccountManager.selectionRevision(); }

    public boolean accountsReady() { return mAccountManager.ready(); }
    private long mCacheUpdateTime;

    private YouTubeSignInService() {
        mAccountManager = YouTubeAccountManager.instance(this);

        GlobalPreferences.setOnInit(() -> {
            if (!restoreLocalAccounts()) return;
            try {
                updateAuthHeadersIfNeeded();
            } catch (Exception e) {
                // Host not found
                Log.e(TAG, "OAuth refresh unavailable");
            }
        });
    }

    public static synchronized YouTubeSignInService instance() {
        if (sInstance == null) {
            sInstance = new YouTubeSignInService();
        }

        return sInstance;
    }

    @Override
    public Observable<String> signInObserve() {
        return mAccountManager.signInObserve();
    }

    public void checkAuth() {
        updateAuthHeadersIfNeeded();
    }

    private void updateAuthHeadersIfNeeded() {
        if (!restoreLocalAccounts()) return;
        synchronized (refreshLock) {
            Account selected;
            List<Account> snapshot;
            long owner;
            synchronized (this) {
                if (mCachedAuthorizationHeader != null && Helpers.equals(mCachedAuthorizationHeader,
                        RetrofitOkHttpHelper.getAuthHeaders().get("Authorization"))
                        && System.currentTimeMillis() - mCacheUpdateTime < TOKEN_REFRESH_PERIOD_MS) return;
                selected = getSelectedAccount();
                snapshot = getAccounts();
                owner = revision;
            }
            String header = selected == null ? null : createAuthorizationHeader(((YouTubeAccount) selected).getRefreshToken());
            synchronized (this) {
                if (revision != owner || selected != getSelectedAccount()) return;
                mCachedAuthorizationHeader = header;
                syncWithRetrofit();
                mCacheUpdateTime = System.currentTimeMillis();
            }
            mAccountManager.syncStorage(snapshot, selected, header);
        }
    }

    public Map<String, String> headersFor(Account owner) {
        long expected;
        synchronized (this) {
            if (owner == null || owner != getSelectedAccount()) return null;
            expected = revision;
        }
        checkAuth();
        synchronized (this) {
            if (expected != revision || mCachedAuthorizationHeader == null) return null;
            Map<String, String> headers = new java.util.HashMap<>();
            headers.put("Authorization", mCachedAuthorizationHeader);
            String page = ((YouTubeAccount) owner).getPageIdToken();
            if (page != null) headers.put("X-Goog-Pageid", page);
            return headers;
        }
    }

    @Override
    public boolean isSigned() {
        // Condition created for the case when a device in offline mode.
        return getSelectedAccount() != null;
    }

    @Override
    public List<Account> getAccounts() {
        // The account picker may be the first reader after process recreation.
        if (!accountsReady() && GlobalPreferences.isInitialized()) restoreLocalAccounts();
        return mAccountManager.getAccounts();
    }

    @Nullable
    @Override
    public Account getSelectedAccount() {
        if (!accountsReady() && GlobalPreferences.isInitialized()) restoreLocalAccounts();
        return mAccountManager.getSelectedAccount();
    }

    public synchronized void invalidateCache() {
        revision++;
        RetrofitOkHttpHelper.getAuthHeaders().clear();
        mCachedAuthorizationHeader = null;
        mCacheUpdateTime = 0;
    }

    // Fix empty content when quickly switch accounts???
    @Override
    public synchronized void selectAccount(Account account) {
        mAccountManager.selectAccount(account);
    }

    @Override
    public synchronized void removeAccount(Account account) {
        mAccountManager.removeAccount(account);
    }

    @Override
    public String printDebugInfo() {
        String name = "none";
        String header = "none";
        String token = "none";

        if (mCachedAuthorizationHeader != null) {
            header = "ok";
        }

        Account account = getSelectedAccount();

        if (account instanceof YouTubeAccount) {
            if (account.getName() != null) {
                name = "ok";
            }
            if (((YouTubeAccount) account).getRefreshToken() != null) {
                token = "ok";
            }
        }

        return String.format("name=%s;header=%s;token=%s", name, header, token);
    }

    /**
     * Authorization should be updated periodically (see expire_in field in response)
     */
    private String createAuthorizationHeader(String refreshToken) {
        Log.d(TAG, "Updating authorization header...");

        String authorizationHeader = null;

        AccessToken token = obtainAccessToken(refreshToken);

        if (token != null) {
            authorizationHeader = String.format("%s %s", token.getTokenType(), token.getAccessToken());
        } else {
            Log.e(TAG, "Access token is null!");
        }

        return authorizationHeader;
    }

    private AccessToken obtainAccessToken(String refreshToken) {
        // We don't have context, so can't create instance here.
        // Let's hope someone already created one for us.
        if (GlobalPreferences.sInstance == null) {
            Log.e(TAG, "GlobalPreferences is null!");
            return null;
        }

        AccessToken token = null;

        if (refreshToken != null) {
            token = getAuthService().updateAccessToken(refreshToken);
        }

        return token;
    }

    private void syncWithRetrofit() {
        if (Helpers.isJUnitTest()) {
            return;
        }

        Map<String, String> headers = RetrofitOkHttpHelper.getAuthHeaders();
        headers.clear();

        Account selectedAccount = getSelectedAccount();

        if (mCachedAuthorizationHeader != null && selectedAccount != null) {
            headers.put("Authorization", mCachedAuthorizationHeader);
            String pageIdToken = ((YouTubeAccount) selectedAccount).getPageIdToken();
            if (pageIdToken != null) {
                // Apply branded account rights (restricted videos). Branded refresh token with current account page id.
                headers.put("X-Goog-Pageid", pageIdToken);
            }
        }
    }

    @Override
    public void addOnAccountChange(OnAccountChange listener) {
        mAccountManager.addOnAccountChange(listener);
    }

    @NonNull
    private static AuthService getAuthService() {
        return AuthService.instance();
    }
}
