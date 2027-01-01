package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.graphics.Color;
import android.graphics.Typeface;
import android.os.SystemClock;
import android.text.TextUtils;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.LinearLayout.LayoutParams;
import android.widget.SeekBar;
import android.widget.TextView;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Playlist;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.controllers.PlayerUIController;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.manager.PlayerConstants;
import com.liskovsoft.smartyoutubetv2.common.app.views.PlaybackView;
import com.liskovsoft.smartyoutubetv2.common.utils.PlaybackTime;
import com.liskovsoft.smartyoutubetv2.common.utils.YourTubeMotion;
import com.liskovsoft.smartyoutubetv2.tv.R;
import com.liskovsoft.smartyoutubetv2.tv.ui.browse.PhoneCasting.CastTransport;
import java.util.Collections;
import java.util.Map;
import java.util.Objects;
import org.json.JSONObject;

import static android.view.View.GONE;
import static android.view.View.VISIBLE;
import static com.liskovsoft.smartyoutubetv2.tv.ui.browse.PhoneUi.INK;

/** Playback controls and periodic player state updates. */
final class PhoneTransport {
    private final PhoneScreen rootScreen;

    PhoneTransport(PhoneScreen rootScreen){
        this.rootScreen=rootScreen;
    }

    TextView title, time;
    TextView speedButton;
    PhoneAutoplay autoplayButton;
    boolean syncingAutoplay;
    float displayedSpeed;
    ImageView pause;
    TimelineSeek seek;
    ImageView localChapters;
    private long elapsedSecond=-1,durationSecond=-1;
    private String elapsedLabel;
    private ImageView compactToggle;

    String playbackAction(boolean playing){
        return rootScreen.host.getString(playing?androidx.leanback.R.string.lb_playback_controls_pause:
                androidx.leanback.R.string.lb_playback_controls_play);
    }
    void showPlayPause(boolean playing){
        String action=playbackAction(playing);
        if(!action.contentEquals(pause.getContentDescription())){
            pause.setImageResource(playing?R.drawable.yt_pause:R.drawable.yt_play);
            pause.setContentDescription(action);
            YourTubeMotion.enter(pause,0);
        }
    }

    @androidx.annotation.VisibleForTesting
    void updateControls(boolean remote, Video current, JSONObject state) {
        boolean watching=rootScreen.playback!=null && !remote;
        if(rootScreen.controlsState.bind(current, rootScreen.page, remote, rootScreen.compactTransport(), Playlist.instance().queueSize()>1,
                watching?rootScreen.watchPage.watchMetadata(current):null, watching?PhoneThreads.hiddenRevision:0,
                watching && rootScreen.presenter.getController(PlayerUIController.class).canToggleAutoplay())){
            controls(remote,current);
        }
        if(remote && rootScreen.castTransport!=null){
            // The video can recur with identical metadata. Keep the bar and any in-flight drag.
            rootScreen.castTransport.render(state);
            seek.setMarks(rootScreen.options.markers && state.optLong("duration")>0
                    ?NearbyTimeline.from(state).marks:Collections.emptyList(),0);
        }else if(!remote && rootScreen.playback!=null && seek!=null){
            seek.setMarks(rootScreen.options.markers?rootScreen.playback.phoneMarks():Collections.emptyList(),
                    rootScreen.options.markers?rootScreen.playback.phoneMarksRevision():0);
            if(localChapters!=null){
                PlaybackView player=rootScreen.presenter.getPlayer();
                localChapters.setVisibility(player!=null && player.getDurationMs()>0 &&
                        !rootScreen.watchPage.chapters(current).isEmpty()?VISIBLE:GONE);
            }
        }
    }

