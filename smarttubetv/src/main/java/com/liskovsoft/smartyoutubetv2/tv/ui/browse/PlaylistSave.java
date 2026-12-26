package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Activity;
import android.content.DialogInterface;
import android.graphics.Color;
import android.text.TextUtils;
import android.widget.*;
import com.liskovsoft.mediaserviceinterfaces.MediaItemService;
import com.liskovsoft.mediaserviceinterfaces.data.PlaylistInfo;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.misc.MediaServiceManager;
import com.liskovsoft.smartyoutubetv2.common.prefs.AppPrefs;
import com.liskovsoft.smartyoutubetv2.common.prefs.GeneralData;
import com.liskovsoft.smartyoutubetv2.common.utils.YourTubeDialog;
import com.liskovsoft.smartyoutubetv2.tv.ui.widgets.LoadingLogo;
import com.liskovsoft.youtubeapi.service.YouTubeServiceManager;
import com.liskovsoft.youtubeapi.service.internal.MediaServicePrefs;
import java.util.*;
import io.reactivex.Observable;
import io.reactivex.android.schedulers.AndroidSchedulers;
import io.reactivex.disposables.Disposable;
import io.reactivex.schedulers.Schedulers;

/** Saves to the signed-in account independently of the local or cast playback queue. */
final class PlaylistSave {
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
    private final String videoId;
    private final AppPrefs prefs;
    private final MediaItemService api=YouTubeServiceManager.instance().getMediaItemService();
    private final long generation=MediaServicePrefs.INSTANCE.getGeneration();
    private final String owner=account();
    private final String key="lastSavedPlaylist."+owner;

    static void open(Activity host,Video video,boolean quick){
        if(video==null || TextUtils.isEmpty(video.videoId) || GeneralData.instance(host).isChildModeEnabled())return;
        new PlaylistSave(host,video.videoId).load(quick);
    }

    private PlaylistSave(Activity host,String videoId){
        this.host=host;
        this.videoId=videoId;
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
        new PlaylistSave(host,video.videoId).load(true,true);
    }
    private void load(boolean quick){load(quick,false);}
    private void load(boolean quick,boolean watchLater){
        if(!active())return;
        YourTubeDialog wait=new YourTubeDialog.Builder(host).setTitle("Save to playlist")
            .setView(new LoadingLogo(host)).setNegativeButton("Cancel",null).show();
        Disposable request=api.getPlaylistsInfoObserve(videoId).firstOrError()
            .subscribeOn(Schedulers.io()).observeOn(AndroidSchedulers.mainThread())
            .subscribe(items->{
                // Dismissal dispatches its listener asynchronously. Ignore a result queued before Cancel.
                if(!wait.isShowing())return;
                wait.dismiss();
                if(!active())return;
                if(quick){
                    PlaylistInfo fallback=null;
                    String last=watchLater?"WL":prefs.getProfileData(key);
                    for(PlaylistInfo item:items){
                        if("WL".equals(item.getPlaylistId()))fallback=item;
                        if(!TextUtils.isEmpty(last) && last.equals(item.getPlaylistId())){fallback=item;break;}
                    }
                    if(fallback!=null){
                        String title=fallback.getTitle();
                        if(fallback.isSelected())saved(title);
                        else if(watchLater)addWatchLater();
                        else apply(Collections.singletonList(fallback),title);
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
        track(Observable.defer(()->active()?api.addToPlaylistObserve("WL",videoId):Observable.<Void>empty()).ignoreElements()
            .andThen(Observable.defer(()->active()?api.getPlaylistsInfoObserve(videoId):Observable.empty()))
            .firstOrError().subscribeOn(Schedulers.io()).observeOn(AndroidSchedulers.mainThread())
            .doFinally(this::finished).subscribe(items->{
                if(!active())return;
                for(PlaylistInfo item:items){
                    if("WL".equals(item.getPlaylistId()) && item.isSelected()){saved(item.getTitle());return;}
                }
                failed();
            },error->failed()));
    }
    private void choose(List<PlaylistInfo> items){
        LinearLayout rows=new LinearLayout(host);
        rows.setOrientation(LinearLayout.VERTICAL);
        List<CheckBox> boxes=new ArrayList<>();
        for(PlaylistInfo item:items){
            CheckBox box=new CheckBox(host);
            box.setText(item.getTitle());
            box.setTextColor(Color.WHITE);
            float unit=host.getResources().getDisplayMetrics().density;
            MenuIcons.attach(box,"WL".equals(item.getPlaylistId())?"Watch later":"Open playlist",
                    Math.round(19*unit),Math.round(10*unit));
            // Keep native CheckBox semantics even on TVs that disable RTL layouts.
            android.graphics.drawable.Drawable icon=box.getCompoundDrawablesRelative()[0];
            box.setButtonDrawable((android.graphics.drawable.Drawable)null);
            android.graphics.drawable.Drawable check=androidx.core.content.ContextCompat.getDrawable(host,com.liskovsoft.smartyoutubetv2.tv.R.drawable.yt_playlist_check).mutate();
            int size=Math.round(23*unit);
            check.setBounds(0,0,size,size);
            box.setGravity(android.view.Gravity.START|android.view.Gravity.CENTER_VERTICAL);
            box.setCompoundDrawables(icon,null,check,null);
            box.setPadding(Math.round(4*unit),0,Math.round(10*unit),0);
            box.setChecked(item.isSelected());
            box.setMinHeight(Math.round(52*host.getResources().getDisplayMetrics().density));
            box.setOnFocusChangeListener((v,on)->v.setBackgroundColor(on?0xff555555:0));
            rows.addView(box,-1,-2);
            boxes.add(box);
        }
        YourTubeDialog picker=new YourTubeDialog.Builder(host).setTitle("Save to playlist").setView(rows)
            .setNeutralButton("New playlist",null)
            .setPositiveButton("Done",(d,i)->{
                List<PlaylistInfo> changes=new ArrayList<>();
                for(int n=0;n<items.size();n++)
                    if(boxes.get(n).isChecked()!=items.get(n).isSelected())changes.add(items.get(n));
                if(!changes.isEmpty())apply(changes,null);
            }).show();
        // Leave the same rows, focus and scroll position underneath the editor on Cancel or Back.
        picker.getButton(DialogInterface.BUTTON_NEUTRAL).setOnClickListener(v->create(picker,Collections.emptyList(),null));
    }

    interface Scope { boolean valid(); }
    private Scope scope=()->true;

    static void createQueue(Activity host,Set<String> unique,Scope valid,Runnable reopenPicker){
        if(unique.isEmpty() || !valid.valid())return;
        // Creation seeds the private playlist with the first video. Append only the rest.
        List<String> remaining=new ArrayList<>(unique);
        PlaylistSave save=new PlaylistSave(host,remaining.remove(0));
        save.scope=valid;
        save.create(null,remaining,reopenPicker);
    }

    private void create(YourTubeDialog picker,List<String> remaining,Runnable reopenPicker){
        if(!active()){
            if(picker!=null)picker.dismiss();
            return;
        }
        EditText name=new EditText(host);
        name.setHint("Playlist name");
        name.setSingleLine();
        name.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(150)});
        YourTubeDialog editor=new YourTubeDialog.Builder(host).setTitle("New private playlist").setView(name)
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
            createPrivate(title,remaining,picker!=null);
        });
    }

