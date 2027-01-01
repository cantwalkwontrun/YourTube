package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Build;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.LinearLayout.LayoutParams;
import android.widget.Space;
import android.widget.TextView;
import com.liskovsoft.mediaserviceinterfaces.data.ChapterItem;
import com.liskovsoft.mediaserviceinterfaces.data.MediaItemMetadata;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Playlist;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.controllers.CommentsController;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.controllers.PlayerUIController;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.controllers.SuggestionsController;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.manager.PlayerConstants;
import com.liskovsoft.smartyoutubetv2.common.app.views.PlaybackView;
import com.liskovsoft.smartyoutubetv2.common.exoplayer.selector.FormatItem;
import com.liskovsoft.smartyoutubetv2.common.prefs.GeneralData;
import com.liskovsoft.smartyoutubetv2.common.prefs.PlayerTweaksData;
import com.liskovsoft.smartyoutubetv2.common.utils.PlaybackTime;
import com.liskovsoft.smartyoutubetv2.common.utils.YourTubeMotion;
import com.liskovsoft.smartyoutubetv2.tv.R;
import com.liskovsoft.smartyoutubetv2.tv.ui.browse.PhoneWatch.WatchInfo;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.json.JSONObject;

import static android.view.View.GONE;
import static android.view.View.VISIBLE;
import static android.widget.LinearLayout.VERTICAL;
import static com.liskovsoft.smartyoutubetv2.tv.ui.browse.PhoneSettings.AGE_FILTER;

/** Video details, watch actions, chapters and playback options. */
final class PhoneWatchPage {
    private final PhoneScreen rootScreen;

    PhoneWatchPage(PhoneScreen rootScreen){
        this.rootScreen=rootScreen;
    }

    float playbackSpeed(){
        PlaybackView player=rootScreen.presenter.getPlayer();
        float speed=player==null || !player.isEngineInitialized()?0:player.getSpeed();
        return speed>0?speed:rootScreen.options.player.getSpeed();
    }
    void speed(boolean setDefault) {
        String[] rates=new String[12];
        float active=setDefault?rootScreen.options.player.getSpeed():playbackSpeed();
        int selected=-1;
        for(int j=0;j<rates.length;j++){
            float rate=.25f+j*.25f;
            rates[j]=rate+"×";
            if(Math.abs(active-rate)<.001f)selected=j;
        }
        rootScreen.menus.menu("Playback speed",rates,selected,i->{
            float rate=.25f+i*.25f;
            if(setDefault)rootScreen.options.player.setAllSpeedEnabled(true);
            if(setDefault || !com.liskovsoft.smartyoutubetv2.common.app.models.playback.controllers.CastJournal.isPrivatePlayback())
                rootScreen.options.player.setSpeed(rate);
            if(rootScreen.presenter.getPlayer()!=null) rootScreen.presenter.getPlayer().setSpeed(rate);
            rootScreen.controlsState.invalidate();
        });
    }

    private void playerTools(Video v){
        List<String> actions=new ArrayList<>();
        actions.add("Back to video details");
        if(!v.playDownload && !v.isUpcoming)actions.add(v.isLive?"Live chat":"Comments");
        int firstSetting=actions.size();
        Collections.addAll(actions,"Video quality","Audio track","Captions","Volume","Playback settings","Video options");
        rootScreen.menus.menu("Now playing",actions.toArray(new String[0]),index->{
            if(index<firstSetting){
                if(NearbyLink.casting() || !TextUtils.equals(rootScreen.discussionUi.watchId,v.videoId))return;
                rootScreen.playerWindow.returnToVideo();
                if(index==1)rootScreen.discussionUi.discuss();
                return;
            }
            int i=index-firstSetting;
            PlaybackView p=rootScreen.presenter.getPlayer();if(p==null)return;
            if(i==5){rootScreen.videoActions.more(v,"",true);return;}
            if(i==4){rootScreen.settingsUi.gestures();return;}
            if(i==3){rootScreen.menus.menu("Player volume",new String[]{"Mute","25%","50%","75%","100%"},j->{p.setVolume(j*.25f);rootScreen.options.player.setPlayerVolume(j*.25f);});return;}
            chooseTrack(v,i);
        });
    }
    private void chooseTrack(Video v,int i){
        PlaybackView p=rootScreen.presenter.getPlayer();
        if(p==null)return;
        List<FormatItem> formats=i==0?p.getVideoFormats():i==1?p.getAudioFormats():p.getSubtitleFormats();
        if(formats==null || formats.isEmpty()){PhoneNotice.show(rootScreen.host,"No tracks available");return;}
        String[] names=new String[formats.size()];
        int selected=-1;
        for(int j=0;j<names.length;j++){
            FormatItem track=formats.get(j);
            CharSequence label=track.getTitle();
            names[j]=(TextUtils.isEmpty(label)?(i==2?"Captions off":i==1?"Audio off":"Video off"):label.toString());
            if(track.isSelected())selected=j;
        }
        rootScreen.menus.menu("Choose track",names,selected,j->{
            if(p!=rootScreen.presenter.getPlayer() || p.getVideo()!=v)return;
            if(i==2)rootScreen.presenter.getController(PlayerUIController.class).selectSubtitle(formats.get(j));
            else p.setFormat(formats.get(j));
        });
    }

