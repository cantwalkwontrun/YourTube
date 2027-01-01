package com.liskovsoft.smartyoutubetv2.common.misc;

import com.liskovsoft.mediaserviceinterfaces.MediaItemService;
import com.liskovsoft.mediaserviceinterfaces.data.MediaItem;
import com.liskovsoft.youtubeapi.playlist.impl.YouTubePlaylistInfo;
import com.liskovsoft.mediaserviceinterfaces.data.PlaylistInfo;
import java.util.concurrent.TimeUnit;
import io.reactivex.Observable;
import io.reactivex.Scheduler;
import io.reactivex.Single;
import io.reactivex.android.schedulers.AndroidSchedulers;
import io.reactivex.functions.BooleanSupplier;

/** Confirm membership after a single edit, even if the server accepted it but the reply was lost. */
public final class WatchLater {
    // Membership can lag behind a successful write. Read at 0, .25, 1, 2.5 and 5 seconds.
    // These delays apply only to reads. A repeated add could move an existing entry.
    private static final long[] RECHECK_MS = {250, 750, 1500, 2500};

    private WatchLater() {}

    public static Single<PlaylistInfo> save(MediaItemService api, String videoId, MediaItem item,
                                            BooleanSupplier active) {
        return change(api, videoId, api.saveWatchLaterObserve(videoId, item), active, true, AndroidSchedulers.mainThread());
    }

    public static Single<PlaylistInfo> remove(MediaItemService api, String videoId, BooleanSupplier active) {
        return change(api, videoId, api.removeFromPlaylistObserve("WL", videoId).map(ignored -> false), active, false, AndroidSchedulers.mainThread());
    }

    static Single<PlaylistInfo> change(MediaItemService api, String videoId, Observable<Boolean> edit,
                                       BooleanSupplier active, boolean selected, Scheduler scheduler) {
        return Single.defer(() -> {
            if (!active.getAsBoolean()) return Single.error(new IllegalStateException("Inactive playlist"));
            // A stale read must not override a positive server receipt. Never retry the edit.
            return edit.first(false).onErrorResumeNext(error ->
                            error instanceof com.liskovsoft.youtubeapi.playlist.PlaylistService.PlacementFailed
                                    ? Single.error(error) : Single.just(false))
                    .observeOn(scheduler)
                    .flatMap(acknowledged -> {
                        if (!active.getAsBoolean()) return Single.error(new IllegalStateException("Inactive playlist"));
                        if (selected && acknowledged) return Single.just(YouTubePlaylistInfo.watchLaterEntry());
                        return confirm(api, videoId, active, selected, scheduler, 0);
                    });
        }).subscribeOn(scheduler);
    }

    private static Single<PlaylistInfo> confirm(MediaItemService api, String videoId, BooleanSupplier active,
                                                 boolean selected, Scheduler scheduler, int attempt) {
        return Single.defer(() -> {
            if (!active.getAsBoolean()) return Single.error(new IllegalStateException("Inactive playlist"));
            return api.getPlaylistsInfoObserve(videoId).firstOrError().observeOn(scheduler)
                    .flattenAsObservable(items -> items)
                    .filter(item -> "WL".equals(item.getPlaylistId()) && Boolean.valueOf(selected).equals(item.getMembership()))
                    .firstOrError()
                    .onErrorResumeNext(error -> {
                        if (!active.getAsBoolean()) return Single.error(error);
                        if (attempt >= RECHECK_MS.length) {
                            if (!selected) return Single.error(error);
                            // A missing or stale checkbox can outlast all five reads. Only a real
                            // entry in the account's Watch Later list can override it, never a local edit.
                            return api.watchLaterEntryObserve(videoId)
                                    .filter(item -> "WL".equals(item.getPlaylistId()) && Boolean.TRUE.equals(item.getMembership()))
                                    .firstOrError().observeOn(scheduler);
                        }
                        return Single.timer(RECHECK_MS[attempt], TimeUnit.MILLISECONDS, scheduler)
                                .flatMap(tick -> confirm(api, videoId, active, selected, scheduler, attempt + 1));
                    })
                    .map(item -> {
                        if (!active.getAsBoolean()) throw new IllegalStateException("Inactive playlist");
                        return item;
                    });
        }).subscribeOn(scheduler);
    }
}
