package com.liskovsoft.smartyoutubetv2.common.misc;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build.VERSION;

import com.liskovsoft.sharedutils.helpers.MessageHelpers;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.settings.BackupSettingsPresenter;
import com.liskovsoft.smartyoutubetv2.common.misc.MediaServiceManager.OnError;
import com.liskovsoft.smartyoutubetv2.common.misc.MotherActivity.OnResult;
import com.liskovsoft.smartyoutubetv2.common.prefs.AccountsData;
import com.liskovsoft.smartyoutubetv2.common.prefs.GeneralData;

import java.io.File;

public class BackupAndRestoreHelper implements OnResult {
    public static final String BACKUP_FOLDER_NAME = "SmartTubeBackup";
    private static final int REQ_PICK_FILES = 1001;
    private final Context mContext;
    private Runnable mOnSuccess;
    public BackupAndRestoreHelper(Context context) {
        mContext = context;
    }

    void exportAppMediaFolder(File backup) throws java.io.IOException {
        if (VERSION.SDK_INT < 29) throw new java.io.IOException("Scoped storage unavailable");
        File temp = File.createTempFile("yourtube", ".zip", mContext.getCacheDir());
        String name = getSavedBackupZipName();
        MediaStoreFile current = new MediaStoreFile(mContext, name, BACKUP_FOLDER_NAME);
        MediaStoreFile staged = new MediaStoreFile(mContext, "pending-" + java.util.UUID.randomUUID() + ".zip", BACKUP_FOLDER_NAME);
        MediaStoreFile old = new MediaStoreFile(mContext, "previous-" + name, BACKUP_FOLDER_NAME);
        try {
            ZipHelper.zip(backup, temp, "data/" + mContext.getPackageName() + "/Backup/");
            BackupStore.require(staged.createNewFile());
            staged.copyFrom(temp);
            BackupStore.require(BackupStore.digest(new java.io.FileInputStream(temp)).equals(BackupStore.digest(staged.openInputStream())));
            if (old.exists() && !current.exists()) BackupStore.require(old.renameTo(current));
            if (old.exists()) BackupStore.require(old.delete());
            if (current.exists()) BackupStore.require(current.renameTo(old));
            try {
                BackupStore.require(staged.renameTo(current) && current.exists());
            } catch (Exception e) {
                if (old.exists() && !current.exists()) old.renameTo(current);
                throw e;
            }
            if (old.exists()) old.delete();
        } finally {
            temp.delete();
            if (staged.exists()) staged.delete();
        }
    }

    /**
     * NOTE: The file picker relies on apps that support the Storage Access Framework (SAF).
     * At the moment, no known third-party file manager properly supports selecting ZIP
     * archives through this API, so the backup file may not appear in the picker.
     */
    public void importAppMediaFolder(Runnable onSuccess) {
        if (VERSION.SDK_INT < 19 || onSuccess == null) {
            return;
        }

        mOnSuccess = onSuccess;

        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.setType("*/*");
        //intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        //intent.addCategory(Intent.CATEGORY_OPENABLE);
        //intent.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{
        //        "application/zip",
        //        "application/x-zip-compressed"
        //});

        ((MotherActivity) mContext).addOnResult(this);

        try {
            ((Activity) mContext).startActivityForResult(intent, REQ_PICK_FILES);
        } catch (android.content.ActivityNotFoundException | SecurityException unavailable) {
            mOnSuccess = null;
            BackupSettingsPresenter.unhold();
            MessageHelpers.showLongMessage(mContext, "No file picker available.");
        }
    }

    @Override
    public void onResult(int requestCode, int resultCode, Intent data) {
        if (requestCode != REQ_PICK_FILES) return;
        Runnable success = mOnSuccess;
        mOnSuccess = null;
        if (resultCode != Activity.RESULT_OK || data == null || success == null) {
            BackupSettingsPresenter.unhold();
            return;
        }
        Uri uri = data.getData();
        if (uri == null && data.getClipData() != null && data.getClipData().getItemCount() > 0) {
            uri = data.getClipData().getItemAt(0).getUri();
        }
        if (uri == null) {
            BackupSettingsPresenter.unhold();
            MessageHelpers.showLongMessage(mContext, "No ZIP received");
            return;
        }
        unpackTempZip(uri, success, error -> {
            BackupSettingsPresenter.unhold();
            MessageHelpers.showLongMessage(mContext, "Invalid backup. Existing files kept.");
        });
    }

