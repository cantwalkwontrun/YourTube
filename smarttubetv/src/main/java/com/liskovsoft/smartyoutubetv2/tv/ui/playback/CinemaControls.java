package com.liskovsoft.smartyoutubetv2.tv.ui.playback;

import com.liskovsoft.smartyoutubetv2.common.utils.PlaybackTime;
import com.liskovsoft.smartyoutubetv2.tv.ui.browse.VerifiedUploader;
import com.liskovsoft.smartyoutubetv2.common.utils.YourTubeMotion;
import com.liskovsoft.smartyoutubetv2.tv.ui.browse.TvVideoActions;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.os.SystemClock;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.*;
import android.view.accessibility.AccessibilityManager;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityEvent;
import android.widget.*;
import androidx.leanback.widget.PlaybackSeekDataProvider;
import com.bumptech.glide.Glide;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Playlist;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.controllers.*;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.SeekBarSegment;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.PlaybackPresenter;
import com.liskovsoft.smartyoutubetv2.common.prefs.*;
import com.liskovsoft.smartyoutubetv2.common.utils.YourTubeDialog;
import com.liskovsoft.smartyoutubetv2.tv.R;
import com.liskovsoft.smartyoutubetv2.tv.ui.browse.CastIcon;
import com.liskovsoft.smartyoutubetv2.tv.ui.browse.NearbyLink;
import com.liskovsoft.smartyoutubetv2.tv.ui.browse.FeedOptions;
import java.util.*;
import static android.view.KeyEvent.*;
import static android.view.ViewGroup.LayoutParams.*;

/** A single D-pad cursor keeps the focused card stable during phone queue updates. */
// Created only in code with required runtime dependencies. No XML inflation.
@android.annotation.SuppressLint("ViewConstructor")
final class CinemaControls extends FrameLayout {
    private enum Mode { MAIN, SPEED, TIMELINE, SEEK, QUEUE, CAST }
    private Mode mode=Mode.MAIN;
    private final PlaybackActivity host;
    private final PlaybackFragment player;
    private final Playlist list=Playlist.instance();
    private final CastIcon icon;
    private final LinearLayout buttons, picker, strip;
    private final TextView title, elapsed, duration, heading, hint;
    private final ImageView preview;
    private final Timeline timeline;
    private final Runnable tick=this::update;
    private final AccessibilityManager accessibility;
    private final FeedOptions prefs;
    private int previousImportance;
    private View coveredPlayer;
    private float unit;
    private long last, seekTo;
    private int action=1, rate, cursor, previewToken;
    private final android.util.SparseBooleanArray consumed=new android.util.SparseBooleanArray();
    // Retain ownership of old releases, but only the latest press can act or delay hiding.
    private int activeKey=-1;
    private final PlayerData playerData;
    private final PlayerTweaksData tweaks;
    private final boolean[] allowed={true,true,true,true,true,true,true,true,true};
    private final List<String> queueIds=new ArrayList<>();
    private long queueRevision=-1, queueDuration, durationCheckedAt;
    private boolean partialDuration, resumeAfterSeek, directSeek;
    private long previewPauseRevision;
    private int occurrence, firstVisible=-1;
    private String renderedCards;
    private final List<View> cardViews=new ArrayList<>();
    private final List<View> actionViews=new ArrayList<>();
    private final List<View> rateViews=new ArrayList<>();
    private String signature, playingId;
    private Video moving, selected;
    private static final int WHITE=Color.WHITE, RED=0xffff0033;
    private boolean showingQueue() {return mode==Mode.QUEUE;}
    private boolean timelineFocused() {return mode==Mode.TIMELINE || mode==Mode.SEEK;}
    private int px(int n) {return Math.round(unit*n);}

