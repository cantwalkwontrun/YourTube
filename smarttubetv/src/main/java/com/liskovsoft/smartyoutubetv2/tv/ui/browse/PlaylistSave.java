package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import static com.liskovsoft.smartyoutubetv2.common.prefs.YourTubeAppearance.PRESS_OVERLAY;

import android.app.Activity;
import android.content.DialogInterface;
import android.graphics.Color;
import android.text.TextUtils;
import android.widget.*;
import com.liskovsoft.mediaserviceinterfaces.MediaItemService;
import com.liskovsoft.mediaserviceinterfaces.data.PlaylistInfo;
import com.liskovsoft.mediaserviceinterfaces.data.MediaItem;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.SimpleMediaItem;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.misc.MediaServiceManager;
import com.liskovsoft.smartyoutubetv2.common.misc.WatchLater;
import com.liskovsoft.smartyoutubetv2.common.prefs.AppPrefs;
import com.liskovsoft.smartyoutubetv2.common.prefs.AccountsData;
import com.liskovsoft.smartyoutubetv2.common.prefs.GeneralData;
import com.liskovsoft.smartyoutubetv2.common.utils.YourTubeDialog;
import com.liskovsoft.smartyoutubetv2.tv.ui.widgets.LoadingLogo;
import com.liskovsoft.youtubeapi.playlist.PlaylistService;
import com.liskovsoft.youtubeapi.playlistgroups.PlaylistGroupServiceImpl;
import com.liskovsoft.youtubeapi.service.YouTubeServiceManager;
import com.liskovsoft.youtubeapi.service.internal.MediaServicePrefs;
import java.util.*;
import io.reactivex.Observable;
import io.reactivex.android.schedulers.AndroidSchedulers;
import io.reactivex.disposables.Disposable;
import io.reactivex.schedulers.Schedulers;

/** Saves to the signed-in account independently of the local or cast playback queue. */
final class PlaylistSave {
    static final String WATCH_LATER="Save to Watch later";
    private final Activity host;
    // Edits may outlive the sheet. Scope subscriptions to the host view.
    private final io.reactivex.disposables.SerialDisposable edit=new io.reactivex.disposables.SerialDisposable();
    private final android.view.View.OnAttachStateChangeListener detach=new android.view.View.OnAttachStateChangeListener(){
        public void onViewAttachedToWindow(android.view.View v){}
        public void onViewDetachedFromWindow(android.view.View v){
            v.removeOnAttachStateChangeListener(this);
            edit.dispose();
        }
    };
    private void track(Disposable request){
        edit.set(request);
        android.view.View decor=host.getWindow().getDecorView();
        if(!decor.isAttachedToWindow()){edit.dispose();return;}
        if(!request.isDisposed())decor.addOnAttachStateChangeListener(detach);
    }
    private void finished(){
        host.getWindow().getDecorView().removeOnAttachStateChangeListener(detach);
    }
    private YourTubeDialog pendingPicker;
    private final MediaItem firstVideo;
    private final String videoId;
    private final AppPrefs prefs;
    private final MediaItemService api=YouTubeServiceManager.instance().getMediaItemService();
    private final long generation=MediaServicePrefs.INSTANCE.getGeneration();
    private final String owner=account();
    private final String key="lastSavedPlaylist."+owner;

    // UI requests and their completion handlers run on the main thread.
    private static long nextSave;
    private static final PlaylistChecks checks=new PlaylistChecks();

    private void confirmed(String id,boolean added,long order){
        if(active())checks.confirmed(owner,generation,videoId,id,added,order,android.os.SystemClock.elapsedRealtime());
    }
    private static final Map<String,Long> lastSuccessfulSave=new HashMap<>();
    static boolean rememberSave(String key,long order){
        Long last=lastSuccessfulSave.get(key);
        if(last!=null && order<last)return false;
        lastSuccessfulSave.put(key,order);
        return true;
    }

