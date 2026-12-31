package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Dialog;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.text.TextUtils;
import android.view.GestureDetector;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.LinearLayout.LayoutParams;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Space;
import android.widget.TextView;
import com.bumptech.glide.Glide;
import com.liskovsoft.mediaserviceinterfaces.data.MediaGroup;
import com.liskovsoft.mediaserviceinterfaces.data.MediaItem;
import com.liskovsoft.mediaserviceinterfaces.data.MediaItemMetadata;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.controllers.CommentsController;
import com.liskovsoft.smartyoutubetv2.common.prefs.BlockedChannelData;
import com.liskovsoft.smartyoutubetv2.common.prefs.GeneralData;
import com.liskovsoft.smartyoutubetv2.common.prefs.PlayerTweaksData;
import com.liskovsoft.smartyoutubetv2.common.utils.PlaybackTime;
import com.liskovsoft.smartyoutubetv2.common.utils.YourTubeMotion;
import com.liskovsoft.smartyoutubetv2.tv.R;
import com.liskovsoft.smartyoutubetv2.tv.ui.browse.PhoneCards.CompactVideoRow;
import com.liskovsoft.smartyoutubetv2.tv.ui.browse.PhoneWatch.WatchInfo;
import com.liskovsoft.smartyoutubetv2.tv.ui.widgets.LoadingLogo;
import com.liskovsoft.youtubeapi.service.YouTubeServiceManager;
import io.reactivex.disposables.Disposable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.json.JSONObject;

import static android.view.View.GONE;
import static android.view.View.IMPORTANT_FOR_ACCESSIBILITY_AUTO;
import static android.view.View.IMPORTANT_FOR_ACCESSIBILITY_NO;
import static android.view.View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS;
import static android.view.View.LAYOUT_DIRECTION_RTL;
import static android.view.View.VISIBLE;
import static android.widget.LinearLayout.VERTICAL;
import static com.liskovsoft.smartyoutubetv2.tv.ui.browse.PhoneUi.INK;

/** Cast connection menu and the remote now-playing dialog. */
final class PhoneCasting {
    private final PhoneScreen rootScreen;

    PhoneCasting(PhoneScreen rootScreen){
        this.rootScreen=rootScreen;
    }

    FrameLayout castButton(CastIcon icon){
        FrameLayout slot=new FrameLayout(rootScreen.host);
        slot.addView(icon,new FrameLayout.LayoutParams(rootScreen.dp(25),rootScreen.dp(20),Gravity.CENTER));
        icon.setOnClickListener(null);
        icon.setClickable(false);
        icon.setFocusable(false);
        icon.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        slot.setFocusable(true);
        PhoneMotion.responsive(slot);
        slot.setOnClickListener(v->castMenu());
        updateCastButton(icon,NearbyLink.casting());
        return slot;
    }
    void updateCastButton(CastIcon icon,boolean active){
        icon.update(active && NearbyLink.online());
        String label=NearbyLink.retryPaused()?"Retry TV connection":
                active?(NearbyLink.online()?"Cast controls and remote":"Reconnecting to TV"):
                NearbyLink.hasPeer(rootScreen.host)?"Cast to YourTube":RemoteSetup.SCAN;
        View slot=(View)icon.getParent();
        if(slot!=null && !TextUtils.equals(slot.getContentDescription(),label))slot.setContentDescription(label);
    }
    PhoneRemote remoteCard;
    private void castMenu() {
        if(RemoteSetup.connecting(rootScreen.host) || NearbyLink.startingCast())return;
        if(GeneralData.instance(rootScreen.host).isChildModeEnabled()){rootScreen.notice("Linking is unavailable in child mode");return;}
        if(!NearbyLink.casting() && !NearbyLink.hasPeer(rootScreen.host)){
            RemoteSetup.scanCode(rootScreen.host);
            return;
        }
        if(!NearbyLink.online() && !NearbyLink.casting()){
            RemoteSetup.connect(rootScreen.host);
            return;
        }
        boolean active=NearbyLink.casting();
        String tv=NearbyLink.linkedTvName();
        Object session=NearbyLink.castSession();
        if(active && NearbyLink.remoteReady(session)){
            if(remoteCard!=null && remoteCard.isShowing())return;
            PhoneRemote card=new PhoneRemote(rootScreen.host,session,tv);
            remoteCard=card;
            card.setOnDismissListener(d->{if(remoteCard==card)remoteCard=null;});
            card.show();
            return;
        }
        rootScreen.menus.menu(!NearbyLink.online()?"Offline · Disconnect pauses the TV on reconnection":tv==null?"Watch on TV":tv,
                active?new String[]{"Disconnect device","Manage TV","Remote"}:
                        new String[]{tv==null?"Cast to linked TV":"Cast to "+tv,"Manage TV",RemoteSetup.SCAN,RemoteSetup.TV_CODE},i->{
            if(active && session!=NearbyLink.castSession())return;
            if(!active && i==0 && NearbyLink.casting()){castMenu();return;}
            if(active && i==2){
                if(NearbyLink.remoteReady(session)){castMenu();return;}
                rootScreen.notice(NearbyLink.online()?"Update YourTube on the TV to use Remote.":"Reconnect the TV to use Remote.");
                return;
            }
            if(i==3) RemoteSetup.connectCode(rootScreen.host);
            else if(i==2) RemoteSetup.scanCode(rootScreen.host);
            else if(i==1) NearbyLink.choose(rootScreen.host);
            else if(active && NearbyLink.casting()) NearbyLink.command("disconnect",null,0);
            else if(!active && !NearbyLink.casting()) RemoteSetup.connect(rootScreen.host);
        });
    }
    final class CastTransport {
        JSONObject rendered=NearbyLink.state();
        boolean playing;

