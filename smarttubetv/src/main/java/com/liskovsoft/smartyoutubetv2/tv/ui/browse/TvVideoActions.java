package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Activity;
import android.text.TextUtils;
import android.widget.Toast;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Playlist;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.service.VideoStateService;
import com.liskovsoft.smartyoutubetv2.common.misc.MediaServiceManager;
import com.liskovsoft.smartyoutubetv2.common.prefs.AccountsData;
import com.liskovsoft.smartyoutubetv2.common.prefs.GeneralData;
import com.liskovsoft.smartyoutubetv2.common.utils.YourTubeDialog;
import com.liskovsoft.smartyoutubetv2.tv.ui.browse.settings.SettingsGridFragment;
import org.json.JSONException;
import org.json.JSONObject;
import java.util.List;
import java.util.Objects;

/** Shared shortcuts for TV browse cards and player recommendations. */
public final class TvVideoActions {
    public static final String WATCHED="Mark as watched", BLOCK="Block channel";
    private final Activity host;
    private final Video video;
    private final Object owner;
    private final String password;
    private final FeedOptions options;
    private final Runnable refresh;

    public TvVideoActions(Activity host,Video video,FeedOptions options,Runnable refresh){
        this.host=host;
        this.video=video;
        this.options=options;
        this.refresh=refresh;
        owner=MediaServiceManager.instance().getSelectedAccount();
        password=GeneralData.instance(host).getSettingsPassword();
    }

    private boolean valid(){
        return !host.isFinishing() && !host.isDestroyed() && !GeneralData.instance(host).isChildModeEnabled()
                && AccountsData.instance(host).isPasswordAccepted()
                && owner==MediaServiceManager.instance().getSelectedAccount()
                && Objects.equals(password,GeneralData.instance(host).getSettingsPassword());
    }

    private static final String LATER="Add to Watch Later", SAVE="Save to playlist";

    public void appendSaves(List<String> labels){
        if(!valid() || video==null || TextUtils.isEmpty(video.videoId))return;
        if(!labels.contains(LATER))labels.add(LATER);
        if(!labels.contains(SAVE))labels.add(SAVE);
    }

    private void savedMessage(String text){
        host.runOnUiThread(()->{
            if(valid())Toast.makeText(host,text,Toast.LENGTH_SHORT).show();
        });
    }

    public void append(List<String> labels){
        if(!valid() || video==null)return;
        if(!TextUtils.isEmpty(video.videoId) && !video.isLive && !video.isUpcoming && video.getDurationMs()>0
                && !labels.contains(WATCHED))labels.add(WATCHED);
        if((!TextUtils.isEmpty(video.channelId) || !TextUtils.isEmpty(video.videoId)) && !labels.contains(BLOCK))labels.add(BLOCK);
    }

    public boolean handle(String label){
        if(SAVE.equals(label) || LATER.equals(label)){
            if(valid() && video!=null && !TextUtils.isEmpty(video.videoId)){
                if(SAVE.equals(label))PlaylistSave.open(host,video,false);
                else MediaServiceManager.instance().changeWatchLater(video,true,
                        ()->savedMessage("Saved to Watch Later"),
                        ()->savedMessage("Could not confirm a change to Watch Later"));
            }
            return true;
        }
        if(!WATCHED.equals(label) && !BLOCK.equals(label))return false;
        if(!valid())return true;
        if(WATCHED.equals(label)){
            long duration=video.getDurationMs();
            if(duration<=0)return true;
            MediaServiceManager.instance().updateHistory(video,duration);
            video.markFullyViewed();
            VideoStateService.instance(host).save(new VideoStateService.State(video,duration,duration));
            Playlist.instance().sync(video);
            refresh.run();
            Toast.makeText(host,"Marked as watched",Toast.LENGTH_SHORT).show();
        }else SettingsGridFragment.requestUnlock(host,this::resolveBlock);
        return true;
    }

    static void track(Activity host, io.reactivex.disposables.Disposable work){
        if(work.isDisposed())return;
        android.view.View root=host.getWindow().getDecorView();
        if(!root.isAttachedToWindow()){work.dispose();return;}
        root.addOnAttachStateChangeListener(new android.view.View.OnAttachStateChangeListener(){
            public void onViewAttachedToWindow(android.view.View view){}
            public void onViewDetachedFromWindow(android.view.View view){
                view.removeOnAttachStateChangeListener(this);
                work.dispose();
            }
        });
    }

    private void resolveBlock(){
        if(!valid())return;
        if(!TextUtils.isEmpty(video.channelId)){confirmBlock();return;}
        String source=video.videoId;
        if(TextUtils.isEmpty(source))return;
        track(host,io.reactivex.Single.fromCallable(()->com.liskovsoft.youtubeapi.service.YouTubeMediaItemService.resolveCardChannel(source))
                .subscribeOn(io.reactivex.schedulers.Schedulers.io())
                .observeOn(io.reactivex.android.schedulers.AndroidSchedulers.mainThread())
                .subscribe(id->{
                    if(!valid() || !source.equals(video.videoId))return;
                    if(TextUtils.isEmpty(video.channelId))video.channelId=id;
                    if(id.equals(video.channelId))confirmBlock();
                },error->savedMessage("Couldn’t identify this channel. Try again later.")));
    }

    private void confirmBlock(){
        if(!valid() || TextUtils.isEmpty(video.channelId))return;
        String id=video.channelId;
        String name=TextUtils.isEmpty(video.getAuthor())?id:video.getAuthor();
        FeedOptions prefs=options==null?new FeedOptions(host):options;
        new YourTubeDialog.Builder(host).setTitle("Block "+name+"?")
                .setMessage("Hide this channel from Home only. You can undo this in Settings under Channel rules.")
                .setNegativeButton("Cancel",null).setPositiveButton(BLOCK,(dialog,index)->{
                    if(!valid())return;
                    try{
                        JSONObject rule=prefs.rules.optJSONObject(id);
                        if(rule==null)rule=new JSONObject();
                        if(rule.optInt("age")>0)rule.put("blockedAge",rule.optInt("age"));
                        prefs.rules.put(id,rule.put("enabled",true).put("name",name).put("age",-1));
                        if(prefs.save(host)){
                            refresh.run();
                            Toast.makeText(host,"Channel blocked on Home",Toast.LENGTH_SHORT).show();
                        }
                    }catch(JSONException error){
                        prefs.read();
                        Toast.makeText(host,"Couldn’t save channel rule",Toast.LENGTH_SHORT).show();
                    }
                }).show();
    }
}