    static void open(Activity host,Video video,boolean quick){
        open(host,video,quick,null);
    }

    interface OnEdit { void changed(String playlistId,boolean added); }
    private OnEdit onEdit;

    static void open(Activity host,Video video,boolean quick,OnEdit onEdit){
        if(video==null || TextUtils.isEmpty(video.videoId) || GeneralData.instance(host).isChildModeEnabled())return;
        PlaylistSave save=new PlaylistSave(host,SimpleMediaItem.from(video));
        save.onEdit=onEdit;
        save.load(quick);
    }

    private PlaylistSave(Activity host,MediaItem firstVideo){
        this.host=host;
        this.firstVideo=firstVideo;
        this.videoId=firstVideo.getVideoId();
        prefs=AppPrefs.instance(host);
    }
    private static String account(){
        return AppPrefs.accountKey(MediaServiceManager.instance().getSelectedAccount());
    }
    private boolean active(){
        return generation==MediaServicePrefs.INSTANCE.getGeneration() && scope.valid() && !host.isFinishing() && !host.isDestroyed() && Objects.equals(owner,account())
                && !GeneralData.instance(host).isChildModeEnabled();
    }
    static void watchLater(Activity host,Video video){
        if(video==null || TextUtils.isEmpty(video.videoId) || GeneralData.instance(host).isChildModeEnabled())return;
        new PlaylistSave(host,SimpleMediaItem.from(video)).load(true,true);
    }

    private static final Set<String> removing=new HashSet<>();

    static boolean ordinaryPlaylist(String id){
        return id!=null && id.matches("PL[A-Za-z0-9_-]{32}");
    }

    static boolean localPlaylist(String id){
        return id!=null && id.length()==12 && PlaylistGroupServiceImpl.findPlaylistGroup(id)!=null;
    }

    static PlaylistInfo writable(String id,List<PlaylistInfo> remote){
        if(!ordinaryPlaylist(id) || remote==null)return null;
        for(PlaylistInfo item:remote){
            if(item!=null && id.equals(item.getPlaylistId()) && item.isSelected())return item;
        }
        return null;
    }

    static void remove(Activity host,Video video,String id,String title,Scope valid,Runnable removed){
        PlaylistSave save=new PlaylistSave(host,SimpleMediaItem.from(video));
        save.scope=()->valid.valid() && AccountsData.instance(host).isPasswordAccepted();
        if(!save.active())return;
        String request=save.generation+"/"+save.videoId+"/"+id;
        if(!removing.add(request))return;
        long order=++nextSave;
        save.track(Observable.<Void>defer(()->{
            if(!save.active())throw new IllegalStateException("Playlist account changed");
            // A saved public playlist can also appear in the library. Check the actual
            // server membership before trying to edit it, without consulting the picker cache.
            if(ordinaryPlaylist(id)){
                List<PlaylistInfo> remote=new PlaylistService().getPlaylistsInfo(save.videoId);
                if(remote==null)throw new IllegalStateException("Playlist check unavailable");
                if(writable(id,remote)==null)throw new IllegalAccessException();
            }else if(!"WL".equals(id) && !localPlaylist(id))throw new IllegalAccessException();
            if(!save.active())throw new IllegalStateException("Playlist account changed");
            return save.removeFrom(id);
        }).subscribeOn(Schedulers.io()).observeOn(AndroidSchedulers.mainThread())
                .doFinally(()->{removing.remove(request);save.finished();})
                .subscribe(ignored->{},error->{
                    if(save.active())PhoneNotice.show(host,error instanceof IllegalAccessException?
                            "This playlist can’t be edited here.":"Couldn’t confirm removal from "+title);
                },()->{
                    if(!save.active())return;
                    save.confirmed(id,false,order);
                    removed.run();
                    PhoneNotice.show(host,"Removed from "+title);
                }));
    }

