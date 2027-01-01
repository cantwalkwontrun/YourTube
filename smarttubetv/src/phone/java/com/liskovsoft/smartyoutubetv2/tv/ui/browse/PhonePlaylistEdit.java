package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Activity;
import android.content.DialogInterface;
import android.text.InputFilter;
import android.widget.EditText;

import com.liskovsoft.mediaserviceinterfaces.MediaItemService;
import com.liskovsoft.mediaserviceinterfaces.data.MediaItem;
import com.liskovsoft.mediaserviceinterfaces.data.MediaItemMetadata;
import com.liskovsoft.mediaserviceinterfaces.data.PlaylistInfo;
import com.liskovsoft.mediaserviceinterfaces.oauth.Account;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.misc.MediaServiceManager;
import com.liskovsoft.smartyoutubetv2.common.prefs.AccountsData;
import com.liskovsoft.smartyoutubetv2.common.prefs.GeneralData;
import com.liskovsoft.smartyoutubetv2.common.utils.YourTubeDialog;
import com.liskovsoft.smartyoutubetv2.tv.ui.widgets.LoadingLogo;
import com.liskovsoft.youtubeapi.playlist.PlaylistService;
import com.liskovsoft.youtubeapi.service.YouTubeServiceManager;
import com.liskovsoft.youtubeapi.service.internal.MediaServicePrefs;
import java.util.List;

import io.reactivex.Completable;
import io.reactivex.Single;
import io.reactivex.android.schedulers.AndroidSchedulers;
import io.reactivex.disposables.Disposable;
import io.reactivex.schedulers.Schedulers;

/** Applies playlist edits to the active viewer and preserves the ordering of visible rows. */
final class PhonePlaylistEdit {
    interface TitleChanged { void accept(String name); }
    private final Activity host;
    private final Account owner;
    private final long generation;
    private final String id;
    private final TitleChanged refreshed;

    private PhonePlaylistEdit(Activity host,String id,TitleChanged refreshed){
        this.host=host;
        this.id=id;
        this.refreshed=refreshed;
        generation=MediaServicePrefs.INSTANCE.getGeneration();
        owner=MediaServiceManager.instance().getSelectedAccount();
    }

    // Use the opened playlist, never a row's playback context or a display-name match.
    static String removalId(PhonePages.Page page, Video video, Iterable<Video> rows){
        if(video==null || video.videoId==null || !video.videoId.matches("[A-Za-z0-9_-]{11}"))return null;
        String id=playlistId(page);
        if(!"WL".equals(id) && !"LL".equals(id) && !PlaylistSave.ordinaryPlaylist(id) && !PlaylistSave.localPlaylist(id))return null;
        for(Video row:rows)if(row==video)return id;
        return null;
    }

    static String playlistId(PhonePages.Page page){
        if(page==null || page.number!=6 || page.playlist==null)return null;
        String id=page.playlist.getPlaylistId();
        String browse=page.playlist.getChannelId();
        if(browse!=null && browse.startsWith("VL") && !browse.equals(id)){
            String fromBrowse=browse.substring(2);
            if(fromBrowse.startsWith("LL") && "LL".equals(id))return "LL";
            if(id!=null && !id.isEmpty() && !id.equals(fromBrowse))return null;
            id=fromBrowse;
            if(id.matches("LL[A-Za-z0-9_-]{22}"))return "LL";
        }
        return id;
    }

    // Liked videos is a rating view. Never send a playlist mutation or toggle
    // a stale row into a new like.
    static Completable removeLike(MediaItemService api,MediaItem video,PlaylistSave.Scope active){
        String id=video.getVideoId();
        return api.getMetadataObserve(id).firstOrError().flatMapCompletable(meta->{
            if(!active.valid() || !id.equals(meta.getVideoId()) ||
                    meta.getLikeStatus()!=MediaItemMetadata.LIKE_STATUS_LIKE)
                return Completable.error(new IllegalStateException("Like no longer available"));
            return api.removeLikeObserve(video).ignoreElements();
        });
    }

    static String removalTitle(PhonePages.Page page,String id){
        if("WL".equals(id))return "Watch later";
        if("LL".equals(id))return "Liked videos";
        String title=page.playlistTitle!=null?page.playlistTitle:page.playlist.getTitle();
        return title==null || title.trim().isEmpty()?"this playlist":title.trim();
    }

    static void moveToEnd(List<Video> rows,String videoId){
        Video saved=null;
        for(int i=rows.size()-1;i>=0;i--){
            if(videoId.equals(rows.get(i).videoId))saved=rows.remove(i);
        }
        if(saved!=null)rows.add(saved);
    }