    TextView subscription;
    ImageView like,dislike;
    private void rate(Video current,int id){
        PlaybackView player=rootScreen.presenter.getPlayer();
        if(player==null || player.getVideo()==null || !TextUtils.equals(current.videoId,player.getVideo().videoId))return;
        int state=player.getButtonState(id);
        if(state==0 || state==1)rootScreen.presenter.onButtonClicked(id,state);
    }

    void updateRating(ImageView button,boolean active){
        if(button==null || button.isSelected()==active)return;
        button.setSelected(active);
        button.setImageResource(active?R.drawable.phone_thumb_filled:
                button==like?R.drawable.phone_watch_like:R.drawable.phone_watch_dislike);
        button.setRotation(active && button==dislike?180f:0f);
    }

    MediaItemMetadata watchMetadata(Video video){
        CommentsController c=rootScreen.presenter.getController(CommentsController.class);
        return c==null || video==null?null:c.previewFor(video.videoId);
    }

    final io.reactivex.disposables.CompositeDisposable commentPreview=new io.reactivex.disposables.CompositeDisposable();
    void watchDetails(Video current){
        if(!TextUtils.equals(rootScreen.discussionUi.watchId,current.videoId)){
            rootScreen.playerWindow.closeDescription();
            rootScreen.discussionUi.watchId=current.videoId;
            if(!rootScreen.chatOpen && rootScreen.page==0 && rootScreen.restore==null)rootScreen.scroll.scrollTo(0,0);
            if(rootScreen.page==0 && rootScreen.query.isEmpty() && !rootScreen.videos.isEmpty())rootScreen.feed.post(()->{
                if(rootScreen.feed.isAttachedToWindow() && rootScreen.page==0 && rootScreen.query.isEmpty() && !rootScreen.videos.isEmpty())rootScreen.feedWindow.renderWindow();
            });
        }
        MediaItemMetadata data=watchMetadata(current);
        WatchInfo info=rootScreen.watchUi.new WatchInfo(rootScreen.transport,current,()->showChannel(current));
        rootScreen.transportUi.title=info.heading;
        if(data!=null)info.update(current,data);
        rootScreen.watchUi.bindHandle(info.creator,current,data,commentPreview);
        info.description(v->rootScreen.playerWindow.descriptionSheet=new java.lang.ref.WeakReference<>(PhoneDescription.show(rootScreen.host,rootScreen.spacer,current,
                watchMetadata(current),()->showChannel(current),()->subscribe(current),subscription!=null && subscription.isSelected())));

        LinearLayout actions=rootScreen.watchUi.rail(rootScreen.transport);
        String author=current.getAuthor();
        if(!TextUtils.isEmpty(author)){
            FrameLayout avatar=rootScreen.watchUi.avatar(current,author);
            avatar.setContentDescription("Open channel "+author);
            avatar.setOnClickListener(v->showChannel(current));
            PhoneMotion.responsive(avatar);
            actions.addView(avatar,rootScreen.dp(36),rootScreen.dp(36));
        }
        boolean normal=!GeneralData.instance(rootScreen.host).isChildModeEnabled() && !TextUtils.isEmpty(current.videoId);
        if(!current.playDownload && normal){
            subscription=rootScreen.watchUi.chip("",0,()->subscribe(current));
            rootScreen.watchUi.followStyle(subscription,false);
            rootScreen.watchUi.addFollow(actions,subscription);
        }
        actions.addView(new Space(rootScreen.host),new LayoutParams(rootScreen.dp(6),1,1));
        if(!TextUtils.isEmpty(current.videoId)){
            if(!current.playDownload && normal){
                LinearLayout votes=transparentRow();
                like=rootScreen.watchUi.action(votes,R.drawable.phone_watch_like,"Like",()->rate(current,R.id.action_thumbs_up));
                dislike=rootScreen.watchUi.action(votes,R.drawable.phone_watch_dislike,"Dislike",()->rate(current,R.id.action_thumbs_down));
                actions.addView(votes,-2,rootScreen.dp(48));
            }
            rootScreen.watchUi.action(actions,R.drawable.phone_watch_share,"Share",()->rootScreen.videoActions.shareVideo(current));
            if(normal && !rootScreen.flag("hide.Save to playlist"))
                rootScreen.watchUi.action(actions,R.drawable.yt_action_save,"Save",()->rootScreen.videoActions.savePlaylist(current,false));
            ImageView more=rootScreen.watchUi.action(actions,R.drawable.yt_action_more,"More options",()->watchMenu(current));
            if(normal)more.setOnLongClickListener(v->{rootScreen.videoActions.savePlaylist(current,true);return true;});
        }
        if(!current.playDownload && !rootScreen.flag("hideChat")){
            LayoutParams lp=new LayoutParams(-1,rootScreen.dp(48));lp.setMargins(rootScreen.dp(12),rootScreen.dp(4),rootScreen.dp(12),rootScreen.dp(12));
            if(current.isLive){
                TextView comments=rootScreen.label("Live chat",15,Color.WHITE);
                comments.setTypeface(Typeface.DEFAULT_BOLD);
                MenuIcons.attach(comments,"Open comments",rootScreen.dp(19),rootScreen.dp(10));
                comments.setBackground(PhoneUi.shape(rootScreen.host,0xff242424,14));
                comments.setOnClickListener(v->rootScreen.discussionUi.discuss());
                PhoneMotion.responsive(comments);
                rootScreen.transport.addView(comments,lp);
            }else{
                CommentPreview preview=new CommentPreview(rootScreen.host,rootScreen.largeText,rootScreen.options.highContrast,VideoTimestamps.local(rootScreen.host,current));
                LinearLayout box=preview.box;
                box.setOnClickListener(v->rootScreen.discussionUi.discuss());
                PhoneMotion.responsive(box);
                lp.height=-2;
                rootScreen.transport.addView(box,lp);
                if(data!=null)preview.load(current.videoId,data.getCommentsKey(),rootScreen.presenter.getController(CommentsController.class),commentPreview);
            }
        }
    }

