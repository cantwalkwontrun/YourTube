package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.text.TextUtils;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import com.liskovsoft.mediaserviceinterfaces.data.MediaItem;
import com.liskovsoft.mediaserviceinterfaces.data.MediaItemMetadata;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Playlist;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.controllers.VideoStateController;
import com.liskovsoft.smartyoutubetv2.common.prefs.AccountsData;
import com.liskovsoft.smartyoutubetv2.common.prefs.GeneralData;
import com.liskovsoft.smartyoutubetv2.common.utils.YourTubeDialog;
import com.liskovsoft.smartyoutubetv2.tv.ui.browse.PhoneActionSheet.Choice;
import com.liskovsoft.smartyoutubetv2.tv.ui.playback.SponsorPanel;
import com.liskovsoft.youtubeapi.service.YouTubeServiceManager;
import io.reactivex.Observable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import static android.widget.LinearLayout.VERTICAL;
import static com.liskovsoft.smartyoutubetv2.tv.ui.browse.PhoneSettings.ACTIONS;
import static com.liskovsoft.smartyoutubetv2.tv.ui.browse.PhoneSettings.AGE_FILTER;
import static com.liskovsoft.smartyoutubetv2.tv.ui.browse.PhoneSettings.EXTRA;
import static com.liskovsoft.smartyoutubetv2.tv.ui.browse.PhoneUi.INK;

/** Video actions, feedback and playlist mutations. */
final class PhoneVideoActions {
    private final PhoneScreen rootScreen;

    PhoneVideoActions(PhoneScreen rootScreen){
        this.rootScreen=rootScreen;
    }

    void reportVideo(Video video){
                    new YourTubeDialog.Builder(rootScreen.host).setTitle("Report on YouTube")
                        .setMessage("Open the video in YouTube, then select More and Report to choose a reason.")
                        .setNegativeButton("Cancel",null).setPositiveButton("Open YouTube",(dialog,which)->{
                            android.content.Intent open=new android.content.Intent(android.content.Intent.ACTION_VIEW,
                                android.net.Uri.parse("https://www.youtube.com/watch?v="+android.net.Uri.encode(video.videoId)));
                            try{rootScreen.host.startActivity(open.setPackage("com.google.android.youtube"));}
                            catch(android.content.ActivityNotFoundException unavailable){
                                try{rootScreen.host.startActivity(open.setPackage(null));}
                                catch(android.content.ActivityNotFoundException missing){rootScreen.notice("YouTube is unavailable");}
                            }
                        }).show();
    }
    void markCardWatched(Video video){
        if(!rootScreen.owner.equals(rootScreen.sessionOwner()) || GeneralData.instance(rootScreen.host).isChildModeEnabled())return;
        long duration=video.getDurationMs();
        if(duration<=0){rootScreen.notice("Video duration unavailable");return;}
        com.liskovsoft.smartyoutubetv2.common.misc.MediaServiceManager.instance().updateHistory(video,duration);
        video.markFullyViewed();
        com.liskovsoft.smartyoutubetv2.common.app.models.playback.service.VideoStateService.instance(rootScreen.host).save(
                new com.liskovsoft.smartyoutubetv2.common.app.models.playback.service.VideoStateService.State(video,duration,duration));
        Playlist.instance().sync(video);
        if(rootScreen.page==0 && rootScreen.query.isEmpty())rootScreen.feedLoader.redraw();
        else if(rootScreen.visibleFeed.contains(video))rootScreen.feedWindow.renderWindow();
        rootScreen.notice("Marked as watched");
    }

