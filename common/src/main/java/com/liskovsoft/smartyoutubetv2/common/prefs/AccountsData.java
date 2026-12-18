package com.liskovsoft.smartyoutubetv2.common.prefs;

import android.annotation.SuppressLint;
import android.content.Context;
import androidx.annotation.NonNull;
import com.liskovsoft.mediaserviceinterfaces.oauth.Account;
import com.liskovsoft.sharedutils.helpers.Helpers;
import com.liskovsoft.smartyoutubetv2.common.misc.MediaServiceManager;
import com.liskovsoft.smartyoutubetv2.common.misc.MediaServiceManager.AccountChangeListener;

import java.util.HashMap;
import java.util.Map;

public class AccountsData implements AccountChangeListener {
    private static final String ACCOUNTS_DATA = "accounts_data";
    @SuppressLint("StaticFieldLeak")
    private static AccountsData sInstance;
    private final AppPrefs mAppPrefs;
    private boolean mIsSelectAccountOnBootEnabled;
    private volatile String mAcceptedAccount;
    private final Map<String, PasswordItem> mPasswords = new HashMap<>();

    private static class PasswordItem {
        public String accountName;
        public String password;

        public PasswordItem(String accountName, String password) {
            this.accountName = accountName;
            this.password = password;
        }

        public static PasswordItem fromString(String specs) {
            String[] split = Helpers.splitObj(specs);

            if (split == null || split.length != 2) {
                return new PasswordItem(null, null);
            }

            return new PasswordItem(Helpers.parseStr(split[0]), Helpers.parseStr(split[1]));
        }

        @NonNull
        @Override
        public String toString() {
            return Helpers.mergeObj(accountName, password);
        }
    }

    private AccountsData(Context context) {
        this(AppPrefs.instance(context));
        MediaServiceManager.instance().addAccountListener(this);
    }

    AccountsData(AppPrefs prefs) {
        mAppPrefs = prefs;
        restoreState();
    }

    public static AccountsData instance(Context context) {
        if (sInstance == null) {
            sInstance = new AccountsData(context.getApplicationContext());
        }

        return sInstance;
    }

    public synchronized boolean selectAccountOnBoot(boolean select) {
        if (!persistState(select, mPasswords)) return false;
        mIsSelectAccountOnBootEnabled = select;
        return true;
    }

    public boolean isSelectAccountOnBootEnabled() {
        return mIsSelectAccountOnBootEnabled;
    }

    public boolean setAccountPassword(String owner, String password) {
        Account selected = MediaServiceManager.instance().getSelectedAccount();
        return owner != null && owner.equals(AppPrefs.accountKey(selected)) && savePassword(selected, password);
    }

    synchronized boolean savePassword(Account account, String password) {
        if (account == null || account.isEmpty()) return false;
        Map<String, PasswordItem> pending = new HashMap<>(mPasswords);
        String key = AppPrefs.accountKey(account);
        PasswordItem legacy = AppPrefs.isLegacyName(account.getName()) ? mPasswords.get(account.getName()) : null;
        if (legacy != null && legacy.password != null && !com.liskovsoft.smartyoutubetv2.common.utils.LocalPassword.isEncoded(legacy.password)) {
            pending.put(legacy.accountName, new PasswordItem(legacy.accountName, com.liskovsoft.smartyoutubetv2.common.utils.LocalPassword.encode(legacy.password)));
        }
        // A null entry explicitly clears only this account's legacy PIN.
        pending.put(key, new PasswordItem(key, com.liskovsoft.smartyoutubetv2.common.utils.LocalPassword.encode(password)));

        // A failed write must leave both the active lock and the next boot unchanged.
        if (!persistState(mIsSelectAccountOnBootEnabled, pending)) return false;
        mPasswords.clear();
        mPasswords.putAll(pending);
        mAcceptedAccount = null;
        return true;
    }

    public String getAccountPassword() {
        return passwordFor(MediaServiceManager.instance().getSelectedAccount());
    }

    synchronized String passwordFor(Account account) {
        if (account == null) return null;
        PasswordItem passwordItem = mPasswords.get(AppPrefs.accountKey(account));
        if (passwordItem == null && account.getLegacyPinKey() != null) passwordItem = mPasswords.get(account.getLegacyPinKey());
        if (passwordItem == null && AppPrefs.isLegacyName(account.getName())) passwordItem = mPasswords.get(account.getName());

        return passwordItem != null ? passwordItem.password : null;
    }

    public boolean isPasswordAccepted() {
        Account selected = MediaServiceManager.instance().getSelectedAccount();
        String accepted = mAcceptedAccount;
        return passwordFor(selected) == null || (accepted != null && accepted.equals(AppPrefs.accountKey(selected)));
    }

    public void clearPasswordAcceptance() {
        mAcceptedAccount = null;
    }

    public boolean acceptVerifiedAccount(String owner) {
        // Never transfer a PIN check to an account selected during password verification.
        if (owner == null || !owner.equals(AppPrefs.accountKey(MediaServiceManager.instance().getSelectedAccount()))) return false;
        mAcceptedAccount = owner;
        return true;
    }

    private void restoreState() {
        String data = mAppPrefs.readAppData(ACCOUNTS_DATA);

        String[] split = Helpers.splitData(data);

        mIsSelectAccountOnBootEnabled = Helpers.parseBoolean(split, 0, false);
        // mIsAccountProtectedWithPassword
        // mAccountPassword
        String[] passwords = Helpers.parseArray(split, 3);

        if (passwords != null) {
            for (String passwordSpec : passwords) {
                PasswordItem item = PasswordItem.fromString(passwordSpec);
                mPasswords.put(item.accountName, item);
            }
        }
    }

    private boolean persistState(boolean select, Map<String, PasswordItem> passwords) {
        return mAppPrefs.writeAppData(ACCOUNTS_DATA, Helpers.mergeData(
                select, null, null, Helpers.mergeArray(passwords.values().toArray())
        ));
    }

    @Override
    public void onAccountChanged(Account account) {
        mAcceptedAccount = null;
    }
}
