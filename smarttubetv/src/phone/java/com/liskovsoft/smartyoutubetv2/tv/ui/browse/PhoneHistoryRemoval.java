package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.content.Context;
import com.liskovsoft.mediaserviceinterfaces.ServiceManager;
import com.liskovsoft.mediaserviceinterfaces.SignInService;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.service.VideoStateService;
import com.liskovsoft.smartyoutubetv2.common.prefs.AccountsData;
import com.liskovsoft.smartyoutubetv2.common.prefs.GeneralData;
import com.liskovsoft.youtubeapi.service.YouTubeServiceManager;
import io.reactivex.Completable;
import io.reactivex.android.schedulers.AndroidSchedulers;
import io.reactivex.disposables.Disposable;
import io.reactivex.disposables.Disposables;
import io.reactivex.schedulers.Schedulers;

/** Validates the history row and active viewer before applying removal to local state. */
final class PhoneHistoryRemoval {
    interface Owner { String current(); }
    private interface Allowed { boolean now(); }

    // Only use the direct action supplied on a history row. A recommendation's
    // token or a generic feedback endpoint can instead hide a recommendation.
    static boolean available(PhonePages.Page page, Video video) {
        if (page == null || (page.number != 3 && page.number != HistorySearch.PAGE)
                || video == null || video.mediaItem == null || video.videoId == null
                || video.videoId.isEmpty() || !video.videoId.equals(video.mediaItem.getVideoId())) return false;
        String token = video.mediaItem.getFeedbackToken();
        return token != null && !token.trim().isEmpty();
    }

    // A recommendation, a queue row and a history row may compare equal by video ID.
    // Only the exact displayed history row owns the removal token.
    static boolean available(PhonePages.Page page, Video video, Iterable<Video> rows) {
        if (!available(page, video)) return false;
        for (Video row : rows) {
            if (row == video) return true;
        }
        return false;
    }

    // An account switch and immediate switch back can precede the UI account callbacks.
    static boolean sameSession(String owner, String current, long revision, long actual, boolean child, boolean unlocked) {
        return owner != null && owner.equals(current) && revision == actual && !child && unlocked;
    }

    static Disposable remove(Context host, PhonePages pages, PhonePages.Page origin, Video video,
                             String owner, Owner active, Runnable success, Runnable failure) {
        if (pages.current != origin || !available(origin, video)) return Disposables.disposed();
        ServiceManager service = YouTubeServiceManager.instance();
        SignInService signIn = service.getSignInService();
        long revision = signIn.selectionRevision();
        GeneralData general = GeneralData.instance(host);
        AccountsData accounts = AccountsData.instance(host);
        // Returning through Splash can relock the current profile without switching accounts.
        Allowed allowed = () -> sameSession(owner, active.current(), revision,
                signIn.selectionRevision(), general.isChildModeEnabled(), accounts.isPasswordAccepted());
        if (!allowed.now())
            return Disposables.disposed();
        String id = video.videoId;
        String token = video.mediaItem.getFeedbackToken();
        return Completable.fromAction(() -> {
            if (!signIn.isSigned() || !allowed.now())
                throw new IllegalStateException("History account changed");
            service.getMediaItemService().markAsNotInterested(token);
        }).subscribeOn(Schedulers.io()).observeOn(AndroidSchedulers.mainThread()).subscribe(() -> {
            if (!allowed.now()) return;
            pages.removeHistoryItem(id);
            VideoStateService.instance(host).forgetVideo(id);
            success.run();
        }, error -> {
            if (allowed.now()) failure.run();
        });
    }
}