    void showChannel(Video video){
        PhoneChannelHeader.Data info=new PhoneChannelHeader.Data(video.channelId,video.getAuthor(),
                video.authorImageUrl,video.isAuthorVerified);
        info.videoId=video.videoId;
        MediaItemMetadata data=rootScreen.playback==null?null:watchMetadata(video);
        if(data!=null && (TextUtils.isEmpty(info.id) || info.id.equals(data.getChannelId()))){
            info.id=data.getChannelId();
            info.subscribers=data.getSubscriberCount();
            if(!TextUtils.isEmpty(data.getAuthor()))info.name=data.getAuthor();
            if(!TextUtils.isEmpty(data.getAuthorImageUrl()))info.avatar=data.getAuthorImageUrl();
            info.verified|=data.isAuthorVerified();
        }
        rootScreen.navigationUi.show(4,TextUtils.isEmpty(info.id)?"video:"+video.videoId:info.id,info);
    }

    private void subscribe(Video video){
        PlaybackView player=rootScreen.presenter.getPlayer();
        if(player==null || GeneralData.instance(rootScreen.host).isChildModeEnabled())return;
        int state=player.getButtonState(R.id.action_subscribe);
        if((state!=0 && state!=1) || subscription==null || !subscription.isAttachedToWindow())return;
        LinearLayout list=new LinearLayout(rootScreen.host);
        list.setOrientation(VERTICAL);
        android.widget.PopupWindow dropdown=new android.widget.PopupWindow(list,rootScreen.dp(184),-2,true);
        android.graphics.drawable.GradientDrawable surface=new android.graphics.drawable.GradientDrawable();
        surface.setColor(0xff242424);
        surface.setCornerRadius(rootScreen.dp(14));
        list.setBackground(surface);
        dropdown.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
        dropdown.setOutsideTouchable(true);
        dropdown.setElevation(rootScreen.dp(8));
        for(int target:new int[]{1,0}){
            String name=target==1?"Subscribe":"Unsubscribe";
            TextView item=rootScreen.label(name,15,Color.WHITE);
            item.setGravity(Gravity.CENTER_VERTICAL);
            item.setPadding(rootScreen.dp(16),0,rootScreen.dp(16),0);
            item.setSelected(state==target);
            item.setCompoundDrawablesRelativeWithIntrinsicBounds(
                    target==1?R.drawable.phone_subscribe:R.drawable.phone_unsubscribe,
                    0,state==target?R.drawable.phone_choice_tick:0,0);
            item.setCompoundDrawablePadding(rootScreen.dp(10));
            item.setOnClickListener(view->{
                dropdown.dismiss();
                if(state!=target && rootScreen.presenter.getPlayer()==player && player.getButtonState(R.id.action_subscribe)==state)
                    rate(video,R.id.action_subscribe);
            });
            PhoneMotion.responsive(item);
            list.addView(item,-1,rootScreen.dp(48));
        }
        dropdown.setAnimationStyle(0);
        dropdown.showAsDropDown(subscription,0,0,Gravity.START);
        if(YourTubeMotion.enabled(list)){
            list.setPivotX(rootScreen.dp(24));
            list.setPivotY(dropdown.isAboveAnchor()?rootScreen.dp(96):0);
            list.setAlpha(0f);
            list.setScaleY(.94f);
            list.setTranslationY(rootScreen.dp(6)*(dropdown.isAboveAnchor()?1:-1));
            list.animate().alpha(1f).scaleY(1f).translationY(0f).setDuration(175)
                    .setInterpolator(YourTubeMotion.SETTLE).start();
        }
    }