        void render(JSONObject state){
            rendered=state;
            playing=NearbyLink.displayedPlaying(state);
            if(rootScreen.transportUi.pause!=null)rootScreen.transportUi.showPlayPause(playing);
        }

        void toggle(){
            if(this!=rootScreen.castTransport || !NearbyQueue.sameOccurrence(rendered,NearbyLink.state()))return;
            send(playing?"pause":"play",0);
            render(rendered);
        }

        boolean send(String action,long value){
            return this==rootScreen.castTransport && NearbyLink.transport(rendered,action,value);
        }
    }
    void castNowPlaying(Video video){
        if(!NearbyLink.casting() || !rootScreen.owner.equals(rootScreen.sessionOwner()) || rootScreen.lockPanel!=null)return;
        JSONObject item=NearbyLink.state().optJSONObject("current");
        if(item==null || !item.optString("id").equals(video.videoId)){
            rootScreen.notice("The TV video changed. Tap the current video again.");
            return;
        }
        if(rootScreen.castPage!=null && rootScreen.castPage.isShowing())return;
        rootScreen.castPage=new CastPage();
        rootScreen.castPage.setOwnerActivity(rootScreen.host);
        rootScreen.castPage.show();
        YourTubeMotion.page(rootScreen.castPage.watchPane,rootScreen.dp(32));
        PhoneNotice.queueWindow(rootScreen.castPage);
        rootScreen.castPage.refresh(NearbyLink.state());
    }

    // Now Playing borrows the existing queue so row actions always use the same TV session.
    final class CastPage extends Dialog {
        private final Object session=NearbyLink.castSession();
        private final String account=rootScreen.owner;
        private final LinearLayout body=rootScreen.row();
        private final LinearLayout queuePane=rootScreen.row();
        private final FrameLayout watchPane=new FrameLayout(rootScreen.host);
        private final PhoneQueueBar queueBar=new PhoneQueueBar(rootScreen.host,PhoneQueueBar.Placement.FLOATING,rootScreen.largeText,this::openQueue);
        private LinearLayout commentsPanel;
        private final List<Video> related=new ArrayList<>();
        private final LinearLayout recommendations=rootScreen.row();
        private final ScrollView content=new ScrollView(rootScreen.host){
            @Override protected void onScrollChanged(int x,int y,int oldX,int oldY){
                super.onScrollChanged(x,y,oldX,oldY);
                if(y>oldY)requestRows();
            }
        };
        private final TextView elapsed=rootScreen.label("",12,Color.WHITE);
        private final ImageView toggle,skip;
        private final LoadingLogo tvLoading = new LoadingLogo(rootScreen.host);
        private int tvBufferPercent;
        private final TimelineSeek progress=new TimelineSeek(rootScreen.host,rootScreen.dp(3));
        private final ImageView chapterButton=rootScreen.watchPage.chapterButton(this);
        private JSONObject displayed,dragStart;
        private CastTransport dragTransport;
        private boolean dragging;
        private LinearLayout votes;
        private TextView castHeading;
        private boolean metadataKnown,shownPlaying;
        private long ratingRevision;
        private final io.reactivex.disposables.CompositeDisposable requests=new io.reactivex.disposables.CompositeDisposable();
        private LinearLayout threads,discussionCard;
        private int observedHidden=PhoneThreads.hiddenRevision;

        private void updatePreview(){
            if(observedHidden==PhoneThreads.hiddenRevision)return;
            observedHidden=PhoneThreads.hiddenRevision;
            if(discussionCard==null || discussionCard.getChildCount()<2)return;
            View preview=discussionCard.getChildAt(discussionCard.getChildCount()-1);
            if(preview.getTag() instanceof String && PhoneThreads.hidden(rootScreen.host).contains(preview.getTag()))
                discussionCard.removeView(preview);
        }
        private Video video;
        private ImageView artwork;
        private Disposable metadataRequest;
        private CommentsController discussion;
        private Dialog videoOptions;

        private final PhonePlayerOverlay player;
        private final CastIcon sessionIcon=new CastIcon(rootScreen.host);
        private final LinearLayout root;
        private boolean collapsing;
        private PhoneCollapse castCollapse;
        private PhoneCollapse prepareCastCollapse(){
            if(castCollapse!=null)return castCollapse;
            Rect target=rootScreen.castBar==null || rootScreen.expanded?null:rootScreen.castBar.thumbnailIn(root);
            if(target==null || target.top<=player.getTop() || target.bottom>root.getHeight()){
                // The expanded queue borrows the dock until the dialog closes.
                int x=root.getLayoutDirection()==LAYOUT_DIRECTION_RTL
                        ?root.getWidth()-root.getPaddingRight()-rootScreen.dp(82):root.getPaddingLeft()+rootScreen.dp(10);
                int y=Math.max(player.getTop(),root.getHeight()-root.getPaddingBottom()-rootScreen.dp(PhoneNavigation.NAV_HEIGHT_DP+76));
                target=new Rect(x,y,x+rootScreen.dp(72),y+rootScreen.dp(41));
            }
            castCollapse=PhoneCollapse.cast(root,player,queuePane.getVisibility()==VISIBLE?queuePane:watchPane,
                    target,this::finishCastCollapse,()->castCollapse=null);
            return castCollapse;
        }