    private void createPrivate(String title,List<String> remaining,boolean singleVideo){
        track(io.reactivex.Single.fromCallable(()->{
            if(!active())throw new IllegalStateException();
            String id=com.liskovsoft.youtubeapi.service.YouTubeMediaItemService.instance().createPlaylist(title,videoId);
            if(TextUtils.isEmpty(id))throw new IllegalStateException();
            return id;
        }).flatMap(id->Observable.fromIterable(remaining)
            .concatMapCompletable(next->{
                if(!active())return io.reactivex.Completable.error(new IllegalStateException());
                return api.addToPlaylistObserve(id,next).ignoreElements();
            }).andThen(io.reactivex.Single.just(id)))
            .subscribeOn(Schedulers.io()).observeOn(AndroidSchedulers.mainThread()).doFinally(this::finished)
            .subscribe(id->{
                if(!active())return;
                prefs.setProfileData(key,id);
                if(singleVideo)saved(title);
                else PhoneNotice.show(host,"Saved to "+title);
            },error->failed()));
    }

    private void apply(List<PlaylistInfo> changes,String quickTitle){
        if(!active())return;
        track(Observable.fromIterable(changes).concatMap(item->{
            if(!active())return Observable.<Void>empty();
            String id=item.getPlaylistId();
            return Observable.defer(()->{
                if(!active())return Observable.<Void>empty();
                return item.isSelected()?api.removeFromPlaylistObserve(id,videoId):api.addToPlaylistObserve(id,videoId);
            })
                .subscribeOn(Schedulers.io()).observeOn(AndroidSchedulers.mainThread()).doOnComplete(()->{
                    if(active() && !item.isSelected())prefs.setProfileData(key,id);
                });
        },1).observeOn(AndroidSchedulers.mainThread()).doFinally(this::finished).subscribe(ignored->{},error->failed(),()->{
            if(!active())return;
            if(quickTitle!=null)saved(quickTitle);
            else PhoneNotice.show(host,"Playlists updated");
        }));
    }
    private void saved(String title){
        if(active())PhoneNotice.show(host,"Saved to "+title,()->load(false));
    }
    private void failed(){
        if(active())PhoneNotice.show(host,"Could not confirm all changes. Check your playlists.");
    }
}