    boolean canFilterUploads(Video video){
        return !GeneralData.instance(rootScreen.host).isChildModeEnabled()
                && (!TextUtils.isEmpty(video.channelId) || !TextUtils.isEmpty(video.videoId));
    }
    void filterUploads(Video video,String scope,PhoneCasting.CastPage origin){
        PhonePages.Page source=rootScreen.pages.current;
        FeedOptions.Access valid=()->rootScreen.isAttachedToWindow() && scope.equals(rootScreen.sessionOwner()) && canFilterUploads(video)
                && source==rootScreen.pages.current && rootScreen.lockPanel==null && (origin==null || origin.currentAction(video));
        if(!valid.allowed())return;
        rootScreen.options.read();
        rootScreen.options.editChannel(rootScreen.host,video,valid,()->{
            rootScreen.feedLoader.redraw();
            PhoneScreen home=PhoneScreen.browser.get();
            if(home!=null && home!=rootScreen && home.isAttachedToWindow() && scope.equals(home.owner))home.feedLoader.redraw();
            rootScreen.notice("Home upload filter updated");
        });
    }
    private void watchMenu(Video video){
        String scope=rootScreen.owner;
        List<String> actions=new ArrayList<>();
        if(!GeneralData.instance(rootScreen.host).isChildModeEnabled()){
            actions.add(PlaylistSave.WATCH_LATER);
            actions.add("Save to playlist");
            if(!video.isLive && !video.isUpcoming && video.getDurationMs()>0)actions.add("Mark as watched");
            if(canFilterUploads(video) && !rootScreen.flag("hide.Channel rule"))actions.add(AGE_FILTER);
            if(!TextUtils.isEmpty(video.channelId))actions.add("Block channel");
        }
        if(video.playDownload)actions.add("Downloaded");
        else if(!video.isLive && !video.isUpcoming)actions.add("Download");
        actions.add("Report");
        rootScreen.menus.menu(video.getTitle(),actions.toArray(new String[0]),i->{
            switch(actions.get(i)){
                case AGE_FILTER:filterUploads(video,scope,null);break;
                case "Mark as watched":rootScreen.videoActions.markCardWatched(video);break;
                case "Block channel":rootScreen.videoActions.blockHomeChannel(video.channelId,video.getAuthor());break;
                case PlaylistSave.WATCH_LATER:PlaylistSave.watchLater(rootScreen.host,video);break;
                case "Save to playlist":rootScreen.videoActions.savePlaylist(video,false);break;
                case "Download":rootScreen.downloadPageUi.requestDownload(video);break;
                case "Downloaded":rootScreen.downloadPageUi.downloadOptions(video);break;
                case "Report":rootScreen.videoActions.reportVideo(video);
                    break;
            }
        });
    }

    android.graphics.drawable.GradientDrawable pill(int color,int radius){
        return PhoneUi.shape(rootScreen.host,color,radius);
    }
    LinearLayout transparentRow(){
        return PhoneUi.row(rootScreen.host,Color.TRANSPARENT);
    }

