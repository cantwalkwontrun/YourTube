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
    enum Status { MISSING, LOADED, UNREADABLE, MALFORMED }
    private volatile Status status;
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

    public static synchronized AccountsData instance(Context context) {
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

    public boolean canRemove(Account target) {
        if (target == null || !isPasswordAccepted()) return false;
        if (passwordFor(target) == null) return true;
        String key = AppPrefs.accountKey(target);
        return key != null && key.equals(mAcceptedAccount) &&
                key.equals(AppPrefs.accountKey(MediaServiceManager.instance().getSelectedAccount()));
    }

    public boolean isPasswordAccepted() {
        if (!available() || !com.liskovsoft.youtubeapi.service.YouTubeSignInService.instance().accountsReady()) return false;
        Account selected = MediaServiceManager.instance().getSelectedAccount();
        String accepted = mAcceptedAccount;
        return (passwordFor(selected) == null || (accepted != null && accepted.equals(AppPrefs.accountKey(selected))))
                && selected == MediaServiceManager.instance().getSelectedAccount();
    }

    public void clearPasswordAcceptance() {
        mAcceptedAccount = null;
    }

    public boolean acceptVerifiedAccount(String owner) {
        // Never transfer a PIN check to an account selected during password verification.
        if (!available() || owner == null || !owner.equals(AppPrefs.accountKey(MediaServiceManager.instance().getSelectedAccount()))) return false;
        mAcceptedAccount = owner;
        return true;
    }

    public boolean available() {
        return status == Status.MISSING || status == Status.LOADED;
    }

    public synchronized boolean retryRead() {
        if (!available()) restoreState();
        return available();
    }

    private void restoreState() {
        String data;
        try {
            data = mAppPrefs.readAccounts();
        } catch (java.io.IOException | SecurityException failure) {
            status = Status.UNREADABLE;
            return;
        } catch (ClassCastException wrongType) {
            status = Status.MALFORMED;
            return;
        }
        if (data == null) {
            status = Status.MISSING;
            return;
        }
        status = Status.MALFORMED;
        String[] split = Helpers.splitData(data);
        if (split.length != 4 || !("true".equals(split[0]) || "false".equals(split[0]))) return;
        String[] records = Helpers.parseArray(split, 3);
        if (records == null || !Helpers.mergeArray((Object[]) records).equals(split[3])) return;
        Map<String, PasswordItem> loaded = new HashMap<>();
        for (String record : records) {
            PasswordItem item = PasswordItem.fromString(record);
            if (item.accountName == null || item.accountName.isEmpty() || !record.equals(item.toString())
                    || loaded.put(item.accountName, item) != null) return;
            if (item.password != null && (item.password.isEmpty() || (item.password.startsWith("yt-pin-")
                    && !com.liskovsoft.smartyoutubetv2.common.utils.LocalPassword.isEncoded(item.password)))) return;
        }
        mPasswords.clear();
        mPasswords.putAll(loaded);
        mIsSelectAccountOnBootEnabled = Boolean.parseBoolean(split[0]);
        status = Status.LOADED;
    }

    private boolean persistState(boolean select, Map<String, PasswordItem> passwords) {
        return available() && mAppPrefs.writeAppData(ACCOUNTS_DATA, Helpers.mergeData(
                select, null, null, Helpers.mergeArray(passwords.values().toArray())
        ));
    }

    @Override
    public void onAccountChanged(Account account) {
        mAcceptedAccount = null;
    }
}
