package com.liskovsoft.smartyoutubetv2.common.app.presenters.settings;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.drawable.Drawable;
import android.text.TextUtils;

import com.liskovsoft.mediaserviceinterfaces.oauth.Account;
import com.liskovsoft.sharedutils.helpers.Helpers;
import com.liskovsoft.sharedutils.helpers.MessageHelpers;
import com.liskovsoft.smartyoutubetv2.common.R;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.OptionItem;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.UiOptionItem;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.AppDialogPresenter;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.BrowsePresenter;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.YTSignInPresenter;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.base.BasePresenter;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.dialogs.AccountSelectionPresenter;
import com.liskovsoft.smartyoutubetv2.common.misc.MediaServiceManager;
import com.liskovsoft.smartyoutubetv2.common.prefs.AccountsData;
import com.liskovsoft.smartyoutubetv2.common.prefs.AppPrefs;
import com.liskovsoft.smartyoutubetv2.common.utils.AppDialogUtil;
import com.liskovsoft.smartyoutubetv2.common.utils.GlideIconFetcher;
import com.liskovsoft.smartyoutubetv2.common.utils.SimpleEditDialog;
import com.liskovsoft.smartyoutubetv2.common.utils.Utils;

import java.util.ArrayList;
import java.util.List;

public class AccountSettingsPresenter extends BasePresenter<Void> {
    private static final String TAG = AccountSettingsPresenter.class.getSimpleName();
    @SuppressLint("StaticFieldLeak")
    private static AccountSettingsPresenter sInstance;
    private final MediaServiceManager mMediaServiceManager;

    public AccountSettingsPresenter(Context context) {
        super(context);
        mMediaServiceManager = MediaServiceManager.instance();
    }

    public static AccountSettingsPresenter instance(Context context) {
        if (sInstance == null) {
            sInstance = new AccountSettingsPresenter(context);
        }

        sInstance.setContext(context);

        return sInstance;
    }

    public void unhold() {
        sInstance = null;
    }

    public void show() {
        AppDialogPresenter dialog = AppDialogPresenter.instance(getContext());
        mMediaServiceManager.loadAccounts(accounts -> dialog.runSettingsAction(() ->
                fetchImagesAndShowDialog(accounts, dialog)));
    }

    private void fetchImagesAndShowDialog(List<Account> accounts, AppDialogPresenter dialog) {
        GlideIconFetcher.fetchDrawables(getContext(),
                Helpers.map(accounts, Account::getAvatarImageUrl),
                icons -> dialog.runSettingsAction(() -> createAndShowDialog(accounts, icons)));
    }

    private void createAndShowDialog(List<Account> accounts, List<Drawable> icons) {
        AppDialogPresenter settingsPresenter = AppDialogPresenter.instance(getContext());

        appendSelectAccountSection(accounts, icons, settingsPresenter);
        appendSignInButton(settingsPresenter);
        appendSignOutSection(accounts, icons, settingsPresenter);
        appendProtectAccountWithPassword(settingsPresenter);
        appendSeparateSettings(settingsPresenter);
        appendSelectAccountOnBoot(settingsPresenter);

        Account account = getSignInService().getSelectedAccount();
        int accountIndex = accounts != null ? accounts.indexOf(account) : -1;
        CharSequence accountIcon = accountIndex >= 0 && icons != null && accountIndex < icons.size() ? Utils.icon(icons.get(accountIndex)) : null;
        settingsPresenter.showDialog(account != null ? accountLabel(account, accountIcon)
                : getContext().getString(R.string.settings_accounts), this::unhold);
    }

