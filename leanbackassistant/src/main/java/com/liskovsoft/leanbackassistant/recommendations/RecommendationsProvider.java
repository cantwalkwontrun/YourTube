package com.liskovsoft.leanbackassistant.recommendations;

import android.app.Notification;
import com.liskovsoft.leanbackassistant.channels.UpdateChannelsTask;
import android.app.NotificationManager;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;

import androidx.annotation.RequiresApi;

import com.liskovsoft.leanbackassistant.R;
import com.liskovsoft.leanbackassistant.media.Clip;
import com.liskovsoft.leanbackassistant.media.Playlist;
import com.liskovsoft.leanbackassistant.utils.AppUtil;
import com.liskovsoft.sharedutils.mylogger.Log;
import com.liskovsoft.sharedutils.okhttp.OkHttpManager;
import okhttp3.Response;

@RequiresApi(21)
public class RecommendationsProvider {
    private static final String TAG = RecommendationsProvider.class.getSimpleName();
    private static final int MAX_RECOMMENDATIONS = 30;

    public static void clear(Context context) {
        NotificationManager manager = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (manager == null) return;
        for (int id = 1; id <= MAX_RECOMMENDATIONS; id++) manager.cancel(TAG, id);
        if (android.os.Build.VERSION.SDK_INT >= 23) {
            for (android.service.notification.StatusBarNotification previous : manager.getActiveNotifications()) {
                if (Notification.CATEGORY_RECOMMENDATION.equals(previous.getNotification().category)) {
                    manager.cancel(previous.getTag(), previous.getId());
                }
            }
        }
    }

    public static void createOrUpdateRecommendations(Context context, Playlist playlist, UpdateChannelsTask task) {
        if (playlist != null) {
            NotificationManager notificationManager = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);

            if (notificationManager != null) {
                synchronized (UpdateChannelsTask.class) {
                    if (!task.canPublish()) return;
                    clear(context);
                }
                int clipCounter = 0;
                for (Clip clip : playlist.getClips()) {
                    if (++clipCounter > MAX_RECOMMENDATIONS || !task.canPublish()) {
                        break;
                    }

                    Bitmap image = null;

                    try (Response response = OkHttpManager.instance().doGetRequest(clip.getCardImageUrl())) {
                        if (response.body() != null) {
                            image = BitmapFactory.decodeStream(response.body().byteStream());
                        }
                    }

                    Notification rec = new RecommendationBuilder()
                            .setContext(context)
                            .setDescription(clip.getDescription())
                            .setImage(image)
                            .setTitle(clip.getTitle())
                            .setSmallIcon(R.drawable.generic_channels)
                            .setIntent(AppUtil.getInstance(context).createAppPendingIntent(clip.getVideoUrl()))
                            .build();

                    synchronized (UpdateChannelsTask.class) {
                        if (!task.canPublish()) return;
                        notificationManager.notify(TAG, clipCounter, rec);
                    }

                    Log.d(TAG, "Posting recommendation: " + clip.getTitle());
                }
            }
        }
    }
}
