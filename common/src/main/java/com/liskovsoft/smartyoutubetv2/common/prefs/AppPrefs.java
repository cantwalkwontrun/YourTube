package com.liskovsoft.smartyoutubetv2.common.prefs;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.SharedPreferences;
import android.text.TextUtils;

import com.liskovsoft.mediaserviceinterfaces.oauth.Account;
import com.liskovsoft.sharedutils.misc.WeakHashSet;
import com.liskovsoft.sharedutils.mylogger.Log;
import com.liskovsoft.sharedutils.prefs.SharedPreferencesBase;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.service.SidebarService;
import com.liskovsoft.smartyoutubetv2.common.misc.MediaServiceManager;
import com.liskovsoft.smartyoutubetv2.common.misc.MediaServiceManager.AccountChangeListener;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.Charset;
import java.util.HashMap;
import java.util.Map;

public class AppPrefs extends SharedPreferencesBase implements AccountChangeListener {
    private static final String TAG = AppPrefs.class.getSimpleName();
    private static final String PREFS_DIR = "app_prefs";
    @SuppressLint("StaticFieldLeak")
    private static AppPrefs sInstance;
    private static final String ANONYMOUS_PROFILE_NAME = "anonymous";
    private static final String MULTI_PROFILES = "multi_profiles";
    private static final String STATE_UPDATER_DATA = "state_updater_data";
    private static final String CHANNEL_GROUP_DATA = "channel_group_data";
    private static final String SIDEBAR_DATA = "sidebar_data";
    private static final String WEB_PROXY_URI = "web_proxy_uri";
    private static final String WEB_PROXY_ENABLED = "web_proxy_enabled";
    private static final String LAST_PROFILE_NAME = "last_profile_name";
    private String mBootResolution;
    private final WeakHashSet<ProfileChangeListener> mListeners = new WeakHashSet<>();

    public interface ProfileChangeListener {
        default void beforeProfileChange() {}
        void onProfileChanged();
    }

    private AppPrefs(Context context) {
        //super(context, R.xml.app_prefs); // IndexOutOfBoundsException on Google Streamer
        super(com.liskovsoft.smartyoutubetv2.common.misc.BackupAndRestoreManager.recoverBeforePreferences(context));

        initProfiles();
    }

    private void initProfiles() {
        MediaServiceManager service = MediaServiceManager.instance();
        service.addAccountListener(this);
        Account selected = service.getSelectedAccount();
        if (selected != null && !selected.isEmpty()) {
            selectProfile(selected);
            profileReady = true;
        }
    }

    private boolean profileReady;

    /** Commit delayed edits on the UI thread before a manual backup or restore. */
    public void flushPendingProfileEdits() {
        mListeners.forEach(ProfileChangeListener::beforeProfileChange);
    }

    public void reconcileStartupProfile() {
        if (profileReady) return;
        flushPendingProfileEdits();
        selectProfile(MediaServiceManager.instance().getSelectedAccount());
        profileReady = true;
        onProfileChanged();
    }

    @Override
    public void onAccountChanged(Account account) {
        flushPendingProfileEdits();
        selectProfile(account);
        profileReady = true;
        onProfileChanged();
    }

    public static synchronized AppPrefs instance(Context context) {
        if (sInstance == null) {
            sInstance = new AppPrefs(context);
        }

        return sInstance;
    }

    public boolean isMultiProfilesEnabled() {
        return getBoolean(MULTI_PROFILES, false);
    }

    public void enableMultiProfiles(boolean enabled) {
        if (isMultiProfilesEnabled() == enabled) {
            return;
        }

        flushPendingProfileEdits();
        putBoolean(MULTI_PROFILES, enabled);
        onProfileChanged();
        //selectAccount(enabled ? MediaServiceManager.instance().getSelectedAccount() : null);
    }

    public String getBootResolution() {
        return mBootResolution;
    }

    public void setBootResolution(String resolution) {
        mBootResolution = resolution;
    }

    public String historyScope() {
        return getProfileKey(STATE_UPDATER_DATA, true);
    }

    public String getStateUpdaterData() {
        // Always use multiple profiles for the history
        return profileData(STATE_UPDATER_DATA, true);
    }

    public void setStateUpdaterData(String data) {
        // Always use multiple profiles for the history
        writeAppData(historyScope(), data);
    }

    public synchronized String getChannelGroupData() {
        // ChannelGroupServiceImpl writes asynchronously. Retain the old source
        // until that write succeeds, but never replay it over an existing store
        // (including an intentionally empty group list).
        String target = getProfileKey(CHANNEL_GROUP_DATA, true);
        File files = getContext().getFilesDir();
        if (files == null) return null;
        File dir = new File(files, "yt_service_prefs");
        SharedPreferences service = getContext().getSharedPreferences("yt_service_prefs", Context.MODE_PRIVATE);
        if (new File(dir, target).isFile() || service.contains(target) || service.contains("yt_migrated_" + target)) return null;
        // The service can still own newer data under its pre-upgrade display name.
        String legacy = getString("yt_legacy_profile", null);
        if (isLegacyName(legacy) && legacyOwnerMatches(legacy) && !legacy.contains("/") &&
                legacy.indexOf(92) < 0 && legacy.indexOf(0) < 0) {
            String old = legacy + "_" + CHANNEL_GROUP_DATA;
            if (new File(dir, old).isFile() || service.contains(old)) return null;
        }
        return profileData(CHANNEL_GROUP_DATA, true);
    }

