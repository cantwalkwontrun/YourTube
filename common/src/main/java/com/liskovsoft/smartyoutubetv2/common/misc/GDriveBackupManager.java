package com.liskovsoft.smartyoutubetv2.common.misc;

import android.annotation.SuppressLint;
import android.content.Context;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;

import com.liskovsoft.googleapi.service.DriveService;
import com.liskovsoft.googleapi.oauth2.impl.GoogleSignInService;
import com.liskovsoft.sharedutils.helpers.Helpers;
import com.liskovsoft.sharedutils.helpers.MessageHelpers;
import com.liskovsoft.sharedutils.rx.RxHelper;
import com.liskovsoft.smartyoutubetv2.common.R;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.OptionItem;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.UiOptionItem;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.AppDialogPresenter;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.GoogleSignInPresenter;
import com.liskovsoft.smartyoutubetv2.common.prefs.GeneralData;
import com.liskovsoft.smartyoutubetv2.common.utils.AppDialogUtil;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

import io.reactivex.android.schedulers.AndroidSchedulers;
import io.reactivex.disposables.Disposable;
import io.reactivex.schedulers.Schedulers;

public class GDriveBackupManager {
    @SuppressLint("StaticFieldLeak")
    private static GDriveBackupManager sInstance;
    private final Context mContext;
    private static final String BACKUP_NAME = "backup.zip";
    private final GoogleSignInService mSignInService;
    private final String mRootDir;
    private final String mBackupDir;
    private final String mRootBackupDir;
    private final GeneralData mGeneralData;
    private Disposable mBackupAction;
    private Disposable mRestoreAction;

    private GDriveBackupManager(Context context) {
        mContext = context;
        mGeneralData = GeneralData.instance(context);
        mRootDir = mContext.getApplicationInfo().dataDir;
        mBackupDir = String.format("SmartTubeBackup/%s", context.getPackageName());
        mRootBackupDir = "SmartTubeBackup";
        mSignInService = GoogleSignInService.instance();
    }

    public static GDriveBackupManager instance(Context context) {
        if (sInstance == null) {
            sInstance = new GDriveBackupManager(context);
        }

        return sInstance;
    }

    public static void unhold() {
        sInstance = null;
    }

    public void backup() {
        if (RxHelper.isAnyActionRunning(mBackupAction, mRestoreAction)) {
            MessageHelpers.showMessage(mContext, R.string.wait_data_loading);
            return;
        }
        if (mSignInService.isSigned()) startBackupConfirm();
        else logIn(AppDialogPresenter.instance(mContext).onCurrentPage(this::startBackupConfirm, this::showRetryAfterLogin));
    }

    boolean backupBlocking() {
        if (!mSignInService.isSigned() || RxHelper.isAnyActionRunning(mBackupAction, mRestoreAction)) return false;
        try {
            uploadVerified(getBackupDir());
            return true;
        } catch (Exception failure) {
            return false;
        }
    }

    public void restore() {
        if (RxHelper.isAnyActionRunning(mBackupAction, mRestoreAction)) {
            MessageHelpers.showMessage(mContext, R.string.wait_data_loading);
            return;
        }

        if (mSignInService.isSigned()) {
            startRestoreConfirm();
        } else {
            logIn(AppDialogPresenter.instance(mContext).onCurrentPage(this::startRestoreConfirm, this::showRetryAfterLogin));
        }
    }

    private void startBackupConfirm() {
        AppDialogUtil.showConfirmationDialog(mContext,
                "Upload an unencrypted full backup to Google Drive? This can include signed-in accounts and private settings.",
                this::startBackup);
    }

    private void startBackup() {
        String dir = getBackupDir();
        MessageHelpers.showLongMessage(mContext, mContext.getString(R.string.app_backup));
        mBackupAction = io.reactivex.Completable.fromAction(() -> uploadVerified(dir))
                .subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(() -> MessageHelpers.showMessage(mContext, R.string.msg_done),
                        error -> {
                            MessageHelpers.showLongMessage(mContext, "Google Drive backup could not be verified.");
                            if (Helpers.startsWith(error.getMessage(), "AuthError"))
                                MessageHelpers.showLongMessage(mContext, "Drive sign-in expired. Reopen Settings and choose backup again.");
                        });
    }

    private synchronized void uploadVerified(String backupDir) throws java.io.IOException {
        File temp = BackupStore.temp(mContext.getCacheDir());
        try {
            File source = new File(temp, "snapshot");
            new BackupAndRestoreManager(mContext).backupToDir(source);
            File archive = new File(temp, BACKUP_NAME);
            ZipHelper.zip(source, archive, "");
            Uri uri = Uri.parse(backupDir + "/" + BACKUP_NAME);
            DriveService.uploadFile(archive, uri).ignoreElements().blockingAwait();
            BackupStore.require(BackupStore.digest(new java.io.FileInputStream(archive))
                    .equals(BackupStore.digest(DriveService.getFile(uri).blockingFirst())));
        } finally {
            BackupStore.discard(temp);
        }
    }