    void watchControls(Video current){
        LinearLayout tools=transparentRow();
        rootScreen.action(tools,R.drawable.phone_watch_collapse,"Collapse player",rootScreen.playerWindow::minimise);
        // Pin the two exits. In narrow windows the remaining controls scroll between them.
        LinearLayout shortcuts=transparentRow();
        shortcuts.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);
        HorizontalScrollView strip=new HorizontalScrollView(rootScreen.host){
            @Override public boolean dispatchTouchEvent(MotionEvent event){
                // Pass the empty part of a wide toolbar through to the video.
                if(event.getActionMasked()==MotionEvent.ACTION_DOWN && shortcuts.getWidth()<=getWidth()){
                    for(int i=0;i<shortcuts.getChildCount();i++){
                        View button=shortcuts.getChildAt(i);
                        if(button.getVisibility()==VISIBLE && event.getX()>=button.getLeft()
                                && event.getX()<button.getRight())return super.dispatchTouchEvent(event);
                    }
                    return false;
                }
                return super.dispatchTouchEvent(event);
            }
        };
        strip.setFillViewport(true);
        strip.setHorizontalScrollBarEnabled(false);
        strip.addView(shortcuts,-2,rootScreen.dp(48));
        tools.addView(strip,new LayoutParams(0,rootScreen.dp(48),1));
        PlayerUIController ui=rootScreen.presenter.getController(PlayerUIController.class);
        if(!current.playDownload && !current.isLive && !current.finishOnEnded && ui.canToggleAutoplay()){
            PhoneAutoplay auto=rootScreen.transportUi.autoplayButton=new PhoneAutoplay(rootScreen.host);
            auto.setContentDescription(PlayerUIController.AUTOPLAY_LABEL);
            int mode=rootScreen.options.player.getPlaybackMode();
            auto.setChecked(mode!=PlayerConstants.PLAYBACK_MODE_PAUSE && mode!=PlayerConstants.PLAYBACK_MODE_CLOSE);
            auto.setOnCheckedChangeListener((button,checked)->{
                if(rootScreen.transportUi.syncingAutoplay)return;
                if(!ui.setAutoplay(checked)){
                    button.setVisibility(GONE);
                    return;
                }
                boolean queueContinues=!PlayerTweaksData.instance(rootScreen.host).isQueueRespectsPlaybackMode();
                rootScreen.notice(checked?"Autoplay recommendations on":queueContinues?
                        "Autoplay recommendations off. Queued videos still play.":"Autoplay recommendations off");
            });
            shortcuts.addView(auto,rootScreen.dp(52),rootScreen.dp(48));
        }
        if(rootScreen.castSlot.getParent()!=null)((ViewGroup)rootScreen.castSlot.getParent()).removeView(rootScreen.castSlot);
        shortcuts.addView(rootScreen.castSlot,rootScreen.dp(48),rootScreen.dp(48));
        rootScreen.captionsButton=rootScreen.icon(R.drawable.yt_cc,"Closed captions",()->rootScreen.playback.phoneAction(3));
        rootScreen.captionsButton.setOnLongClickListener(v->{chooseTrack(current,2);return true;});
        shortcuts.addView(rootScreen.captionsButton,rootScreen.dp(48),rootScreen.dp(48));
        rootScreen.action(shortcuts,R.drawable.yt_sponsor,"SponsorBlock",()->{if(current.playDownload)rootScreen.preferences.sponsorSettings();else rootScreen.playback.phoneAction(4);});
        rootScreen.action(tools,R.drawable.yt_settings,"Player settings",()->playerTools(current));
        LinearLayout centre=transparentRow();
        boolean transportQueue=!current.playDownload || Playlist.instance().queueSize()>1;
        if(transportQueue){
            if(current.playDownload || rootScreen.flag("prev"))rootScreen.action(centre,R.drawable.yt_previous,"Previous",()->rootScreen.playback.phoneAction(0));
            else centre.addView(new Space(rootScreen.host),rootScreen.dp(48),rootScreen.dp(48));
            centre.addView(new Space(rootScreen.host),rootScreen.dp(24),1);
        }
        int size=rootScreen.dp(rootScreen.flag("compactPlayer")?48:56);
        centre.addView(rootScreen.transportUi.pause,size,size);
        if(transportQueue){
            centre.addView(new Space(rootScreen.host),rootScreen.dp(24),1);
            rootScreen.action(centre,R.drawable.yt_next,"Next",()->rootScreen.playback.phoneAction(2));
        }
        LinearLayout bottom=transparentRow();
        bottom.setOrientation(VERTICAL);
        LinearLayout line=transparentRow();
        rootScreen.transportUi.time.setSingleLine(true);
        line.addView(rootScreen.transportUi.time,new LayoutParams(0,-2,1));
        rootScreen.transportUi.displayedSpeed=playbackSpeed();
        TextView speed=rootScreen.transportUi.speedButton=rootScreen.label(rootScreen.host.getString(R.string.yt_playback_rate,Float.toString(rootScreen.transportUi.displayedSpeed)),14,Color.WHITE);
        speed.setGravity(Gravity.CENTER);
        speed.setMinWidth(rootScreen.dp(48));
        speed.setContentDescription("Playback speed "+rootScreen.transportUi.displayedSpeed);
        speed.setOnClickListener(v->speed(false));
        PhoneMotion.responsive(speed);
        rootScreen.transportUi.localChapters=chapterButton(null);
        line.addView(rootScreen.transportUi.localChapters,rootScreen.dp(48),rootScreen.dp(48));
        line.addView(speed,-2,rootScreen.dp(48));
        rootScreen.fullButton=rootScreen.icon(rootScreen.fullScreen?R.drawable.phone_watch_exit_full:R.drawable.phone_watch_full,
                rootScreen.fullScreen?"Exit full screen":"Full screen",()->rootScreen.playerWindow.fullScreen(!rootScreen.fullScreen));
        line.addView(rootScreen.fullButton,rootScreen.dp(48),rootScreen.dp(48));
        bottom.addView(line,-1,-2);
        bottom.addView(rootScreen.transportUi.seek,-1,rootScreen.dp(rootScreen.flag("compactPlayer")?22:32));
        rootScreen.spacer.bind(tools,centre,bottom);
    }

    List<ChapterItem> chapters(Video current){
        SuggestionsController suggestions=rootScreen.presenter.getController(SuggestionsController.class);
        return suggestions==null?Collections.emptyList():suggestions.chaptersFor(current);
    }

    ImageView chapterButton(PhoneCasting.CastPage origin){
        ImageView button=rootScreen.icon(R.drawable.yt_segment_chapter,"Chapters",()->openChapters(origin));
        button.setVisibility(GONE);
        if(Build.VERSION.SDK_INT>=26)button.setTooltipText("Chapters");
        return button;
    }

    private void openChapters(PhoneCasting.CastPage origin){
        boolean remote=origin!=null;
        PlaybackView player=rootScreen.presenter.getPlayer();
        Video current=remote?origin.currentVideo():player!=null?player.getVideo():null;
        if(current==null || remote && !origin.current(current))return;
        JSONObject snapshot=remote?origin.snapshot():null;
        List<ChapterItem> items=remote?NearbyTimeline.from(snapshot).chapters:chapters(current);
        if(items.isEmpty())return;
        long duration=remote?snapshot.optLong("duration"):player.getDurationMs();
        long position=remote?snapshot.optLong("position"):player.getPositionMs();
        String viewer=rootScreen.owner;
        List<String> labels=new ArrayList<>();
        int selected=-1;
        for(ChapterItem item:items){
            long start=item.getStartTimeMs();
            if(start>=duration)break;
            if(start<=position)selected=labels.size();
            String name=item.getTitle();
            if(TextUtils.isEmpty(name))name="Chapter "+(labels.size()+1);
            labels.add(PlaybackTime.compact(start)+"  "+name);
        }
        if(labels.isEmpty())return;
        rootScreen.menus.menu("Chapters",labels.toArray(new String[0]),selected,origin,0,i->{
            if(rootScreen.lockPanel!=null || !viewer.equals(rootScreen.sessionOwner()))return;
            long start=items.get(i).getStartTimeMs();
            if(remote){
                JSONObject state=NearbyLink.state();
                if(origin.current(current) && NearbyQueue.sameOccurrence(snapshot,state) &&
                        NearbyTimeline.known(snapshot)==NearbyTimeline.known(state) && start<state.optLong("duration"))
                    NearbyLink.transport(snapshot,"seek",start);
            }else if(!NearbyLink.casting() && player==rootScreen.presenter.getPlayer() && current==player.getVideo()
                    && items==chapters(current) && start<player.getDurationMs()){
                player.setPositionMs(start);
            }
        });
    }
}
