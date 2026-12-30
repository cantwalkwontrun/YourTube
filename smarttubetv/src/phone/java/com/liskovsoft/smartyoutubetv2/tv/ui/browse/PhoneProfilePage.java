package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Dialog;
import android.graphics.Typeface;
import android.os.SystemClock;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.LinearLayout.LayoutParams;
import android.widget.TextView;
import com.bumptech.glide.Glide;
import com.liskovsoft.mediaserviceinterfaces.data.MediaItem;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.controllers.CastJournal;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.controllers.PlayerUIController;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.manager.PlayerConstants;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.service.DownloadStore;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.settings.AccountSettingsPresenter;
import com.liskovsoft.smartyoutubetv2.common.app.views.PlaybackView;
import com.liskovsoft.smartyoutubetv2.common.prefs.AccountsData;
import com.liskovsoft.smartyoutubetv2.common.prefs.GeneralData;
import com.liskovsoft.smartyoutubetv2.common.utils.YourTubeDialog;
import com.liskovsoft.smartyoutubetv2.tv.R;
import com.liskovsoft.youtubeapi.service.YouTubeServiceManager;
import java.util.List;
import java.util.Locale;

import static android.view.View.VISIBLE;
import static android.widget.LinearLayout.VERTICAL;
import static com.liskovsoft.smartyoutubetv2.tv.ui.browse.PhoneUi.INK;

/** Profile sections, playlist navigation and watch time reminders. */
final class PhoneProfilePage {
    private final PhoneScreen rootScreen;
    Dialog watchDialog;

    PhoneProfilePage(PhoneScreen rootScreen){
        this.rootScreen=rootScreen;
    }

    WatchTime watchTime;
    private PlaybackView reminderPlayer;
    private Video reminderVideo;
    private long reminderRevision;
    void playlistNavigation(MediaItem chosenPlaylist){
        rootScreen.channelPanel.setVisibility(VISIBLE);
        rootScreen.channelPanel.setPadding(rootScreen.dp(10),rootScreen.dp(6),rootScreen.dp(10),rootScreen.dp(6));
        if(chosenPlaylist!=null){
            rootScreen.action(rootScreen.channelPanel,R.drawable.yt_action_back,"Back to playlists",()->{
                if(rootScreen.pages.hasParent())rootScreen.navigationUi.backToPage(2);else rootScreen.navigationUi.show(PhonePages.PLAYLIST_RESULTS,"");
            });
            PhonePages.Page source=rootScreen.pages.current;
            TextView title=rootScreen.label(source!=null && source.playlistTitle!=null?source.playlistTitle:chosenPlaylist.getTitle(),18,-1);
            title.setTypeface(Typeface.DEFAULT_BOLD);
            rootScreen.channelPanel.addView(title,new LayoutParams(0,-2,1));
            if(PlaylistSave.ordinaryPlaylist(chosenPlaylist.getPlaylistId()) &&
                    !GeneralData.instance(rootScreen.host).isChildModeEnabled() &&
                    YouTubeServiceManager.instance().getSignInService().isSigned()){
                rootScreen.action(rootScreen.channelPanel,R.drawable.yt_action_edit,"Rename playlist",()->{
                    if(source!=rootScreen.pages.current || source==null || !rootScreen.owner.equals(rootScreen.sessionOwner()))return;
                    for(Video video:rootScreen.videos){
                        if(TextUtils.isEmpty(video.videoId) || !video.videoId.matches("[A-Za-z0-9_-]{11}"))continue;
                        PhonePlaylistEdit.rename(rootScreen.host,chosenPlaylist,video.videoId,name->{
                            source.playlistTitle=name;
                            if(source==rootScreen.pages.current)title.setText(name);
                        });
                        return;
                    }
                    rootScreen.notice("Open a playlist with videos to rename it.");
                });
            }
        }
    }

