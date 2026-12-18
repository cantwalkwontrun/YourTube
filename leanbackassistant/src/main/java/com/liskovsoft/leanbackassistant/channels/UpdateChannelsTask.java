package com.liskovsoft.leanbackassistant.channels;

import android.content.Context;
import android.content.SharedPreferences;
import com.liskovsoft.mediaserviceinterfaces.oauth.Account;
import com.liskovsoft.youtubeapi.service.YouTubeServiceManager;
import java.util.concurrent.atomic.AtomicLong;

import androidx.annotation.RequiresApi;

import com.liskovsoft.leanbackassistant.media.ClipService;
import com.liskovsoft.leanbackassistant.media.Playlist;
import com.liskovsoft.leanbackassistant.recommendations.RecommendationsProvider;
import com.liskovsoft.sharedutils.helpers.Helpers;
import com.liskovsoft.sharedutils.mylogger.Log;
import com.liskovsoft.sharedutils.prefs.GlobalPreferences;

@RequiresApi(21)
public class UpdateChannelsTask {
    private static final String TAG = UpdateChannelsTask.class.getSimpleName();
    private final Context mContext;
    private final GlobalPreferences mPrefs;
    private final ClipService mService;

    public UpdateChannelsTask(Context context) {
        mContext = context;

        Log.d(TAG, "Creating GlobalPreferences...");
        mPrefs = GlobalPreferences.instance(context);
        mService = ClipService.instance(context);
    }

    private static final AtomicLong GENERATION = new AtomicLong();
    private long mGeneration;
    private String mOwner;

    static void invalidate() {
        GENERATION.incrementAndGet();
    }

    private static String owner(Context context) {
        if (!GlobalPreferences.instance(context).isChannelsServiceEnabled()) return "";
        Account account = YouTubeServiceManager.instance().getSignInService().getSelectedAccount();
        return account == null || account.isEmpty() ? "guest" : account.getProfileKey();
    }

    static synchronized void clearStale(Context context) {
        try {
            String current = owner(context);
            SharedPreferences state = context.getSharedPreferences("launcher_owner", Context.MODE_PRIVATE);
            if (!current.isEmpty() && current.equals(state.getString("scope", null))) return;
            if (Helpers.isATVChannelsSupported(context)) ChannelsProvider.clearPreviews(context);
            if (Helpers.isATVRecommendationsSupported(context)) RecommendationsProvider.clear(context);
            state.edit().putString("scope", current).apply();
        } catch (RuntimeException e) {
            Log.e(TAG, "Cannot clear previous launcher rows: " + e.getMessage());
        }
    }

    public boolean canPublish() {
        return mGeneration == GENERATION.get() && !mOwner.isEmpty() && mOwner.equals(owner(mContext));
    }

    public void run() {
        mGeneration = GENERATION.get();
        mOwner = owner(mContext);
        clearStale(mContext);
        if (!canPublish()) return;
        updateChannels();
        updateRecommendations();
    }

    private void updateChannels() {
        if (Helpers.isATVChannelsSupported(mContext)) {
            try {
                updateOrPublishChannel(mService.getSubscriptionsPlaylist());
                updateOrPublishChannel(mService.getRecommendedPlaylist());
                updateOrPublishChannel(mService.getHistoryPlaylist());
            } catch (Exception e) {
                Log.e(TAG, e.getMessage());
                e.printStackTrace();
            }
        }
    }

    private void updateRecommendations() {
        if (Helpers.isATVRecommendationsSupported(mContext)) {
            try {
                updateOrPublishRecommendations(getSinglePreferredPlaylist());
            } catch (Exception e) {
                Log.e(TAG, e.getMessage());
                e.printStackTrace();
            }
        }
    }

    private Playlist getSinglePreferredPlaylist() {
        Playlist playlist = null;

        switch (mPrefs.getRecommendedPlaylistType()) {
            case GlobalPreferences.PLAYLIST_TYPE_RECOMMENDATIONS:
                playlist = mService.getRecommendedPlaylist();
                break;
            case GlobalPreferences.PLAYLIST_TYPE_SUBSCRIPTIONS:
                playlist = mService.getSubscriptionsPlaylist();
                break;
            case GlobalPreferences.PLAYLIST_TYPE_HISTORY:
                playlist = mService.getHistoryPlaylist();
                break;
        }

        return playlist;
    }

    private void updateOrPublishRecommendations(Playlist playlist) {
        if (playlist == null || !canPublish()) return;
        Log.d(TAG, "Syncing recommended: " + playlist.getName());
        RecommendationsProvider.createOrUpdateRecommendations(mContext, playlist, this);
    }

    private void updateOrPublishChannel(Playlist playlist) {
        Log.d(TAG, "Syncing channel: " + playlist.getName());
        if (!canPublish()) return;
        playlist.getClips(); // Finish the fetch before checking ownership and entering the publication lock.
        synchronized (UpdateChannelsTask.class) {
            if (canPublish()) ChannelsProvider.createOrUpdateChannel(mContext, playlist);
        }
    }
}
