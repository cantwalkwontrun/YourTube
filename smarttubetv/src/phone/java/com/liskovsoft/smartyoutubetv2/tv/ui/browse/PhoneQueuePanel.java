package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.graphics.Color;
import android.graphics.Typeface;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.LinearLayout.LayoutParams;
import android.widget.Space;
import android.widget.TextView;
import com.liskovsoft.mediaserviceinterfaces.data.MediaItem;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Playlist;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.controllers.VideoStateController;
import com.liskovsoft.smartyoutubetv2.common.prefs.GeneralData;
import com.liskovsoft.smartyoutubetv2.common.utils.YourTubeDialog;
import com.liskovsoft.smartyoutubetv2.common.utils.YourTubeMotion;
import com.liskovsoft.smartyoutubetv2.tv.R;
import com.liskovsoft.youtubeapi.service.YouTubeServiceManager;
import io.reactivex.Observable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.json.JSONArray;
import org.json.JSONObject;

import static android.view.View.GONE;
import static android.view.View.VISIBLE;
import static com.liskovsoft.smartyoutubetv2.tv.ui.browse.PhoneUi.INK;
import static com.liskovsoft.smartyoutubetv2.tv.ui.browse.PhoneUi.RED;

/** Queue rendering, row metadata, reordering and layout. */
final class PhoneQueuePanel {
    private final PhoneScreen rootScreen;

    PhoneQueuePanel(PhoneScreen rootScreen){
        this.rootScreen=rootScreen;
    }