    private void startRestoreConfirm() {
        showRestoreChooserDialog();
    }

    private void startRestore(String backupDir) {
        MessageHelpers.showLongMessage(mContext, mContext.getString(R.string.app_restore));
        mRestoreAction = io.reactivex.Completable.fromAction(() -> restoreBlocking(backupDir))
                .subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(() -> {
                    MessageHelpers.showMessage(mContext, R.string.msg_done);
                    new Handler(mContext.getMainLooper()).postDelayed(() -> Runtime.getRuntime().exit(0), 1_000);
                }, error -> MessageHelpers.showLongMessage(mContext, "Restore failed. Check your backup and available space."));
    }

    private void restoreBlocking(String backupDir) throws java.io.IOException {
        File temp = BackupStore.temp(mContext.getCacheDir());
        try {
            File source = new File(temp, "snapshot");
            List<String> names = DriveService.getFileList(Uri.parse(backupDir)).blockingFirst();
            if (names.contains(BACKUP_NAME)) {
                File archive = new File(temp, BACKUP_NAME);
                BackupStore.copy(DriveService.getFile(Uri.parse(backupDir + "/" + BACKUP_NAME)).blockingFirst(), archive);
                ZipHelper.unpack(archive, source);
                if (!new File(source, "shared_prefs").isDirectory()) {
                    // Older archives contained only preference XMLs.
                    File legacy = new File(temp, "legacy");
                    BackupStore.mkdir(legacy);
                    BackupStore.require(source.renameTo(new File(legacy, "shared_prefs")));
                    source = legacy;
                }
            } else {
                // Older Drive backups used a folder of separate preference XMLs.
                for (String name : names) {
                    if (name == null || !name.matches("[a-zA-Z0-9._-]+[.]xml")) continue;
                    BackupStore.copy(DriveService.getFile(Uri.parse(backupDir + "/" + name)).blockingFirst(),
                            new File(source, "shared_prefs/" + name));
                }
            }
            BackupStore.restore(source, new File(mRootDir), mContext.getPackageName());
        } finally {
            BackupStore.discard(temp);
        }
    }

    private void showRetryAfterLogin() {
        MessageHelpers.showLongMessage(mContext, "Signed in to Google Drive. Reopen Settings and select backup or restore again.");
    }

    private void logIn(Runnable onDone) {
        GoogleSignInPresenter.instance(mContext).start(onDone);
    }

    private String getDeviceSuffix() {
        return mGeneralData.isDeviceSpecificBackupEnabled() ? "_" + Build.MODEL.replace(" ", "_") : "";
    }

    public String getBackupDir() {
        return mBackupDir + getDeviceSuffix();
    }

    private void showRestoreChooserDialog() {
        AppDialogPresenter dialog=AppDialogPresenter.instance(mContext);
        AppDialogPresenter.PageResult<List<String>> result=dialog.onPageResult(this::showLocalRestoreDialog);
        AppDialogPresenter.PageResult<Throwable> failure=dialog.onPageResult(error -> {
            MessageHelpers.showLongMessage(mContext,error.getMessage());
            if (Helpers.startsWith(error.getMessage(),"AuthError"))
                logIn(dialog.onCurrentPage(this::startRestoreConfirm, this::showRetryAfterLogin));
        });
        mRestoreAction = DriveService.getFolderList(Uri.parse(mRootBackupDir))
                .subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread()) // run subscribe on separate thread
                .subscribe(result::accept,failure::accept);
    }

    private void showLocalRestoreDialog(List<String> backups) {
        if (backups != null && !backups.isEmpty()) {
            showLocalRestoreSelectorDialog(backups);
        } else {
            MessageHelpers.showLongMessage(mContext, R.string.nothing_found);
        }
    }

    private void showLocalRestoreSelectorDialog(List<String> backups) {
        AppDialogPresenter dialog = AppDialogPresenter.instance(mContext);
        List<OptionItem> options = new ArrayList<>();

        for (String name : backups) {
            options.add(UiOptionItem.from(name, optionItem -> {
                AppDialogUtil.showConfirmationDialog(mContext, "Restore accounts and settings from this trusted Google Drive backup and restart YourTube?", () -> {
                    String backupDir = String.format("%s/%s", mRootBackupDir, name);
                    startRestore(backupDir);
                });
            }));
        }

        dialog.appendStringsCategory(mContext.getString(R.string.app_restore), options);
        dialog.showDialog();
    }
}