    void controls(boolean remote,Video current) {
        autoplayButton=null;
        rootScreen.castTransport=null;
        if(remote && !rootScreen.remotePlayer){
            rootScreen.playerWindow.closeDescription();
            if(rootScreen.playback!=null)rootScreen.playerWindow.resetWatchScroll();
            PlaybackView local=rootScreen.presenter.getPlayer();
            rootScreen.presenter.onPauseClicked();
            if(local!=null && local.getPlayWhenReady())local.setPlayWhenReady(false);
        }
        boolean switching=rootScreen.remotePlayer!=remote;
        rootScreen.remotePlayer=remote;
        if(rootScreen.playback!=null){
            rootScreen.navigationUi.showNav(remote);
            if(switching && rootScreen.pages.current!=null && rootScreen.page==0 && rootScreen.query.isEmpty() && !rootScreen.videos.isEmpty())rootScreen.feedWindow.renderWindow();
            if(remote && rootScreen.fullScreen)rootScreen.playerWindow.fullScreen(false);
            rootScreen.header.setVisibility(remote?VISIBLE:GONE);
            rootScreen.spacer.setVisibility(remote?GONE:VISIBLE);
            if(remote && rootScreen.castSlot.getParent()!=rootScreen.standardHeader){
                if(rootScreen.castSlot.getParent()!=null)((ViewGroup)rootScreen.castSlot.getParent()).removeView(rootScreen.castSlot);
                rootScreen.standardHeader.addView(rootScreen.castSlot,rootScreen.standardHeader.getChildCount()-1,new LayoutParams(rootScreen.dp(48),rootScreen.dp(48)));
            }
        }
        rootScreen.watchPage.commentPreview.clear();
        rootScreen.watchPage.like=rootScreen.watchPage.dislike=null;
        rootScreen.watchPage.subscription=null;
        compactToggle=null;
        boolean appearing=rootScreen.transport.getChildCount()==0;
        rootScreen.transport.removeAllViews();
        pause=localChapters=null;
        seek=null;
        title=time=speedButton=null;
        rootScreen.castBar=null;
        if(!remote && rootScreen.playback==null){
            if(!rootScreen.compactTransport() || current==null)return;
            LinearLayout bar=rootScreen.row();
            TextView restorePlayer=new QueueTitleView(rootScreen.host,current.getTitle(),rootScreen.largeText?16:14);
            restorePlayer.setContentDescription("Open player: "+current.getTitle());
            restorePlayer.setOnClickListener(v->rootScreen.playerWindow.restoreLocalPlayer());
            PhoneMotion.responsive(restorePlayer);
            bar.addView(restorePlayer,new LayoutParams(0,rootScreen.dp(52),1));
            ImageView toggle=rootScreen.icon(R.drawable.yt_pause,"Pause",()->{
                PlaybackView active=rootScreen.presenter.getPlayer();
                if(active!=null)active.togglePlaybackFromUser();
            });
            compactToggle=toggle;
            bar.addView(toggle,rootScreen.dp(48),rootScreen.dp(48));
            rootScreen.action(bar,R.drawable.phone_mini_close,"Close player",()->{
                PlaybackView active=rootScreen.presenter.getPlayer();
                if(active!=null){active.setPlayWhenReady(false);active.finishReally();}
                rootScreen.transport.removeAllViews();
                rootScreen.controlsState.invalidate();
            });
            rootScreen.transport.addView(bar,-1,-2);
            return;
        }
        if(current==null){
            if(rootScreen.spacer!=null)rootScreen.spacer.clearControls();
            return;
        }
        if(remote){
            if(rootScreen.spacer!=null)rootScreen.spacer.clearControls();
            title=new QueueTitleView(rootScreen.host,current.getTitle(),rootScreen.largeText?16:14);
            title.setTypeface(Typeface.DEFAULT_BOLD);
            title.setMaxLines(1);
        }else rootScreen.watchPage.watchDetails(current);
        PhoneCasting.CastTransport bound=remote?rootScreen.castingUi.new CastTransport():null;
        rootScreen.castTransport=bound;
        pause=rootScreen.icon(R.drawable.yt_pause,"Pause",()->{
            if(remote)bound.toggle();
            else rootScreen.playback.phoneAction(1);
        });
        time=rootScreen.label("",12,remote?INK:Color.WHITE);
        elapsedLabel=null;
        TimelineSeek timeline=new TimelineSeek(rootScreen.host,rootScreen.dp(2));
        seek=timeline;
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            private boolean dragging;
            private JSONObject dragStart;
            private PlaybackView dragPlayer;
            private Video dragVideo;
            private int beforeDrag;
            public void onStartTrackingTouch(SeekBar s){
                dragging=true;
                beforeDrag=s.getProgress();
                dragStart=remote?bound.rendered:null;
                dragPlayer=remote?null:rootScreen.presenter.getPlayer();
                dragVideo=dragPlayer!=null?dragPlayer.getVideo():null;
            }
            public void onProgressChanged(SeekBar s,int p,boolean user){
                if(user && !dragging && !timeline.touching)commit(s);
            }
            public void onStopTrackingTouch(SeekBar s){
                if(dragging && timeline.cancelled)s.setProgress(beforeDrag);
                if(dragging && !timeline.cancelled && (remote || dragPlayer!=null && dragPlayer==rootScreen.presenter.getPlayer()
                        && dragVideo==dragPlayer.getVideo()))commit(s);
                dragging=false;
                dragStart=null;
                dragPlayer=null;
                dragVideo=null;
            }
            private void commit(SeekBar s){
                if(s!=seek || remote!=NearbyLink.casting())return;
                if(remote){
                    JSONObject current=NearbyLink.state();
                    if(dragStart!=null && !NearbyQueue.sameOccurrence(dragStart,current))return;
                    long duration=current.optLong("duration");
                    if(duration>0)bound.send("seek",duration*s.getProgress()/10000);
                }
                else if(rootScreen.presenter.getPlayer()!=null && rootScreen.presenter.getPlayer().getDurationMs()>0) rootScreen.presenter.getPlayer().setPositionMs(rootScreen.presenter.getPlayer().getDurationMs()*s.getProgress()/10000);
            }
        });
        TimelineMarker.apply(seek,rootScreen.preferences);
        if(remote){
            ImageView thumb=new ImageView(rootScreen.host);
            thumb.setScaleType(ImageView.ScaleType.CENTER_CROP);
            rootScreen.videoCards.thumbnail(thumb,"https://i.ytimg.com/vi/"+current.videoId+"/mqdefault.jpg");
            SponsorBadge.bind(thumb,current.videoId,current.channelId);
            ImageView next=rootScreen.icon(R.drawable.yt_next,"Next",()->bound.send("next",0));
            rootScreen.castBar=new PhoneCastBar(rootScreen.host,rootScreen.dock,thumb,title,time,pause,next,
                    ()->rootScreen.queueUi.expandQueue(!rootScreen.expanded),()->rootScreen.castingUi.castNowPlaying(current));
            rootScreen.castBar.queue(rootScreen.castCount,rootScreen.expanded);
            rootScreen.transport.addView(rootScreen.castBar,-1,-2);
            rootScreen.transport.addView(seek,-1,rootScreen.dp(rootScreen.flag("compactPlayer")?22:28));
        }else rootScreen.watchPage.watchControls(current);
        if(appearing)YourTubeMotion.enter(rootScreen.transport,rootScreen.dp(10));
    }
    void syncMini(PlaybackView local,Video current,boolean remote){
        if(!remote && local instanceof com.liskovsoft.smartyoutubetv2.tv.ui.playback.PlaybackFragment && !rootScreen.flag("hideMini"))
            rootScreen.mini.sync((com.liskovsoft.smartyoutubetv2.tv.ui.playback.PlaybackFragment)local,current,
                    rootScreen.getPaddingTop()+rootScreen.dp(52),rootScreen.playerWindow.miniBottomInset(),rootScreen.options.markers);
        else rootScreen.mini.hide();
    }

    // Attachment owns the loop. Browser focus can request an immediate refresh without
    // starting a second loop. Background ticks still synchronise the media session.
    void start(){
        stop();
        rootScreen.post(tick);
    }

    void stop(){rootScreen.removeCallbacks(tick);}

    final Runnable tick=new Runnable() {
        public void run() {
            if(!rootScreen.isAttachedToWindow()) return;
            rootScreen.postDelayed(this,500);
            // A cast can be accepted after the phone locks or the app goes into the background.
            PlaybackView local=rootScreen.presenter.getPlayer();
            if(local instanceof com.liskovsoft.smartyoutubetv2.tv.ui.playback.PlaybackFragment)
                ((com.liskovsoft.smartyoutubetv2.tv.ui.playback.PlaybackFragment)local).syncPhoneMedia();
            if(rootScreen.getWindowVisibility()!=VISIBLE || !rootScreen.isShown() && !rootScreen.inPip)return;
            rootScreen.profileUi.watchTick(local);
            if(rootScreen.waitingForNetwork && rootScreen.hasWindowFocus() && SystemClock.elapsedRealtime()>=rootScreen.feedLoader.checkConnectionAt){
                rootScreen.feedLoader.checkConnectionAt=SystemClock.elapsedRealtime()+2000;
                if(!PhoneOffline.disconnected(rootScreen.host))rootScreen.feedLoader.networkRestored();
            }
            if(rootScreen.page==1 && rootScreen.pages.current!=null && rootScreen.pages.current.subscriptionRevision!=PhoneScreen.subscriptionRevision() && rootScreen.owner.equals(rootScreen.sessionOwner())){
                rootScreen.navigationUi.display(rootScreen.pages.current);
            }
            if(rootScreen.header.isShown())rootScreen.settingsUi.updateIcon.setVisibility(RepoUpdates.available(rootScreen.host).isEmpty()?GONE:VISIBLE);
            if(rootScreen.page==PhoneTabs.DOWNLOADS){
                // A metadata repair can finish while an earlier list read is in flight.
                // Let that read finish, then take the newest revision on the next tick.
                if(rootScreen.downloadPageUi.downloadsRevision!=PhoneDownloads.revision && (rootScreen.loading==null || rootScreen.loading.isDisposed()))rootScreen.downloadPageUi.downloadPage();
                for(Map.Entry<Video,DownloadOverlay> entry:rootScreen.downloadPageUi.transfers.entrySet())
                    entry.getValue().update(PhoneDownloads.status(entry.getKey()));
                rootScreen.downloadPageUi.bindDownloadStatus();
            }
            rootScreen.feedLoader.refreshFiltersIfChanged();
            boolean remote=NearbyLink.casting();
            Object session=remote?NearbyLink.castSession():null;
            if(!remote || session!=rootScreen.handoffSession){
                rootScreen.handoffSession=session;
                rootScreen.returningFromCast=rootScreen.castFallback=false;
            }
            if(remote && rootScreen.playback!=null && !rootScreen.castFallback && !rootScreen.inPip && rootScreen.lockPanel==null){
                // Never expose the player's compact recommendations as a second Home.
                // Wait for a foreground player, and leave the browser's scroll position intact.
                if(rootScreen.returningFromCast || !rootScreen.hasWindowFocus() || rootScreen.getWindowVisibility()!=VISIBLE)return;
                if(rootScreen.playback.returnToBrowserForCast()){
                    rootScreen.returningFromCast=true;
                    return;
                }
                rootScreen.castFallback=true;
            }
            rootScreen.castingUi.updateCastButton(rootScreen.cast,remote);
            if(rootScreen.channelUi.toolbarCast!=null)rootScreen.castingUi.updateCastButton(rootScreen.channelUi.toolbarCast,remote);
            JSONObject state=NearbyLink.state();
            JSONObject item=state.optJSONObject("current");
            Video current;
            if(remote)current=item==null?null:PhonePlaybackState.unpack(item);
            else current=local!=null && local.getVideo()!=null?local.getVideo():rootScreen.presenter.getVideo();
            if(rootScreen.playback!=null && !remote){
                // Profile can change autoplay while this singleInstance player is minimized.
                // Update the switch without rebuilding controls or interrupting a seek.
                if(autoplayButton!=null){
                    syncingAutoplay=true;
                    try{autoplayButton.setChecked(rootScreen.options.player.getPlaybackMode()==PlayerConstants.PLAYBACK_MODE_ALL);}
                    finally{syncingAutoplay=false;}
                }
            }
            if(rootScreen.playback!=null && !remote && speedButton!=null){
                float rate=rootScreen.watchPage.playbackSpeed();
                if(rate!=displayedSpeed){
                    displayedSpeed=rate;
                    speedButton.setText(rootScreen.host.getString(R.string.yt_playback_rate,Float.toString(rate)));
                    speedButton.setContentDescription("Playback speed "+rate);
                }
            }
            rootScreen.queueCurrent=(remote || rootScreen.playback!=null) && current!=null && !TextUtils.isEmpty(current.videoId)?current:null;
            PhonePlaybackState.Queue next=rootScreen.queueUi.queueState(remote?state:null);
            if(!next.matches(rootScreen.queueUi.renderedQueue))rootScreen.queueUi.renderQueue(next);
            else if(remote && rootScreen.queueUi.refreshPlayingRow!=null && rootScreen.queueCurrent!=null && rootScreen.queueUi.playingRow!=null &&
                    (rootScreen.queueCurrent.isAuthorVerified!=rootScreen.queueUi.playingRow.isAuthorVerified ||
                    !TextUtils.isEmpty(rootScreen.queueCurrent.author) && !Objects.equals(rootScreen.queueUi.playingRow.author,rootScreen.queueCurrent.author) ||
                    !TextUtils.isEmpty(rootScreen.queueCurrent.channelId) && !Objects.equals(rootScreen.queueUi.playingRow.channelId,rootScreen.queueCurrent.channelId))){
                rootScreen.queueUi.refreshPlayingRow.run();
            }
            if(rootScreen.mini!=null)syncMini(local,current,remote);
            updateControls(remote,current,state);
            if(rootScreen.castPage!=null)rootScreen.castPage.refresh(state);
            PlaybackView player=rootScreen.presenter.getPlayer();
            if(compactToggle!=null && player!=null){
                String action=playbackAction(player.getPlayWhenReady());
                if(!action.contentEquals(compactToggle.getContentDescription())){
                    compactToggle.setImageResource(player.getPlayWhenReady()?R.drawable.yt_pause:R.drawable.yt_play);
                    compactToggle.setContentDescription(action);
                }
            }
            rootScreen.queueUi.visibleDetails();
            if(rootScreen.queueUi.bars!=null){
                boolean moving=remote?NearbyLink.displayedPlaying(state) && !state.optBoolean("buffering")
                        && state.optBoolean("moving",true):player!=null && player.isPlaying();
                if(moving!=rootScreen.queueUi.bars.isActivated()){rootScreen.queueUi.bars.setActivated(moving);rootScreen.queueUi.bars.invalidate();}
            }
            if(pause==null || !remote && player==null) return;
            boolean playing=remote?rootScreen.castTransport!=null && rootScreen.castTransport.playing:player.getPlayWhenReady();
            long pos=Math.max(0,remote?state.optLong("position"):player.getPositionMs());
            long total=Math.max(0,remote?state.optLong("duration"):player.getDurationMs());
            if(!remote)showPlayPause(playing);
            if(!remote && rootScreen.spacer!=null){
                rootScreen.spacer.playing(playing);
                if(rootScreen.watchPage.subscription!=null){
                    boolean subscribed=player.getButtonState(R.id.action_subscribe)==1;
                    if(rootScreen.watchPage.subscription.isSelected()!=subscribed)rootScreen.watchUi.followStyle(rootScreen.watchPage.subscription,subscribed);
                }
                if(rootScreen.watchPage.like!=null){
                    rootScreen.watchPage.updateRating(rootScreen.watchPage.like,player.getButtonState(R.id.action_thumbs_up)==1);
                    rootScreen.watchPage.updateRating(rootScreen.watchPage.dislike,player.getButtonState(R.id.action_thumbs_down)==1);
                }
                boolean cc=player.getButtonState(R.id.lb_control_closed_captioning)==1;
                if(rootScreen.captionsButton!=null && !Boolean.valueOf(cc).equals(rootScreen.captionsButton.getTag())){
                    rootScreen.captionsButton.setTag(cc);
                    rootScreen.captionsButton.setImageResource(cc?R.drawable.yt_cc_on:R.drawable.yt_cc);
                    rootScreen.captionsButton.setContentDescription(cc?"Closed captions on":"Closed captions off");
                }
            }
            com.liskovsoft.smartyoutubetv2.common.app.models.playback.controllers.SponsorBlockController sb=
                    rootScreen.presenter.getController(com.liskovsoft.smartyoutubetv2.common.app.models.playback.controllers.SponsorBlockController.class);
            String label=remote || sb==null?"":sb.currentLabel(pos);
            if(elapsedSecond!=pos/1000 || durationSecond!=total/1000 || !label.equals(elapsedLabel)){
                elapsedSecond=pos/1000;
                durationSecond=total/1000;
                elapsedLabel=label;
                String clocks=rootScreen.getContext().getString(R.string.yt_ui_times,PlaybackTime.compact(pos),PlaybackTime.compact(total));
                String elapsed=rootScreen.getContext().getString(R.string.yt_ui_segment_times,clocks,label);
                if(!elapsed.contentEquals(time.getText()))time.setText(elapsed);
            }
            if(remote && !seek.isPressed())seek.setEnabled(total>0);
            if(!seek.isPressed()){
                int progress=total==0?0:(int)(10000*pos/total);
                int step=progress-seek.getProgress();
                if(android.os.Build.VERSION.SDK_INT>=24 && playing && step>0 && step<200 && YourTubeMotion.enabled(seek))
                    seek.setProgress(progress,true);
                else seek.setProgress(progress);
            }
        }
    };
}
