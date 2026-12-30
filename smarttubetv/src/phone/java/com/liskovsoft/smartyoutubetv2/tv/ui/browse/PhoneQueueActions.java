package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Activity;
import android.text.TextUtils;
import com.liskovsoft.mediaserviceinterfaces.data.MediaItem;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Playlist;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.controllers.SuggestionsController;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.PlaybackPresenter;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.settings.PlayerSettingsPresenter;
import com.liskovsoft.smartyoutubetv2.common.prefs.AppPrefs;
import com.liskovsoft.smartyoutubetv2.common.prefs.GeneralData;
import com.liskovsoft.smartyoutubetv2.common.prefs.PlayerTweaksData;
import com.liskovsoft.smartyoutubetv2.common.utils.YourTubeDialog;
import com.liskovsoft.youtubeapi.service.YouTubeServiceManager;
import io.reactivex.Observable;
import io.reactivex.disposables.CompositeDisposable;
import java.util.*;
import org.json.*;
import static com.liskovsoft.smartyoutubetv2.tv.ui.browse.PhoneActionSheet.flag;

/** Queue mutations keep their original account, receiver and revision guards.
 * The screen still owns row identity and the lifetime of pending requests. */
final class PhoneQueueActions {
    private final Activity host;
    private final PhoneScreen screen;
    private final PlaybackPresenter presenter;
    private final FeedOptions options;
    private final PhoneSettings preferences;
    private final CompositeDisposable queueRequests;

    PhoneQueueActions(Activity host,PhoneScreen screen,PlaybackPresenter presenter,FeedOptions options,
                      PhoneSettings preferences,CompositeDisposable requests){
        this.host=host;
        this.screen=screen;
        this.presenter=presenter;
        this.options=options;
        this.preferences=preferences;
        this.queueRequests=requests;
    }

    void queueSettings(){
        PlayerTweaksData tweaks=PlayerTweaksData.instance(host);
        screen.menu("Playlist and autoplay",new String[]{"Playback and repeat mode","Respect playback mode for playlist"+flag(tweaks.isQueueRespectsPlaybackMode()),
            "Skip Shorts during playback"+flag(options.player.isSkipShortsEnabled()),"Clear upcoming videos on phone","Save upcoming videos to this profile","Restore saved playlist","Remove saved playlist"},i->{
            if(i==0){PlayerSettingsPresenter.instance(host).showPlaybackMode();return;}
            if(i==1)tweaks.setQueueRespectsPlaybackMode(!tweaks.isQueueRespectsPlaybackMode());
            if(i==2)options.player.setSkipShortsEnabled(!options.player.isSkipShortsEnabled());
            if(i>=4){savedQueue(i);return;}
            if(i==3){
                long revision=Playlist.instance().orderRevision();
                boolean live=screen.localQueueActive();
                screen.menu("Clear upcoming videos on this phone?",new String[]{"Cancel","Clear playlist"},j->{
                    if(j==1)clearLocalUpcoming(revision,live);
                });
                return;
            }
            queueSettings();
        });
    }
    void savedQueue(int action){
        String scope=screen.sessionOwner();
        String account=AppPrefs.accountKey(com.liskovsoft.smartyoutubetv2.common.misc.MediaServiceManager.instance().getSelectedAccount());
        String saved="saved."+(account==null?"guest":account);
        Playlist list=Playlist.instance();
        if(action==6){screen.menu("Forget the saved playlist?",new String[]{"Cancel","Forget"},i->{if(i==1 && scope.equals(screen.sessionOwner()))preferences.write(saved,"[]");});return;}
        try{
            if(action==4){
                JSONArray items=new JSONArray();
                if(NearbyLink.casting()){
                    JSONArray remote=NearbyLink.state().optJSONArray("queue");
                    int start=NearbyLink.state().optBoolean("fullQueue")?
                            Math.max(0,NearbyLink.state().optInt("queuePosition")):0;
                    if(remote!=null)for(int i=start;i<remote.length();i++)items.put(remote.getJSONObject(i));
                }else{
                    List<Video> next=screen.localQueueActive()?list.getAllAfterCurrent():list.getAll();
                    if(next!=null)for(Video v:next)if(v!=null && v.videoId!=null)
                        items.put(new JSONObject().put("id",v.videoId).put("title",v.getTitle()));
                }
                if(items.length()==0){screen.notice("There are no upcoming videos to save.");return;}
                String data=items.toString();
                screen.menu("Save "+items.length()+" videos on this phone?",new String[]{"Cancel","Replace saved playlist"},i->{
                    if(i==1 && scope.equals(screen.sessionOwner()))screen.notice(options.prefs.setProfileData(PhoneSettings.key(saved),data)?"Playlist saved":"Couldn’t save playlist");
                });
                return;
            }
            JSONArray data=new JSONArray(preferences.read(saved,"[]"));
            if(data.length()==0){screen.notice("No playlist saved on this profile.");return;}
            if(NearbyLink.casting()){screen.notice("Disconnect casting to restore the phone playlist.");return;}
            List<Video> next=new ArrayList<>();
            for(int j=0;j<data.length();j++)next.add(PhonePlaybackState.unpack(data.getJSONObject(j)));
            long revision=list.orderRevision();
            boolean live=screen.localQueueActive();
            screen.menu("Replace upcoming videos on this phone?",new String[]{"Cancel","Restore "+next.size()+" videos"},i->{
                if(i!=1)return;
                if(!scope.equals(screen.sessionOwner()) || NearbyLink.casting())return;
                if(!sameLocalQueue(revision,live)){screen.notice("Queue changed. Please try again.");return;}
                if(!list.restoreTail(next,live)){screen.notice("Saved playlist is incomplete");return;}
                refreshLocalQueue();
            });
        }catch(JSONException e){screen.notice("Couldn’t read the saved playlist.");}
    }