    CinemaControls(PlaybackActivity host, PlaybackFragment player) {
        super(host);
        this.host=host;
        this.player=player;
        playerData=PlayerData.instance(host);
        tweaks=PlayerTweaksData.instance(host);
        accessibility=(AccessibilityManager)host.getSystemService(android.content.Context.ACCESSIBILITY_SERVICE);
        prefs=new FeedOptions(host);
        unit=prefs.factor(host);
        setVisibility(GONE);
        LinearLayout top=row();
        ImageView logo=new ImageView(host);
        logo.setImageResource(R.mipmap.yourtube_wordmark);
        logo.setContentDescription("YourTube");
        logo.setScaleType(ImageView.ScaleType.FIT_CENTER);
        top.addView(logo,px(163),px(42));
        top.addView(new android.view.View(host),weight());
        icon=new CastIcon(host);
        top.addView(icon,px(72),px(52));
        top.setPadding(px(32),px(12),px(32),px(26));
        top.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,prefs.highContrast?new int[]{Color.BLACK,0xee000000}:new int[]{0xee000000,0xbb000000,0}));
        addView(top,new LayoutParams(MATCH_PARENT,px(106),Gravity.TOP));
        LinearLayout bottom=row();
        bottom.setOrientation(LinearLayout.VERTICAL);
        bottom.setGravity(Gravity.CENTER_HORIZONTAL);
        bottom.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,prefs.highContrast?
                new int[]{0,Color.BLACK,Color.BLACK,Color.BLACK,Color.BLACK,Color.BLACK}:
                new int[]{0,0xb8000000,0xd9000000,0xf6000000}));
        bottom.setPadding(px(36),px(76),px(36),px(30));
        preview=new ImageView(host);
        bottom.addView(preview,px(240),px(135));
        title=text("",30);
        bottom.addView(title,MATCH_PARENT,px(54));
        picker=row();
        picker.setGravity(Gravity.CENTER);
        picker.setAccessibilityDelegate(new RowScroll(true));
        bottom.addView(picker,MATCH_PARENT,px(60));
        LinearLayout bar=row();
        elapsed=text("",18);
        duration=text("",18);
        for (TextView stamp:new TextView[]{elapsed,duration}) {
            stamp.setBackgroundColor(0xe0101115);
            stamp.setPadding(px(6),px(3),px(6),px(3));
        }
        timeline=new Timeline();
        // The timeline exposes both times as one accessible control.
        elapsed.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        duration.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        bar.addView(elapsed);
        bar.addView(timeline,weight());
        bar.addView(duration);
        bottom.addView(bar,MATCH_PARENT,px(48));
        buttons=row();
        bottom.addView(buttons,MATCH_PARENT,px(66));
        LinearLayout info=row();
        heading=text("",20);
        hint=text("",16);
        info.addView(heading,weight());
        info.addView(hint);
        bottom.addView(info,MATCH_PARENT,px(48));
        strip=row();
        strip.setAccessibilityDelegate(new RowScroll(false));
        strip.setClipChildren(false);
        strip.setClipToPadding(false);
        strip.setPadding(px(9),px(5),px(9),px(5));
        bottom.addView(strip,MATCH_PARENT,WRAP_CONTENT);
        addView(bottom,new LayoutParams(MATCH_PARENT,WRAP_CONTENT,Gravity.BOTTOM));
    }

    boolean needsRefresh() {
        FeedOptions fresh=new FeedOptions(host);
        return prefs.highContrast!=fresh.highContrast || prefs.reduceMotion!=fresh.reduceMotion || prefs.layout!=fresh.layout || prefs.text!=fresh.text || prefs.margin!=fresh.margin ||
            prefs.knob!=fresh.knob || prefs.timeout!=fresh.timeout || prefs.tile!=fresh.tile || unit!=fresh.factor(host);
    }

    private void readButtons() {
        allowed[0]=tweaks.isPlayerButtonEnabled(PlayerTweaksData.PLAYER_BUTTON_PREVIOUS);
        allowed[1]=tweaks.isPlayerButtonEnabled(PlayerTweaksData.PLAYER_BUTTON_PLAY_PAUSE);
        allowed[2]=tweaks.isPlayerButtonEnabled(PlayerTweaksData.PLAYER_BUTTON_NEXT);
        // Playback speed stays visible in the compact player. The optional legacy
        // speed, queue and content-block buttons configure the advanced row.
        allowed[4]=tweaks.isPlayerButtonEnabled(PlayerTweaksData.PLAYER_BUTTON_SUBTITLES);
        allowed[5]=!GeneralData.instance(host).isChildModeEnabled();
        allowed[7]=tweaks.isPlayerButtonEnabled(PlayerTweaksData.PLAYER_BUTTON_VIDEO_INFO);
        action=allowed[1]?1:3;
    }

    private LinearLayout row() {
        LinearLayout row=new LinearLayout(host);
        row.setGravity(Gravity.CENTER_VERTICAL);
        return row;
    }
    private LinearLayout.LayoutParams weight() {return new LinearLayout.LayoutParams(0,MATCH_PARENT,1);}
    private TextView text(String value,int size) {
        TextView v=new TextView(host);
        v.setText(value);

        v.setTextSize(TypedValue.COMPLEX_UNIT_PX,px(size)*prefs.font());
        v.setTextColor(WHITE);
        v.setIncludeFontPadding(false);
        v.setSingleLine();
        v.setEllipsize(TextUtils.TruncateAt.END);
        v.setGravity(Gravity.CENTER_VERTICAL);
        v.setTypeface(Typeface.DEFAULT_BOLD);
        return v;
    }
    private void label(TextView view,String value) {
        if (!TextUtils.equals(view.getText(),value)) view.setText(value);
    }

    private GradientDrawable box(int colour,int stroke,int radius) {
        GradientDrawable bg=new GradientDrawable();
        bg.setColor(colour);
        bg.setCornerRadius(px(radius));
        if (stroke!=0) bg.setStroke(px(prefs.highContrast?4:3),stroke);
        return bg;
    }
    private static boolean connected(PlaybackActivity host) {
        RemoteController r=PlaybackPresenter.instance(host).getController(RemoteController.class);
        return r!=null && r.ownsCastQueue();
    }
    private boolean locked() {return connected(host) || GeneralData.instance(host).isChildModeEnabled();}
    private static void sync(PlaybackActivity host) {
        PlaybackPresenter p=PlaybackPresenter.instance(host);
        SuggestionsController c=p.getController(SuggestionsController.class);
        if (c!=null && p.getPlayer()!=null && p.isEngineInitialized()) c.refreshPlaybackQueue();
    }
    static void recommendation(PlaybackActivity host,Video video,Runnable more) {
        if (connected(host) || GeneralData.instance(host).isChildModeEnabled()) {more.run();return;}
        TvVideoActions shortcuts=new TvVideoActions(host,video,null,()->{});
        java.util.List<String> actions=new java.util.ArrayList<>(java.util.Arrays.asList("Play next","Add to queue"));
        shortcuts.appendSaves(actions);
        shortcuts.append(actions);
        actions.add("More video options");
        new YourTubeDialog.Builder(host).setTitle(video.getTitle()).setItems(
            actions.toArray(new String[0]),(d,i)->{
                if (i==actions.size()-1) {more.run();return;}
                if (shortcuts.handle(actions.get(i)))return;
                if (connected(host) || GeneralData.instance(host).isChildModeEnabled()) return;
                boolean ok=Playlist.instance().schedule(video,i==0);
                if (ok) sync(host);
                Toast.makeText(host,ok?"Queue updated":"Already playing",Toast.LENGTH_SHORT).show();
            }).show();
    }
    // ExoPlayer can defer acknowledgement until audio starts again.
    private String speedVideo;
    private float requestedSpeed;
    private long requestedAt;
    private float displaySpeed() {
        float actual=player.getSpeed();
        if (!CinemaPolicy.pendingSpeed(requestedSpeed,actual,
                player.getVideo()!=null && TextUtils.equals(speedVideo,player.getVideo().videoId),
                SystemClock.uptimeMillis()-requestedAt)) requestedSpeed=0;
        return requestedSpeed>0?requestedSpeed:actual;
    }
    private String speed(float value) {
        String label=String.format(Locale.UK,"%.2f",value);
        if (label.endsWith(".00")) label=label.substring(0,label.length()-3);
        else if (label.endsWith("0")) label=label.substring(0,label.length()-1);
        return label+"×";
    }
    private boolean captionHoldEnabled() {
        return tweaks.isButtonLongClickEnabled() && !GeneralData.instance(host).isOkButtonLongPressDisabled();
    }

    private void chip(LinearLayout parent,String label,boolean focus,int width,int drawable,int index,String description) {
        List<View> views=parent==buttons?actionViews:rateViews;
        int slot=parent==buttons?index:index-1;
        boolean create=slot>=views.size();
        if (parent==buttons && !allowed[index]) {
            if (create) views.add(null);
            return;
        }
        TextView v;
        if (create) {
            v=text(label,19);
            v.setGravity(Gravity.CENTER);
            v.setFocusable(true);
            v.setAccessibilityDelegate(new AccessibilityDelegate() {
                @Override public void onInitializeAccessibilityNodeInfo(View view, AccessibilityNodeInfo info) {
                    super.onInitializeAccessibilityNodeInfo(view,info);
                    info.setClassName(Button.class.getName());
                    if (parent==buttons && index==4) info.addAction(new AccessibilityNodeInfo.AccessibilityAction(
                            view.isLongClickable()?AccessibilityNodeInfo.ACTION_LONG_CLICK:AccessibilityNodeInfo.ACTION_CLICK,
                            "Subtitle options"));
                }
            });
            v.setOnClickListener(view->{
                if (view.isShown()) activate(parent,index,false);
            });
            if (parent==buttons && index==4 && captionHoldEnabled())
                v.setOnLongClickListener(view->{
                    if (!view.isShown()) return false;
                    activate(parent,index,true);
                    return true;
                });
            views.add(v);
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(px(width),px(54));
            lp.setMargins(px(4),0,px(4),0);
            parent.addView(v,lp);
        } else v=(TextView)views.get(slot);
        if (!create && v.isActivated()==focus && TextUtils.equals(description,v.getContentDescription())) return;
        boolean animate=focus && !v.isActivated();
        v.setText(label);
        v.setContentDescription(description);
        v.setActivated(focus);
        if (parent==buttons) v.setSelected(focus);
        v.setTextColor(focus?Color.BLACK:WHITE);
        if (drawable!=0) {
            android.graphics.drawable.Drawable glyph=androidx.core.content.ContextCompat.getDrawable(host,drawable).mutate();
            glyph.setTint(focus?Color.BLACK:WHITE);
            int size=px(label.isEmpty()?31:27);
            glyph.setBounds(0,0,size,size);
            v.setCompoundDrawables(glyph,null,null,null);
            v.setCompoundDrawablePadding(label.isEmpty()?0:px(9));
            int inset=label.isEmpty()?(px(width)-size)/2:Math.max(px(4),
                    (px(width)-size-px(9)-Math.round(v.getPaint().measureText(label)))/2);
            v.setPadding(inset,0,0,0);
        }
        v.setBackground(box(focus?WHITE:prefs.highContrast?Color.BLACK:0x880f1014,
                prefs.highContrast && !focus?0xff989898:0,28));
        if (animate) YourTubeMotion.select(v);
    }

    private boolean validTarget() {
        return getVisibility()==VISIBLE && !host.isFinishing() && player.isEngineInitialized() &&
                player.getVideo()!=null && TextUtils.equals(playingId,player.getVideo().videoId);
    }

    private void resetInteraction() {
        activeKey=-1;
        moving=null;
        directSeek=false;
        last=SystemClock.uptimeMillis();
    }

    private void activate(LinearLayout parent,int index,boolean held) {
        if (!validTarget() || parent==picker && mode!=Mode.SPEED || parent==buttons && !allowed[index]) return;
        resetInteraction();
        if (parent==buttons) {
            if (mode==Mode.SEEK) {
                // Play must toggle the state shown on the button, even when the preview paused it.
                if (index==1) resumeAfterSeek=false;
                finishSeek(false);
            }
            mode=Mode.MAIN;
            action=index;
        } else {
            mode=Mode.SPEED;
            rate=index;
        }
        accept(held);
        update();
    }

    private com.liskovsoft.smartyoutubetv2.tv.ui.browse.PlayingBars currentBars;
    private long snapshotRevision=-1;
    private List<Video> snapshot=Collections.emptyList();
    private List<Video> queueItems() {
        if (snapshotRevision!=list.revision()){
            snapshot=list.getAll();
            snapshotRevision=list.revision();
        }
        return snapshot;
    }
    private void controls(int count, boolean pause, boolean cast) {
        boolean create=actionViews.isEmpty();
        boolean main=mode==Mode.MAIN;
        boolean cc=player.getButtonState(R.id.lb_control_closed_captioning)==1;
        float shownSpeed=displaySpeed();
        String speed=speed(shownSpeed);
        chip(buttons,"",main && action==0,56,R.drawable.yt_previous,0,"Previous video");
        chip(buttons,"",main && action==1,56,pause?R.drawable.yt_pause:R.drawable.yt_play,1,pause?"Pause":"Play");
        chip(buttons,"",main && action==2,56,R.drawable.yt_next,2,"Next video");
        chip(buttons,speed,main && action==3,120,R.drawable.yt_speed,3,"Playback speed "+speed.replace("×"," times"));
        chip(buttons,"",main && action==4,56,cc?R.drawable.yt_cc_on:R.drawable.yt_cc,4,cc?"Subtitles on":"Subtitles off");
        chip(buttons,"",main && action==5,56,R.drawable.yt_sponsor,5,"SponsorBlock, segments and submissions");
        chip(buttons,"",main && action==6,56,R.drawable.yt_settings,6,"Advanced controls");
        chip(buttons,"",main && action==7,56,R.drawable.yt_pref_info,7,"Video details and transcript");
        if (create) buttons.addView(new Space(host),weight());
        chip(buttons,(cast?"Phone queue  ":"Queue  ")+count,main && action==8,227,R.drawable.yt_queue,8,(cast?"Read only phone queue, ":"Queue, ")+count+(count==1?" video":" videos"));
        if (mode==Mode.SPEED) {
            int start=CinemaPolicy.speedStart(rate);
            for (int i=1;i<=12;i++) {
                String label=speed(i*.25f);
                boolean applied=Math.abs(shownSpeed-i*.25f)<.001f;
                chip(picker,(applied?"✓ ":"")+label,i==rate,106,0,i,label.replace("×"," times")+(applied?", applied":""));
                // The cursor can preview a different speed before OK confirms it.
                View option=rateViews.get(i-1);
                option.setSelected(applied);
                option.setVisibility(i>=start && i<start+7?VISIBLE:GONE);
            }
            rateViews.get(rate-1).requestFocus();
        } else if (main) {
            View v=actionViews.get(action);
            if (v!=null) v.requestFocus();
        } else if (timelineFocused()) timeline.requestFocus();
        else if (mode==Mode.CAST) icon.requestFocus();
    }

    private String videoTitle(Video item,int i) {
        return TextUtils.isEmpty(item.getTitle())?"Video "+(i+1)+"  ·  Loading details…":item.getTitle();
    }

    private void selectCard(int index, Video item, boolean hold) {
        List<Video> items=queueItems();
        if (!validTarget() || !showingQueue() || index>=items.size() || items.get(index)!=item ||
                list.revision()!=queueRevision || locked()) return;
        activeKey=-1;
        cursor=index;
        selected=item;
        last=SystemClock.uptimeMillis();
        edit(hold);
        update();
    }

    private void cards(List<Video> items,boolean cast) {
        label(hint,cast?"Read only · Edit on phone":locked()?"":moving==null?"Hold OK to reorder   ·   OK for options":"Move left or right   ·   OK to finish");
        int visible=4-prefs.tile;
        int start=CinemaPolicy.queueStart(cursor,items.size(),visible);
        boolean editable=!locked();
        StringBuilder key=new StringBuilder().append(queueRevision).append(':').append(start)
                .append(':').append(editable).append(':').append(cast)
                .append(':').append(items.isEmpty() && tweaks.isSuggestionsDisabled());
        for (int i=start;i<Math.min(start+visible,items.size());i++) {
            Video item=items.get(i);
            key.append(':').append(item.getAuthor()).append(':').append(item.isAuthorVerified).append(':').append(item.getSecondTitle());
            key.append(':').append(item.getTitle()).append(':').append(item.getCardImageUrl()).append(':').append(item.getDurationMs());
        }
        if (!key.toString().equals(renderedCards)) {
            renderedCards=key.toString();
            firstVisible=start;
            currentBars=null;
            cardViews.clear();
            buildCards(items,start,visible,editable,cast);
        }
        if (currentBars!=null) currentBars.setActivated(player.isPlaying());
        if (items.isEmpty() && !strip.hasFocus() && host.hasWindowFocus()) strip.getChildAt(0).requestFocus();
        for (int i=0;i<cardViews.size();i++) {
            View card=cardViews.get(i);
            boolean active=firstVisible+i==cursor;
            if (active!=card.isSelected() || (moving!=null)!=card.isActivated() || card.getBackground()==null) {
                card.setSelected(active);
                card.setActivated(moving!=null);
                if (editable) {
                    card.setClickable(moving==null || active);
                    card.setLongClickable(moving==null);
                }
                card.setBackground(box(prefs.highContrast?Color.BLACK:0x44000000,active?(moving==null?WHITE:RED):0,14));
            }
            if (active && !card.hasFocus() && host.hasWindowFocus()) card.requestFocus();
        }
    }

    private void buildCards(List<Video> items,int start,int visible,boolean editable,boolean cast) {
        strip.removeAllViews();
        if (items.isEmpty()) {
            TextView empty=text(tweaks.isSuggestionsDisabled()?"Queue empty":"Queue empty   ·   Down for recommendations",19);
            empty.setFocusable(true);
            strip.addView(empty,MATCH_PARENT,px(70));
            return;
        }
        int height=Math.min(px(154),Math.max(px(80),(getWidth()-px(100))*9/16/visible));
        for(int i=start;i<start+visible;i++) {
            LinearLayout card=row();
            card.setOrientation(LinearLayout.VERTICAL);
            card.setPadding(px(8),px(8),px(8),px(6));
            strip.addView(card,new LinearLayout.LayoutParams(0,WRAP_CONTENT,1));
            if (i>=items.size()) continue;
            Video v=items.get(i);
            int index=i;
            cardViews.add(card);
            card.setFocusable(true);
            YourTubeMotion.responsive(card,true);
            card.setContentDescription((i==list.currentPosition()-1?"Current video, ":"")+(i+1)+" of "+items.size()+", "+videoTitle(v,i)+
                    (v.getDurationMs()>0?", "+PlaybackTime.padded(v.getDurationMs()):"")+(cast?", edit on phone":""));
            if (editable) {
                card.setOnClickListener(view->selectCard(index,v,false));
                card.setOnLongClickListener(view->{selectCard(index,v,true);return true;});
                card.setAccessibilityDelegate(new AccessibilityDelegate() {
                    @Override public void onInitializeAccessibilityNodeInfo(View view,AccessibilityNodeInfo info) {
                        super.onInitializeAccessibilityNodeInfo(view,info);
                        if (view.isClickable()) info.addAction(new AccessibilityNodeInfo.AccessibilityAction(
                                AccessibilityNodeInfo.ACTION_CLICK,moving==null?"Queue options":"Finish moving"));
                        if (view.isLongClickable()) info.addAction(new AccessibilityNodeInfo.AccessibilityAction(
                                AccessibilityNodeInfo.ACTION_LONG_CLICK,"Move in queue"));
                    }
                });
            }
            FrameLayout frame=new FrameLayout(host);
            frame.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
            ImageView image=new ImageView(host);
            image.setScaleType(ImageView.ScaleType.CENTER_CROP);
            image.setBackground(box(0xff242529,0,9));
            image.setClipToOutline(true);
            frame.addView(image,MATCH_PARENT,MATCH_PARENT);
            String url=v.getCardImageUrl();
            com.liskovsoft.smartyoutubetv2.tv.ui.browse.SponsorBadge.bind(image,v.videoId,v.channelId);
            Glide.with(host).load(TextUtils.isEmpty(url)?"https://i.ytimg.com/vi/"+v.videoId+"/hqdefault.jpg":url).centerCrop().into(image);
            if (i==list.currentPosition()-1) {
                currentBars=new com.liskovsoft.smartyoutubetv2.tv.ui.browse.PlayingBars(host);
                frame.addView(currentBars,new LayoutParams(px(30),px(26),Gravity.BOTTOM|Gravity.END));
            } else if (v.getDurationMs()>0) {
                TextView badge=text(PlaybackTime.padded(v.getDurationMs()),15);
                badge.setBackground(box(0xe6000000,0,5));
                badge.setPadding(px(6),0,px(6),0);
                frame.addView(badge,new LayoutParams(WRAP_CONTENT,px(26),Gravity.BOTTOM|Gravity.END));
            }
            card.addView(frame,MATCH_PARENT,height);
            TextView caption=text(videoTitle(v,i),18);
            caption.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
            caption.setSingleLine(false);
            caption.setLines(2);
            caption.setMinimumHeight(px(48));
            caption.setEllipsize(TextUtils.TruncateAt.END);
            card.addView(caption,MATCH_PARENT,WRAP_CONTENT);
            com.liskovsoft.smartyoutubetv2.tv.ui.browse.CardMetadata meta=
                    new com.liskovsoft.smartyoutubetv2.tv.ui.browse.CardMetadata(v);
            String byline=meta.channel.isEmpty()?meta.views:meta.views.isEmpty()?meta.channel:meta.channel+" ∙ "+meta.views;
            TextView detail=text(byline,15);
            detail.setText(VerifiedUploader.mark(byline,meta.channel.length(),meta.verified));
            detail.setTypeface(Typeface.DEFAULT);
            detail.setTextColor(com.liskovsoft.smartyoutubetv2.tv.ui.browse.CardMetadata.CHANNEL);
            detail.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
            detail.setMinimumHeight(px(23));
            card.addView(detail,MATCH_PARENT,WRAP_CONTENT);
            if(!byline.isEmpty())card.setContentDescription(card.getContentDescription()+", "+byline+
                    (meta.verified && !meta.channel.isEmpty() ? ", "+getContext().getString(R.string.queue_verified_channel) : ""));
        }
    }

    private int timeoutMillis() {
        int seconds=playerData.getUiHideTimeoutSec();
        int recommended=0;
        if (accessibility!=null && android.os.Build.VERSION.SDK_INT>=29 && seconds>0) {
            recommended=accessibility.getRecommendedTimeoutMillis(CinemaPolicy.timeoutMillis(seconds,0,false),
                    AccessibilityManager.FLAG_CONTENT_CONTROLS | AccessibilityManager.FLAG_CONTENT_TEXT);
        }
        return CinemaPolicy.timeoutMillis(seconds,recommended,accessibility!=null && accessibility.isTouchExplorationEnabled());
    }

    private void update() {
        removeCallbacks(tick);
        if (getVisibility()!=VISIBLE) return;
        if (!player.isEngineInitialized() || player.getVideo()==null || host.isFinishing()) {close();return;}
        if (CinemaPolicy.expireMillis(SystemClock.uptimeMillis()-last,timeoutMillis(),
                player.isPlaying() || resumeAfterSeek,moving!=null || activeKey!=-1 || mode==Mode.SEEK || mode==Mode.SPEED,host.hasWindowFocus())) {close();return;}
        Video current=player.getVideo();
        if (!TextUtils.equals(current.videoId,playingId)) {
            activeKey=-1;
            playingId=current.videoId;
            if (timelineFocused() || mode==Mode.SPEED) mode=Mode.MAIN;
            requestedSpeed=0;
            resumeAfterSeek=directSeek=false;
            previewToken++;
            moving=selected=null;
            cursor=Math.max(0,list.currentPosition()-1);
            signature=null;
        }
        boolean cast=connected(host);
        RemoteController receiver=PlaybackPresenter.instance(host).getController(RemoteController.class);
        icon.updateReceiver(receiver);
        icon.setBackground(mode==Mode.CAST?box(0xff383b44,WHITE,12):null);
        if (cast || GeneralData.instance(host).isChildModeEnabled()) moving=null;
        long total=player.getDurationMs(), pos=mode==Mode.SEEK?seekTo:player.getPositionMs();
        label(duration,total>0?PlaybackTime.padded(total):current.isLive?"Live":"–:––");
        if (mode==Mode.SEEK && total>0) {
            seekTo=pos=CinemaPolicy.seek(seekTo,0,total);
        } else if (mode==Mode.SEEK) {
            finishSeek(false);
            pos=player.getPositionMs();
        } else if (mode==Mode.TIMELINE && total<=0) {
            activeKey=-1;
            mode=Mode.MAIN;
        }
        timeline.setEnabled(total>0);
        timeline.setFocusable(total>0);
        timeline.setClickable(total>0);
        timeline.setContentDescription(total>0?"Seek, "+PlaybackTime.padded(pos)+" of "+PlaybackTime.padded(total):
                (current.isLive?"Live, ":"")+PlaybackTime.padded(pos)+", seeking unavailable");
        com.liskovsoft.smartyoutubetv2.common.app.models.playback.controllers.SponsorBlockController sb=
                PlaybackPresenter.instance(host).getController(com.liskovsoft.smartyoutubetv2.common.app.models.playback.controllers.SponsorBlockController.class);
        elapsed.setMaxWidth(Math.max(px(96),getWidth()/3));
        label(elapsed,PlaybackTime.padded(pos)+(sb==null?"":sb.currentLabel(pos)));
        String name=current.getTitleFull();
        // A YourTube link shares the pause indicator but still allows local queue editing.
        boolean playRequested = player.playRequested();
        label(title,(cast || NearbyLink.casting()) && !playRequested && mode!=Mode.SEEK
                ? "Paused  ·  "+(name==null?"":name) : name);
        title.setVisibility(showingQueue()?GONE:VISIBLE);
        if (mode==Mode.SPEED && picker.getVisibility()!=VISIBLE) YourTubeMotion.enter(picker,px(9));
        if (showingQueue() && strip.getVisibility()!=VISIBLE) YourTubeMotion.enter(strip,px(13));
        picker.setVisibility(mode==Mode.SPEED?VISIBLE:GONE);
        if (mode!=Mode.SEEK) preview.setVisibility(GONE);
        timeline.progress=total>0?Math.max(0,Math.min(1,pos/(float)total)):0;
        timeline.invalidate();
        ((View)heading.getParent()).setVisibility(showingQueue()?VISIBLE:GONE);
        strip.setVisibility(showingQueue()?VISIBLE:GONE);
        List<Video> items=queueItems();
        if (showingQueue()) {
            if (list.revision()!=queueRevision) {
                queueRevision=list.revision();
                durationCheckedAt=-1;
                queueIds.clear();
                int exact=-1;
                for(int i=0;i<items.size();i++) {
                    Video v=items.get(i);
                    if (selected==v && (exact<0 || i==cursor)) exact=i;
                    queueIds.add(v.videoId);
                }
                cursor=CinemaPolicy.queueCursor(exact,cursor,queueIds,selected==null?null:selected.videoId,occurrence);
            }
            cursor=Math.max(0,Math.min(cursor,items.size()-1));
            Video item=items.isEmpty()?null:items.get(cursor);
            if (selected!=item || selectionIndex!=cursor || selectionRevision!=queueRevision) {
                selectionIndex=cursor;
                selectionRevision=queueRevision;
                occurrence=0;
                if (item!=null) for (int i=0;i<cursor;i++) if (TextUtils.equals(items.get(i).videoId,item.videoId)) occurrence++;
            }
            if (selected!=item && com.liskovsoft.sharedutils.helpers.KeyHelpers.isConfirmKey(activeKey)) activeKey=-1;
            selected=item;
            if (moving!=selected) moving=null;
            // Metadata can arrive without a change to the order of the phone queue.
            long now=SystemClock.uptimeMillis();
            if (durationCheckedAt<0 || now-durationCheckedAt>=1000) {
                durationCheckedAt=now;
                queueDuration=0;
                partialDuration=false;
                for (int i=list.currentPosition();i<items.size();i++) {
                    Video queued=items.get(i);
                    long length=queued.getDurationMs();
                    if (length>0) queueDuration+=Math.min(length,Long.MAX_VALUE-queueDuration);
                    else partialDuration=true;
                }
            }
            long remaining=CinemaPolicy.remainingMillis(total,pos,queueDuration,displaySpeed());
            boolean estimate=partialDuration || total<=0;
            label(heading,(cast?"Phone queue":"Queue")+"  ·  "+(list.currentPosition()>0?list.currentPosition()+"/":"")+items.size()+
                (remaining>0?"  ·  "+PlaybackTime.padded(remaining)+(estimate?"+":"")+" left":""));
            heading.setContentDescription((cast?"Phone queue":"Queue")+", "+items.size()+
                    (items.size()==1?" video":" videos")+(remaining>0?", "+(estimate?"at least ":"")+PlaybackTime.padded(remaining)+" left":""));
        }
        String state=mode+":"+cast+":"+action+":"+rate+":"+items.size()+":"+
            playRequested+":"+displaySpeed()+":"+player.getButtonState(R.id.lb_control_closed_captioning);
        if (!state.equals(signature)) {
            signature=state;
            controls(items.size(),playRequested,cast);
        }
        if (showingQueue()) cards(items,cast);
        postDelayed(tick,500);
    }

    private int selectionIndex=-1;
    private long selectionRevision=-1;

    private void finishSeek(boolean commit) {
        if (mode!=Mode.SEEK) return;
        previewToken++;
        preview.setVisibility(GONE);
        mode=Mode.MAIN;
        directSeek=false;
        boolean resume=resumeAfterSeek;
        resumeAfterSeek=false;
        if (!player.isEngineInitialized() || player.getVideo()==null ||
                !TextUtils.equals(playingId,player.getVideo().videoId)) return;
        if (commit && player.getDurationMs()>0) {
            long target=CinemaPolicy.seek(seekTo,0,player.getDurationMs());
            player.setPositionMs(target);
            player.onSeekPositionChanged(target);
        }
        if (resume && CinemaPolicy.ownsPreviewPause(previewPauseRevision,player.transportRevision(),
                connected(host),host.isFinishing())) player.setPlayWhenReady(true);
    }

    private void seek(long delta) {
        if (mode!=Mode.SEEK) {
            if (player.getDurationMs()<=0) return;
            moving=null;
            mode=Mode.SEEK;
            seekTo=player.getPositionMs();
            resumeAfterSeek=playerData.isSeekConfirmPauseEnabled() && player.getPlayWhenReady() && !connected(host);
            if (resumeAfterSeek) {
                previewPauseRevision=player.transportRevision()+1;
                player.setPlayWhenReady(false);
            }
        }
        seekTo=CinemaPolicy.seek(seekTo,delta,player.getDurationMs());
        int token=++previewToken;
        preview.setImageDrawable(null);
        if (preview.getVisibility()==VISIBLE) preview.setVisibility(INVISIBLE);
        if (playerData.getSeekPreviewMode()==PlayerData.SEEK_PREVIEW_NONE) return;
        PlaybackSeekDataProvider provider=player.previews();
        long[] steps=provider==null?null:provider.getSeekPositions();
        if (steps==null || steps.length==0) return;
        int index=Arrays.binarySearch(steps,seekTo);
        provider.getThumbnail(index<0?Math.max(0,-index-2):index,new PlaybackSeekDataProvider.ResultCallback(){
            @Override public void onThumbnailLoaded(Bitmap bitmap,int i) {
                if (token==previewToken && bitmap!=null && mode==Mode.SEEK && validTarget()) {
                    preview.setImageBitmap(bitmap);
                    preview.setVisibility(VISIBLE);
                }
            }
        });
    }

    private void edit(boolean hold) {
        if (locked() || selected==null || list.revision()!=queueRevision) return;
        if (moving!=null || hold) {moving=moving==null?selected:null;return;}
        Video item=selected;
        new com.liskovsoft.smartyoutubetv2.tv.ui.browse.TvQueueActions(host,
            ()->validTarget() && showingQueue() && !locked(),
            ()->{sync(host); update();}).open(item,cursor,()->{moving=item;update();});
    }

    private void accept(boolean held) {
        if (mode==Mode.CAST) {
            close();
            icon.showOptions();
            return;
        }
        if (mode==Mode.QUEUE) {
            if (selected!=null && connected(host)) Toast.makeText(host,"Edit this queue on your phone",Toast.LENGTH_SHORT).show();
            else edit(held);
            return;
        }
        if (mode==Mode.SPEED) {
            speedVideo=playingId;
            requestedSpeed=rate*.25f;
            requestedAt=SystemClock.uptimeMillis();
            player.setSpeed(requestedSpeed);
            mode=Mode.MAIN;
            return;
        }
        if (timelineFocused()) {
            if (mode==Mode.SEEK) finishSeek(true);
            else seek(0);
            return;
        }
        switch(action) {
            case 0: close();player.skipToPrevious();break;
            case 1: player.togglePlaybackFromUser();break;
            case 2: close();player.skipToNext();break;
            case 3: mode=Mode.SPEED;rate=Math.max(1,Math.min(12,Math.round(displaySpeed()*4)));break;
            case 4: close();player.captions(held || !captionHoldEnabled());break;
            case 5:
                close();
                if (!GeneralData.instance(host).isChildModeEnabled()) SponsorPanel.open(host,player);
                break;
            case 6: close();player.showControls(true);break;
            case 7: close();PlaybackPresenter.instance(host).onButtonClicked(R.id.action_info,0);break;
            case 8: mode=Mode.QUEUE;break;
        }
    }

    // Keep keyboard focus and the cursor used by Enter together. Merely tabbing
    // onto the timeline must not pause playback or start a seek preview.
    private void moveTab(int step) {
        if (mode==Mode.SPEED || mode==Mode.QUEUE) {
            moving=null;
            int next=(mode==Mode.SPEED?rate-1:cursor)+step;
            if (next>=0 && next<(mode==Mode.SPEED?12:queueItems().size())) horizontal(step,0);
            else mode=Mode.MAIN;
        } else if (mode==Mode.MAIN) {
            int next=CinemaPolicy.move(action,step,allowed);
            if (next!=action) action=next;
            else mode=step<0 && player.getDurationMs()>0?Mode.TIMELINE:Mode.CAST;
        } else if (mode==Mode.CAST && step>0 && player.getDurationMs()>0) {
            mode=Mode.TIMELINE;
        } else {
            boolean toCast=timelineFocused() && step<0;
            finishSeek(false);
            mode=toCast?Mode.CAST:Mode.MAIN;
            if (!toCast) action=CinemaPolicy.move(step>0?-1:allowed.length,step,allowed);
        }
    }

    private void horizontal(int step,int repeats) {
        switch(mode) {
            case SPEED: rate=Math.max(1,Math.min(12,rate+step));break;
            case TIMELINE:
            case SEEK: seek(CinemaPolicy.step(playerData.getSeekIncrementMs(),repeats,step));break;
            case CAST: if(step<0)mode=Mode.MAIN;break;
            case MAIN:
                if (step>0 && action==8) mode=Mode.CAST;
                else action=CinemaPolicy.move(action,step,allowed);
                break;
            case QUEUE:
                if (moving!=null) {
                    if (!locked() && list.revision()==queueRevision &&
                            list.editQueueRow(list.orderRevision(),cursor,moving.videoId,step)) {
                        cursor+=step;
                        sync(host);
                    }
                } else {
                    cursor=Math.max(0,Math.min(queueItems().size()-1,cursor+step));
                    selected=null;
                }
                break;
        }
    }
    void close() {
        activeKey=-1;
        if (getVisibility()!=VISIBLE) return;
        finishSeek(false);
        removeCallbacks(tick);
        setVisibility(GONE);
        mode=Mode.MAIN;
        moving=selected=null;
        signature=null;
        previewToken++;
        preview.setImageDrawable(null);
        if (coveredPlayer!=null) {
            coveredPlayer.setImportantForAccessibility(previousImportance);
            coveredPlayer=null;
        }
        player.cinemaVisibility(false);
    }

    @Override public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (!hasFocus) {
            activeKey=-1;
            if (directSeek) close();
        } else if (getVisibility()==VISIBLE) {
            last=SystemClock.uptimeMillis();
        }
    }

    boolean openForAccessibility() {
        if (host.isFinishing() || player.isOverlayShown() || !player.isEngineInitialized() ||
                player.getVideo()==null || player.isInPIPMode()) return false;
        open();
        update();
        return getVisibility()==VISIBLE;
    }

    private void open() {
        last=SystemClock.uptimeMillis();
        buttons.removeAllViews();
        actionViews.clear();
        readButtons();
        cursor=Math.max(0,list.currentPosition()-1);
        playingId=player.getVideo().videoId;
        int m=px(prefs.margin*10);
        setPadding(m,m,m,m);
        coveredPlayer=player.getView();
        if (coveredPlayer!=null) {
            previousImportance=coveredPlayer.getImportantForAccessibility();
            coveredPlayer.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        }
        setVisibility(VISIBLE);
        YourTubeMotion.enter(this,px(11));
        player.cinemaVisibility(true);
    }

    boolean handle(KeyEvent e) {
        int key=e.getKeyCode();
        if (mode==Mode.SEEK && e.getAction()==ACTION_DOWN &&
                (key==KEYCODE_MEDIA_PLAY || key==KEYCODE_MEDIA_PAUSE ||
                 key==KEYCODE_MEDIA_PLAY_PAUSE || key==KEYCODE_MEDIA_STOP)) {
            // Some remote keys go straight to Leanback without passing through the fragment.
            // Cancel the pending preview and leave the actual transport command to Leanback.
            resumeAfterSeek=false;
            close();
            return false;
        }
        boolean ok=com.liskovsoft.sharedutils.helpers.KeyHelpers.isConfirmKey(key);
        boolean side=key==KEYCODE_DPAD_LEFT || key==KEYCODE_DPAD_RIGHT;
        boolean vertical=key==KEYCODE_DPAD_DOWN || key==KEYCODE_DPAD_UP;
        if (e.getAction()==ACTION_UP) {
            if (consumed.indexOfKey(key)<0) return false;
            boolean suppress=consumed.get(key);
            consumed.delete(key);
            if (activeKey!=key) return true;
            activeKey=-1;
            if (side && directSeek && mode==Mode.SEEK) {
                finishSeek(!e.isCanceled());
                close();
                return true;
            }
            if (suppress) return true;
            if (ok && validTarget() && !e.isCanceled()) {
                last=SystemClock.uptimeMillis();
                accept(!GeneralData.instance(host).isOkButtonLongPressDisabled() && e.getEventTime()-e.getDownTime()>=450);
                update();
            }
            return true;
        }
        if (e.getAction()==ACTION_DOWN && (key==KEYCODE_MEDIA_PLAY || key==KEYCODE_MEDIA_PAUSE ||
                key==KEYCODE_MEDIA_PLAY_PAUSE)) {
            if (e.getRepeatCount()>0) return consumed.indexOfKey(key)>=0;
            consumed.delete(key);
            if (getVisibility()!=VISIBLE || !validTarget()) return false;
            consumed.put(key,true);
            last=SystemClock.uptimeMillis();
            if (key==KEYCODE_MEDIA_PLAY_PAUSE) player.togglePlaybackFromUser();
            else player.setPlaybackFromUser(key==KEYCODE_MEDIA_PLAY);
            update();
            return true;
        }
        // Compact controls hold focus outside the Leanback grid that normally receives digits.
        if (e.getAction()==ACTION_DOWN && key>=KEYCODE_0 && key<=KEYCODE_9) {
            if (e.getRepeatCount()>0) return consumed.indexOfKey(key)>=0;
            consumed.delete(key);
            if (getVisibility()!=VISIBLE || !playerData.isNumberKeySeekEnabled()) return false;
            consumed.put(key,true);
            if (validTarget() && player.getDurationMs()>0) {
                resetInteraction();
                finishSeek(false);
                // The existing number handler seeks but returns false. Own the release here.
                player.handleMappedButton(key);
                update();
            }
            return true;
        }
        boolean tab=key==KEYCODE_TAB && (e.hasNoModifiers() || e.hasModifiers(META_SHIFT_ON));
        if (e.getAction()!=ACTION_DOWN || (!ok && !side && !vertical && !tab && key!=KEYCODE_BACK && key!=KEYCODE_MENU)) return false;
        if (e.getRepeatCount()>0) {
            if (activeKey!=key || !side) return consumed.indexOfKey(key)>=0 || getVisibility()==VISIBLE;
        } else {
            consumed.delete(key);
            activeKey=-1;
        }
        if (getVisibility()!=VISIBLE) {
            if (tab || key==KEYCODE_BACK || player.isOverlayShown() || !player.isEngineInitialized() ||
                    player.getVideo()==null || player.isInPIPMode()) return false;
            if (ok && (playerData.getOKButtonBehavior()==PlayerData.OK_ONLY_PAUSE ||
                       playerData.getOKButtonBehavior()==PlayerData.OK_TOGGLE_SPEED) ||
                    (side || vertical) && mappedDirection(key,side)) {
                if (player.handleMappedButton(key)) {
                    consumed.put(key,true);
                    return true;
                }
            }
            open();
            if (ok && playerData.getOKButtonBehavior()==PlayerData.OK_UI_AND_PAUSE)
                player.togglePlaybackFromUser();
            if (side && player.getDurationMs()>0) {
                directSeek=!playerData.isSeekConfirmPauseEnabled() && !playerData.isSeekConfirmPlayEnabled();
                seek(CinemaPolicy.step(playerData.getSeekIncrementMs(),0,key==KEYCODE_DPAD_LEFT?-1:1));
            }
            if (key==KEYCODE_DPAD_DOWN) mode=Mode.QUEUE;
            activeKey=key;
            consumed.put(key,ok);
            update();
            return true;
        }
        if (key==KEYCODE_MENU) {
            consumed.put(key,true);
            close();
            return true;
        }
        if (!validTarget()) {
            consumed.put(key,true);
            update();
            return true;
        }
        activeKey=key;
        // Play/pause has no hold action. Respond on press and swallow repeats and release.
        boolean toggle=ok && mode==Mode.MAIN && action==1;
        consumed.put(key,toggle);
        last=SystemClock.uptimeMillis();
        if (toggle) accept(false);
        if (tab) moveTab(e.isShiftPressed()?-1:1);
        if (side) {
            int step=CinemaPolicy.horizontalStep(key==KEYCODE_DPAD_RIGHT,
                    getLayoutDirection()==LAYOUT_DIRECTION_RTL,timelineFocused());
            horizontal(step,e.getRepeatCount());
        }
        if (key==KEYCODE_BACK) {
            if (moving!=null) moving=null;
            else if (mode==Mode.SEEK) finishSeek(false);
            else if (mode!=Mode.MAIN) mode=Mode.MAIN;
            else close();
        }
        if (vertical) {
            moving=null;
            if (mode==Mode.QUEUE && key==KEYCODE_DPAD_DOWN) {
                close();
                if (!tweaks.isSuggestionsDisabled()) player.showSuggestions(true);
            } else if (timelineFocused()) {
                finishSeek(false);
                mode=key==KEYCODE_DPAD_UP?Mode.CAST:Mode.MAIN;
            }
            else if (mode!=Mode.MAIN) mode=Mode.MAIN;
            else if (key==KEYCODE_DPAD_DOWN) mode=Mode.QUEUE;
            else if (player.getDurationMs()>0) {seekTo=player.getPositionMs();seek(0);}
            else mode=Mode.CAST;
        }
        update();
        return true;
    }

    private boolean mappedDirection(int key,boolean side) {
        boolean shorts=player.getVideo().belongsToShortsGroup();
        if (side) return shorts?tweaks.isQuickSkipShortsEnabled():tweaks.isQuickSkipVideosEnabled();
        return shorts?tweaks.isQuickSkipShortsAltEnabled():
            tweaks.isQuickSkipVideosAltEnabled() || key==KEYCODE_DPAD_UP && tweaks.isQuickSkipChaptersEnabled();
    }

    /** The D-pad window only shows a few entries. Expose the rest to accessibility services. */
    private final class RowScroll extends AccessibilityDelegate {
        private final boolean speeds;
        RowScroll(boolean speeds) {this.speeds=speeds;}

        private boolean canMove(int direction) {
            if (speeds) return mode==Mode.SPEED && (direction>0?rate<12:rate>1);
            if (!showingQueue() || list.revision()!=queueRevision) return false;
            return direction>0?cursor+1<queueIds.size():cursor>0;
        }

        @Override public void onInitializeAccessibilityNodeInfo(View view,AccessibilityNodeInfo info) {
            super.onInitializeAccessibilityNodeInfo(view,info);
            boolean forward=canMove(1), back=canMove(-1);
            info.setScrollable(forward || back);
            if (forward) info.addAction(new AccessibilityNodeInfo.AccessibilityAction(
                    AccessibilityNodeInfo.ACTION_SCROLL_FORWARD,speeds?"Faster":moving==null?"Next video":"Move later"));
            if (back) info.addAction(new AccessibilityNodeInfo.AccessibilityAction(
                    AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD,speeds?"Slower":moving==null?"Previous video":"Move earlier"));
        }

        @Override public boolean performAccessibilityAction(View view,int id,android.os.Bundle args) {
            int direction=id==AccessibilityNodeInfo.ACTION_SCROLL_FORWARD?1:
                    id==AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD?-1:0;
            if (direction==0) return super.performAccessibilityAction(view,id,args);
            if (!validTarget() || !canMove(direction)) return false;
            activeKey=-1;
            last=SystemClock.uptimeMillis();
            horizontal(direction,0);
            update();
            view.sendAccessibilityEvent(AccessibilityEvent.TYPE_VIEW_SCROLLED);
            return true;
        }
    }

    private final class Timeline extends View {
        final Paint ink=new Paint(Paint.ANTI_ALIAS_FLAG);
        float progress;
        Timeline(){
            super(host);
            setFocusable(true);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
            setOnClickListener(v->{
                if (!validTarget() || player.getDurationMs()<=0) return;
                resetInteraction();
                if (mode==Mode.SEEK) finishSeek(true);
                else seek(0);
                update();
            });
        }
        private long currentPosition(long total) {
            return CinemaPolicy.seek(mode==Mode.SEEK?seekTo:player.getPositionMs(),0,total);
        }
        @Override public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
            super.onInitializeAccessibilityNodeInfo(info);
            if (!validTarget() || player.getDurationMs()<=0) return;
            long total=player.getDurationMs(), position=currentPosition(total);
            info.setClassName(SeekBar.class.getName());
            info.setRangeInfo(AccessibilityNodeInfo.RangeInfo.obtain(
                    AccessibilityNodeInfo.RangeInfo.RANGE_TYPE_FLOAT,0,total/1000f,position/1000f));
            info.setScrollable(true);
            info.addAction(new AccessibilityNodeInfo.AccessibilityAction(
                    AccessibilityNodeInfo.ACTION_CLICK,mode==Mode.SEEK?"Confirm seek":"Preview seek"));
            if (position<total) info.addAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD);
            if (position>0) info.addAction(AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD);
            if (android.os.Build.VERSION.SDK_INT>=24)
                info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SET_PROGRESS);
        }
        @Override public boolean performAccessibilityAction(int id, android.os.Bundle args) {
            boolean next=id==AccessibilityNodeInfo.ACTION_SCROLL_FORWARD;
            boolean absolute=android.os.Build.VERSION.SDK_INT>=24 &&
                    id==AccessibilityNodeInfo.AccessibilityAction.ACTION_SET_PROGRESS.getId();
            if (!absolute && !next && id!=AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD)
                return super.performAccessibilityAction(id,args);
            if (!validTarget() || player.getDurationMs()<=0) return false;
            long total=player.getDurationMs(), position=currentPosition(total);
            long delta;
            if (absolute) {
                if (android.os.Build.VERSION.SDK_INT<24 || args==null) return false;
                float seconds=args.getFloat(AccessibilityNodeInfo.ACTION_ARGUMENT_PROGRESS_VALUE,Float.NaN);
                if (Float.isNaN(seconds) || Float.isInfinite(seconds)) return false;
                delta=CinemaPolicy.seek(Math.round(seconds*1000d),0,total)-position;
            } else delta=CinemaPolicy.step(playerData.getSeekIncrementMs(),0,next?1:-1);
            long target=CinemaPolicy.seek(position,delta,total);
            if (target==position && mode!=Mode.SEEK) return false;
            resetInteraction();
            // Accessibility adjustments apply immediately, even when remote seeks use preview.
            mode=Mode.SEEK;
            seekTo=target;
            finishSeek(true);
            update();
            sendAccessibilityEvent(AccessibilityEvent.TYPE_VIEW_SELECTED);
            return true;
        }
        @Override protected void onDraw(Canvas c) {
            float left=px(18), width=getWidth()-left*2, y=getHeight()/2f;
            ink.setStrokeWidth(px(timelineFocused()?9:6));
            ink.setColor(prefs.highContrast?Color.WHITE:0x88ffffff);
            c.drawLine(left,y,left+width,y,ink);
            ink.setColor(RED);
            c.drawLine(left,y,left+progress*width,y,ink);
            for (SeekBarSegment mark:player.timelineMarks()) {
                ink.setColor(mark.color);
                c.drawLine(left+width*mark.startProgress,y,left+width*Math.max(mark.endProgress,mark.startProgress+.003f),y,ink);
            }
            float x=left+progress*width;
            if (prefs.highContrast) {
                ink.setColor(Color.BLACK);
                c.drawCircle(x,y,px(timelineFocused() || prefs.knob==2?16:13),ink);
            }
            ink.setColor(WHITE);
            c.drawCircle(x,y,px(timelineFocused() || prefs.knob==2?12:9),ink);
            if (prefs.knob>0) {
                ink.setColor(RED);
                c.drawCircle(x,y,px(prefs.knob==2?8:5),ink);
            }
        }
    }
}