        private void collapseToMini(){
            if(collapsing || !isShowing())return;
            collapsing=true;
            if(root.getHeight()==0 || !player.isShown() || player.getWidth()==0)finishCastCollapse();
            else prepareCastCollapse().finish(true);
        }

        private void finishCastCollapse(){
            // The queue borrows the dock. Keep it in this dialog until the last animation frame.
            boolean goHome=valid() && !rootScreen.feedWindow.homeFeed();
            if(rootScreen.expanded && !rootScreen.queueUi.queueOnCastPage())rootScreen.queueUi.expandQueue(false);
            dismiss();
            if(goHome)rootScreen.navigationUi.selectPage(0);
        }

        void updateQueueBar(){
            if(commentsPanel!=null && commentsPanel.getVisibility()==VISIBLE){
                queueBar.setVisibility(GONE);
                return;
            }
            if(rootScreen.castCount==null){
                queueBar.setVisibility(GONE);
                return;
            }
            queueBar.setVisibility(VISIBLE);
            if(rootScreen.queueUi.renderedQueue!=queueBar.getTag()){
                queueBar.setTag(rootScreen.queueUi.renderedQueue);
                queueBar.bindCast(rootScreen.castCount,rootScreen.queueUi.renderedQueue);
            }
        }
        private void openQueue(){
            if(collapsing || !current(video) || rootScreen.castCount==null || rootScreen.queueUi.queueOnCastPage())return;
            if(rootScreen.dock.isResizing())rootScreen.dock.finish(true);
            ((ViewGroup)rootScreen.dock.getParent()).removeView(rootScreen.dock);
            queuePane.addView(rootScreen.dock,-1,-1);
            watchPane.setVisibility(GONE);
            queuePane.setVisibility(VISIBLE);
            rootScreen.queueUi.expandQueue(true);
            if(rootScreen.queueUi.queueOnCastPage() && NearbyLink.state().optBoolean("fullQueue")){
                int index=NearbyLink.state().optInt("queuePosition")-1;
                if(index>=0 && index<rootScreen.queueRows.getChildCount()){
                    rootScreen.queueUi.pendingRowHeight=rootScreen.queueUi.queueHeight();
                    rootScreen.queueUi.pendingQueueOffset=index*rootScreen.queueUi.pendingRowHeight;
                }
            }
        }
        void restoreDock(){
            queuePane.removeView(rootScreen.dock);
            LinearLayout parent=(LinearLayout)rootScreen.navStrip.getParent();
            parent.addView(rootScreen.dock,parent.indexOfChild(rootScreen.navStrip),new LayoutParams(-1,-2));
            queuePane.setVisibility(GONE);
            watchPane.setVisibility(VISIBLE);
        }