    private Observable<Void> removeFrom(String id){
        return "WL".equals(id)?WatchLater.remove(api,videoId,this::active).ignoreElement().toObservable():
                api.removeFromPlaylistObserve(id,videoId);
    }

    private void load(boolean quick){load(quick,false);}
    private void load(boolean quick,boolean watchLater){
        if(!active())return;
        YourTubeDialog wait=new YourTubeDialog.Builder(host).setPlaylistSheet().setTitle("Save to playlist")
            .setView(new LoadingLogo(host)).setNegativeButton("Cancel",null).show();
        Disposable request=api.getPlaylistsInfoObserve(videoId).firstOrError()
            .subscribeOn(Schedulers.io()).observeOn(AndroidSchedulers.mainThread())
            .subscribe(remote->{
                // Dismissal dispatches its listener asynchronously. Ignore a result queued before Cancel.
                if(!wait.isShowing())return;
                wait.dismiss();
                if(!active())return;
                List<PlaylistInfo> items=checks.forPicker(owner,generation,videoId,remote,android.os.SystemClock.elapsedRealtime());
                if(quick){
                    PlaylistInfo fallback=null;
                    String last=watchLater?"WL":prefs.getProfileData(key);
                    for(PlaylistInfo item:items){
                        if("WL".equals(item.getPlaylistId()))fallback=item;
                        if(!TextUtils.isEmpty(last) && last.equals(item.getPlaylistId())){fallback=item;break;}
                    }
                    if(fallback!=null){
                        String title=playlistTitle(fallback);
                        if(watchLater)addWatchLater();
                        else apply(Collections.singletonMap(fallback.getPlaylistId(),true),title);
                        return;
                    }
                }
                if(watchLater){PhoneNotice.show(host,"Watch later unavailable. Check your sign-in.");return;}
                choose(items);
            },error->{
                if(!wait.isShowing())return;
                wait.dismiss();
                if(active())PhoneNotice.show(host,"Check your connection and sign in to see playlists");
            });
        wait.setOnDismissListener(dialog->request.dispose());
    }