    public String getSidebarData(boolean child) {
        return profileData(child ? "child_sidebar_v1" : SIDEBAR_DATA, true);
    }

    public void setSidebarData(boolean child, String data) {
        writeAppData(getProfileKey(child ? "child_sidebar_v1" : SIDEBAR_DATA, true), data);
    }

    // Resume data belongs to the viewer even when device settings are shared.
    // Keep existing per-account keys. A legacy unscoped queue has no known owner.
    public String castScope() {
        String profile = getProfileName();
        return (TextUtils.isEmpty(profile) ? ANONYMOUS_PROFILE_NAME : profile) + "_yt_scope";
    }

    /** Compare only in memory to reject stale edits after the active profile changes. */
    public String activeScope() {
        return getProfileKey("yt_scope", isMultiProfilesEnabled());
    }

    public String getProfileData(String key) {
        return profileData(key, isMultiProfilesEnabled());
    }

    synchronized String profileStorageKey(String key) {
        return getProfileKey(key, isMultiProfilesEnabled());
    }

    private YourTubeAppearance mAppearance;
    private String mAppearanceScope;

    synchronized YourTubeAppearance appearance() {
        String scope = activeScope();
        if (mAppearance == null || !scope.equals(mAppearanceScope)) {
            mAppearance = new YourTubeAppearance(getProfileData(YourTubeAppearance.KEY));
            mAppearanceScope = scope;
        }
        return mAppearance;
    }

    public synchronized boolean setProfileData(String key, String data) {
        if (!writeAppData(getProfileKey(key, isMultiProfilesEnabled()), data)) return false;
        if (YourTubeAppearance.KEY.equals(key)) mAppearance = null;
        return true;
    }

    // SharedPreferencesBase's final getData/setData clear XML before a file
    // write succeeds and skip retries on hash matches. Keep its on-disk format.
    private final Map<String, Integer> savedHashes = new HashMap<>();

    private File appFile(String key) {
        File files = getContext().getFilesDir();
        if (files == null || TextUtils.isEmpty(key) || key.contains("/") || key.indexOf(92) >= 0 ||
                key.indexOf(0) >= 0 || ".".equals(key) || "..".equals(key)) return null;
        return new File(new File(files, PREFS_DIR), key);
    }

    private static String readFile(File file) throws IOException {
        try (InputStreamReader reader = new InputStreamReader(new FileInputStream(file), Charset.forName("UTF-8").newDecoder())) {
            char[] buffer = new char[4096];
            StringBuilder result = new StringBuilder();
            for (int n; (n = reader.read(buffer)) != -1;) result.append(buffer, 0, n);
            return result.toString();
        }
    }

    // A missing PIN store is valid on a new installation. A failed read must
    // never trigger legacy migration or a write of an empty password map.
    synchronized String readAccounts() throws IOException {
        File file = appFile("accounts_data");
        if (file == null) throw new IOException();
        if (file.exists()) return readFile(file);
        File parent = file.getParentFile();
        if (parent.exists() && (!parent.isDirectory() || !parent.canRead())) throw new IOException();
        return getString("accounts_data", null);
    }

    public synchronized String readAppData(String key) {
        File file = appFile(key);
        if (file != null && file.isFile()) {
            try {
                return readFile(file);
            } catch (IOException error) {
                Log.e(TAG, "Preference read failed");
                return null;
            }
        }
        String xml;
        try {
            xml = getString(key, null);
        } catch (ClassCastException invalidType) {
            Log.e(TAG, "Unexpected legacy preference type");
            return null;
        }
        if (xml != null) writeAppData(key, xml);
        return xml;
    }