    void profileIcon(ImageView icon){
        com.liskovsoft.mediaserviceinterfaces.oauth.Account account=
            com.liskovsoft.smartyoutubetv2.common.misc.MediaServiceManager.instance().getSelectedAccount();
        icon.setImageResource(R.drawable.phone_profile);
        if(account!=null && !TextUtils.isEmpty(account.getAvatarImageUrl()))
            Glide.with(rootScreen.host).load(account.getAvatarImageUrl()).circleCrop()
                .placeholder(R.drawable.phone_profile).error(R.drawable.phone_profile).into(icon);
    }
    private void openProfileSection(int target){
        if(rootScreen.page!=PhoneTabs.PROFILE || !rootScreen.owner.equals(rootScreen.sessionOwner()))return;
        rootScreen.navigationUi.rememberPage();
        rootScreen.navigationUi.display(rootScreen.pages.fromProfile(target));
    }
    void profilePage(PhonePages.Page destination){
        rootScreen.first=false;
        rootScreen.feed.setGravity(Gravity.TOP);
        com.liskovsoft.mediaserviceinterfaces.oauth.Account account=
            com.liskovsoft.smartyoutubetv2.common.misc.MediaServiceManager.instance().getSelectedAccount();
        LinearLayout head=rootScreen.row();
        head.setPadding(rootScreen.dp(14),rootScreen.dp(16),rootScreen.dp(12),rootScreen.dp(14));
        ImageView photo=new ImageView(rootScreen.host);profileIcon(photo);
        head.addView(photo,rootScreen.dp(70),rootScreen.dp(70));
        TextView name=rootScreen.label(account==null?"YourTube":account.getName(),24,-1);
        name.setTypeface(Typeface.DEFAULT_BOLD);
        LinearLayout identity=rootScreen.watchPage.transparentRow();
        identity.setOrientation(VERTICAL);
        identity.addView(name,-1,-2);
        head.addView(identity,new LayoutParams(0,-2,1));
        rootScreen.feed.addView(head);
        if(account==null)rootScreen.historyUi.accountAction();
        else if(!GeneralData.instance(rootScreen.host).isChildModeEnabled()){
            TextView change=rootScreen.watchUi.chip("Switch account",R.drawable.phone_person,
                    ()->com.liskovsoft.smartyoutubetv2.common.app.presenters.dialogs.AccountSelectionPresenter.instance(rootScreen.host).show(true));
            change.setSingleLine(false);
            change.setMaxLines(2);
            LayoutParams lp=new LayoutParams(-2,-2);
            lp.setMarginStart(rootScreen.dp(10));
            identity.addView(change,lp);
        }
        if(account!=null){
            com.liskovsoft.mediaserviceinterfaces.ContentService api=YouTubeServiceManager.instance().getContentService();
            LinearLayout recent=profileSection("History",3);
            LinearLayout lists=profileSection("Playlists",2);
            rootScreen.loading=api.getHistoryObserve().firstElement().subscribeOn(io.reactivex.schedulers.Schedulers.io())
                .observeOn(io.reactivex.android.schedulers.AndroidSchedulers.mainThread())
                .subscribe(group->profileCards(destination,recent,group.getMediaItems(),false),e->PhoneLibrary.hideProfileCards(recent),()->PhoneLibrary.hideProfileCards(recent));
            rootScreen.playlists=api.getPlaylistsObserve().firstElement().subscribeOn(io.reactivex.schedulers.Schedulers.io())
                .observeOn(io.reactivex.android.schedulers.AndroidSchedulers.mainThread())
                .subscribe(group->profileCards(destination,lists,group.getMediaItems(),true),e->PhoneLibrary.hideProfileCards(lists),()->PhoneLibrary.hideProfileCards(lists));
        }
        if(!GeneralData.instance(rootScreen.host).isChildModeEnabled())
            rootScreen.button(rootScreen.feed,"Account settings",()->AccountSettingsPresenter.instance(rootScreen.host).show());
        rootScreen.button(rootScreen.feed,"Downloads",()->openProfileSection(PhoneTabs.DOWNLOADS));
        rootScreen.button(rootScreen.feed,"Subscriptions",()->openProfileSection(1));
        rootScreen.button(rootScreen.feed,"Shorts",()->openProfileSection(PhoneTabs.SHORTS));
        rootScreen.button(rootScreen.feed,"Time watched",this::openWatchTime);
    }
    void closeWatchTime(){
        clearReminder();
        if(watchDialog!=null)watchDialog.dismiss();
        watchDialog=null;
        if(watchTime!=null)watchTime.stop();
        watchTime=null;
    }
    private WatchTime watchTime(){
        if(watchTime==null)watchTime=WatchTime.forAccount(rootScreen.host,DownloadStore.owner());
        return watchTime;
    }
    @androidx.annotation.VisibleForTesting
    void openWatchTime(){
        if(!rootScreen.owner.equals(rootScreen.sessionOwner()) || rootScreen.accountSession.checkLock() || rootScreen.host.isFinishing() || rootScreen.host.isDestroyed())return;
        int mode=rootScreen.options.player.getPlaybackMode();
        boolean autoplay=mode==PlayerConstants.PLAYBACK_MODE_ALL;
        PlayerUIController ui=rootScreen.presenter.getController(PlayerUIController.class);
        WatchTimeSheet.Toggle toggle=enable->{
            if(!rootScreen.owner.equals(rootScreen.sessionOwner()) || ui==null || !ui.canToggleAutoplay())return false;
            if(rootScreen.presenter.getPlayer()==null){
                rootScreen.options.player.setPlaybackMode(enable?PlayerConstants.PLAYBACK_MODE_ALL:PlayerConstants.PLAYBACK_MODE_PAUSE);
            }else if(!ui.setAutoplay(enable))return false;
            rootScreen.controlsState.invalidate();
            return true;
        };
        boolean allowed=ui!=null && ui.canToggleAutoplay();
        clearReminder();
        watchDialog=new WatchTimeSheet(rootScreen.host,watchTime(),autoplay,allowed?toggle:null);
        watchDialog.show();
    }
    private void clearReminder(){
        if(reminderPlayer==null)return;
        reminderPlayer=null;
        reminderVideo=null;
        if(watchDialog!=null)watchDialog.dismiss();
        watchDialog=null;
    }
    private boolean ownsReminder(PlaybackView player){
        return player!=null && reminderPlayer==player && player.isEngineInitialized()
                && player.getVideo()==reminderVideo && !player.getPlayWhenReady()
                && player.transportRevision()==reminderRevision && !NearbyLink.casting();
    }
    void watchTick(PlaybackView player){
        if(reminderPlayer!=null && (!ownsReminder(player) || !watchDialog.isShowing()))clearReminder();
        Video video=player!=null && player.isEngineInitialized()?player.getVideo():null;
        if(video==null || video.isRemote || video.incognito || !player.isPlaying() || player.isBuffering()
                || NearbyLink.casting() || rootScreen.lockPanel!=null || CastJournal.isPrivatePlayback() || PhonePlaybackLifecycle.locked(rootScreen.host)
                || rootScreen.getWindowVisibility()!=VISIBLE || rootScreen.playback==null && rootScreen.flag("hideMini") && !rootScreen.inPip
                || GeneralData.instance(rootScreen.host).getHistoryState()==GeneralData.HISTORY_DISABLED
                || !rootScreen.owner.equals(rootScreen.sessionOwner()) || !AccountsData.instance(rootScreen.host).isPasswordAccepted()){
            if(watchTime!=null)watchTime.stop();
            return;
        }
        long now=System.currentTimeMillis();
        watchTime().sample(SystemClock.elapsedRealtime(),now);
        if(rootScreen.inPip || !rootScreen.hasWindowFocus() || rootScreen.host.isFinishing() || rootScreen.host.isDestroyed()
                || watchDialog!=null && watchDialog.isShowing())return;
        String reminder=watchTime.reminder(now);
        if(reminder==null)return;
        if(rootScreen.presenter.getVideo()==video)rootScreen.presenter.onPauseClicked();
        player.setPlayWhenReady(false);
        reminderPlayer=player;
        reminderVideo=video;
        reminderRevision=player.transportRevision();
        watchDialog=new YourTubeDialog.Builder(rootScreen.host).setTitle(reminder)
            .setMessage("Playback paused. You can change reminders in Profile under Time watched.")
            .setNegativeButton("Keep paused",null)
            .setPositiveButton("Continue",(d,i)->{
                if(!rootScreen.isAttachedToWindow() || !rootScreen.owner.equals(rootScreen.sessionOwner()) || rootScreen.lockPanel!=null || NearbyLink.casting()
                        || watchDialog!=d || rootScreen.presenter.getPlayer()!=player || !ownsReminder(player) || PhonePlaybackLifecycle.locked(rootScreen.host))return;
                if(rootScreen.presenter.getVideo()==video)rootScreen.presenter.onPlayClicked();
                player.setPlayWhenReady(true);
            }).show();
    }
    PhoneLibrary library;
    @androidx.annotation.VisibleForTesting
    void playlistRow(MediaItem item){
        rootScreen.feed.addView(library.playlistRow(item,()->rootScreen.navigationUi.show(6,"",null,item)),-1,-2);
    }
    @androidx.annotation.VisibleForTesting
    LinearLayout profileSection(String title,int target){
        PhonePages.Page source=rootScreen.pages.current;
        return library.section(rootScreen.feed,title,target,source,()->source==rootScreen.pages.current,()->openProfileSection(target));
    }
    @androidx.annotation.VisibleForTesting
    void profileCards(PhonePages.Page dest,LinearLayout rail,List<MediaItem> items,boolean lists){
        PhoneLibrary.Current current=()->dest==rootScreen.pages.current && rootScreen.owner.equals(rootScreen.sessionOwner());
        if(!current.valid())return;
        library.populate(dest,rail,items,lists,rootScreen.showProgress,current,(item,video)->{
            if(lists)rootScreen.navigationUi.show(6,"",null,item);
            else if(NearbyLink.casting())NearbyLink.queueVideo("open",video);
            else rootScreen.presenter.openVideo(video);
        },rootScreen.videoActions::more);
    }
    void playlistSearch(String text){
        if(rootScreen.playlists!=null)rootScreen.playlists.dispose();
        View wait=rootScreen.feedLoader.listLoader();
        rootScreen.feed.addView(wait,0,new LayoutParams(-1,rootScreen.dp(48)));
        String term=text.trim().toLowerCase(Locale.ROOT);
        com.liskovsoft.mediaserviceinterfaces.ContentService api=YouTubeServiceManager.instance().getContentService();
        PhonePages.Page destination=rootScreen.pages.current;
        rootScreen.playlists=PhoneFeed.playlistResults(api,api.getPlaylistsObserve(),term)
            .subscribeOn(io.reactivex.schedulers.Schedulers.io())
            .observeOn(io.reactivex.android.schedulers.AndroidSchedulers.mainThread())
            .doFinally(()->rootScreen.feed.removeView(wait))
            .subscribe(items->{
                if(destination!=rootScreen.pages.current || !rootScreen.owner.equals(rootScreen.sessionOwner()))return;
                for(MediaItem item:items)playlistRow(item);
                if(items.isEmpty())rootScreen.feed.addView(rootScreen.label("No matching playlists",15,INK));
                rootScreen.first=false;
                rootScreen.feed.requestLayout();
            },error->{
                if(destination!=rootScreen.pages.current || !rootScreen.owner.equals(rootScreen.sessionOwner()))return;
                rootScreen.button(rootScreen.feed,"Retry loading playlists",()->{
                    if(destination==rootScreen.pages.current && rootScreen.owner.equals(rootScreen.sessionOwner()))rootScreen.navigationUi.display(destination,true);
                });
            });
    }
}