    private void addWatchLater(){
        if(!active())return;
        long order=++nextSave;
        track(WatchLater.save(api,videoId,api.addToPlaylistObserve("WL",firstVideo),this::active)
            .doFinally(this::finished).subscribe(item->{
                confirmed("WL",true,order);
                saved(playlistTitle(item));
            },error->{
                if(active())notifyResult("Could not confirm the save. Check Watch later.");
            }));
    }
    private void choose(List<PlaylistInfo> items){
        LinearLayout rows=new LinearLayout(host);
        rows.setOrientation(LinearLayout.VERTICAL);
        Map<String,Boolean> changes=new LinkedHashMap<>();
        boolean mobile="app.yourtube.mobile".equals(host.getPackageName());
        float unit=host.getResources().getDisplayMetrics().density;
        for(PlaylistInfo item:items){
            CheckBox box=new CheckBox(host);
            box.setText(item.getTitle());
            box.setTextColor(Color.WHITE);
            if(mobile){
                box.setTextSize(16);
                box.setMaxLines(2);
                box.setEllipsize(TextUtils.TruncateAt.END);
            }
            MenuIcons.attach(box,"WL".equals(item.getPlaylistId())?"Watch later":"Open playlist",
                    Math.round(21*unit),Math.round(14*unit));
            // Keep native CheckBox semantics even on TVs that disable RTL layouts.
            android.graphics.drawable.Drawable icon=box.getCompoundDrawablesRelative()[0];
            box.setButtonDrawable((android.graphics.drawable.Drawable)null);
            android.graphics.drawable.Drawable check=androidx.core.content.ContextCompat.getDrawable(host,com.liskovsoft.smartyoutubetv2.tv.R.drawable.yt_playlist_check).mutate();
            int size=Math.round(23*unit);
            check.setBounds(0,0,size,size);
            box.setGravity(android.view.Gravity.START|android.view.Gravity.CENTER_VERTICAL);
            box.setCompoundDrawablesRelative(icon,null,check,null);
            box.setCompoundDrawablePadding(Math.round(14*unit));
            box.setPaddingRelative(Math.round(6*unit),Math.round(6*unit),Math.round(6*unit),Math.round(6*unit));
            // The trailing drawable can miss state changes before TextView resolves its layout direction.
            box.setChecked(item.isSelected());
            check.setState(box.getDrawableState());
            box.setOnCheckedChangeListener((button,selected)->{
                if(check.setState(button.getDrawableState()))button.invalidate();
                // Checking an existing entry again explicitly re-saves it. Leaving
                // it checked while editing other lists must preserve its position.
                if(!selected && !item.isSelected())changes.remove(item.getPlaylistId());
                else changes.put(item.getPlaylistId(),selected);
            });
            box.setMinHeight(Math.round(52*unit));
            // CompoundButton's default background centres its hotspot when the native indicator is removed.
            android.graphics.drawable.StateListDrawable feedback=new android.graphics.drawable.StateListDrawable();
            feedback.addState(new int[]{android.R.attr.state_pressed},new android.graphics.drawable.ColorDrawable(PRESS_OVERLAY));
            feedback.addState(new int[]{android.R.attr.state_focused},new android.graphics.drawable.ColorDrawable(0xff505050));
            feedback.addState(new int[0],new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
            box.setBackground(feedback);
            rows.addView(box,-1,-2);
        }
        YourTubeDialog picker=new YourTubeDialog.Builder(host).setPlaylistSheet().setTitle("Save to playlist").setView(rows)
            .setNeutralButton("New playlist",null)
            .setPositiveButton("Done",(d,i)->{
                if(!changes.isEmpty())apply(changes,saveDestination(changes,items));
            }).show();
        // Leave the same rows, focus and scroll position underneath the editor on Cancel or Back.
        picker.getButton(DialogInterface.BUTTON_NEUTRAL).setOnClickListener(v->{
            if(!active()){picker.dismiss();return;}
            // Keep unsaved edits underneath. Create owns a separate request so that
            // tapping Done in this picker cannot cancel creation, or vice versa.
            if(changes.isEmpty())create(picker,Collections.emptyList(),null);
            else{
                PlaylistSave creation=new PlaylistSave(host,firstVideo);
                creation.pendingPicker=picker;
                creation.create(null,Collections.emptyList(),null);
            }
        });
    }

    interface Scope { boolean valid(); }
    private Scope scope=()->true;

    static void createQueue(Activity host,Collection<MediaItem> items,Scope valid,Runnable reopenPicker){
        if(items.isEmpty() || !valid.valid())return;
        List<MediaItem> queue=new ArrayList<>(items);
        PlaylistSave save=new PlaylistSave(host,queue.get(0));
        save.scope=valid;
        save.create(null,queue,reopenPicker);
    }

    private void create(YourTubeDialog picker,List<MediaItem> queue,Runnable reopenPicker){
        if(!active()){
            if(picker!=null)picker.dismiss();
            return;
        }
        EditText name=new EditText(host);
        name.setHint("Playlist name");
        name.setSingleLine();
        name.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(150)});
        YourTubeDialog editor=new YourTubeDialog.Builder(host).setPlaylistSheet().setTitle("New private playlist").setView(name)
            .setNegativeButton("Cancel",null).setPositiveButton("Create",null).show();
        editor.setOnDismissListener(d->{
            if(!active()){
                if(picker!=null)picker.dismiss();
            }else if(reopenPicker!=null)reopenPicker.run();
        });
        editor.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener(v->{
            if(!active() || picker!=null && !picker.isShowing()){editor.dismiss();return;}
            String title=name.getText().toString().trim();
            if(title.isEmpty()){name.setError("Enter a playlist name");name.requestFocus();return;}
            editor.setOnDismissListener(null);
            editor.dismiss();
            if(picker!=null)picker.dismiss();
            createPrivate(title,queue,picker!=null);
        });
    }

    private void createPrivate(String title,List<MediaItem> queue,boolean singleVideo){
        long order=++nextSave;
        track(io.reactivex.Single.fromCallable(()->{
            if(!active())throw new IllegalStateException();
            com.liskovsoft.youtubeapi.service.YouTubeMediaItemService service=com.liskovsoft.youtubeapi.service.YouTubeMediaItemService.instance();
            // The first queue item is already included in the creation request.
            String id=service.createPlaylist(title,firstVideo);
            if(TextUtils.isEmpty(id))throw new IllegalStateException();
            return id;
        }).flatMap(id->Observable.fromIterable(queue).skip(1)
            .concatMapCompletable(next->{
                if(!active())return io.reactivex.Completable.error(new IllegalStateException());
                return api.addToPlaylistObserve(id,next).ignoreElements();
            }).andThen(io.reactivex.Single.just(id)))
            .subscribeOn(Schedulers.io()).observeOn(AndroidSchedulers.mainThread()).doFinally(this::finished)
            .subscribe(id->{
                if(!active())return;
                if(rememberSave(key,order))prefs.setProfileData(key,id);
                confirmed(id,true,order);
                for(MediaItem row:queue)checks.confirmed(owner,generation,row.getVideoId(),id,true,order,android.os.SystemClock.elapsedRealtime());
                if(singleVideo)saved(title);
                else notifyResult("Saved to "+title);
            },error->failed()));
    }

    static String saveDestination(Map<String,Boolean> changes,List<PlaylistInfo> items){
        int added=Collections.frequency(changes.values(),Boolean.TRUE);
        if(added==0)return null;
        if(added>1)return added+" playlists";
        for(PlaylistInfo item:items){
            if(Boolean.TRUE.equals(changes.get(item.getPlaylistId())))return playlistTitle(item);
        }
        return "playlist";
    }

    private static String playlistTitle(PlaylistInfo item){
        String title=item.getTitle();
        if(title!=null && !title.trim().isEmpty())return title;
        return "WL".equals(item.getPlaylistId())?"Watch Later":"playlist";
    }

    private void apply(Map<String,Boolean> changes,String destination){
        if(!active())return;
        long order=++nextSave;
        track(Observable.fromIterable(changes.entrySet()).concatMap(item->{
            if(!active())return Observable.<Void>empty();
            String id=item.getKey();
            boolean add=item.getValue();
            return Observable.defer(()->{
                if(!active())return Observable.<Void>empty();
                if(!add)return removeFrom(id);
                if("WL".equals(id))return WatchLater.save(api,videoId,api.addToPlaylistObserve(id,firstVideo),this::active)
                        .ignoreElement().<Void>toObservable();
                return api.addToPlaylistObserve(id,firstVideo);
            })
                .subscribeOn(Schedulers.io()).observeOn(AndroidSchedulers.mainThread()).doOnComplete(()->{
                    confirmed(id,add,order);
                    if(active() && onEdit!=null)onEdit.changed(id,add);
                    if(active() && add && rememberSave(key,order))prefs.setProfileData(key,id);
                });
        },1).observeOn(AndroidSchedulers.mainThread()).doFinally(this::finished).subscribe(ignored->{},error->failed(),()->{
            if(!active())return;
            if(destination!=null)saved(destination);
            else PhoneNotice.show(host,"Playlists updated");
        }));
    }
    private void saved(String title){
        if(active())PhoneNotice.show(host,"Saved to "+title,()->load(false));
    }
    private void failed(){
        if(active())notifyResult("Could not confirm all changes. Check your playlists.");
    }
    private void notifyResult(String message){
        if(pendingPicker!=null && pendingPicker.isShowing())
            PhoneNotice.show(host,message,null,false,pendingPicker);
        else PhoneNotice.show(host,message);
    }
}