    boolean holdingQueueRow, queueUpdatePending;
    private boolean refreshAfterResize;
    PhonePlaybackState.Queue renderedQueue;
    int pendingQueueOffset=-1,pendingRowHeight;
    final Map<Video,Integer> queueItems=new IdentityHashMap<>();
    Video playingRow;
    Runnable refreshPlayingRow;
    int editableRows;
    boolean queueOnCastPage(){
        return rootScreen.castPage!=null && rootScreen.castPage.holdsQueue();
    }
    void sizeQueue(int width){
        if(rootScreen.expanded && width>0 && (measuredQueueWidth!=width || measuredQueueHeight!=queueHeight())){
            // Resizing a tablet or folding a phone can keep the same queue views alive.
            measuredQueueWidth=width;
            int thumbnailWidth=queueThumbWidth(), rowHeight=measuredQueueHeight=queueHeight();
            for(int i=0;i<rootScreen.queueRows.getChildCount();i++){
                ViewGroup row=(ViewGroup)rootScreen.queueRows.getChildAt(i);
                row.getLayoutParams().height=rowHeight;
                row.getChildAt(1).getLayoutParams().width=thumbnailWidth;
                row.getChildAt(1).getLayoutParams().height=thumbnailWidth*9/16;
                row.getChildAt(1).forceLayout();
                row.forceLayout();
            }
            rootScreen.queueRows.forceLayout();
            rootScreen.queueScroll.forceLayout();
            rootScreen.dock.forceLayout();
        }
    }
    private int measuredQueueWidth,measuredQueueHeight;
    int queueHeight(){
        int textHeight=Math.round((rootScreen.largeText?69:60)*rootScreen.getResources().getDisplayMetrics().scaledDensity);
        return Math.max(queueThumbWidth()*9/16,textHeight)+rootScreen.dp(10);
    }
    int queueThumbWidth(){return Math.max(rootScreen.dp(96),Math.min(rootScreen.dp(184),(measuredQueueWidth>0?measuredQueueWidth:rootScreen.getWidth())*37/100));}
    final Map<View,ImageView> loadedQueueImages=new IdentityHashMap<>();
    final Map<View,Runnable> queueImages=new IdentityHashMap<>();
    final Map<View,Runnable> queueDetails=new IdentityHashMap<>();
    final android.util.LruCache<String,CardMetadata> detailCache=new android.util.LruCache<>(96);
    final io.reactivex.disposables.CompositeDisposable detailsRequests=new io.reactivex.disposables.CompositeDisposable();
    void visibleDetails(){
        if(!rootScreen.expanded || !rootScreen.queueScroll.isShown() || (queueDetails.isEmpty() && queueImages.isEmpty()))return;
        updateVisibleRows(rootScreen.queueScroll.getScrollY(),rootScreen.queueScroll.getHeight());
    }
    void updateVisibleRows(int y,int viewport){
        if(viewport<=0)return;
        int height=Math.max(1,queueHeight());
        int firstRow=Math.max(0,y/height);
        // Keep two extra rows beyond the prefetch band when direction changes.
        // getY includes the translation of the row being dragged during auto-scroll.
        Iterator<Map.Entry<View,ImageView>> loaded=loadedQueueImages.entrySet().iterator();
        while(loaded.hasNext()){
            Map.Entry<View,ImageView> entry=loaded.next();
            View row=entry.getKey();
            float top=row.getY()-y;
            if(row.getTranslationZ()>0 || top+height>-4*height && top<viewport+4*height)continue;
            PhoneFeedCards.clearArtwork(entry.getValue());
            loaded.remove();
        }
        int end=Math.min(rootScreen.queueRows.getChildCount(),(y+viewport+height-1)/height);
        // Prioritise visible rows. Only warm artwork for the two neighbours on each side.
        for(int i=firstRow;i<end;i++){
            View row=rootScreen.queueRows.getChildAt(i);
            loadQueueImage(row);
            Runnable details=queueDetails.remove(row);
            if(details!=null)details.run();
        }
        for(int i=1;i<=2;i++){
            if(end+i<=rootScreen.queueRows.getChildCount())loadQueueImage(rootScreen.queueRows.getChildAt(end+i-1));
            if(firstRow>=i)loadQueueImage(rootScreen.queueRows.getChildAt(firstRow-i));
        }
    }
    private void loadQueueImage(View row){
        if(loadedQueueImages.containsKey(row))return;
        Runnable image=queueImages.get(row);
        if(image!=null)image.run();
    }
    void loadDetails(Video video,TextView channel,TextView stats){
        CardMetadata cached=detailCache.get(video.videoId);
        if(cached!=null){
            applyDetails(video,cached,channel,stats);
            return;
        }
        String scope=rootScreen.owner;
        detailsRequests.add(Observable.fromCallable(()->com.liskovsoft.youtubeapi.service.YouTubeMediaItemService.getCardMetadata(video.videoId))
            .firstOrError().subscribeOn(io.reactivex.schedulers.Schedulers.io())
            .observeOn(io.reactivex.android.schedulers.AndroidSchedulers.mainThread())
            .subscribe(meta->{
                if(!scope.equals(rootScreen.sessionOwner()) || !video.videoId.equals(meta.getVideoId()))return;
                CardMetadata data=new CardMetadata(meta.getAuthor(),meta.getViewCount(),meta.getSecondTitle(),"",meta.isAuthorVerified(),meta.getChannelId());
                detailCache.put(video.videoId,data);
                applyDetails(video,data,channel,stats);
            },ignored->{ /* Leave unavailable text empty. */ }));
    }
    private void applyDetails(Video video,CardMetadata data,TextView channel,TextView stats){
        boolean sameOwner=!TextUtils.isEmpty(video.channelId) && video.channelId.equals(data.channelId);
        if(!data.channel.isEmpty() && (sameOwner || TextUtils.isEmpty(channel.getText()) && TextUtils.isEmpty(video.channelId))){
            channel.setText(data.channel);
            VerifiedUploader.bind(channel,data.verified);
        }
        if(!data.views.isEmpty()){stats.setText(data.views);stats.setVisibility(VISIBLE);}
    }
    final Map<String,Integer> queueRatings=new HashMap<>();
    final Set<String> pendingVotes=new HashSet<>();
    void showQueueRating(String id,int state){
        queueRatings.put(id,state);
        if(rootScreen.castPage!=null)rootScreen.castPage.showRating(id,state);
    }
    void paintVotes(LinearLayout votes,Integer state){
        for(int i=0;i<2;i++){
            ImageView icon=(ImageView)votes.getChildAt(i);
            boolean on=state!=null && state==i+1;
            icon.setAlpha(state==null?.4f:1f);
            icon.setSelected(on);
            icon.setImageResource(on?R.drawable.phone_thumb_filled:i==0?R.drawable.phone_watch_like:R.drawable.phone_watch_dislike);
            icon.setRotation(on && i==1?180:0);
        }
    }
    void castVote(Video v,boolean up){
        if(!rootScreen.owner.equals(rootScreen.sessionOwner()) || GeneralData.instance(rootScreen.host).isChildModeEnabled())return;
        if(renderedRemote()!=NearbyLink.casting()){rootScreen.notice("Casting changed. Please try again.");return;}
        if(!pendingVotes.add(v.videoId))return;
        Integer shown=queueRatings.get(v.videoId);
        java.util.concurrent.atomic.AtomicBoolean refreshed=new java.util.concurrent.atomic.AtomicBoolean();
        String scope=rootScreen.owner;
        com.liskovsoft.mediaserviceinterfaces.MediaItemService api=YouTubeServiceManager.instance().getMediaItemService();
        MediaItem item=com.liskovsoft.smartyoutubetv2.common.app.models.data.SimpleMediaItem.from(v);
        io.reactivex.disposables.Disposable request=api.getMetadataObserve(v.videoId).firstOrError()
            .flatMap(meta->{
                if(!scope.equals(rootScreen.sessionOwner()) || !v.videoId.equals(meta.getVideoId()))
                    return io.reactivex.Single.<Integer>error(new IllegalStateException());
                if(shown==null || shown!=meta.getLikeStatus()){
                    refreshed.set(true);
                    return io.reactivex.Single.just(meta.getLikeStatus());
                }
                int desired=up?1:2;
                boolean undo=meta.getLikeStatus()==desired;
                Observable<Void> op=up?(undo?api.removeLikeObserve(item):api.setLikeObserve(item)):
                    (undo?api.removeDislikeObserve(item):api.setDislikeObserve(item));
                return op.ignoreElements().andThen(io.reactivex.Single.just(undo?0:desired));
            }).subscribeOn(io.reactivex.schedulers.Schedulers.io()).observeOn(io.reactivex.android.schedulers.AndroidSchedulers.mainThread())
            .doFinally(()->pendingVotes.remove(v.videoId))
            .subscribe(state->{if(scope.equals(rootScreen.sessionOwner())){showQueueRating(v.videoId,state);
                if(refreshed.get())rootScreen.notice("Rating refreshed. Tap again to change it.");}},
                error->rootScreen.notice("Couldn’t update your rating. Check your sign-in."));
        queueRequests.add(request);
    }
    final io.reactivex.disposables.CompositeDisposable queueRequests=new io.reactivex.disposables.CompositeDisposable();
    void expandQueue(boolean open){
        if(rootScreen.dock.isResizing()){
            rootScreen.dock.finish(open);
            return;
        }
        rootScreen.expanded=open;
        queue();
        if(open && rootScreen.expanded)YourTubeMotion.enter(rootScreen.queueScroll,rootScreen.dp(18));
    }