    public synchronized boolean writeAppData(String key, String data) {
        File file = appFile(key);
        if (file == null || data == null) return false;
        File temp = new File(file.getPath() + ".tmp");
        try {
            Integer hash = savedHashes.get(key);
            if (hash != null && hash == data.hashCode() && file.isFile() && data.equals(readFile(file))) return true;
            File dir = file.getParentFile();
            if (!dir.isDirectory() && !dir.mkdirs()) throw new IOException();
            try (FileOutputStream out = new FileOutputStream(temp)) {
                out.write(data.getBytes(Charset.forName("UTF-8")));
                out.getFD().sync();
            }
            // Never delete the previous copy to force replacement.
            if (android.os.Build.VERSION.SDK_INT >= 26) {
                java.nio.file.Files.move(temp.toPath(), file.toPath(), java.nio.file.StandardCopyOption.ATOMIC_MOVE,
                        java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            } else if (!temp.renameTo(file)) {
                throw new IOException();
            }
            savedHashes.put(key, data.hashCode());
            if (getString(key, null) != null) putString(key, null);
        } catch (IOException error) {
            Log.e(TAG, "Preference save failed");
            temp.delete();
            return false;
        } catch (ClassCastException invalidType) {
            // The current file is committed even if the old XML was malformed.
            Log.e(TAG, "Unexpected legacy preference type");
        }
        return true;
    }

    public String getWebProxyUri() {
        return getString(WEB_PROXY_URI, "");
    }

    public void setWebProxyUri(String uri) {
        putString(WEB_PROXY_URI, uri);
    }

    public boolean isWebProxyEnabled() {
        return getBoolean(WEB_PROXY_ENABLED, false);
    }

    public void setWebProxyEnabled(boolean enabled) {
        putBoolean(WEB_PROXY_ENABLED, enabled);
    }

    private String getProfileName() {
        String name = getString(LAST_PROFILE_NAME, null);
        return name != null && (name.contains("/") || name.indexOf(92) >= 0) ? ANONYMOUS_PROFILE_NAME : name;
    }

    private void setProfileName(String profileName) {
        putString(LAST_PROFILE_NAME, profileName);
    }

    public static String accountKey(Account account) {
        return account == null ? null : account.getProfileKey();
    }

    // A legacy display name must never alias a current profile or account PIN key.
    static boolean isLegacyName(String name) {
        return !TextUtils.isEmpty(name) && !(name.length() == 68 && name.matches("yt2_[0-9a-f]{64}"));
    }

    private synchronized void selectProfile(Account account) {
        String profileName = account != null && account.getName() != null ? account.getName().replace(" ", "_") : ANONYMOUS_PROFILE_NAME;

        if (account == null || account.isEmpty()) {
            setProfileName(ANONYMOUS_PROFILE_NAME);
            putString("yt_legacy_profile", null);
            return;
        }
        String key = accountKey(account);
        String owner = null;
        if (isLegacyName(profileName) && !ANONYMOUS_PROFILE_NAME.equals(profileName)
                && !profileName.contains("/") && profileName.indexOf(92) < 0 && profileName.indexOf(0) < 0) {
            String ownerKey = "yt_owner_" + profileName;
            owner = getString(ownerKey, null);
            if (owner == null) {
                // Account names were normalised before use as filenames. If two
                // accounts match, keep their old files unclaimed even after logout.
                MediaServiceManager.instance().loadAccounts(accounts -> {
                    if (accounts == null) return;
                    for (Account other : accounts) {
                        if (other != null && other.getName() != null &&
                                profileName.equals(other.getName().replace(" ", "_")) && !key.equals(accountKey(other))) {
                            putString(ownerKey, "");
                            return;
                        }
                    }
                    putString(ownerKey, key);
                });
                owner = getString(ownerKey, null);
            }
        }
        putString("yt_legacy_profile", key.equals(owner) ? profileName : null);
        setProfileName(key);
    }

    private void onProfileChanged() {
        mListeners.forEach(ProfileChangeListener::onProfileChanged);
    }

    public void addListener(ProfileChangeListener listener) {
        if (!mListeners.contains(listener)) {
            if (listener instanceof GeneralData) {
                mListeners.add(0, listener); // data classes should be called before regular listeners
            } else if (listener instanceof SidebarService) {
                mListeners.add(mListeners.isEmpty() ? 0 : 1, listener); // data classes should be called before regular listeners
            } else {
                mListeners.add(listener);
            }
        }
    }

    public void removeListener(ProfileChangeListener listener) {
        mListeners.remove(listener);
    }

    //private String getProfileKey(String key) {
    //    String profileName = getProfileName();
    //    if (!TextUtils.isEmpty(profileName)) {
    //        key = profileName + "_" + key;
    //    }
    //
    //    return key;
    //}

    private synchronized String profileData(String key, boolean scoped) {
        String target = getProfileKey(key, scoped);
        String value = readAppData(target);
        if (!scoped || value != null) return value;
        // A failed read must not authorise replacing a newer file with legacy data.
        File existing = appFile(target);
        if (existing != null && existing.exists()) return null;
        String legacy = getString("yt_legacy_profile", null);
        if (!isLegacyName(legacy) || ANONYMOUS_PROFILE_NAME.equals(legacy) || legacy.contains("/") || legacy.indexOf(92) >= 0 ||
                !legacyOwnerMatches(legacy)) return null;
        String migrated = readAppData(legacy + "_" + key);
        if (migrated != null) writeAppData(target, migrated);
        return migrated;
    }

    private boolean legacyOwnerMatches(String legacy) {
        return legacy != null && TextUtils.equals(getProfileName(), getString("yt_owner_" + legacy, null));
    }

    private String getProfileKey(String key, boolean isMultiProfilesEnabled) {
        String profileName = getProfileName();
        if (!TextUtils.isEmpty(profileName) && isMultiProfilesEnabled) {
            key = profileName + "_" + key;
        }

        return key;
    }
    
    @Override
    protected String getPrefsDir() {
        return PREFS_DIR;
    }
}