    void schedule(Video v,boolean first){
        if(NearbyLink.casting())NearbyLink.queueVideo(first?"first":"add",v);
        else {
            Playlist list=Playlist.instance();
            if(!Video.isEmpty(v) && list.getCurrent()!=null && !screen.localQueueActive())list.clearPosition();
            boolean added=list.schedule(v,first);
            SuggestionsController controller=presenter.getController(SuggestionsController.class);
            if(added && controller!=null)controller.refreshPlaybackQueue();
            if(added)PhoneNotice.queue(host,first?"Playing next":"Added to queue");
            else PhoneNotice.show(host,"Already playing");
        }
    }
    void move(Video video,Integer index,int delta,boolean remote,long revision){
        if(remote!=NearbyLink.casting()){screen.notice("Casting changed. Please try again.");return;}
        if(remote){NearbyLink.edit(video,delta);return;}
        Playlist list=Playlist.instance();
        if(index!=null && delta==0 && revision==list.orderRevision() &&
                index==list.currentPosition()-1 && !screen.localQueueActive()){
            list.clearPosition();
            revision=list.orderRevision();
        }
        Playlist.Removal removal=delta==0 && index!=null?list.removeQueueRow(revision,index,video.videoId):null;
        if(index==null || (delta==0?removal==null:!list.editQueueRow(revision,index,video.videoId,delta))){
            screen.notice("Queue changed or item cannot move");return;
        }
        refreshLocalQueue();
        if(removal==null)return;
        String scope=screen.boundOwner();
        boolean active=screen.localQueueActive();
        PhoneNotice.removed(host,()->{
            if(!screen.isAttachedToWindow() || !scope.equals(screen.boundOwner()) || NearbyLink.casting() ||
                    !sameLocalQueue(removal.revision,active) || !removal.undo()){
                PhoneNotice.queue(host,"Queue changed. Couldn’t undo.");return;
            }
            refreshLocalQueue();
            PhoneNotice.queue(host,"Restored to queue");
        });
    }

    private boolean sameLocalQueue(long revision,boolean live){
        Playlist list=Playlist.instance();
        return screen.boundOwner().equals(screen.sessionOwner()) && revision==list.orderRevision()
                && (list.getCurrent()==null || live==screen.localQueueActive());
    }
    private void refreshLocalQueue(){
        SuggestionsController sc=presenter.getController(SuggestionsController.class);
        if(sc!=null)sc.refreshPlaybackQueue();
        screen.queue();
    }
    void clearLocalUpcoming(long revision,boolean live){
        if(!sameLocalQueue(revision,live)){screen.notice("Queue changed. Please try again.");return;}
        Playlist list=Playlist.instance();
        if(live && list.getCurrent()!=null)list.removeAllAfterCurrent();
        else if(!list.clearQueue(revision,false)){screen.notice("Queue changed. Please try again.");return;}
        refreshLocalQueue();
        if(screen.settingsPages!=null)screen.notice("Upcoming videos cleared");
        else PhoneNotice.queue(host,"Upcoming videos cleared");
    }
    void queueControl(String action,boolean remote,String receiver,long revision){
        if(remote!=NearbyLink.casting() || !screen.boundOwner().equals(screen.sessionOwner())){screen.notice("Casting changed. Try again.");return;}
        if(remote){
            if(!NearbyQueue.sameQueue(receiver,revision,NearbyLink.state())){screen.notice("TV queue changed. Try again.");return;}
            if(!NearbyLink.state().optBoolean("queueControls")){screen.notice("Update YourTube on the TV to use queue controls.");return;}
            NearbyLink.command(action,null,revision);
        }else{
            Playlist list=Playlist.instance();
            if("shuffleQueue".equals(action) && revision==list.orderRevision() && !screen.localQueueActive()
                    && list.getCurrent()!=null && list.queueSize()>=2){
                list.clearPosition();
                revision=list.orderRevision();
            }
            if(!list.queueControl(revision,action)){screen.notice("Queue changed. Try again.");return;}
            SuggestionsController sc=presenter.getController(SuggestionsController.class);
            if(sc!=null && presenter.getPlayer()!=null)sc.refreshPlaybackQueue();
            screen.queue();
        }
    }
    void confirmClearQueue(boolean remote,String receiver,long revision,boolean keepPlaying){
        Object session=NearbyLink.castSession();
        if(remote && !NearbyLink.state().optBoolean("clearQueue")){
            screen.notice("Update YourTube on the TV to clear the entire queue.");
            return;
        }
        new YourTubeDialog.Builder(host).setTitle(remote?"Clear TV queue?":"Clear queue?")
            .setMessage(keepPlaying?"Remove all videos except the one currently playing?":"Remove all videos from this queue?")
            .setNegativeButton("Cancel",null).setPositiveButton("Clear",(dialog,index)->{
                if(remote!=NearbyLink.casting() || !screen.boundOwner().equals(screen.sessionOwner())){
                    screen.notice("Playback changed. Please try again.");
                    return;
                }
                if(remote){
                    JSONObject state=NearbyLink.state();
                    if(session!=NearbyLink.castSession() || !NearbyLink.online()
                            || !NearbyQueue.sameQueue(receiver,revision,state) || !state.optBoolean("clearQueue")){
                        screen.notice("TV queue changed or disconnected. Please try again.");
                        return;
                    }
                    NearbyLink.command("clearQueue",null,revision);
                    return;
                }
                if(Playlist.instance().getCurrent()!=null && screen.localQueueActive()!=keepPlaying
                        || !Playlist.instance().clearQueue(revision,keepPlaying)){
                    screen.notice("Queue changed. Please try again.");
                    return;
                }
                refreshLocalQueue();
                PhoneNotice.queue(host,"Queue cleared");
            }).show();
    }