    boolean localQueueActive(){
        VideoStateController state=rootScreen.presenter.getController(VideoStateController.class);
        return rootScreen.playback!=null && !rootScreen.playback.isFinishing() && !rootScreen.playback.isDestroyed()
                || rootScreen.presenter.isEngineInitialized() || state!=null && state.isAttaching();
    }

    PlayingBars bars;
    boolean renderedRemote() {
        return renderedQueue != null && renderedQueue.remote;
    }

    PhonePlaybackState.Queue queueState(JSONObject receiver) {
        return new PhonePlaybackState.Queue(receiver, Playlist.instance(), receiver == null && localQueueActive(), rootScreen.queueCurrent);
    }

    private PhonePlaybackState.Queue currentQueue() {
        return queueState(NearbyLink.casting() ? NearbyLink.state() : null);
    }

    void queue() {
        renderQueue(currentQueue());
    }

    void showDock(boolean open) {
        PhonePlaybackState.Queue next=currentQueue();
        // An opening drag already built the rows. Keep their artwork and metadata
        // requests when the same local queue settles at its natural height.
        if(open && rootScreen.expanded && !refreshAfterResize && !next.remote &&
                rootScreen.queueScroll.getParent()==rootScreen.dock && next.matches(renderedQueue)){
            if(rootScreen.playback!=null)rootScreen.scroll.setVisibility(GONE);
            rootScreen.queueScroll.post(this::visibleDetails);
            return;
        }
        rootScreen.expanded=open;
        renderQueue(next);
    }

