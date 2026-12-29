package com.liskovsoft.smartyoutubetv2.common.misc;

import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build.VERSION;
import android.os.Environment;
import android.os.Handler;

import com.liskovsoft.sharedutils.helpers.AppInfoHelpers;
import com.liskovsoft.sharedutils.helpers.FileHelpers;
import com.liskovsoft.sharedutils.helpers.Helpers;
import com.liskovsoft.sharedutils.helpers.MessageHelpers;
import com.liskovsoft.sharedutils.helpers.PermissionHelpers;
import com.liskovsoft.sharedutils.mylogger.Log;
import com.liskovsoft.smartyoutubetv2.common.R;
import com.liskovsoft.smartyoutubetv2.common.prefs.GeneralData;
import com.liskovsoft.smartyoutubetv2.common.prefs.AppPrefs;

import java.io.File;
import java.util.ArrayList;
import java.util.List;


public class BackupAndRestoreManager implements MotherActivity.OnPermissions {
    private static final String TAG = BackupAndRestoreManager.class.getSimpleName();
    private static final String BACKUP_DIR_NAME = "Backup";
    private final Context mContext;
    private final List<File> mBackupDirs;
    private final BackupAndRestoreHelper mHelper;
    private final boolean mForceApi30;
    private Runnable mPendingHandler;
    private Runnable mOnPermissionDenied;

    public interface OnBackupNames {
        void onBackupNames(List<String> backupNames);
    }

    public BackupAndRestoreManager(Context context) {
        this(context, false);
    }

    public BackupAndRestoreManager(Context context, boolean forceApi30) {
        mContext = context;
        mForceApi30 = forceApi30;

        mHelper = new BackupAndRestoreHelper(context);

        mBackupDirs = new ArrayList<>();
    }

    private void initBackupDirs() {
        if (!mBackupDirs.isEmpty()) return;
        File externalDir = getExternalStorageDirectory();
        if (externalDir == null) return;
        // Main backup dir
        mBackupDirs.add(createBackupDir(new File(externalDir, String.format("data/%s", mContext.getPackageName()))));

        File dataDir = new File(externalDir, "data");

        if (!dataDir.exists()) {
            dataDir.mkdirs();
        }

        File[] appDirs = dataDir.listFiles();

        if (appDirs == null) {
            return;
        }

        // Fallback dirs: in case multiple app flavors installed
        for (File appDir : appDirs) {
            File backupDir = createBackupDir(appDir);
            if (!mBackupDirs.contains(backupDir)) {
                mBackupDirs.add(backupDir);
            }
        }
    }

    private File createBackupDir(File appDir) {
        return new File(appDir, BACKUP_DIR_NAME);
    }

    private File getExternalStorageDirectory() {
        File result;

        if (hasAccessOnlyToAppFolders()) {
            result = FileHelpers.getExternalMediaDirectory(mContext);
        } else {
            result = Environment.getExternalStorageDirectory();
        }

        return result;
    }

    public void checkPermAndRestore() {
        List<String> backupNames = getBackupNames();

        if (backupNames.size() == 1) {
            checkPermAndRestore(backupNames.get(0));
        } else if (!backupNames.isEmpty()) {
            com.liskovsoft.smartyoutubetv2.common.app.presenters.settings.BackupSettingsPresenter.instance(mContext)
                    .showRestoreChoices(this, backupNames);
        }
    }

    public void checkPermAndRestore(String backupName) {
        if (backupName == null) {
            return;
        }

        if (FileHelpers.isExternalStorageReadable()) {
            if (hasStoragePermissions(mContext)) {
                restoreData(backupName);
            } else {
                mPendingHandler = () -> restoreData(backupName);
                verifyStoragePermissionsAndReturn();
            }
        }
    }

    public void checkPermAndBackup() {
        if (FileHelpers.isExternalStorageWritable()) {
            if (hasStoragePermissions(mContext)) {
                backupData();
            } else {
                mPendingHandler = this::backupData;
                verifyStoragePermissionsAndReturn();
            }
        }
    }

