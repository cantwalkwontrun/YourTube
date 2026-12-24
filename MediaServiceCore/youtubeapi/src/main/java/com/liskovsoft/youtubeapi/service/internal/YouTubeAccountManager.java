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
    private volatile boolean mStorageSynced;
    private volatile long selectionRevision;
    public long selectionRevision() { return selectionRevision; }
    private enum State { PENDING, GUEST, RESTORED, FAILED }
    private volatile State state = State.PENDING;

    public boolean ready() {
        return state == State.RESTORED || state == State.GUEST;
    }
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

            if (emitter.isDisposed()) return;
            emitter.onNext(userCodeResult.getUserCode());
            if (emitter.isDisposed()) return;

            try {
                AccessToken token = getAuthService().getAccessTokenWait(userCodeResult.getDeviceCode());

                if (emitter.isDisposed()) return;
                if (!persistRefreshToken(token, emitter)) {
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

    private boolean persistRefreshToken(AccessToken token, io.reactivex.ObservableEmitter<String> emitter) {
        if (!ready() || token.getRefreshToken() == null || token.getAccessToken() == null || token.getTokenType() == null) return false;

        // Fetch the candidate accounts without selecting or storing a temporary account.
        List<AccountInt> accounts = getAuthService().getAccounts(token.getTokenType() + " " + token.getAccessToken());
        if (accounts == null || accounts.isEmpty()) return false;

        synchronized (mSignInService) {
            AccountList next = copyAccounts();
            YouTubeAccount preferred = null;
            for (AccountInt info : accounts) {
                if (info == null || info.isDisabled()) continue;
                YouTubeAccount account = YouTubeAccount.from(info);
                account.setRefreshToken(token.getRefreshToken());
                // Default to the first incoming viewer. AccountList replaces duplicates on add.
                if (preferred == null || account.isSelected() || account.equals(preferred)) {
                    preferred = account;
                }
                next.add(account);
            }
            if (preferred == null) return false;
            for (Account account : next) ((YouTubeAccount) account).setSelected(account == preferred);
            // The sign-in screen may have closed while account details were loading.
            if (emitter.isDisposed()) return false;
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
        if (!ready() || Helpers.equals(newAccount, getSelectedAccount()) || (newAccount != null && !mAccounts.contains(newAccount))) return;

        AccountList next = copyAccounts();
        for (Account account : next) {
            ((YouTubeAccount) account).setSelected(newAccount != null && newAccount.equals(account));
        }
        if (persistAccounts(next)) onAccountChanged();
    }

    public void removeAccount(Account account) {
        AccountList next = new AccountList();
        next.addAll(mAccounts);
        if (ready() && account != null && next.remove(account) && persistAccounts(next)) onAccountChanged();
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
        state = getSelectedAccount() == null ? State.GUEST : State.RESTORED;
        return true;
    }

    private void restoreAccounts() {
        String data = getAccountManagerData();

        if (data != null) {
            if (data.isEmpty()) throw new IllegalStateException("Empty account store");
            publishAccounts(Helpers.splitArray(data));
        }
    }

    // Keep storage I/O outside the lock. Readers arriving during decode wait
    // for all names to be available rather than observing a guest selection.
    private synchronized void publishAccounts(String[] split) {
        AccountList restored = new AccountList();
        for (String spec : split) {
            YouTubeAccount account = YouTubeAccount.from(spec);
            String flag = Helpers.parseStr(Helpers.splitData(spec), 3);
            if (account == null || account.getRefreshToken().isEmpty() ||
                    !("true".equals(flag) || "false".equals(flag))) throw new IllegalStateException("Invalid account record");
            restored.add(account);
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

    public synchronized boolean init() {
        if (ready()) return true;
        if (GlobalPreferences.sInstance == null) return false;
        try {
            restoreAccounts();
            state = getSelectedAccount() == null ? State.GUEST : State.RESTORED;
            return true;
        } catch (RuntimeException failure) {
            state = State.FAILED;
            Log.e(TAG, "Local account recovery failed");
            return false;
        }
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
        selectionRevision++;
        mStorageSynced = false;
        mSignInService.invalidateCache();
        AppService.instance().invalidateCache(); // regenerate visitor data
        FormatInfoWrapper.resetClient();

        notifyListeners();
    }

    /**
     * Sync avatars, names and emails
     */
    public void syncStorage(List<Account> snapshot, Account selected, String authorization) {
        if (mStorageSynced || authorization == null || selected == null) return;
        List<AccountInt> updates = getAuthService().getAccounts(authorization);
        synchronized (mSignInService) {
            // Every durable mutation publishes a fresh list, even A -> B -> A.
            if (updates == null || snapshot != mAccounts || selected != getSelectedAccount()) return;
            AccountList next = new AccountList();
            next.addAll(snapshot);
            for (AccountInt update : updates) {
                YouTubeAccount account = YouTubeAccount.from(update);
                account.setSelected(account.equals(selected));
                if (next.contains(account)) next.add(account);
            }
            if (persistAccounts(next)) mStorageSynced = true;
        }
    }

    private void notifyListeners() {
        Account account = getSelectedAccount();
        long revision = selectionRevision;

        // Fix sign in bug
        mListeners.forEach(listener -> {
            if (listener instanceof MediaServicePrefs) {
                listener.onAccountChanged(account);
            } else {
                new android.os.Handler(android.os.Looper.getMainLooper()).post(() -> {
                    if (revision == selectionRevision) listener.onAccountChanged(getSelectedAccount());
                });
            }
        });
    }

    @NonNull
    private static AuthService getAuthService() {
        return AuthService.instance();
    }
}