    static boolean sameSession(Account owner,Account current,long expected,long actual,boolean child,boolean unlocked){
        if(!unlocked || child || expected!=actual || owner==null || current==null || owner.isEmpty() || current.isEmpty())return false;
        // Refreshing an avatar or email replaces the Account while preserving its profile and generation.
        return owner==current || owner.getProfileKey().equals(current.getProfileKey());
    }

    private boolean sameSession(){
        return sameSession(owner,MediaServiceManager.instance().getSelectedAccount(),generation,
                MediaServicePrefs.INSTANCE.getGeneration(),GeneralData.instance(host).isChildModeEnabled(),
                AccountsData.instance(host).isPasswordAccepted());
    }

    private boolean active(){
        return !host.isFinishing() && !host.isDestroyed() && sameSession();
    }

    static void rename(Activity host,MediaItem playlist,String videoId,TitleChanged refreshed){
        if(playlist==null || !PlaylistSave.ordinaryPlaylist(playlist.getPlaylistId()) || videoId==null ||
                !videoId.matches("[A-Za-z0-9_-]{11}"))return;
        PhonePlaylistEdit edit=new PhonePlaylistEdit(host,playlist.getPlaylistId(),refreshed);
        if(edit.active())edit.check(videoId);
    }

    private void check(String videoId){
        YourTubeDialog wait=new YourTubeDialog.Builder(host).setPlaylistSheet().setTitle("Checking playlist")
                .setView(new LoadingLogo(host)).setNegativeButton("Cancel",null).show();
        Disposable request=Single.fromCallable(()->{
            if(!sameSession())throw new IllegalStateException("Account changed");
            // The normal save picker merges cached and saved foreign playlists.
            // Require a fresh server entry containing the video we actually opened.
            return new PlaylistService().getPlaylistsInfo(videoId);
        }).subscribeOn(Schedulers.io()).observeOn(AndroidSchedulers.mainThread()).subscribe(rows->{
            if(!wait.isShowing())return;
            wait.dismiss();
            if(!active())return;
            PlaylistInfo match=PlaylistSave.writable(id,rows);
            if(match!=null && match.getTitle()!=null)prompt(match.getTitle());
            else PhoneNotice.show(host,"This playlist can’t be renamed here.");
        },error->{
            if(!wait.isShowing())return;
            wait.dismiss();
            if(active())PhoneNotice.show(host,"Couldn’t check playlist access.");
        });
        wait.setOnDismissListener(d->request.dispose());
    }

    private void prompt(String title){
        EditText input=new EditText(host);
        input.setSingleLine();
        input.setText(title);
        input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(150)});
        input.selectAll();
        YourTubeDialog dialog=new YourTubeDialog.Builder(host).setPlaylistSheet().setTitle("Rename playlist").setView(input)
                .setNegativeButton("Cancel",null).setPositiveButton("Rename",null).show();
        dialog.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener(button->{
            if(!active()){dialog.dismiss();return;}
            if(title.contentEquals(input.getText())){dialog.dismiss();return;}
            String name=input.getText().toString().trim();
            if(name.isEmpty()){input.setError("Enter a playlist name");return;}
            if(name.equals(title)){dialog.dismiss();return;}
            button.setEnabled(false);
            input.setEnabled(false);
            dialog.getButton(DialogInterface.BUTTON_NEGATIVE).setEnabled(false);
            dialog.setCancelable(false);
            Disposable request=Completable.fromAction(()->{
                if(!sameSession())throw new IllegalStateException("Account changed");
                YouTubeServiceManager.instance().getMediaItemService().renamePlaylist(id,name);
            }).timeout(30,java.util.concurrent.TimeUnit.SECONDS).subscribeOn(Schedulers.io()).observeOn(AndroidSchedulers.mainThread()).subscribe(()->{
                dialog.dismiss();
                if(active()){
                    PhoneNotice.show(host,"Playlist renamed");
                    refreshed.accept(name);
                }
            },error->{
                if(!active()){dialog.dismiss();return;}
                input.setEnabled(true);
                button.setEnabled(true);
                dialog.getButton(DialogInterface.BUTTON_NEGATIVE).setEnabled(true);
                dialog.setCancelable(true);
                input.setError("Couldn’t rename playlist. Check your connection and permissions.");
            });
            dialog.setOnDismissListener(d->request.dispose());
        });
    }
}