    void renderQueue(PhonePlaybackState.Queue queueModel) {
        // An explicit refresh during the gesture still needs to run on release.
        if(rootScreen.dock!=null && rootScreen.dock.isResizing()){
            refreshAfterResize=true;
            return;
        }
        refreshAfterResize=false;
        // Replacing the touched row cancels Android's gesture before ACTION_UP.
        if(holdingQueueRow && rootScreen.expanded && rootScreen.queueScroll.isAttachedToWindow()){
            queueUpdatePending=true;
            return;
        }
        boolean remote=queueModel.remote;
        long revision=queueModel.revision;
        List<Video> items=new ArrayList<>();
        boolean full=queueModel.full;
        // The collapsed cast bar only displays a count. Avoid constructing every Video
        // and retaining the previous row bindings on every queue revision.
        boolean countOnly=remote && rootScreen.queueCurrent!=null && !rootScreen.expanded;
        int counted=0;
        if(remote){
            if(rootScreen.expanded || renderedRemote() && !queueItems.isEmpty())NearbyLink.resetRows();
            JSONArray data=queueModel.entries;
            if(data!=null)for(int i=0;i<data.length();i++){
                JSONObject entry=data.optJSONObject(i);
                if(entry!=null){
                    if(countOnly){counted++;continue;}
                    Video video=PhonePlaybackState.unpack(entry);
                    if(rootScreen.expanded)NearbyLink.bind(video,entry);
                    items.add(video);
                }
            }
        }else{
            items.addAll(Playlist.instance().getAll());
        }
        String receiver=queueModel.receiver;
        boolean sameQueue=queueModel.sameSource(renderedQueue) && rootScreen.queueScroll.getParent()==rootScreen.dock;
        if(!sameQueue)pendingQueueOffset=0;
        else if(pendingQueueOffset<0){
            pendingQueueOffset=rootScreen.queueScroll.getScrollY();
            View firstRow=rootScreen.queueRows.getChildAt(0);
            pendingRowHeight=firstRow==null?0:firstRow.getHeight();
        }
        bars=null;
        rootScreen.dock.removeAllViews();
        for(ImageView image:loadedQueueImages.values())PhoneFeedCards.clearArtwork(image);
        loadedQueueImages.clear();
        detailsRequests.clear();queueDetails.clear();queueImages.clear();rootScreen.queueRows.removeAllViews();
        queueItems.clear();
        renderedQueue=queueModel;
        playingRow=null;
        refreshPlayingRow=null;
        int rowCount=countOnly?counted:items.size();
        editableRows=rowCount;
        boolean live=queueModel.active;
        int position=queueModel.position;
        Video playing=live?rootScreen.queueCurrent:null;
        if(!countOnly && full && position>0 && position<=rowCount)playing=items.get(position-1);
        else if(playing==null)position=0;
        int nextIndex=full?Math.min(position,rowCount):0;
        boolean hasNext=nextIndex<rowCount;
        boolean watching=rootScreen.playback!=null && !remote;
        if(rootScreen.playback!=null){
            if(rootScreen.scroll.getVisibility()==GONE)rootScreen.scroll.setVisibility(VISIBLE);
            if(!queueOnCastPage())rootScreen.dock.setLayoutParams(new LayoutParams(-1,-2));
        }
        rootScreen.navigationUi.showNav(!watching);
        boolean standalone=playing!=null && (!full || position<=0 || position>rowCount);
        int total=rowCount+(standalone?1:0);
        boolean empty=total==0 || (total==1 && playing!=null);
        if(empty)rootScreen.expanded=false;
        rootScreen.castCount=remote && rootScreen.queueCurrent!=null && !empty
                ?(full && position>0 && position<=total?position+"/"+total:total+" videos"):null;
        if(queueOnCastPage() && (!rootScreen.expanded || rootScreen.castCount==null || !rootScreen.castPage.valid())){
            rootScreen.castPage.restoreDock();
            rootScreen.expanded=false;
        }
        if(rootScreen.castPage!=null)rootScreen.castPage.updateQueueBar();
        if(rootScreen.castBar!=null)rootScreen.castBar.queue(rootScreen.castCount,rootScreen.expanded);
        if(empty || rootScreen.castCount!=null && !rootScreen.expanded){
            rootScreen.dock.setVisibility(GONE);
            return;
        }
        rootScreen.dock.setVisibility(VISIBLE);
        boolean looping=queueModel.looping;
        String name=remote?"TV queue":playing!=null && playing.playDownload?"Downloads":"Queue";
        if(standalone)position=1;
        String count=playing==null?total+(total==1?" video":" videos"):position+"/"+total;
        if(!rootScreen.expanded){
            boolean wrap=looping && !hasNext && full && !items.isEmpty();
            Video next=hasNext?items.get(nextIndex):wrap?items.get(0):playing;
            PhoneQueueBar bar=new PhoneQueueBar(rootScreen.host,PhoneQueueBar.Placement.DOCK,rootScreen.largeText,()->expandQueue(true));
            bar.bindLocal(name,count,next==null?null:next.getTitle(),!hasNext && !wrap);
            View rule=new View(rootScreen.host);
            rule.setBackgroundColor(0xff343434);
            rootScreen.dock.addView(rule,-1,rootScreen.dp(1));
            rootScreen.dock.addView(bar,-1,-2);
            return;
        }

        View grip=new View(rootScreen.host);
        grip.setBackground(rootScreen.watchPage.pill(0xff555555,2));
        LayoutParams gripParams=new LayoutParams(rootScreen.dp(42),rootScreen.dp(4));
        gripParams.gravity=Gravity.CENTER_HORIZONTAL;
        gripParams.topMargin=rootScreen.dp(5);
        rootScreen.dock.addView(grip,gripParams);
        LinearLayout summary=rootScreen.watchPage.transparentRow();
        summary.setPadding(rootScreen.dp(10),0,0,0);
        summary.setBackgroundColor(0xff101010);
        LinearLayout info=rootScreen.watchPage.transparentRow();
        TextView title=rootScreen.label(name,17,Color.WHITE);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setMaxLines(1);
        if(watching)info.addView(title,new LayoutParams(0,-2,1));
        else info.addView(title,-2,-2);
        info.addView(rootScreen.label(count,12,INK),-2,-2);
        summary.addView(info,new LayoutParams(0,-2,1));
        summary.setOnClickListener(v->expandQueue(false));
        summary.setContentDescription("Collapse "+name+", "+count);
        PhoneMotion.responsive(summary);
        Runnable clear=()->{
            Object session=NearbyLink.castSession();
            new YourTubeDialog.Builder(rootScreen.host).setTitle("Clear upcoming videos?").setMessage("Remove all upcoming videos?")
                .setNegativeButton("Cancel",null).setPositiveButton("Clear",(dialog,index)->{
                    if(remote!=NearbyLink.casting()){rootScreen.notice("Casting changed. Please try again.");return;}
                    if(!rootScreen.owner.equals(rootScreen.sessionOwner()) || remote && (session!=NearbyLink.castSession() || !NearbyLink.online()
                            || !NearbyQueue.sameQueue(receiver,revision,NearbyLink.state()))){
                        rootScreen.notice("Queue changed. Please try again.");return;
                    }
                    if(remote)NearbyLink.clearUpcoming(revision);
                    else rootScreen.queueActions.clearLocalUpcoming(revision,live);
                }).show();
        };
        summary.addView(rootScreen.icon(R.drawable.phone_mini_close,"Collapse queue",()->expandQueue(false)),rootScreen.dp(48),rootScreen.dp(48));
        rootScreen.dock.addView(summary,-1,rootScreen.dp(56));
        List<Video> snapshot=new ArrayList<>(items);
        if(standalone)snapshot.add(0,playing);
        LinearLayout tools=rootScreen.row();tools.setBackgroundColor(0xff101010);
        ImageView loop=rootScreen.icon(R.drawable.phone_loop,looping?"Turn off repeat queue":"Repeat queue",
                ()->rootScreen.queueActions.queueControl("loopQueue",remote,receiver,revision));
        loop.setEnabled(!full || items.size()>=2);
        if(!loop.isEnabled())loop.setAlpha(.38f);
        loop.setSelected(looping);
        if(looping)loop.setColorFilter(RED);
        tools.addView(loop,rootScreen.dp(52),rootScreen.dp(48));
        ImageView shuffle=rootScreen.icon(R.drawable.phone_shuffle,"Shuffle upcoming videos",()->rootScreen.queueActions.queueControl("shuffleQueue",remote,receiver,revision));
        shuffle.setEnabled(items.size()-nextIndex>=2);
        if(!shuffle.isEnabled())shuffle.setAlpha(.38f);
        tools.addView(shuffle,rootScreen.dp(52),rootScreen.dp(48));
        tools.addView(new Space(rootScreen.host),new LayoutParams(0,1,1));
        boolean keepPlaying=playing!=null;
        String queueOwner=rootScreen.owner;
        Object queueSession=NearbyLink.castSession();
        rootScreen.action(tools,R.drawable.phone_card_more,"Queue options",()->{
            List<String> choices=new ArrayList<>();
            if((!remote || full) && !GeneralData.instance(rootScreen.host).isChildModeEnabled()){
                choices.add("Save as playlist");
                choices.add("Add to playlist");
            }
            if(hasNext)choices.add("Clear upcoming videos");
            choices.add("Clear queue");
            rootScreen.menus.menu(null,choices.toArray(new String[0]),index->{
                if(!queueOwner.equals(rootScreen.sessionOwner()) || queueSession!=NearbyLink.castSession() || remote!=NearbyLink.casting()
                        || !(remote?NearbyQueue.sameQueue(receiver,revision,NearbyLink.state())
                                   :revision==Playlist.instance().orderRevision())){
                    rootScreen.notice("Queue changed. Please try again.");
                    return;
                }
                String choice=choices.get(index);
                if("Save as playlist".equals(choice))rootScreen.queueActions.saveQueue(snapshot,true);
                if("Add to playlist".equals(choice))rootScreen.queueActions.saveQueue(snapshot,false);
                if("Clear upcoming videos".equals(choice))clear.run();
                if("Clear queue".equals(choice))rootScreen.queueActions.confirmClearQueue(remote,receiver,revision,keepPlaying);
            });
        });
        // The local player needs room for the transport and timeline above the queue.
        if(watching){
            summary.addView(tools,1,new LayoutParams(rootScreen.dp(152),rootScreen.dp(48)));
        }else rootScreen.dock.addView(tools,-1,rootScreen.dp(48));
        if(watching){
            rootScreen.scroll.setVisibility(GONE);
            rootScreen.dock.setLayoutParams(new LayoutParams(-1,0,1));
        }
        // A legacy receiver only supplies upcoming rows. Never send it absolute indices.
        if(standalone){
            playingRow=playing;
            rootScreen.feedCards.card(playing,true,true);
        }
        for(int i=0;i<items.size();i++){
            Video video=remote?items.get(i):Video.from(items.get(i));
            if(!standalone && i==position-1)playingRow=video;
            queueItems.put(video,remote?NearbyLink.rowIndex(video):i);
            rootScreen.feedCards.card(video,true,true);
        }
        int height=Math.max(rootScreen.dp(76),Math.min(rootScreen.getHeight()/2,rootScreen.getHeight()-rootScreen.getPaddingTop()-rootScreen.getPaddingBottom()
                -rootScreen.dp((watching?0:PhoneNavigation.NAV_HEIGHT_DP)+112)-(rootScreen.header.isShown()?rootScreen.header.getHeight():0)
                -(watching?0:rootScreen.transport.getHeight())-(rootScreen.spacer==null?0:rootScreen.spacer.getHeight())));
        rootScreen.queueScroll.setVisibility(VISIBLE);
        if(watching || queueOnCastPage())rootScreen.dock.addView(rootScreen.queueScroll,new LayoutParams(-1,0,1));
        else rootScreen.dock.addView(rootScreen.queueScroll,-1,Math.min(height,queueHeight()*Math.min(total,10)));
    }
}