    private io.reactivex.disposables.Disposable backupAction;

    public synchronized void backupData() {
        if (backupAction != null && !backupAction.isDisposed()) return;
        AppPrefs.instance(mContext).flushPendingProfileEdits();
        backupAction = io.reactivex.Single.fromCallable(this::backupBlocking)
                .subscribeOn(io.reactivex.schedulers.Schedulers.io())
                .observeOn(io.reactivex.android.schedulers.AndroidSchedulers.mainThread())
                .subscribe(ok -> MessageHelpers.showLongMessage(mContext, ok ? "Full backup verified" : "Backup failed. Check available storage."),
                        ignored -> MessageHelpers.showLongMessage(mContext, "Backup failed. Check available storage."));
    }

    boolean backupBlocking() {
        synchronized (BackupStore.class) {
            try {
                File current = getBackup();
                if (current == null || !hasStoragePermissions(mContext)) return false;
                backupToDir(current);
                if (hasAccessOnlyToAppFolders() && VERSION.SDK_INT >= 29) {
                    mHelper.exportAppMediaFolder(current);
                } else {
                    File destination = new File(getExternalStorageDirectory(), "YourTubeBackup.zip");
                    File temp = File.createTempFile("yourtube", ".part", destination.getParentFile());
                    try {
                        ZipHelper.zip(current, temp, "data/" + mContext.getPackageName() + "/Backup/");
                        BackupStore.publish(temp, destination);
                    } finally {
                        temp.delete();
                    }
                }
                return true;
            } catch (Exception error) {
                Log.e(TAG, "Backup verification failed");
                return false;
            }
        }
    }

    public void backupToDir(File target) throws java.io.IOException {
        BackupStore.snapshot(new File(mContext.getApplicationInfo().dataDir), target);
    }

    public static Context recoverBeforePreferences(Context context) {
        try {
            BackupStore.recover(new File(context.getApplicationInfo().dataDir));
        } catch (Exception error) {
            Log.e(TAG, "Restore recovery incomplete. Keep the previous copy.");
        }
        return context;
    }

    private void restoreData(String backupName) {
        try {
            // Cancel delayed writes before replacing the on-disk preferences.
            AppPrefs.instance(mContext).flushPendingProfileEdits();
            BackupStore.restore(getBackupCheck(backupName), new File(mContext.getApplicationInfo().dataDir), mContext.getPackageName());
        } catch (Exception error) {
            MessageHelpers.showLongMessage(mContext, "Restore failed. Check your backup and available space.");
            return;
        }
        MessageHelpers.showMessage(mContext, R.string.msg_done);
        new Handler(mContext.getMainLooper()).postDelayed(() -> Runtime.getRuntime().exit(0), 1_000);
    }

    private void verifyStoragePermissionsAndReturn() {
        if (mContext instanceof MotherActivity) {
            ((MotherActivity) mContext).addOnPermissions(this);

            PermissionHelpers.verifyStoragePermissions(mContext);
        }
    }

    private File getBackup() {
        initBackupDirs();
        return mBackupDirs.isEmpty() ? null : mBackupDirs.get(0);
    }

    private File getBackupCheck(String backupName) {
        File currentBackup = null;

        for (File backupDir : getBackupDirs()) {
            File parentFile = backupDir.getParentFile(); // backupDir: /data/<app_id>/Backup

            if (parentFile == null) {
                continue;
            }

            if (backupDir.exists() && Helpers.equals(backupLabel(backupDir), backupName)) {
                currentBackup = backupDir;
                break;
            }
        }

        return currentBackup;
    }

    private File getBackupCheck() {
        for (File backupDir : getBackupDirs()) {
            if (backupDir.exists()) {
                return backupDir.getParentFile();
            }
        }

        return null;
    }