    private void appendSelectAccountSection(List<Account> accounts, List<Drawable> icons, AppDialogPresenter settingsPresenter) {
        if (accounts == null || accounts.isEmpty()) {
            return;
        }

        List<OptionItem> optionItems = new ArrayList<>();

        int selected = -1;
        for (int i=0; i<accounts.size(); i++) {
            if (accounts.get(i).isSelected()) { selected=i; break; }
        }
        optionItems.add(UiOptionItem.from(
                getContext().getString(R.string.dialog_account_none), optionItem -> {
                    AccountSelectionPresenter.instance(getContext()).selectAccount(null);
                    settingsPresenter.closeDialog();
                }, selected == -1
        ));
        for (int i=0; i<accounts.size(); i++) {
            Account account=accounts.get(i);
            CharSequence icon=icons!=null && i<icons.size() ? Utils.icon(icons.get(i)) : null;
            optionItems.add(UiOptionItem.from(accountLabel(account, icon), option -> {
                AccountSelectionPresenter.instance(getContext()).selectAccount(account);
                settingsPresenter.closeDialog();
            }, i==selected));
        }

        String categoryTitle = getContext().getString(R.string.dialog_account_list);
        settingsPresenter.appendRadioCategory(categoryTitle, optionItems);
    }

    private void appendSignOutSection(List<Account> accounts, List<Drawable> icons, AppDialogPresenter settingsPresenter) {
        if (accounts == null || accounts.isEmpty()) {
            return;
        }

        List<OptionItem> optionItems = new ArrayList<>();

        AccountsData access = AccountsData.instance(getContext());
        int index = -1;

        for (Account account : accounts) {
            index++;
            if (!access.canRemove(account)) continue;
            CharSequence icon = icons!=null && index<icons.size() ? Utils.icon(icons.get(index)) : null;
            optionItems.add(UiOptionItem.from(
                    accountLabel(account, icon), option ->
                        AppDialogUtil.showConfirmationDialog(
                                getContext(), getContext().getString(R.string.dialog_remove_account) + " · " + displayName(account), () -> {
                                    MediaServiceManager.changeAccount(() -> {
                                        if (access.canRemove(account)) getSignInService().removeAccount(account);
                                    }, () -> {
                                        if (getSignInService().getAccounts().contains(account)) {
                                            MessageHelpers.showLongMessage(getContext(), "Could not remove the account. Check available storage and retry.");
                                            return;
                                        }
                                        BrowsePresenter.instance(getContext()).refresh(false);
                                        settingsPresenter.closeDialog();
                                        MessageHelpers.showMessage(getContext(), R.string.msg_done);
                                    });
                                })
            ));
        }

        if (!optionItems.isEmpty()) settingsPresenter.appendStringsCategory(getContext().getString(R.string.dialog_remove_account), optionItems);
    }

    private void appendSignInButton(AppDialogPresenter settingsPresenter) {
        settingsPresenter.appendSingleButton(UiOptionItem.from(
                getContext().getString(R.string.dialog_add_account), option -> YTSignInPresenter.instance(getContext()).start()));
    }

    private void appendSelectAccountOnBoot(AppDialogPresenter settingsPresenter) {
        settingsPresenter.appendSingleSwitch(UiOptionItem.from(getContext().getString(R.string.select_account_on_boot), optionItem -> {
            if (!AccountsData.instance(getContext()).selectAccountOnBoot(optionItem.isSelected())) {
                MessageHelpers.showLongMessage(getContext(), "Could not save the startup preference.");
                settingsPresenter.closeDialog();
            }
        }, AccountsData.instance(getContext()).isSelectAccountOnBootEnabled()));
    }

    private void appendProtectAccountWithPassword(AppDialogPresenter settingsPresenter) {
        if (AppPrefs.accountKey(mMediaServiceManager.getSelectedAccount()) == null) return;
        settingsPresenter.appendSingleSwitch(UiOptionItem.confirmedSwitch(
                getContext().getString(R.string.protect_account_with_password), null, optionItem -> {
            if (optionItem.isSelected()) {
                showAddPasswordDialog(settingsPresenter);
            } else {
                showRemovePasswordDialog(settingsPresenter);
            }
        }, () -> AccountsData.instance(getContext()).getAccountPassword() != null));
    }