    public void handleIncomingZip(Intent intent) {
        if (intent == null) {
            return;
        }

        Uri zipUri = null;

        if (Intent.ACTION_VIEW.equals(intent.getAction())) {
            zipUri = intent.getData();
        } else if (Intent.ACTION_SEND.equals(intent.getAction())) {
            zipUri = intent.getParcelableExtra(Intent.EXTRA_STREAM);
        }

        unpackTempZip(
                zipUri,
                () -> {
                    // External intents enter outside the normal Settings and startup PIN checks.
                    GeneralData general = getGeneralData();
                    if (general.isChildModeEnabled() || general.getSettingsPassword() != null ||
                            general.getMasterPassword() != null || !AccountsData.instance(mContext).isPasswordAccepted()) {
                        MessageHelpers.showLongMessage(mContext, "Backup imported. Open Settings to restore it.");
                        return;
                    }
                    BackupSettingsPresenter.instance(mContext).showLocalRestoreDialogApi30();
                },
                error -> MessageHelpers.showLongMessage(mContext, "Invalid backup. Existing files kept.")
        );
    }

    File imports() {
        return new File(mContext.getCacheDir(), "yourtube-imports");
    }

    public void unpackTempZip(File tempZip) {
        try {
            unpackChecked(tempZip, tempZip.getName(), tempZip.lastModified());
        } catch (Exception failure) {
            MessageHelpers.showLongMessage(mContext, "Invalid backup. Existing files kept.");
        }
    }

    static String importName(String name, long time, String digest) {
        String safe = name == null ? "backup.zip" : name.replaceAll("[^a-zA-Z0-9._ -]", "_");
        String stamp = new java.text.SimpleDateFormat("yyyy-MM-dd HH-mm-ss", java.util.Locale.UK).format(new java.util.Date(time));
        return stamp + " " + safe.substring(0, Math.min(safe.length(), 60)) + " " + digest.substring(0, Math.min(12, digest.length()));
    }

    private void unpackChecked(File tempZip, String name, long time) throws java.io.IOException {
        String hash = BackupStore.digest(new java.io.FileInputStream(tempZip));
        File target = new File(imports(), importName(name, time, hash));
        File work = BackupStore.temp(mContext.getCacheDir());
        try {
            ZipHelper.unpack(tempZip, work);
            File data = new File(work, "data");
            if (!data.isDirectory()) data = work;
            int valid = 0;
            for (File app : BackupStore.children(data)) {
                if (!app.isDirectory() || !app.getName().matches("[a-zA-Z0-9._-]+")) continue;
                File backup = new File(app, "Backup");
                if (!backup.isDirectory()) continue;
                BackupStore.validate(backup);
                valid++;
            }
            BackupStore.require(valid > 0);
            BackupStore.mkdir(imports());
            BackupStore.publish(data, target);
        } finally {
            BackupStore.discard(work);
        }
    }

    private void unpackTempZip(Uri zipUri, Runnable onSuccess, OnError onError) {
        if (zipUri == null) {
            MessageHelpers.showLongMessage(mContext, "No ZIP received");
            return;
        }

        // Cannot use async calls because the app usually isn't started yet.
        try {
            unpackTempZip(zipUri);
            if (onSuccess != null) {
                onSuccess.run();
            }
        } catch (Exception ex) {
            if (onError != null) {
                onError.onError(ex);
            } else {
                MessageHelpers.showLongMessage(mContext, "Invalid backup. Existing files kept.");
            }
        }
    }

    private void unpackTempZip(Uri zipUri) throws java.io.IOException {
        File tempZip = File.createTempFile("import", ".zip", mContext.getCacheDir());
        try {
            BackupStore.copy(mContext.getContentResolver().openInputStream(zipUri), tempZip);
            String label = zipUri.getLastPathSegment();
            String column = android.provider.OpenableColumns.DISPLAY_NAME;
            try (android.database.Cursor cursor = mContext.getContentResolver().query(zipUri, new String[] {column}, null, null, null)) {
                if (cursor != null && cursor.moveToFirst()) {
                    int index = cursor.getColumnIndex(column);
                    if (index >= 0) label = cursor.getString(index);
                }
            } catch (RuntimeException ignored) {
                // Providers may grant stream access without exposing metadata.
            }
            unpackChecked(tempZip, label, System.currentTimeMillis());
        } finally {
            tempZip.delete();
        }
    }

    private GeneralData getGeneralData() {
        return GeneralData.instance(mContext);
    }
    
    private String createBackupZipNameWithTimestamp() {
        return mContext.getPackageName() + "_" + getTimeStamp() + ".zip";
    }

    private String getTimeStamp() {
        return Long.toString(System.currentTimeMillis());
    }

    private String getSavedBackupZipName() {
        String oldBackupZipName = getGeneralData().getBackupZipName();
        if (oldBackupZipName == null || !oldBackupZipName.startsWith(mContext.getPackageName() + "_") || !oldBackupZipName.matches("[a-zA-Z0-9._-]+[.]zip")) {
            oldBackupZipName = createBackupZipNameWithTimestamp();
            getGeneralData().setBackupZipName(oldBackupZipName);
        }
        return oldBackupZipName;
    }
}