    @Override
    public void onPermissions(int requestCode, String[] permissions, int[] grantResults) {
        if (requestCode == PermissionHelpers.REQUEST_EXTERNAL_STORAGE) {
            boolean granted = grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED;
            Runnable callback = granted ? mPendingHandler : mOnPermissionDenied;
            mPendingHandler = null;
            mOnPermissionDenied = null;
            if (callback != null) callback.run();
        }
    }

    public String getBackupRootPath() {
        // NOTE: Android 11+ only backup through the file manager (no shared dir)
        if (hasAccessOnlyToAppFolders() && VERSION.SDK_INT > 29) {
            String backupZipName = GeneralData.instance(mContext).getBackupZipName();
            backupZipName = backupZipName != null ? "/" + backupZipName : "";
            return Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS).getAbsolutePath()
                    + "/" + BackupAndRestoreHelper.BACKUP_FOLDER_NAME + backupZipName;
        }

        return getRestoreRootPath();
    }

    public String getRestoreRootPath() {
        // NOTE: Android 11+ only restore through the file manager (no shared dir)
        if (hasAccessOnlyToAppFolders()) {
            return getExternalStorageDirectory().toString();
        }

        return String.format("%s/data", getExternalStorageDirectory());
    }

    public void getBackupNames(OnBackupNames callback) {
        if (FileHelpers.isExternalStorageReadable()) {
            if (hasStoragePermissions(mContext)) {
                if (hasAccessOnlyToAppFolders()) {
                    // Try to restore externally copied backup zip (if any)
                    unpackBackupZip();
                }
                callback.onBackupNames(getBackupNames());
            } else {
                mPendingHandler = () -> callback.onBackupNames(getBackupNames());
                mOnPermissionDenied = () -> callback.onBackupNames(java.util.Collections.emptyList());
                verifyStoragePermissionsAndReturn();
            }
        } else {
            callback.onBackupNames(java.util.Collections.emptyList());
        }
    }

    private List<String> getBackupNames() {
        List<String> names = new ArrayList<>();

        for (File backupDir : getBackupDirs()) {
            File parentFile = backupDir.getParentFile();

            if (parentFile == null) {
                continue;
            }

            if (backupDir.exists()) {
                names.add(backupLabel(backupDir));
            }
        }

        return names;
    }

    private String backupLabel(File backupDir) {
        File app = backupDir.getParentFile();
        File parent = app.getParentFile();
        if (parent != null && mHelper.imports().equals(parent.getParentFile()))
            return "Imported · " + parent.getName() + " · " + app.getName();
        return (mHelper.imports().equals(parent) ? "Imported · " : "") + app.getName();
    }

    private List<File> getBackupDirs() {
        initBackupDirs();
        List<File> result = new ArrayList<>(mBackupDirs);
        File[] imported = mHelper.imports().listFiles();
        if (imported != null) {
            java.util.Arrays.sort(imported, java.util.Collections.reverseOrder());
            for (File archive : imported) {
                if (archive.getName().startsWith(".")) continue;
                File oldBackup = createBackupDir(archive);
                if (oldBackup.isDirectory()) result.add(oldBackup);
                File[] apps = archive.listFiles();
                if (apps != null) for (File app : apps) {
                    File backup = createBackupDir(app);
                    if (backup.isDirectory()) result.add(backup);
                }
            }
        }
        return result;
    }

    private boolean hasStoragePermissions(Context context) {
        return hasAccessOnlyToAppFolders() || PermissionHelpers.hasStoragePermissions(context);
    }

    public boolean hasBackup() {
        return getBackupCheck() != null;
    }

    // Android 11+: only backup through the file manager (no shared dir)
    private boolean hasAccessOnlyToAppFolders() {
        return AppInfoHelpers.getRealSdkVersion(mContext) > 29 || mForceApi30;
    }

    private void unpackBackupZip() {
        File media = FileHelpers.getExternalMediaDirectory(mContext);
        File[] files = media != null ? media.listFiles() : null;
        if (files != null) {
            for (File file : files) {
                if (file.getName().endsWith(".zip")) {
                    mHelper.unpackTempZip(file);
                    // More than one zip file
                    //break;
                }
            }
        }
    }
}