    private void appendSeparateSettings(AppDialogPresenter settingsPresenter) {
        settingsPresenter.appendSingleSwitch(UiOptionItem.from(getContext().getString(R.string.multi_profiles),
                option -> {
                    AppPrefs.instance(getContext()).enableMultiProfiles(option.isSelected());
                    BrowsePresenter.instance(getContext()).updateSections();
                },
                AppPrefs.instance(getContext()).isMultiProfilesEnabled()));
    }

    public static CharSequence accountLabel(Account account, CharSequence icon) {
        return icon == null ? displayName(account) : TextUtils.concat(icon, " ", displayName(account));
    }

    public static String displayName(Account account) {
        String name = account.getName();
        if (TextUtils.isEmpty(name) || name.contains("@")) name = "YouTube account";
        String email = account.getEmail();
        if (TextUtils.isEmpty(email) || email.indexOf('@') <= 0) return name;
        return name + " (" + email.charAt(0) + "•••)";
    }

    private boolean savePassword(String owner, String value) {
        if (AccountsData.instance(getContext()).setAccountPassword(owner, value)) return true;
        MessageHelpers.showLongMessage(getContext(), "Could not save the account PIN. Check available storage and retry.");
        return false;
    }

    private void showAddPasswordDialog(AppDialogPresenter settingsPresenter) {
        String owner = AppPrefs.accountKey(mMediaServiceManager.getSelectedAccount());
        if (owner == null || AccountsData.instance(getContext()).getAccountPassword() != null) return;
        settingsPresenter.closeDialog();
        SimpleEditDialog.showPassword(
                getContext(),
                getContext().getString(R.string.enter_account_password),
                null,
                newValue -> {
                    AccountsData data = AccountsData.instance(getContext());
                    if (!owner.equals(AppPrefs.accountKey(mMediaServiceManager.getSelectedAccount())) ||
                            data.getAccountPassword() != null) return false;
                    if (!savePassword(owner, newValue)) return false;
                    BrowsePresenter.instance(getContext()).updateSections();
                    //onSuccess.run();
                    return true;
                });
    }

    private void showRemovePasswordDialog(AppDialogPresenter settingsPresenter) {
        String owner = AppPrefs.accountKey(mMediaServiceManager.getSelectedAccount());
        String password = AccountsData.instance(getContext()).getAccountPassword();

        if (password == null) {
            return;
        }

        settingsPresenter.closeDialog();
        SimpleEditDialog.showPassword(
                getContext(),
                getContext().getString(R.string.enter_account_password),
                null,
                newValue -> {
                    if (owner != null && owner.equals(AppPrefs.accountKey(mMediaServiceManager.getSelectedAccount())) &&
                            password.equals(AccountsData.instance(getContext()).getAccountPassword()) &&
                            Utils.passwordMatch(password, newValue)) {
                        if (!savePassword(owner, null)) return false;
                        BrowsePresenter.instance(getContext()).updateSections();
                        //onSuccess.run();
                        return true;
                    }
                    return false;
                });
    }

    public void showCheckPasswordDialog() {
        String owner = AppPrefs.accountKey(mMediaServiceManager.getSelectedAccount());
        String password = AccountsData.instance(getContext()).getAccountPassword();

        if (password == null) {
            return;
        }

        SimpleEditDialog.showPassword(
                getContext(),
                getContext().getString(R.string.enter_account_password),
                null,
                newValue -> {
                    if (owner != null && owner.equals(AppPrefs.accountKey(mMediaServiceManager.getSelectedAccount())) &&
                            password.equals(AccountsData.instance(getContext()).getAccountPassword()) &&
                            Utils.passwordMatch(password, newValue)) {
                        AccountsData data = AccountsData.instance(getContext());
                        if (!com.liskovsoft.smartyoutubetv2.common.utils.LocalPassword.isEncoded(password))
                            data.setAccountPassword(owner, newValue);
                        if (!data.acceptVerifiedAccount(owner)) return false;
                        com.liskovsoft.smartyoutubetv2.common.app.presenters.SplashPresenter.instance(getContext()).onAccountUnlocked();
                        BrowsePresenter.instance(getContext()).updateSections();
                        //onSuccess.run();
                        return true;
                    }
                    return false;
                });
    }
}