    void blockHomeChannel(String id,String name){
        if(TextUtils.isEmpty(id) || !rootScreen.owner.equals(rootScreen.sessionOwner()) || GeneralData.instance(rootScreen.host).isChildModeEnabled())return;
        String label=TextUtils.isEmpty(name)?id:name;
        new YourTubeDialog.Builder(rootScreen.host).setTitle("Block "+label+"?")
            .setMessage("Hide this channel from Home only. You can undo this in Settings under Channel rules.")
            .setNegativeButton("Cancel",null).setPositiveButton("Block channel",(dialog,index)->{
                if(!rootScreen.isAttachedToWindow() || !rootScreen.owner.equals(rootScreen.sessionOwner()) || GeneralData.instance(rootScreen.host).isChildModeEnabled())return;
                rootScreen.options.read();
                try{
                    org.json.JSONObject rule=rootScreen.options.rules.optJSONObject(id);
                    if(rule==null)rule=new org.json.JSONObject();
                    if(rule.optInt("age")>0)rule.put("blockedAge",rule.optInt("age"));
                    rootScreen.options.rules.put(id,rule.put("enabled",true).put("name",label).put("age",-1));
                    if(rootScreen.options.save(rootScreen.host)){rootScreen.feedLoader.redraw();rootScreen.notice("Channel blocked on Home");}
                }catch(org.json.JSONException error){rootScreen.options.read();rootScreen.notice("Couldn’t save channel rule");}
            }).show();
    }

