package com.liskovsoft.youtubeapi.service.internal;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.liskovsoft.googlecommon.common.models.auth.AccessToken;
import com.liskovsoft.mediaserviceinterfaces.SignInService.OnAccountChange;
import com.liskovsoft.mediaserviceinterfaces.oauth.Account;
import com.liskovsoft.sharedutils.helpers.Helpers;
import com.liskovsoft.sharedutils.misc.WeakHashSet;
import com.liskovsoft.sharedutils.mylogger.Log;
import com.liskovsoft.sharedutils.prefs.GlobalPreferences;
import com.liskovsoft.youtubeapi.app.AppService;
import com.liskovsoft.youtubeapi.auth.V2.AuthService;
import com.liskovsoft.googlecommon.common.models.auth.UserCode;
import com.liskovsoft.googlecommon.common.models.auth.info.AccountInt;
import com.liskovsoft.sharedutils.rx.RxHelper;
import com.liskovsoft.youtubeapi.service.YouTubeSignInService;
import com.liskovsoft.googlecommon.service.oauth.YouTubeAccount;

import io.reactivex.Observable;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

public class YouTubeAccountManager {
    private static final String TAG = YouTubeAccountManager.class.getSimpleName();
    private static YouTubeAccountManager sInstance;
    private boolean mStorageSynced;
    private final YouTubeSignInService mSignInService;
    private final WeakHashSet<OnAccountChange> mListeners = new WeakHashSet<>();
    /**
     * Fix ConcurrentModificationException when using {@link #getSelectedAccount()}
     */
    private volatile List<Account> mAccounts = new AccountList();

    private static final class AccountList extends CopyOnWriteArrayList<Account> {
        @Override
        public boolean add(Account account) {
            if (account == null) {
                return false;
            }

            mergeAndRemove(account);

            return super.add(account);
        }

        private void mergeAndRemove(Account account) {
            int index = indexOf(account);

            if (index != -1) {
                Account matched = get(index);

                // Don't remove these lines or you won't be able to enter to the account.
                while (contains(account)) {
                    remove(account);
                }

                // Do merge after the remove not before!!!
                ((YouTubeAccount) account).merge(matched);
            }
        }
    }

    private YouTubeAccountManager(YouTubeSignInService signInService) {
        mSignInService = signInService;
    }

    public static YouTubeAccountManager instance(YouTubeSignInService signInService) {
        if (sInstance == null) {
            sInstance = new YouTubeAccountManager(signInService);
        }

        return sInstance;
    }

    public Observable<String> signInObserve() {
        return RxHelper.createLong(emitter -> {
            UserCode userCodeResult = getAuthService().getUserCode();

            if (userCodeResult == null) {
                RxHelper.onError(emitter, "User code result is empty");
                return;
            }

            emitter.onNext(userCodeResult.getUserCode());

            try {
                AccessToken token = getAuthService().getAccessTokenWait(userCodeResult.getDeviceCode());

                if (!persistRefreshToken(token)) {
                    RxHelper.onError(emitter, "Could not save the account. Please retry.");
                    return;
                }

                emitter.onComplete();
            } catch (InterruptedException e) {
                // NOP
            }
        });
    }

    @Nullable
    public synchronized List<Account> getAccounts() {
        return mAccounts;
    }

    private boolean persistRefreshToken(AccessToken token) {
        if (token.getRefreshToken() == null || token.getAccessToken() == null || token.getTokenType() == null) return false;

        // Fetch the candidate accounts without selecting or storing a temporary account.
        List<AccountInt> accounts = getAuthService().getAccounts(token.getTokenType() + " " + token.getAccessToken());
        if (accounts == null || accounts.isEmpty()) return false;

        synchronized (mSignInService) {
            AccountList next = copyAccounts();
            for (Account account : next) ((YouTubeAccount) account).setSelected(false);
            for (AccountInt info : accounts) {
                YouTubeAccount account = YouTubeAccount.from(info);
                account.setRefreshToken(token.getRefreshToken());
                if (account.isSelected()) {
                    for (Account existing : next) ((YouTubeAccount) existing).setSelected(false);
                }
                next.add(account);
            }
            boolean selected = false;
            for (Account account : next) selected |= account.isSelected();
            if (!selected) ((YouTubeAccount) next.get(0)).setSelected(true);
            if (!persistAccounts(next)) return false;
            onAccountChanged();
            return true;
        }
    }