    void saveQueue(List<Video> snapshot,boolean createNew){
        if(GeneralData.instance(host).isChildModeEnabled() || !screen.boundOwner().equals(screen.sessionOwner()))return;
        Map<String,MediaItem> unique=new LinkedHashMap<>();
        for(Video v:snapshot)if(!TextUtils.isEmpty(v.videoId)){
            unique.remove(v.videoId);
            unique.put(v.videoId,com.liskovsoft.smartyoutubetv2.common.app.models.data.SimpleMediaItem.from(v));
        }
        if(unique.isEmpty())return;
        String scope=screen.boundOwner();
        if(createNew){
            PlaylistSave.createQueue(host,unique.values(),()->scope.equals(screen.sessionOwner()) && screen.isAttachedToWindow(),null);
            return;
        }
        com.liskovsoft.mediaserviceinterfaces.MediaItemService api=YouTubeServiceManager.instance().getMediaItemService();
        queueRequests.add(api.getPlaylistsInfoObserve(unique.keySet().iterator().next()).firstOrError()
            .subscribeOn(io.reactivex.schedulers.Schedulers.io()).observeOn(io.reactivex.android.schedulers.AndroidSchedulers.mainThread())
            .subscribe(lists->{
                if(!scope.equals(screen.sessionOwner()) || !screen.isAttachedToWindow())return;
                List<String> names=new ArrayList<>(),targets=new ArrayList<>();
                for(com.liskovsoft.mediaserviceinterfaces.data.PlaylistInfo item:lists){
                    if(TextUtils.isEmpty(item.getPlaylistId()) || TextUtils.isEmpty(item.getTitle()))continue;
                    targets.add(item.getPlaylistId());names.add(item.getTitle());
                }
                names.add("New private playlist");
                screen.chooseQueuePlaylist("Save "+unique.size()+" videos to playlist",names.toArray(new String[0]),targets.size(),index->{
                    if(!scope.equals(screen.sessionOwner()) || GeneralData.instance(host).isChildModeEnabled())return;
                    if(index==targets.size()){
                        PlaylistSave.createQueue(host,unique.values(),()->scope.equals(screen.sessionOwner()) && screen.isAttachedToWindow(),()->saveQueue(snapshot,false));
                        return;
                    }
                    String id=targets.get(index);
                    queueRequests.add(Observable.fromIterable(unique.values()).concatMapCompletable(item->{
                        if(!scope.equals(screen.sessionOwner()) || GeneralData.instance(host).isChildModeEnabled())return io.reactivex.Completable.error(new IllegalStateException());
                        return "WL".equals(id)?com.liskovsoft.smartyoutubetv2.common.misc.WatchLater.save(
                                api,item.getVideoId(),api.addToPlaylistObserve(id,item),
                                ()->scope.equals(screen.sessionOwner()) && screen.isAttachedToWindow() && !GeneralData.instance(host).isChildModeEnabled()).ignoreElement():
                                api.addToPlaylistObserve(id,item).ignoreElements();
                    }).subscribeOn(io.reactivex.schedulers.Schedulers.io())
                        .observeOn(io.reactivex.android.schedulers.AndroidSchedulers.mainThread())
                        .subscribe(()->{
                            if(!scope.equals(screen.sessionOwner()) || !screen.isAttachedToWindow())return;
                            screen.playlistUpdated(id);
                            PhoneNotice.show(host,"Saved to "+names.get(index));
                        },error->{
                            if(scope.equals(screen.sessionOwner()) && screen.isAttachedToWindow())screen.notice("Couldn’t finish saving. Check the playlist before retrying.");
                        }));
                });
            },error->screen.notice("Couldn’t load playlists. Check your sign-in.")));
    }
}
