package com.liskovsoft.smartyoutubetv2.common.app.models.playback.service;

import android.content.Context;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.misc.MediaServiceManager;
import com.liskovsoft.smartyoutubetv2.common.prefs.AccountsData;
import com.liskovsoft.smartyoutubetv2.common.prefs.AppPrefs;
import java.io.File;

/** Downloads are account data, even when preferences are shared. */
public final class DownloadStore {
    private DownloadStore() {}

    public static String owner() {
        String key=AppPrefs.accountKey(MediaServiceManager.instance().getSelectedAccount());
        return key==null?"guest":key;
    }

    public static File directory(Context c,String owner) {
        if(android.os.Build.VERSION.SDK_INT<21)throw new UnsupportedOperationException();
        if(!owner.matches("[a-zA-Z0-9_-]+"))throw new IllegalArgumentException();
        return new File(c.getNoBackupFilesDir(),"downloads_"+owner);
    }

    public static boolean allowed(Context c,Video v) {
        return v!=null && v.playDownload && v.videoId!=null && v.videoId.matches("[a-zA-Z0-9_-]{11}") &&
            owner().equals(v.downloadOwner) && AccountsData.instance(c).isPasswordAccepted();
    }

    public static File playable(Context c,Video v) {
        if(!allowed(c,v))return null;
        File dir=directory(c,v.downloadOwner);
        return new File(dir,v.videoId+".json").isFile()?new File(dir,v.videoId+".mp4"):null;
    }
}
