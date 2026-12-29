package com.liskovsoft.smartyoutubetv2.common.prefs;

import android.annotation.SuppressLint;
import android.content.Context;
import com.liskovsoft.sharedutils.helpers.Helpers;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.prefs.common.DataChangeBase;

import java.util.UUID;

public class RemoteControlData extends DataChangeBase {
    private static final String DEVICE_LINK_DATA = "device_link_data";
    @SuppressLint("StaticFieldLeak")
    private static RemoteControlData sInstance;
    private final Context mContext;
    private final AppPrefs mAppPrefs;
    private boolean mIsDeviceLinkEnabled;
    private boolean mIsFinishOnDisconnectEnabled;
    private boolean mIsConnectMessagesEnabled;
    private boolean mIsRemoteHistoryDisabled;
    private String mSessionKey;
    private Video mLastVideo;
    private boolean mIsConnectedBefore;
    private boolean mIsDialEnabled;
    private String mDialUdn;

    private RemoteControlData(Context context) {
        mContext = context;
        mAppPrefs = AppPrefs.instance(mContext);
        restoreState();
    }

    public static RemoteControlData instance(Context context) {
        if (sInstance == null) {
            sInstance = new RemoteControlData(context.getApplicationContext());
        }

        return sInstance;
    }

    public void enableDeviceLink(boolean select) {
        mIsDeviceLinkEnabled = select;
        persistState();
    }

    public boolean isDeviceLinkEnabled() {
        // Merge device link and background service (saves memory)
        return mIsDeviceLinkEnabled;
    }

    public void enableFinishOnDisconnect(boolean enable) {
        mIsFinishOnDisconnectEnabled = enable;
        persistState();
    }

    public boolean isFinishOnDisconnectEnabled() {
        return mIsFinishOnDisconnectEnabled;
    }

    public void enableConnectMessages(boolean enable) {
        mIsConnectMessagesEnabled = enable;
        persistState();
    }

    public boolean isConnectMessagesEnabled() {
        return mIsConnectMessagesEnabled;
    }

    public void disableRemoteHistory(boolean disable) {
        mIsRemoteHistoryDisabled = disable;
        persistState();
    }

    public boolean isRemoteHistoryDisabled() {
        return mIsRemoteHistoryDisabled;
    }

    public Video getLastVideo() {
        ensureSession();
        return mLastVideo;
    }

    public void setLastVideo(Video video) {
        ensureSession();
        mLastVideo = video;
        persistSession();
    }

    public void enableDial(boolean enable) {
        mIsDialEnabled = enable;
        persistState();
    }

    public boolean isDialEnabled() {
        return mIsDialEnabled;
    }

    /**
     * The lounge listener (background service) is needed for "Link with TV code" and for casting over DIAL.
     */
    public boolean isRemoteListeningEnabled() {
        return !"app.yourtube.mobile".equals(mContext.getPackageName()) && (mIsDeviceLinkEnabled || mIsDialEnabled);
    }

    /**
     * Stable unique device name for DIAL discovery.
     */
    public String getDialUdn() {
        if (mDialUdn == null) {
            mDialUdn = UUID.randomUUID().toString();
            persistState();
        }
        return mDialUdn;
    }

    // Removing linked devices can finish after the active viewer has changed.
    public void clearSession(String viewer) {
        String key = "cast_session_" + viewer;
        mAppPrefs.writeAppData(key, Helpers.mergeData(null, false));
        mContext.getSharedPreferences("cast_resume_" + viewer, Context.MODE_PRIVATE).edit().clear().apply();
        if (key.equals(mSessionKey)) mSessionKey = null;
        if (viewer.equals(mAppPrefs.castScope())) onDataChange();
    }

    public void setConnectedBefore(boolean connected) {
        ensureSession();
        mIsConnectedBefore = connected;
        persistSession();
    }

    public boolean isConnectedBefore() {
        ensureSession();
        return mIsConnectedBefore;
    }

    // Settings and pairing are device-wide. Never assign an old unowned
    // video to whichever profile happens to start the upgraded app.
    private void ensureSession() {
        String key = "cast_session_" + mAppPrefs.castScope();
        if (key.equals(mSessionKey)) return;
        String[] session = Helpers.splitData(mAppPrefs.readAppData(key));
        mLastVideo = Helpers.parseItem(session, 0, Video::fromString);
        mIsConnectedBefore = Helpers.parseBoolean(session, 1, false);
        mSessionKey = key;
    }

    private void persistSession() {
        mAppPrefs.writeAppData(mSessionKey, Helpers.mergeData(mLastVideo, mIsConnectedBefore));
        onDataChange();
    }

    private void restoreState() {
        String data = mAppPrefs.readAppData(DEVICE_LINK_DATA);

        String[] split = Helpers.splitData(data);

        // null
        // null
        mIsDeviceLinkEnabled = Helpers.parseBoolean(split, 2, true);
        mIsFinishOnDisconnectEnabled = Helpers.parseBoolean(split, 3, false);
        mIsConnectMessagesEnabled = Helpers.parseBoolean(split, 4, false);
        mIsRemoteHistoryDisabled = Helpers.parseBoolean(split, 5, false);
        mIsDialEnabled = Helpers.parseBoolean(split, 8, false);
        mDialUdn = Helpers.parseStr(split, 9);
    }

    private void persistState() {
        mAppPrefs.writeAppData(DEVICE_LINK_DATA, Helpers.mergeData(
                null, null, mIsDeviceLinkEnabled, mIsFinishOnDisconnectEnabled, mIsConnectMessagesEnabled,
                mIsRemoteHistoryDisabled, null, false, mIsDialEnabled, mDialUdn
        ));

        onDataChange();
    }
}