        CastPage(){
            super(rootScreen.host,android.R.style.Theme_Material_NoActionBar);
            getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
            getWindow().clearFlags(android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            NearbyLink.routeVolumeKeys(this);
            toggle=rootScreen.icon(R.drawable.yt_play,"Play",()->{
                if(current(video) && rootScreen.castTransport!=null && displayed!=null &&
                        NearbyQueue.sameOccurrence(displayed,NearbyLink.state())){
                    rootScreen.castTransport.send(shownPlaying?"pause":"play",0);
                    refresh(NearbyLink.state());
                }
            });
            skip=rootScreen.icon(R.drawable.yt_next,"Next",()->{
                if(current(video) && rootScreen.castTransport!=null && displayed!=null &&
                        NearbyQueue.sameOccurrence(displayed,NearbyLink.state()))rootScreen.castTransport.send("next",0);
            });
            PhoneCastLayout layout=new PhoneCastLayout(rootScreen.host,watchPane,queuePane,rootScreen.queueUi::sizeQueue,
                    elapsed,progress,toggle,skip);
            root=layout;
            player=layout.player;
            artwork=layout.artwork;
            LinearLayout bar=rootScreen.watchPage.transparentRow();
            rootScreen.action(bar,R.drawable.phone_watch_collapse,"Collapse player",this::collapseToMini);
            TextView heading=rootScreen.label("Playing on TV",14,Color.WHITE);
            heading.setSingleLine(true);
            heading.setTypeface(Typeface.DEFAULT_BOLD);
            heading.setPadding(0,0,0,0);
            tvLoading.setVisibility(GONE);
            tvLoading.setContentDescription("Loading on TV");
            tvLoading.setProgressSource(() -> tvBufferPercent);
            LinearLayout status=layout.status;
            status.addView(tvLoading,rootScreen.dp(32),rootScreen.dp(32));
            status.addView(heading,new LayoutParams(0,-2,1));
            bar.addView(status,new LayoutParams(0,-2,1));
            bar.addView(chapterButton,rootScreen.dp(48),rootScreen.dp(48));
            bar.addView(castButton(sessionIcon),rootScreen.dp(48),rootScreen.dp(48));
            rootScreen.action(bar,R.drawable.phone_card_more,"Video options",()->{
                if(current(video))rootScreen.videoActions.more(video,"",true);
            });
            layout.controls.addView(bar,0,new FrameLayout.LayoutParams(-1,rootScreen.dp(48)));
            progress.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
                public void onStartTrackingTouch(SeekBar s){
                    dragging=true;
                    dragStart=displayed;
                    dragTransport=rootScreen.castTransport;
                }
                public void onProgressChanged(SeekBar s,int p,boolean user){
                    // Touch seeks commit on release. Keyboard and accessibility actions
                    // remain available even after a disabled bar lost its last ACTION_UP.
                    if(user && !dragging && !progress.touching)seekTo(displayed,rootScreen.castTransport,p);
                }
                public void onStopTrackingTouch(SeekBar s){
                    if(dragging && !progress.cancelled)seekTo(dragStart,dragTransport,s.getProgress());
                    progress.cancelled=false;
                    dragging=false;
                    dragStart=null;
                    dragTransport=null;
                    if(valid())refresh(NearbyLink.state());
                }
            });
            attachSeeks(player);
            body.setOrientation(VERTICAL);
            body.setGravity(Gravity.TOP);
            content.addView(body,-1,-2);
            layout.addDetails(content,queueBar);
            queuePane.setOrientation(VERTICAL);
            queuePane.setGravity(Gravity.BOTTOM);
            queuePane.setVisibility(GONE);
            recommendations.setOrientation(VERTICAL);
            recommendations.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->requestRows());
            player.onPull(new PhoneVideoFrame.Pull(){
                public boolean enabled(){return !collapsing && isShowing();}
                public void drag(float distance){
                    if(enabled())prepareCastCollapse().drag(distance);
                }
                public void finish(boolean minimize){
                    if(minimize)collapseToMini();
                    else if(castCollapse!=null)castCollapse.finish(false);
                }
            });
            setContentView(root);
        }
        @Override public void onWindowFocusChanged(boolean focused){
            super.onWindowFocusChanged(focused);
            // The dialog can regain focus after Home without the activity receiving focus.
            if(focused && isShowing())PhoneNotice.foreground(rootScreen.host);
        }
        // Buttons and the accessible timeline receive touches first. A pull cancels this detector.
        @android.annotation.SuppressLint("ClickableViewAccessibility")
        private void attachSeeks(PhonePlayerOverlay player){
            GestureDetector taps=new GestureDetector(rootScreen.host,new PlayerTaps(player,rootScreen::flag){
                JSONObject start;
                CastTransport source;
                Video tapped;
                @Override void firstTap(){start=displayed;source=rootScreen.castTransport;tapped=video;}
                @Override public boolean onSingleTapConfirmed(MotionEvent event){
                    return !collapsing && current(tapped) && start!=null && displayed!=null &&
                            start.optInt("queuePosition",-1)==displayed.optInt("queuePosition",-1) &&
                            player.isShown() && player.performClick();
                }
                @Override boolean sameVideo(){
                    return !collapsing && current(video) && start!=null && NearbyLink.online()
                            && source!=null && source==rootScreen.castTransport && NearbyQueue.sameOccurrence(start,NearbyLink.state());
                }
                @Override boolean jump(int seconds,boolean repeating){
                    JSONObject state=NearbyLink.state();
                    long duration=state.optLong("duration");
                    if(!sameVideo() || duration<=0)return false;
                    // The receiver can discover a live stream before the phone gets metadata.
                    if(repeating && (video.isLive || NearbyLink.isLive(state)))return false;
                    long from=NearbyLink.seekOrigin(state);
                    // Wait for the TV to acknowledge the last seek instead of building a backlog.
                    if(repeating && from!=state.optLong("position"))return true;
                    long target=Math.max(0,Math.min(duration,from+seconds*1000L));
                    if(target==from || !source.send("seek",target))return false;
                    if(!repeating)player.reveal(true);
                    return feedback(from,target,duration);
                }
            });
            player.setOnTouchListener((view,event)->taps.onTouchEvent(event));
        }

        private void seekTo(JSONObject start,CastTransport source,int value){
            JSONObject state=NearbyLink.state();
            long duration=state.optLong("duration");
            if(start!=null && source!=null && source==rootScreen.castTransport && duration>0 &&
                    current(video) && NearbyQueue.sameOccurrence(start,state))
                source.send("seek",duration*value/10000);
        }

        void trackOptions(Dialog dialog){
            videoOptions=dialog;
            dialog.setOnDismissListener(ignored->{if(videoOptions==dialog)videoOptions=null;});
        }
        boolean holdsQueue(){return rootScreen.dock.getParent()==queuePane;}
        void showRating(String id,int state){
            if(votes==null || !current(video) || !id.equals(video.videoId))return;
            ratingRevision++;
            rootScreen.queueUi.paintVotes(votes,state);
        }
        Video currentVideo(){return video;}
        JSONObject snapshot(){return displayed;}
        boolean valid(){
            return session!=null && session==NearbyLink.castSession() && rootScreen.lockPanel==null
                    && account.equals(rootScreen.owner) && account.equals(rootScreen.sessionOwner()) && isShowing();
        }
        boolean current(Video target){
            JSONObject item=NearbyLink.state().optJSONObject("current");
            return target!=null && video==target && valid() && item!=null && target.videoId.equals(item.optString("id"));
        }
        void refresh(JSONObject state){
            JSONObject item=state.optJSONObject("current");
            if(!valid() || item==null || item.optString("id").isEmpty()){dismiss();return;}
            boolean newVideo=video==null || !video.videoId.equals(item.optString("id"));
            if(newVideo)bind(PhonePlaybackState.unpack(item));
            else if(castHeading!=null){
                String receiver=item.optString("title");
                JSONObject previous=displayed==null?null:displayed.optJSONObject("current");
                if(!TextUtils.isEmpty(receiver) && (previous==null || !receiver.equals(previous.optString("title")))){
                    String title=PhonePlaybackState.castTitle(video.videoId,receiver,video.title);
                    if(!TextUtils.equals(title,video.title)){
                        video.title=title;
                        castHeading.setText(title);
                    }
                }
            }
            updateCastButton(sessionIcon,true);
            updateQueueBar();
            updatePreview();
            skip.setEnabled(PhoneCastBar.canSkip(state));
            skip.setAlpha(skip.isEnabled()?1f:.38f);
            shownPlaying=NearbyLink.displayedPlaying(state);
            boolean loading=state.optBoolean("buffering");
            tvBufferPercent=loading ? state.optInt("bufferPercent",0) : state.optBoolean("moving") ? 100 : 0;
            tvLoading.setVisibility(loading && shownPlaying ? VISIBLE : GONE);
            player.playing(shownPlaying && !loading);
            String label=rootScreen.transportUi.playbackAction(shownPlaying);
            if(!TextUtils.equals(toggle.getContentDescription(),label)){
                toggle.setImageResource(shownPlaying?R.drawable.yt_pause:R.drawable.yt_play);
                toggle.setContentDescription(label);
            }
            long pos=Math.max(0,state.optLong("position")),total=state.optLong("duration");
            String stamp=total>0?PlaybackTime.compact(pos)+" / "+PlaybackTime.compact(total):PlaybackTime.compact(pos);
            if(!TextUtils.equals(stamp,elapsed.getText()))elapsed.setText(stamp);
            if(displayed!=null && !NearbyQueue.sameOccurrence(displayed,state))player.clearSeek();
            // Queue revisions can change without changing the playing item.
            if(newVideo || displayed!=null && displayed.optInt("queuePosition",-1)!=state.optInt("queuePosition",-1))
                player.reveal(true);
            displayed=state;
            if(dragging && (total<=0 || dragStart==null || !NearbyQueue.sameOccurrence(dragStart,state))){
                // A disabled SeekBar need not deliver onStopTrackingTouch.
                dragging=false;
                dragStart=null;
                dragTransport=null;
                progress.cancelled=true;
            }
            NearbyTimeline timeline=NearbyTimeline.from(state);
            progress.setMarks(rootScreen.options.markers && total>0?timeline.marks:Collections.emptyList(),0);
            chapterButton.setVisibility(total>0 && !timeline.chapters.isEmpty()?VISIBLE:GONE);
            progress.setEnabled(total>0);
            if(!dragging)progress.setProgress(total<=0?0:(int)(10000L*Math.min(pos,total)/total));
        }
        private void clearVideo(){
            if(videoOptions!=null){videoOptions.dismiss();videoOptions=null;}
            if(metadataRequest!=null){metadataRequest.dispose();metadataRequest=null;}
            if(discussion!=null){discussion.onFinish();discussion=null;}
            Glide.with(rootScreen.host.getApplicationContext()).clear(artwork);
            requests.clear();
            content.removeCallbacks(appendRows);
            related.clear();
            recommendations.removeAllViews();
            if(commentsPanel!=null){
                watchPane.removeView(commentsPanel);
                commentsPanel=null;
                content.setVisibility(VISIBLE);
                content.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_AUTO);
            }
            threads=discussionCard=votes=null;
            castHeading=null;
            metadataKnown=false;
            body.removeAllViews();
            video=null;
        }
        @Override public void dismiss(){
            if(castCollapse!=null)castCollapse.reset();
            if(rootScreen.dock.getParent()==queuePane){
                // A disconnect can close the dialog partway through a pull gesture.
                if(rootScreen.dock.isResizing())rootScreen.dock.finish(false);
                else rootScreen.queueUi.expandQueue(false);
            }
            if(rootScreen.castPage==this)rootScreen.castPage=null;
            clearVideo();
            super.dismiss();
        }
        private void bind(Video target){
            clearVideo();
            video=target;
            content.scrollTo(0,0);
            // On short split-screen windows the frame can be shallower than 16:9.
            // Let the view letterbox instead of cutting the title or faces out of the image.
            String base="https://i.ytimg.com/vi/"+target.videoId+"/";
            Glide.with(rootScreen.host).load(base+"hq720.jpg").fitCenter()
                    .error(Glide.with(rootScreen.host).load(base+"mqdefault.jpg").fitCenter()).into(artwork);
            Runnable openChannel=()->{
                if(current(target)){dismiss();rootScreen.watchPage.showChannel(target);}
            };
            WatchInfo info=rootScreen.watchUi.new WatchInfo(body,target,openChannel);
            castHeading=info.heading;
            LinearLayout actions=rootScreen.watchUi.rail(body);
            ChannelPicture avatar=new ChannelPicture(rootScreen.host);
            avatar.bind(target,target.getAuthor());
            avatar.setContentDescription("Open channel "+target.getAuthor());
            avatar.setOnClickListener(v->openChannel.run());
            avatar.setVisibility(TextUtils.isEmpty(target.getAuthor())?GONE:VISIBLE);
            PhoneMotion.responsive(avatar);
            actions.addView(avatar,rootScreen.dp(36),rootScreen.dp(36));
            TextView follow=rootScreen.watchUi.chip("",0,()->{});
            follow.setVisibility(GONE);
            rootScreen.watchUi.addFollow(actions,follow);
            actions.addView(new Space(rootScreen.host),new LayoutParams(rootScreen.dp(6),1,1));
            if(!GeneralData.instance(rootScreen.host).isChildModeEnabled()){
                votes=rootScreen.watchPage.transparentRow();
                for(boolean up:new boolean[]{true,false}){
                    rootScreen.watchUi.action(votes,up?R.drawable.phone_watch_like:R.drawable.phone_watch_dislike,
                            up?"Like":"Dislike",()->{
                                if(current(target))rootScreen.queueUi.castVote(target,up);
                            });
                }
                rootScreen.queueUi.paintVotes(votes,rootScreen.queueUi.queueRatings.get(target.videoId));
                actions.addView(votes,-2,rootScreen.dp(48));
            }
            rootScreen.watchUi.action(actions,R.drawable.phone_watch_share,"Share",()->{
                if(current(target))rootScreen.videoActions.shareVideo(target);
            });
            if(!GeneralData.instance(rootScreen.host).isChildModeEnabled() && !rootScreen.flag("hide.Save to playlist"))
                rootScreen.watchUi.action(actions,R.drawable.yt_action_save,"Save",()->{
                    if(current(target) && !GeneralData.instance(rootScreen.host).isChildModeEnabled())rootScreen.videoActions.savePlaylist(target,false);
                });
            rootScreen.watchUi.action(actions,R.drawable.yt_action_more,"More options",()->{
                if(current(target))rootScreen.videoActions.more(target,"",true);
            });
            updateQueueBar();
            TextView status=rootScreen.label("Loading description and comments…",15,INK);
            body.addView(status,-1,rootScreen.dp(52));
            PhoneMotion.revealIfPending(status);
            long initialRating=ratingRevision;
            metadataRequest=YouTubeServiceManager.instance().getMediaItemService().getMetadataObserve(target.videoId)
                    .subscribeOn(io.reactivex.schedulers.Schedulers.io()).firstOrError()
                    .observeOn(io.reactivex.android.schedulers.AndroidSchedulers.mainThread())
                    .subscribe(data->{
                        if(!current(target))return;
                        if(!TextUtils.isEmpty(data.getVideoId()) && !target.videoId.equals(data.getVideoId())){
                            retry(status,target);return;
                        }
                        body.removeView(status);
                        metadataKnown=true;
                        target.isLive=data.isLive();
                        target.isUpcoming=data.isUpcoming();
                        if(!TextUtils.isEmpty(data.getTitle())){
                            target.title=PhonePlaybackState.castTitle(target.videoId,target.title,data.getTitle());
                            info.heading.setText(target.title);
                        }
                        if(!TextUtils.isEmpty(data.getChannelId()))target.channelId=data.getChannelId();
                        if(!TextUtils.isEmpty(data.getAuthor()))target.author=data.getAuthor();
                        if(!TextUtils.isEmpty(data.getAuthorImageUrl()))target.authorImageUrl=data.getAuthorImageUrl();
                        target.isAuthorVerified|=data.isAuthorVerified();
                        if(!TextUtils.isEmpty(target.getAuthor())){
                            avatar.bind(target,target.getAuthor());
                            avatar.setContentDescription("Open channel "+target.getAuthor());
                            avatar.setVisibility(VISIBLE);
                            if(!TextUtils.isEmpty(target.channelId) && !GeneralData.instance(rootScreen.host).isChildModeEnabled()
                                    && YouTubeServiceManager.instance().getSignInService().isSigned()){
                                bindFollow(follow,target,data.isSubscribed());
                                follow.setVisibility(VISIBLE);
                            }
                        }
                        if(votes!=null && ratingRevision==initialRating)rootScreen.queueUi.showQueueRating(target.videoId,data.getLikeStatus());
                        info.update(target,data);
                        rootScreen.watchUi.bindHandle(info.creator,target,data,requests);
                        details(data,info);
                    },error->{if(current(target))retry(status,target);});
        }
        private void bindFollow(TextView button,Video target,boolean subscribed){
            rootScreen.watchUi.followStyle(button,subscribed);
            button.setEnabled(true);
            button.setOnClickListener(v->{
                if(!current(target))return;
                rootScreen.menus.menu(target.getAuthor(),ChannelSubscription.choices(subscribed),-1,this,0,i->{
                    if(i!=0 || !current(target) || GeneralData.instance(rootScreen.host).isChildModeEnabled()
                            || !YouTubeServiceManager.instance().getSignInService().isSigned())return;
                    button.setEnabled(false);
                    SubscriptionButton.bind(button,subscribed,true);
                    requests.add(ChannelSubscription.toggle(target.channelId,subscribed)
                            .subscribe(()->{
                                rootScreen.channelUi.channelsRevision=-1;
                                if(current(target))bindFollow(button,target,!subscribed);
                            },error->{
                                if(current(target)){bindFollow(button,target,subscribed);rootScreen.notice("Couldn’t update subscription");}
                            }));
                });
            });
        }
        private void retry(TextView status,Video target){
            status.animate().cancel();
            status.setAlpha(1f);
            status.setVisibility(VISIBLE);
            status.setText(R.string.yt_cast_retry_details);
            status.setOnClickListener(v->{if(current(target))bind(target);});
            PhoneMotion.responsive(status);
        }
        private VideoTimestamps.Seek timestampSeek(){
            Video target=video;
            return millis->{
                JSONObject state=displayed;
                if(state!=null && current(target) && VideoTimestamps.inRange(millis,state.optLong("duration")))
                    NearbyLink.transport(state,"seek",millis);
            };
        }

        private void details(MediaItemMetadata data,WatchInfo info){
            if(!TextUtils.isEmpty(data.getDescription())){
                LinearLayout panel=rootScreen.watchPage.transparentRow();
                panel.setOrientation(VERTICAL);
                panel.setVisibility(GONE);
                TextView expand=rootScreen.label(rootScreen.host.getString(R.string.yt_cast_description_less),15,Color.WHITE);
                expand.setTypeface(Typeface.DEFAULT_BOLD);
                expand.setMinHeight(rootScreen.dp(48));
                info.description(v->{
                    if(panel.getParent()!=body)return;
                    boolean open=panel.getVisibility()!=VISIBLE;
                    panel.setVisibility(open?VISIBLE:GONE);
                    if(open)content.post(()->{if(panel.getParent()==body && panel.isShown())scrollToDetail(panel);});
                });
                expand.setOnClickListener(v->panel.setVisibility(GONE));
                PhoneMotion.responsive(expand);
                panel.addView(expand,-1,-2);
                TextView description=rootScreen.label(data.getDescription(),14,INK);
                VideoTimestamps.bind(description,timestampSeek());
                description.setMaxLines(Integer.MAX_VALUE);
                description.setLineSpacing(0,1.12f);
                description.setPadding(rootScreen.dp(12),0,rootScreen.dp(12),rootScreen.dp(8));
                panel.addView(description,-1,-2);
                body.addView(panel,new LayoutParams(-1,-2));
            }
            discussionPreview(data);
            showRelated(data);
        }
        private void discussionPreview(MediaItemMetadata data){
            if(rootScreen.flag("hideChat"))return;
            CommentPreview preview=new CommentPreview(rootScreen.host,rootScreen.largeText,rootScreen.options.highContrast,timestampSeek());
            discussionCard=preview.box;
            LayoutParams card=new LayoutParams(-1,-2);
            card.setMargins(rootScreen.dp(12),rootScreen.dp(12),rootScreen.dp(12),rootScreen.dp(12));
            body.addView(discussionCard,card);
            if(TextUtils.isEmpty(data.getCommentsKey())){
                TextView unavailable=rootScreen.label("Comments unavailable for this video",14,INK);
                unavailable.setPadding(rootScreen.dp(12),0,rootScreen.dp(12),rootScreen.dp(12));
                discussionCard.addView(unavailable,-1,-2);
                return;
            }
            Video target=video;
            discussion=new CommentsController(rootScreen.host,data);
            preview.load(target.videoId,data.getCommentsKey(),discussion,requests);
            discussionCard.setOnClickListener(v->{
                if(!current(target))return;
                boolean firstOpen=commentsPanel==null;
                openDiscussionPanel();
                if(firstOpen)new PhoneThreads(threads,discussion.inlineComments(),timestampSeek());
            });
            PhoneMotion.responsive(discussionCard);
        }
        // The header handles drags only. TalkBack and keyboard users have the labelled Close button.
        @android.annotation.SuppressLint("ClickableViewAccessibility")
        private void openDiscussionPanel(){
            if(commentsPanel==null){
                commentsPanel=rootScreen.row();
                commentsPanel.setOrientation(VERTICAL);
                commentsPanel.setGravity(Gravity.TOP);
                commentsPanel.setClickable(true);
                CommentHeader.attach(commentsPanel,rootScreen.largeText,this::collapseDiscussion);
                ScrollView list=new com.liskovsoft.smartyoutubetv2.common.utils.MenuScrollView(rootScreen.host);
                threads=rootScreen.row();
                threads.setOrientation(VERTICAL);
                threads.setPadding(rootScreen.dp(4),rootScreen.dp(8),rootScreen.dp(4),rootScreen.dp(20));
                list.addView(threads,-1,-2);
                commentsPanel.addView(list,new LayoutParams(-1,0,1));
                watchPane.addView(commentsPanel,-1,-1);
            }
            // Keep the covered scroll view out of focus and layout. Resizing the panel
            // or hiding its preview must not clamp the saved details scroll position.
            content.setVisibility(GONE);
            content.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
            queueBar.setVisibility(GONE);
            commentsPanel.setTranslationY(0);
            commentsPanel.setVisibility(VISIBLE);
            setDiscussionExpanded(true);
        }
        private void scrollToDetail(View target){
            int top=target.getTop();
            if(YourTubeMotion.enabled(content))content.smoothScrollTo(0,top);
            else content.scrollTo(0,top);
        }
        boolean waitingForMetadata(Video item){return video==item && !metadataKnown;}
        boolean owns(Video item){
            if(item==video)return true;
            if(rootScreen.queueUi.queueOnCastPage() && (rootScreen.queueUi.queueItems.containsKey(item) || item==rootScreen.queueUi.playingRow))return true;
            for(Video suggestion:related)if(item==suggestion)return true;
            return false;
        }
        boolean currentAction(Video item){
            return current(video) && owns(item);
        }
        private void showRelated(MediaItemMetadata data){
            if(video==null || GeneralData.instance(rootScreen.host).isChildModeEnabled()
                    || PlayerTweaksData.instance(rootScreen.host).isSuggestionsDisabled())return;
            Set<String> seen=new HashSet<>();
            seen.add(video.videoId);
            BlockedChannelData blocked=BlockedChannelData.instance(rootScreen.host);
            List<MediaGroup> groups=data.getSuggestions();
            if(groups!=null)for(MediaGroup group:groups){
                if(group==null || (group.getType()!=MediaGroup.TYPE_SUGGESTIONS
                        && group.getType()!=MediaGroup.TYPE_RECOMMENDED))continue;
                List<MediaItem> items=group.getMediaItems();
                if(items==null)continue;
                for(MediaItem item:items)addRelated(item,seen,blocked);
            }
            if(related.isEmpty())addRelated(data.getNextVideo(),seen,blocked);
            if(related.isEmpty())return;
            body.addView(recommendations,-1,-2);
            appendRows.run();
        }
        private void addRelated(MediaItem item,Set<String> seen,BlockedChannelData blocked){
            // A compact Next card may lack the shelf's Shorts or blocked channel metadata.
            if(item==null || TextUtils.isEmpty(item.getVideoId())
                    || TextUtils.isEmpty(item.getTitle()) || !TextUtils.isEmpty(item.getPlaylistId())
                    || (item.getType()!=MediaItem.TYPE_VIDEO && item.getType()!=MediaItem.TYPE_MUSIC)
                    || !seen.add(item.getVideoId())
                    || item.isUpcoming() || item.isShorts() && rootScreen.options.player.isSkipShortsEnabled())return;
            Video next=Video.from(item);
            if(blocked.containsChannel(next.channelId,next.getAuthor()))return;
            related.add(next);
        }
        private void requestRows(){
            if(recommendations.getChildCount()>=related.size()
                    || body.getHeight()>content.getScrollY()+content.getHeight()+rootScreen.dp(200))return;
            content.removeCallbacks(appendRows);
            content.post(appendRows);
        }
        // Inflate only a few thumbnails ahead of the scroll position.
        private final Runnable appendRows=()->{
            int start=recommendations.getChildCount();
            for(int i=start;i<Math.min(start+5,related.size());i++){
                Video item=related.get(i);
                CompactVideoRow line=new CompactVideoRow(rootScreen.host);
                line.setTag(item.videoId);
                rootScreen.videoCards.bind(line,item,null,null,rootScreen.showProgress,rootScreen.largeText);
                Runnable options=()->{if(currentAction(item))rootScreen.videoActions.more(item);};
                ImageView more=rootScreen.icon(R.drawable.phone_card_more,"Options for "+item.title,options);
                more.setPadding(rootScreen.dp(15),rootScreen.dp(15),rootScreen.dp(15),rootScreen.dp(15));
                line.addView(more,rootScreen.dp(48),rootScreen.dp(48));
                PhoneMotion.responsive(line);
                line.setOnClickListener(v->{if(currentAction(item))NearbyLink.queueVideo("open",item);});
                line.setOnLongClickListener(v->{options.run();return true;});
                recommendations.addView(line,-1,-2);
            }
        };
        private void setDiscussionExpanded(boolean expanded){
            discussionCard.setSelected(expanded);
            // The preview is the first row of the full thread, not an additional comment.
            View last=discussionCard.getChildAt(discussionCard.getChildCount()-1);
            if(last!=null && last.getTag() instanceof String)last.setVisibility(expanded?View.INVISIBLE:VISIBLE);
        }
        private boolean collapseDiscussion(){
            if(commentsPanel==null || commentsPanel.getVisibility()!=VISIBLE)return false;
            updatePreview();
            commentsPanel.animate().cancel();
            commentsPanel.setVisibility(GONE);
            // A fold or resize can reflow the text above the hidden comment card.
            // Restore its viewport offset after the details have their new dimensions.
            View card=discussionCard;
            int oldTop=card.getTop();
            int offset=oldTop-content.getScrollY();
            if(offset<content.getHeight() && offset+card.getHeight()>0){
                content.addOnLayoutChangeListener(new View.OnLayoutChangeListener(){
                    @Override public void onLayoutChange(View view,int l,int t,int r,int b,int ol,int ot,int or,int ob){
                        view.removeOnLayoutChangeListener(this);
                        if(card==discussionCard && card.getTop()!=oldTop && !card.isSelected())
                            content.scrollTo(0,card.getTop()-offset);
                    }
                });
            }
            content.setVisibility(VISIBLE);
            content.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_AUTO);
            setDiscussionExpanded(false);
            updateQueueBar();
            return true;
        }
        @Override public void onBackPressed(){
            if(rootScreen.queueUi.queueOnCastPage())rootScreen.queueUi.expandQueue(false);
            else if(!collapseDiscussion())super.onBackPressed();
        }
    }
}