    private AccountList copyAccounts() {
        AccountList next = new AccountList();
        for (Account account : mAccounts) next.add(YouTubeAccount.from(account.toString()));
        return next;
    }

    public void selectAccount(Account newAccount) {
        if (Helpers.equals(newAccount, getSelectedAccount()) || (newAccount != null && !mAccounts.contains(newAccount))) return;

        AccountList next = copyAccounts();
        for (Account account : next) {
            ((YouTubeAccount) account).setSelected(newAccount != null && newAccount.equals(account));
        }
        if (persistAccounts(next)) onAccountChanged();
    }

    public void removeAccount(Account account) {
        AccountList next = new AccountList();
        next.addAll(mAccounts);
        if (account != null && next.remove(account) && persistAccounts(next)) onAccountChanged();
    }

    public synchronized Account getSelectedAccount() {
        for (Account account : mAccounts) {
            if (account != null && account.isSelected()) {
                return account;
            }
        }

        return null;
    }

    private boolean persistAccounts(AccountList next) {
        if (!setAccountManagerData(Helpers.mergeArray(next.toArray()))) return false;
        mAccounts = next;
        return true;
    }

    private void restoreAccounts() {
        String data = getAccountManagerData();

        if (data != null) publishAccounts(Helpers.splitArray(data));
    }

    // Keep storage I/O outside the lock. Readers arriving during decode wait
    // for all names to be available rather than observing a guest selection.
    private synchronized void publishAccounts(String[] split) {
        AccountList restored = new AccountList();
        for (String spec : split) {
            restored.add(YouTubeAccount.from(spec));
        }
        YouTubeAccount.preserveUniqueScopes(restored);
        mAccounts = restored;
    }

    private boolean setAccountManagerData(String data) {
        // We don't have context, so can't create instance here.
        // Let's hope someone already created one for us.
        if (GlobalPreferences.sInstance == null) {
            Log.e(TAG, "GlobalPreferences is null!");
            return false;
        }

        return GlobalPreferences.sInstance.setMediaServiceAccountData(data);
    }

    private String getAccountManagerData() {
        // We don't have context, so can't create instance here.
        // Let's hope someone already created one for us.
        if (GlobalPreferences.sInstance == null) {
            Log.e(TAG, "GlobalPreferences is null!");
            return null;
        }

        return GlobalPreferences.sInstance.getMediaServiceAccountData();
    }

    public void init() {
        restoreAccounts();
    }

    public void addOnAccountChange(OnAccountChange listener) {
        if (!mListeners.contains(listener)) {
            if (listener instanceof MediaServicePrefs) {
                mListeners.add(0, listener);
            } else {
                mListeners.add(listener);
            }
        }
    }

    private void onAccountChanged() {
        mSignInService.invalidateCache();
        AppService.instance().invalidateCache(); // regenerate visitor data
        FormatInfoWrapper.resetClient();

        notifyListeners();
    }

    /**
     * Sync avatars, names and emails
     */
    public void syncStorage() {
        if (mStorageSynced)
            return;

        List<Account> storedAccounts = getAccounts();

        if (storedAccounts != null && !storedAccounts.isEmpty()) {
            List<AccountInt> newAccounts = getAuthService().getAccounts();

            Account selectedAccount = getSelectedAccount();

            if (newAccounts != null) {
                AccountList next = new AccountList();
                next.addAll(storedAccounts);
                for (AccountInt newAccount : newAccounts) {
                    YouTubeAccount account = YouTubeAccount.from(newAccount);
                    account.setSelected(account.equals(selectedAccount));
                    if (next.contains(account)) next.add(account);
                }
                if (!persistAccounts(next)) return;
            }
        }

        mStorageSynced = true;
    }

    private void notifyListeners() {
        Account account = getSelectedAccount();

        // Fix sign in bug
        mListeners.forEach(listener -> {
            if (listener instanceof MediaServicePrefs) {
                listener.onAccountChanged(account);
            } else {
                RxHelper.runUser(() -> listener.onAccountChanged(account));
            }
        });
    }

    @NonNull
    private static AuthService getAuthService() {
        return AuthService.instance();
    }
}
