package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Activity;
import android.widget.Toast;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Playlist;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.SimpleMediaItem;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.misc.MediaServiceManager;
import com.liskovsoft.smartyoutubetv2.common.utils.YourTubeDialog;
import com.liskovsoft.youtubeapi.service.YouTubeServiceManager;
import java.util.ArrayList;
import java.util.List;
import io.reactivex.Single;
import io.reactivex.android.schedulers.AndroidSchedulers;
import io.reactivex.schedulers.Schedulers;

/** Validates account and queue order before applying edits. */
public final class TvQueueActions {
    public interface Guard { boolean valid(); }
    private final Activity host;
    private final Playlist queue=Playlist.instance();
    private final MediaServiceManager service=MediaServiceManager.instance();
    private final Object account=service.getSelectedAccount();
    private final Guard guard;
    private final Runnable sync;

    public TvQueueActions(Activity host, Guard guard, Runnable sync) {
        this.host=host;
        this.guard=guard;
        this.sync=sync;
    }
    private boolean active(){
        return !host.isFinishing() && !host.isDestroyed() && account==service.getSelectedAccount();
    }
    private void message(String text){
        if(active()) Toast.makeText(host,text,Toast.LENGTH_SHORT).show();
    }

    public void open(Video video,int index,Runnable drag) {
        long revision=queue.orderRevision();
        List<String> actions=new ArrayList<>();
        if(drag!=null && queue.queueSize()>1) actions.add("Move");
        if(index>0){actions.add("Move up");if(index>1) actions.add("Move to top");}
        int last=queue.queueSize()-1;
        if(index<last){actions.add("Move down");if(index<last-1) actions.add("Move to bottom");}
        if(index!=queue.currentPosition()-1)actions.add("Remove from queue");
        TvVideoActions shortcuts=new TvVideoActions(host,video,null,()->{});
        shortcuts.appendSaves(actions);
        actions.add("Like");
        actions.add("Dislike");
        if(last>=1)actions.add(queue.isLoopingQueue()?"Turn off loop":"Loop queue");
        if(queue.queueSize()-queue.currentPosition()>1)actions.add("Shuffle upcoming videos");
        new YourTubeDialog.Builder(host).setTitle(video.getTitle()).setItems(actions.toArray(new String[0]),(d,i)->{
            if(!active() || !guard.valid() || revision!=queue.orderRevision()){
                message("Queue changed. Reopen this menu.");
                return;
            }
            String label=actions.get(i);
            if(shortcuts.handle(label)) return;
            int delta;
            switch(label){
                case "Move":drag.run();return;
                case "Move up":delta=-1;break;
                case "Move down":delta=1;break;
                case "Move to top":delta=-index;break;
                case "Move to bottom":delta=last-index;break;
                case "Remove from queue":delta=0;break;
                case "Like":case "Dislike":rate(video,label.equals("Like"));return;
                default:
                    if(queue.queueControl(revision,label.equals("Shuffle upcoming videos")?"shuffleQueue":"loopQueue")){
                        sync.run();
                        message(label.equals("Shuffle upcoming videos")?"Queue shuffled":queue.isLoopingQueue()?"Loop on":"Loop off");
                    }
                    return;
            }
            boolean wasLooping=queue.isLoopingQueue();
            if(!queue.editQueueRow(revision,index,video.videoId,delta)){message("Queue changed");return;}
            long after=queue.orderRevision();
            sync.run();
            if(delta==0)new YourTubeDialog.Builder(host).setTitle("Removed from queue").setMessage(video.getTitle())
                .setPositiveButton("Done",null).setNeutralButton("Undo",(dialog,button)->{
                    if(active() && guard.valid() && queue.restoreQueueRow(after,video,index,wasLooping))sync.run();
                    else message("Queue changed");
                }).show();
        }).show();
    }

    private void rate(Video video,boolean like){
        com.liskovsoft.mediaserviceinterfaces.MediaItemService api=YouTubeServiceManager.instance().getMediaItemService();
        com.liskovsoft.mediaserviceinterfaces.data.MediaItem item=SimpleMediaItem.from(video);
        TvVideoActions.track(host,api.getMetadataObserve(video.videoId).firstOrError().subscribeOn(Schedulers.io())
            .observeOn(AndroidSchedulers.mainThread()).flatMap(meta->{
                if(!active() || !guard.valid() || !video.videoId.equals(meta.getVideoId()))
                    return Single.<String>error(new IllegalStateException());
                boolean undo=meta.getLikeStatus()==(like?1:2);
                if(undo){
                    return Single.just("confirm");
                }
                io.reactivex.Observable<Void> request=like?
                    api.setLikeObserve(item):
                    api.setDislikeObserve(item);
                return request.subscribeOn(Schedulers.io()).ignoreElements()
                    .andThen(Single.just(like?"Liked":"Disliked"));
            }).observeOn(AndroidSchedulers.mainThread())
            .subscribe(result->{
                if(!"confirm".equals(result)){message(result);return;}
                if(!active() || !guard.valid())return;
                new YourTubeDialog.Builder(host).setTitle(like?"Remove from Liked videos?":"Remove dislike?")
                    .setMessage(video.getTitle()).setNegativeButton("Cancel",null)
                    .setPositiveButton("Remove",(dialog,index)->{
                        if(!active() || !guard.valid())return;
                        TvVideoActions.track(host,(like?api.removeLikeObserve(item):api.removeDislikeObserve(item))
                                .subscribeOn(Schedulers.io()).observeOn(AndroidSchedulers.mainThread())
                                .ignoreElements().subscribe(()->message(like?"Removed from Liked videos":"Rating removed"),
                                        error->message("Could not update rating.")));
                    }).show();
            },error->message("Could not update rating. Check your sign-in.")));
    }
}