    private void feedback(Video video,boolean channel){
        if(video.mediaItem==null || !rootScreen.owner.equals(rootScreen.sessionOwner()))return;
        String scope=rootScreen.owner;
        PhonePages.Page origin=rootScreen.pages.current;
        MediaItem item=video.mediaItem;
        com.liskovsoft.mediaserviceinterfaces.MediaItemService api=YouTubeServiceManager.instance().getMediaItemService();
        String token=channel?item.getFeedbackToken2():item.getFeedbackToken();
        Observable<String> source=!TextUtils.isEmpty(token)?Observable.just(token):
            api.getFeedbackTokensObserve(item.getFeedbackEndpoint()).map(tokens->{
                if(tokens.size()!=2)throw new IllegalStateException();
                return tokens.get(channel?1:0);
            });
        rootScreen.accountSession.requests.add(source.firstOrError().flatMapCompletable(value->{
            if(TextUtils.isEmpty(value)||!scope.equals(rootScreen.sessionOwner()))return io.reactivex.Completable.error(new IllegalStateException());
            return api.markAsNotInterestedObserve(value).ignoreElements();
        }).subscribeOn(io.reactivex.schedulers.Schedulers.io()).observeOn(io.reactivex.android.schedulers.AndroidSchedulers.mainThread())
          .subscribe(()->completeFeedback(scope,origin,video,channel),
                  error->rootScreen.notice("Couldn’t send feedback. Try again later.")));
    }
    @androidx.annotation.VisibleForTesting
    void completeFeedback(String scope,PhonePages.Page origin,Video video,boolean channel){
        if(!scope.equals(rootScreen.sessionOwner()))return;
        if(origin!=null)removeFeedbackRows(origin.items,video,channel);
        if(origin!=rootScreen.pages.current || rootScreen.chatOpen)return;
        removeFeedbackRows(rootScreen.videos,video,channel);
        rootScreen.feedLoader.redraw();
        PhoneNotice.show(rootScreen.host,"Feedback sent");
    }
    private static void removeFeedbackRows(List<Video> rows,Video video,boolean channel){
        for(Iterator<Video> it=rows.iterator();it.hasNext();){
            Video entry=it.next();
            if(Objects.equals(video.videoId,entry.videoId) || channel && !TextUtils.isEmpty(video.channelId)
                    && video.channelId.equals(entry.channelId))it.remove();
        }
    }
    private void removePlaylistLike(PhonePages.Page source,Video video,PlaylistSave.Scope owner){
        if(!rootScreen.queueUi.pendingVotes.add(video.videoId))return;
        PlaylistSave.Scope active=()->owner.valid() && AccountsData.instance(rootScreen.host).isPasswordAccepted() &&
                !GeneralData.instance(rootScreen.host).isChildModeEnabled();
        MediaItem item=com.liskovsoft.smartyoutubetv2.common.app.models.data.SimpleMediaItem.from(video);
        rootScreen.accountSession.requests.add(PhonePlaylistEdit.removeLike(YouTubeServiceManager.instance().getMediaItemService(),item,active)
                .subscribeOn(io.reactivex.schedulers.Schedulers.io()).observeOn(io.reactivex.android.schedulers.AndroidSchedulers.mainThread())
                .doFinally(()->rootScreen.queueUi.pendingVotes.remove(video.videoId))
                .subscribe(()->{
                    if(!active.valid())return;
                    rootScreen.queueUi.showQueueRating(video.videoId,MediaItemMetadata.LIKE_STATUS_INDIFFERENT);
                    playlistRowRemoved(source,"LL",video);
                    PhoneNotice.show(rootScreen.host,"Removed from Liked videos");
                },error->{if(active.valid())rootScreen.notice("Couldn’t remove this like. Refresh Liked videos and try again.");}));
    }
    @androidx.annotation.VisibleForTesting
    void playlistRowRemoved(PhonePages.Page source,String id,Video video){
        removeFeedbackRows(source.items,video,false);
        if(rootScreen.chatOpen || rootScreen.page!=6 || !id.equals(PhonePlaylistEdit.playlistId(rootScreen.pages.current)))return;
        if(source!=rootScreen.pages.current)removeFeedbackRows(rootScreen.pages.current.items,video,false);
        if(!rootScreen.ids.remove(video.videoId))return;
        if(rootScreen.restore==null && rootScreen.scroll.getScrollY()>0)rootScreen.restore=rootScreen.navigationUi.capturePosition();
        removeFeedbackRows(rootScreen.videos,video,false);
        rootScreen.feedWindow.renderWindow();
        if(rootScreen.videos.isEmpty() && rootScreen.pages.current.feed.cursors.isEmpty()){
            rootScreen.feed.removeAllViews();
            rootScreen.feed.addView(rootScreen.label("No videos in this playlist",15,INK));
        }
    }
    void more(Video v){more(v,"",v==rootScreen.queueUi.playingRow);}
    void more(Video v,String path,boolean nowPlaying) {
        PhoneCasting.CastPage origin=rootScreen.castPage!=null && rootScreen.castPage.owns(v)?rootScreen.castPage:null;
        boolean remote=NearbyLink.casting();
        Object castSession=NearbyLink.castSession();
        Playlist list=Playlist.instance();
        boolean edit=rootScreen.queueUi.queueItems.containsKey(v);
        if((edit || v==rootScreen.queueUi.playingRow) && remote!=rootScreen.queueUi.renderedRemote()){
            rootScreen.queueUi.queue();rootScreen.notice("Casting changed. Please try again.");return;
        }
        List<String> actions=new ArrayList<>();
        long revision=edit && rootScreen.queueUi.renderedQueue!=null?rootScreen.queueUi.renderedQueue.revision:list.orderRevision();
        int count=rootScreen.queueUi.editableRows;
        int index=edit?rootScreen.queueUi.queueItems.get(v):-1;
        Map<String,Integer> moves=new LinkedHashMap<>();
        if(edit && path.isEmpty() && index>=0){
            if(!nowPlaying){
                moves.put("Remove from queue",0);
                actions.add("Remove from queue");
            }
            if(index>0)moves.put("Move up",-1);
            if(index<count-1)moves.put("Move down",1);
            if(index>1)moves.put("Move to top",-index);
            if(index<count-2)moves.put("Move to bottom",count-index-1);
        }
        String historyOwner=rootScreen.owner;
        PhonePages.Page historyOrigin=rootScreen.pages.current;
        boolean adult=!GeneralData.instance(rootScreen.host).isChildModeEnabled();
        boolean feedRow=path.isEmpty() && !edit && !nowPlaying && adult;
        String playlistId=feedRow && rootScreen.page==6 && origin==null && !rootScreen.chatOpen && AccountsData.instance(rootScreen.host).isPasswordAccepted()?
                PhonePlaylistEdit.removalId(historyOrigin,v,rootScreen.videos):null;
        String playlistTitle=playlistId!=null?PhonePlaylistEdit.removalTitle(historyOrigin,playlistId):null;
        com.liskovsoft.smartyoutubetv2.common.misc.MediaServiceManager.Selection selection=playlistId==null?null:
                com.liskovsoft.smartyoutubetv2.common.misc.MediaServiceManager.instance().selection();
        if(feedRow){
            if(origin==null && PhoneHistoryRemoval.available(historyOrigin,v,rootScreen.videos))
                actions.add("Remove from watch history");
            if(!remote && !v.playDownload && !TextUtils.isEmpty(v.videoId) && !v.isLive && !v.isUpcoming){
                if(rootScreen.options.progress(v)>0)actions.add("Play from start");
                actions.add("Play incognito");
            }
        }
        if(path.isEmpty() && adult && !"WL".equals(playlistId))actions.add(PlaylistSave.WATCH_LATER);
        Map<String,String> submenus=new HashMap<>();
        for(String name:rootScreen.preferences.order()) {
            if(rootScreen.flag("hide."+name) || (edit || nowPlaying) && (name.equals(ACTIONS[0]) || name.equals(ACTIONS[1])))continue;
            if(name.equals(ACTIONS[2]) && !rootScreen.watchPage.canFilterUploads(v))continue;
            if(TextUtils.isEmpty(v.channelId) && name.equals(ACTIONS[4]))continue;
            if(name.equals("Download") && (v.isLive || v.isUpcoming ||
                    nowPlaying && rootScreen.castPage!=null && rootScreen.castPage.waitingForMetadata(v)))continue;
            if(name.equals("Save to playlist") && !adult)continue;
            if(name.equals(ACTIONS[7]) && v.deArrowTitle==null && v.altCardImageUrl==null)continue;
            String group=rootScreen.preferences.groupFor(name);
            if(!group.isEmpty())group+="/";
            if(!group.startsWith(path))continue;
            if(!group.equals(path)){
                String part=group.substring(path.length()).split("/")[0], label=part+"  ›";
                if(!submenus.containsKey(label)){actions.add(label);submenus.put(label,path+part+"/");}
            }else actions.add(PhoneSettings.actionLabel(name));
        }
        if(path.isEmpty() && adult){
            if(!TextUtils.isEmpty(v.videoId) && !v.isLive && !v.isUpcoming && v.getDurationMs()>0)actions.add("Mark as watched");
            if(origin==null && !edit && !nowPlaying && rootScreen.page==0 && rootScreen.query.isEmpty() && v.mediaItem!=null){
                if(v.mediaItem.getFeedbackEndpoint()!=null || !TextUtils.isEmpty(v.mediaItem.getFeedbackToken()))actions.add("Not interested");
                if(v.mediaItem.getFeedbackEndpoint()!=null || !TextUtils.isEmpty(v.mediaItem.getFeedbackToken2()))actions.add("Don't recommend channel");
            }
            String label=EXTRA+"  ›";
            actions.remove(label);
            actions.add(label);
            submenus.put(label,EXTRA+"/");
        }else if(path.equals(EXTRA+"/") && adult){
            if(!TextUtils.isEmpty(v.channelId))actions.add("Block channel");
            actions.add("Report");
        }
        for(String action:moves.keySet())if(!actions.contains(action))actions.add(action);
        if(!path.isEmpty())actions.add("Back");
        if(actions.isEmpty()){rootScreen.preferences.customise();return;}
        if(actions.remove(PlaylistSave.WATCH_LATER)){
            int save=actions.indexOf("Save to playlist");
            actions.add(save<0?0:save,PlaylistSave.WATCH_LATER);
        }
        if(playlistId!=null)actions.add(0,"Remove from "+playlistTitle);
        Runnable parent=path.isEmpty()?null:()->{
            if(!historyOwner.equals(rootScreen.sessionOwner()) || castSession!=NearbyLink.castSession()
                    || origin!=null && !origin.currentAction(v))return;
            more(v,path.substring(0,path.lastIndexOf('/',path.length()-2)+1),nowPlaying);
        };
        rootScreen.menus.menu(null,actions.toArray(new String[0]),-1,origin,0,parent,i->{
            if(!historyOwner.equals(rootScreen.sessionOwner()))return;
            if(castSession!=NearbyLink.castSession()){rootScreen.notice("Casting changed. Please try again.");return;}
            if(origin!=null && !origin.currentAction(v)){rootScreen.notice("The TV video changed.");return;}
            if(playlistId!=null && i==0){
                if(historyOrigin!=rootScreen.pages.current || !selection.current() ||
                        !playlistId.equals(PhonePlaylistEdit.removalId(historyOrigin,v,rootScreen.videos)))return;
                if("LL".equals(playlistId))removePlaylistLike(historyOrigin,v,selection::current);
                else PlaylistSave.remove(rootScreen.host,v,playlistId,playlistTitle,selection::current,
                        ()->playlistRowRemoved(historyOrigin,playlistId,v));
                return;
            }
            if(submenus.containsKey(actions.get(i))){more(v,submenus.get(actions.get(i)),nowPlaying);return;}
            Integer delta=moves.get(actions.get(i));
            if(delta!=null){
                rootScreen.queueActions.move(v,rootScreen.queueUi.queueItems.get(v),delta,remote,revision);
                return;
            }
            if(parent!=null && actions.get(i).equals("Back")){parent.run();return;}
            switch(actions.get(i)){
                case "Remove from watch history":
                    if(!PhoneHistoryRemoval.available(historyOrigin,v,rootScreen.videos))return;
                    rootScreen.accountSession.requests.add(PhoneHistoryRemoval.remove(rootScreen.host,rootScreen.pages,historyOrigin,v,historyOwner,rootScreen::sessionOwner,()->{
                        rootScreen.historyUi.removed(v.videoId);
                        if(rootScreen.searchUi.historyPage() && !rootScreen.chatOpen && rootScreen.ids.contains(v.videoId)){
                            if(rootScreen.loading!=null)rootScreen.loading.dispose();
                            removeFeedbackRows(rootScreen.videos,v,false);
                            rootScreen.ids.remove(v.videoId);
                            rootScreen.historyUi.renderHistory();
                            rootScreen.historyUi.historyFooter(rootScreen.pages.current);
                        }
                        rootScreen.notice("Removed from watch history");
                    },()->rootScreen.notice("Couldn’t remove from watch history")));
                    break;
                case "Play from start":
                case "Play incognito":
                    if(NearbyLink.casting() || !historyOwner.equals(rootScreen.sessionOwner()) || GeneralData.instance(rootScreen.host).isChildModeEnabled())return;
                    if("Play from start".equals(actions.get(i)))VideoStateController.openFromStart(rootScreen.presenter,v);
                    else{
                        v.incognito=true;
                        rootScreen.presenter.openVideo(v);
                    }
                    break;
                case "Mark as watched":markCardWatched(v);break;
                case "Block channel":blockHomeChannel(v.channelId,v.getAuthor());break;
                case "Not interested":feedback(v,false);break;
                case "Don't recommend channel":feedback(v,true);break;
                case "Report":reportVideo(v);break;
                case PlaylistSave.WATCH_LATER:PlaylistSave.watchLater(rootScreen.host,v);break;
                case "Save to playlist":savePlaylist(v,false);break;
                case "Download":if(v.playDownload)rootScreen.downloadPageUi.downloadOptions(v);else rootScreen.downloadPageUi.requestDownload(v);break;
                case AGE_FILTER:rootScreen.watchPage.filterUploads(v,historyOwner,origin);break;
                case "SponsorBlock channel profile":SponsorPanel.forChannel(rootScreen.host,v);break;
                case "Share":shareVideo(v);break;
                case "Go to channel":
                    if(origin!=null)origin.dismiss();
                    rootScreen.watchPage.showChannel(v);
                    break;
                case "Compare DeArrow":
                    LinearLayout comparison=rootScreen.row();comparison.setOrientation(VERTICAL);
                    for(int j=0;j<2;j++){
                        FrameLayout preview=new FrameLayout(rootScreen.host);
                        ImageView img=new ImageView(rootScreen.host);preview.addView(img,-1,-1);
                        SponsorBadge.bind(img,v.videoId,v.channelId);
                        rootScreen.videoCards.thumbnail(img,j==0?v.cardImageUrl:v.getCardImageUrl());
                        comparison.addView(preview,-1,rootScreen.dp(112));comparison.addView(rootScreen.label(j==0?v.title:v.getTitle(),14,-1));
                    }
                    new YourTubeDialog.Builder(rootScreen.host).setTitle("Original and DeArrow").setView(comparison).setNegativeButton("Close",null).show();break;
                case "Play next":case "Add to queue":
                    if(remote!=NearbyLink.casting()){rootScreen.notice("Casting changed. Please try again.");return;}
                    rootScreen.queueActions.schedule(v,actions.get(i).equals("Play next"));break;
            }
        });
    }
    // Keep the queue's title (including user display overrides) unless a later
    // response supplies a missing title or expands a fragment of the same one.
    void chooseQueuePlaylist(String title,String[] names,int count,Choice callback){
        rootScreen.menus.menu(title,names,-1,null,count,callback);
    }
    void playlistUpdated(String id){
        if(!rootScreen.chatOpen && id.equals(PhonePlaylistEdit.playlistId(rootScreen.pages.current)))rootScreen.feedLoader.retryFeed();
    }
    void savePlaylist(Video video,boolean quick){
        PhonePages.Page source=rootScreen.pages.current;
        String opened=PhonePlaylistEdit.playlistId(source);
        PlaylistSave.open(rootScreen.host,video,quick,opened==null?null:(id,added)->{
            if(!opened.equals(id) || !rootScreen.owner.equals(rootScreen.sessionOwner()))return;
            if(!added){playlistRowRemoved(source,id,video);return;}
            if(source!=rootScreen.pages.current || rootScreen.page!=6 || rootScreen.chatOpen || !rootScreen.isAttachedToWindow()){
                source.items.clear();
                return;
            }
            // A loaded page boundary isn't necessarily the end of the playlist.
            if(!source.feed.cursors.isEmpty() || !rootScreen.ids.contains(video.videoId)){
                rootScreen.feedLoader.retryFeed();
                return;
            }
            if(rootScreen.scroll.getScrollY()>0)rootScreen.restore=new PhonePages.Position(rootScreen.scroll.getScrollY(),null,0);
            PhonePlaylistEdit.moveToEnd(rootScreen.videos,video.videoId);
            PhonePlaylistEdit.moveToEnd(source.items,video.videoId);
            rootScreen.feedWindow.renderWindow();
        });
    }
    void shareVideo(Video video){
        if(TextUtils.isEmpty(video.videoId))return;
        shareLink("Share video","https://youtu.be/"+video.videoId);
    }
    void shareLink(String title,String url){
        try{
            rootScreen.host.startActivity(android.content.Intent.createChooser(new android.content.Intent(android.content.Intent.ACTION_SEND)
                    .setType("text/plain").putExtra(android.content.Intent.EXTRA_TEXT,url),title));
        }catch(android.content.ActivityNotFoundException unavailable){rootScreen.notice("Sharing is unavailable");}
    }
}
