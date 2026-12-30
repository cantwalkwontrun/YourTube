package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import com.liskovsoft.mediaserviceinterfaces.ContentService;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.service.VideoStateService;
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

    interface Eligibility { boolean accepts(Video video, MediaGroup group); }

    boolean hasRecommendation(FeedOptions options, Eligibility eligibility) {
        Candidates cards = new Candidates(options, Collections.emptySet(), eligibility);
        return cards.enough(recommendations,groups.subList(recommendations.size(),groups.size()),1);
    }

    private static void ids(MediaGroup group, Set<String> out) {
        if (group == null || group.getMediaItems() == null) return;
        for (MediaItem item : group.getMediaItems()) {
            String id = item == null ? null : item.getVideoId();
            if (id != null && !id.isEmpty()) out.add(id);
        }
    }

    static Observable<HomeRefresh> request(ContentService api, boolean signedIn, Set<String> previous) {
        return request(api,signedIn,previous,null,null);
    }

    /** One request at a time. Check the complete batch before deciding to stop paging. */
    static final class Candidates {
        private final FeedOptions options;
        private final Set<String> known;
        private final Set<String> visible = new HashSet<>();
        private final Map<String,Video> cards = new HashMap<>();
        private Map<String,VideoStateService.State> history;
        private final long now = System.currentTimeMillis();

        private final Eligibility eligibility;

        Candidates(FeedOptions options, Set<String> known, Eligibility eligibility) {
            this.eligibility = eligibility;
            this.options = options;
            this.known = known;
        }

        boolean enough(List<MediaGroup> batch, int limit) {
            return enough(batch,Collections.emptyList(),limit);
        }

        // Index cheap IDs before converting cards. Each ID is safe to count only after
        // its last copy, including subscription progress and later shelves in this batch.
        boolean enough(List<MediaGroup> batch, List<MediaGroup> uploads, int limit) {
            Map<String,Copy> byId = new LinkedHashMap<>();
            index(byId,batch,true);
            index(byId,uploads,false);
            int settled = visible.size();
            for (String id : byId.keySet()) if (visible.contains(id)) settled--;
            for (Map.Entry<String,Copy> entry : byId.entrySet()) {
                String id = entry.getKey();
                if (options == null) visible.add(id);
                else reconcile(id,entry.getValue());
                if (visible.contains(id) && ++settled >= limit) return true;
            }
            return visible.size() >= limit;
        }

        private static final class Copy {
            final MediaGroup group;
            final MediaItem item;
            final boolean recommendation;
            List<Copy> duplicates;
            Copy(MediaGroup group,MediaItem item,boolean recommendation) {
                this.group=group;
                this.item=item;
                this.recommendation=recommendation;
            }
        }

        private void index(Map<String,Copy> byId,List<MediaGroup> groups,boolean home) {
            for (MediaGroup group : groups) {
                if (group == null || group.getMediaItems() == null) continue;
                for (MediaItem item : group.getMediaItems()) {
                    String id = item == null ? null : item.getVideoId();
                    if (id == null || id.isEmpty() || known.contains(id)) continue;
                    // Uploads can invalidate an existing recommendation, never supply one.
                    if (!home && !byId.containsKey(id) && !visible.contains(id)) continue;
                    Copy copy=new Copy(group,item,home);
                    Copy first=byId.get(id);
                    if (first==null) byId.put(id,copy);
                    else {
                        if (first.duplicates==null) first.duplicates=new ArrayList<>(2);
                        first.duplicates.add(copy);
                    }
                }
            }
        }

        private void reconcile(String id,Copy initial) {
            MediaGroup shelf=null;
            Video first=null;
            int count=initial.duplicates==null?1:1+initial.duplicates.size();
            for (int i=0;i<count;i++) {
                Copy copy=i==0?initial:initial.duplicates.get(i-1);
                if (!copy.recommendation && !visible.contains(id)) break;
                Video incoming=Video.from(copy.item);
                if (!incoming.hasVideo() || incoming.isUnplayable ||
                        (eligibility!=null && !eligibility.accepts(incoming,copy.group))) continue;
                incoming.homeShelfTitle=copy.group.getTitle();
                if (history==null) history=options.progressSnapshot();
                Video old=cards.get(id);
                // TV's VideoGroup retains the first equal card within a shelf.
                boolean sameRow=eligibility!=null && shelf==copy.group && incoming.equals(first);
                if (!sameRow) {
                    shelf=copy.group;
                    first=incoming;
                }
                if (old!=null && (sameRow || visible.contains(id))) {
                    if (old.mergeFeedProgress(incoming) && !options.accept(old,now,history)) visible.remove(id);
                } else {
                    if (old!=null) incoming.mergeFeedProgress(old);
                    cards.put(id,incoming);
                    if (options.accept(incoming,now,history)) visible.add(id);
                }
            }
        }
    }

    static Observable<HomeRefresh> request(ContentService api, boolean signedIn, Set<String> previous, FeedOptions options, Eligibility eligibility) {
        Set<String> known = new HashSet<>(previous);
        return Observable.defer(() -> {
            Candidates candidates = new Candidates(options,known,eligibility);
            java.util.concurrent.atomic.AtomicReference<List<MediaGroup>> pendingUploads =
                    new java.util.concurrent.atomic.AtomicReference<>();
            // A paging token on a single shelf says nothing about later Home sections.
            Observable<List<MediaGroup>> home = Observable.defer(api::getHomeObserve)
                .take(3).takeUntil((List<MediaGroup> batch) -> {
                    List<MediaGroup> uploads=pendingUploads.get();
                    // While uploads are pending we cannot safely stop at the first 16.
                    if (uploads==null && options!=null) {
                        candidates.enough(batch,Integer.MAX_VALUE);
                        return false;
                    }
                    return candidates.enough(batch,uploads==null?Collections.emptyList():uploads,16);
                })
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
            return Observable.zip(subscriptions.doOnNext(pendingUploads::set), home, (uploads,groups) ->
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
