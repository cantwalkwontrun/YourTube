package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import com.liskovsoft.mediaserviceinterfaces.ContentService;
import com.liskovsoft.mediaserviceinterfaces.data.MediaGroup;
import com.liskovsoft.mediaserviceinterfaces.data.MediaItem;

import java.util.*;
import java.util.concurrent.TimeUnit;
import io.reactivex.Observable;

/** A manual Home reload. Keep original groups for playback, metadata and paging. */
final class HomeRefresh {
    final List<MediaGroup> groups;
    private final List<MediaGroup> recommendations;
    private final Set<String> subscriptionOnly = new HashSet<>();

    HomeRefresh(List<MediaGroup> recommendations, List<MediaGroup> subscriptions) {
        groups = new ArrayList<>(recommendations);
        this.recommendations = new ArrayList<>(recommendations);
        for (MediaGroup group : subscriptions) {
            ids(group, subscriptionOnly);
            groups.add(group);
        }
        Set<String> home = new HashSet<>();
        for (MediaGroup group : recommendations) ids(group, home);
        subscriptionOnly.removeAll(home);
    }

    interface Match { boolean accepts(MediaGroup shelf, MediaItem item); }

    boolean hasRecommendation(Match filter) {
        for (MediaGroup shelf : recommendations) {
            if (shelf == null || shelf.getMediaItems() == null) continue;
            for (MediaItem item : shelf.getMediaItems()) {
                if (item != null && item.getVideoId() != null && !item.getVideoId().isEmpty()
                        && filter.accepts(shelf, item)) return true;
            }
        }
        return false;
    }

    private static void ids(MediaGroup group, Set<String> out) {
        if (group == null || group.getMediaItems() == null) return;
        for (MediaItem item : group.getMediaItems()) {
            String id = item == null ? null : item.getVideoId();
            if (id != null && !id.isEmpty()) out.add(id);
        }
    }

    static Observable<HomeRefresh> request(ContentService api, boolean signedIn, Set<String> previous) {
        return request(api,signedIn,previous,null);
    }

    static boolean enough(List<MediaGroup> batch, Set<String> found, Set<String> known, FeedOptions options, int limit) {
        long now=System.currentTimeMillis();
        for (MediaGroup group:batch) {
            if(group==null || group.getMediaItems()==null)continue;
            for(MediaItem item:group.getMediaItems()){
                if(item==null)continue;
                String id=item.getVideoId();
                if(id==null || id.isEmpty() || known.contains(id) || found.contains(id))continue;
                if(options!=null){
                    com.liskovsoft.smartyoutubetv2.common.app.models.data.Video v=
                        com.liskovsoft.smartyoutubetv2.common.app.models.data.Video.from(item);
                    v.homeShelfTitle=group.getTitle();
                    if(!v.hasVideo() || v.isUnplayable || !options.accept(v,now))continue;
                }
                found.add(id);
                if(found.size()>=limit)return true;
            }
        }
        return false;
    }

    static Observable<HomeRefresh> request(ContentService api, boolean signedIn, Set<String> previous, FeedOptions options) {
        Set<String> known = new HashSet<>(previous);
        return Observable.defer(() -> {
            Set<String> found = new HashSet<>();
            // A paging token on a single shelf says nothing about later Home sections.
            Observable<List<MediaGroup>> home = Observable.defer(api::getHomeObserve)
                .take(3).takeUntil(batch -> { return enough(batch,found,known,options,16); })
                .takeUntil(Observable.timer(8, TimeUnit.SECONDS))
                .onErrorResumeNext(Observable.<List<MediaGroup>>empty())
                .<List<MediaGroup>>collect(ArrayList::new, (rows,batch) -> {
                    for (MediaGroup group : batch) if (group != null && !group.isEmpty()) rows.add(group);
                }).toObservable();
            Observable<List<MediaGroup>> subscriptions = signedIn
                ? Observable.defer(api::getSubscriptionsObserve).take(1)
                    .timeout(4, TimeUnit.SECONDS).filter(group -> !group.isEmpty())
                    .map(Collections::singletonList).onErrorReturnItem(Collections.emptyList())
                    .defaultIfEmpty(Collections.emptyList())
                : Observable.just(Collections.emptyList());
            // An empty or failed recommendations request must not replace Home with just uploads.
            return Observable.zip(home, subscriptions, (groups,uploads) ->
                    new HomeRefresh(groups, groups.isEmpty()?Collections.emptyList():uploads));
        });
    }

    /** Preserve ranking within each source, with a subscription slot after three recommendations. */
    <T> List<T> rank(Collection<T> rows, Set<String> previous, Key<T> key) {
        List<T> fresh = new ArrayList<>(), uploads = new ArrayList<>();
        List<T> repeats = new ArrayList<>(), priorUploads = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (T row : rows) {
            String id = key.id(row);
            if (id == null || id.isEmpty() || !seen.add(id)) continue;
            boolean old = previous.contains(id);
            if (subscriptionOnly.contains(id)) (old ? priorUploads : uploads).add(row);
            else (old ? repeats : fresh).add(row);
        }
        List<T> result = new ArrayList<>(seen.size());
        // A mostly unchanged Home feed must not become a copy of Subscriptions.
        if (fresh.isEmpty() && !uploads.isEmpty()) result.add(uploads.remove(0));
        fresh.addAll(repeats);
        uploads.addAll(priorUploads);
        weave(result, fresh, uploads);
        return result;
    }
    interface Key<T> { String id(T item); }

    private static <T> void weave(List<T> out, List<T> home, List<T> uploads) {
        int next = 0;
        for (int i = 0; i < home.size(); i++) {
            out.add(home.get(i));
            if ((i+1)%3 == 0 && next < uploads.size()) out.add(uploads.get(next++));
        }
        out.addAll(uploads.subList(next,uploads.size()));
    }
}
