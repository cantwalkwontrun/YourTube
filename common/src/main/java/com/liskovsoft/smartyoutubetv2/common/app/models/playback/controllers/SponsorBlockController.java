package com.liskovsoft.smartyoutubetv2.common.app.models.playback.controllers;

import androidx.annotation.NonNull;
import com.liskovsoft.smartyoutubetv2.common.prefs.*;
import com.liskovsoft.smartyoutubetv2.common.utils.SponsorCategoryIcons;
import com.liskovsoft.smartyoutubetv2.common.utils.YourTubeDialog;
import com.liskovsoft.mediaserviceinterfaces.MediaItemService;
import com.liskovsoft.mediaserviceinterfaces.ServiceManager;
import com.liskovsoft.mediaserviceinterfaces.data.MediaItemMetadata;
import com.liskovsoft.mediaserviceinterfaces.data.SponsorSegment;
import com.liskovsoft.sharedutils.helpers.Helpers;
import com.liskovsoft.sharedutils.helpers.MessageHelpers;
import com.liskovsoft.sharedutils.mylogger.Log;
import com.liskovsoft.smartyoutubetv2.common.R;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.BasePlayerController;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.manager.PlayerUI;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.OptionItem;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.SeekBarSegment;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.UiOptionItem;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.AppDialogPresenter;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.settings.SponsorBlockSettingsPresenter;
import com.liskovsoft.smartyoutubetv2.common.prefs.SponsorBlockData;
import com.liskovsoft.sharedutils.rx.RxHelper;
import com.liskovsoft.smartyoutubetv2.common.utils.Utils;
import com.liskovsoft.youtubeapi.service.YouTubeServiceManager;

import io.reactivex.disposables.Disposable;
import io.reactivex.Single;

import java.util.ArrayList;
import java.util.List;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import com.liskovsoft.smartyoutubetv2.common.prefs.SponsorProfiles;
import static com.liskovsoft.smartyoutubetv2.common.prefs.SponsorBlockData.*;
import java.util.Collections;
import java.util.Set;
import java.util.HashSet;

public class SponsorBlockController extends BasePlayerController {
    private static final String TAG = SponsorBlockController.class.getSimpleName();
    private static final int CONTENT_BLOCK_ID = 144;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable check = this::watch;
    private final List<SponsorSegment> segments = new ArrayList<>();
    private final List<SponsorSegment> automatic = new ArrayList<>();
    private final List<SponsorSegment> prompts = new ArrayList<>();
    private final List<SponsorSegment> mutes = new ArrayList<>();
    private final Set<String> consumed = new HashSet<>();
    private final Set<String> remembered=new HashSet<>();
    private final Set<String> hidden = new HashSet<>();
    private MediaItemService mMediaItemService;
    private Disposable request;
    private SponsorProfiles profile;
    private String videoId, channelId, sourceTitle, author, source;
    private final List<SponsorSegment> presentation=new ArrayList<>();
    private final List<SponsorSegment> classifications=new ArrayList<>();
    private int generation;
    private long lastStart = -1, lastEnd = -1, undoAt = -1, replayUntil = -1;
    private long previewStart = -1, previewUntil = -1;
    private long promptStart = -1, promptEnd = -1;
    private SponsorSegment pendingPrompt;
    private final Set<SponsorSegment> confirmedMutes = new HashSet<>();
    private boolean allowUnknownChannel;
    private long markerDuration;
    private boolean hasMarkers;
    private boolean segmentMuted;
    private SponsorOptions options;
    private SponsorRules rules;
    private final Set<String> reported=new HashSet<>();
    private final Set<SponsorSegment> notices=new HashSet<>();
    private final Set<String> extras=new HashSet<>();
    private boolean highlightHandled;
    private SponsorSegment point;
    private android.app.Dialog question;
    private boolean fetching;
    private boolean lookupFailed;

    public static class SegmentAction {
        public String segmentCategory;
        public int actionType;

        public static SegmentAction from(String spec) {
            if (spec == null) {
                return null;
            }

            String[] split = spec.split(",");

            if (split.length != 2) {
                return null;
            }

            String name = Helpers.parseStr(split[0]);
            int action = Helpers.parseInt(split[1]);

            return from(name, action);
        }

        public static SegmentAction from(String name, int action) {
            SegmentAction blockedSegment = new SegmentAction();
            blockedSegment.segmentCategory = name;
            blockedSegment.actionType = action;

            return blockedSegment;
        }

        @NonNull
        @Override
        public String toString() {
            return String.format("%s,%s", segmentCategory, actionType);
        }
    }

    @Override
    public void onInit() {
        ServiceManager service = YouTubeServiceManager.instance();
        mMediaItemService = service.getMediaItemService();
    }

    @Override public void onNewVideo(Video item) {
        reset();
        allowUnknownChannel=false;
        reported.clear();
        highlightHandled=item==null || item.isRemote || item.startTimeMs>0 || item.startTimeSeconds>0 || item.getPositionMs()>0;
        videoId = item == null ? null : item.videoId;
        channelId = item == null ? null : item.channelId;
        hidden.clear();
        consumed.clear();
    }

    @Override public void onVideoLoaded(Video item) {
        if (item == null || getPlayer() == null || getVideo()==null ||
                !TextUtils.equals(item.videoId,getVideo().videoId)) return;
        if (!TextUtils.equals(videoId,item.videoId)) onNewVideo(item);
        if (!TextUtils.isEmpty(item.channelId)) channelId = item.channelId;
        refresh();
    }

    @Override public void onMetadata(MediaItemMetadata metadata) {
        if (metadata == null || !current() || profile==null) return;
        if (metadata.getVideoId()!=null && !videoId.equals(metadata.getVideoId())) return;
        if (!TextUtils.isEmpty(metadata.getChannelId()) && !TextUtils.equals(channelId,metadata.getChannelId())) {
            // A cast can start with just the video ID. Keep the in-flight lookup, scheduled
            // skip and Undo when the resolved channel uses exactly the same defaults.
            SponsorProfiles resolved=new SponsorProfiles(getContext(),metadata.getChannelId(),getVideo().getAuthor());
            boolean reuse=TextUtils.isEmpty(channelId) && request!=null && !lookupFailed &&
                    !profile.needsChannel() && !rules.needsChannel() && profile.enabled() &&
                    !resolved.custom() && resolved.enabled() && !getVideo().isLive && !getVideo().isUpcoming;
            channelId=metadata.getChannelId();
            if (!reuse) {
                refresh();
                return;
            }
            profile=resolved;
        }
        if (rules.needsTitle() && !TextUtils.equals(sourceTitle,getVideo().getSourceTitle()) ||
                rules.needsAuthor() && !TextUtils.equals(author,getVideo().getAuthor())) {
            sourceTitle=getVideo().getSourceTitle();
            author=getVideo().getAuthor();
            if (!fetching) prepare();
        }
    }

    private boolean current() {
        return videoId != null && getPlayer()!=null && getPlayer().isEngineInitialized() &&
            getVideo()!=null && videoId.equals(getVideo().videoId);
    }

    private void reset() {
        generation++;
        remembered.clear();
        point=null;
        if(question!=null){question.dismiss();question=null;}
        handler.removeCallbacks(check);
        RxHelper.disposeActions(request);
        request = null;
        fetching = lookupFailed = false;
        if (promptEnd>=0) closePrompt();
        restoreVolume();
        confirmedMutes.clear();
        profile=null;
        automatic.clear();
        prompts.clear();
        mutes.clear();
        segments.clear();
        presentation.clear();
        classifications.clear();
        source=null;
        lastStart=lastEnd=undoAt=replayUntil=previewUntil=-1;
        markerDuration=0;
        hasMarkers=false;
        if (getPlayer()!=null){getPlayer().setSponsorMarkers(null);sendChapters();}
    }

    @Override public void onEngineReleased() {
        reset();
        videoId=channelId=null;
        hidden.clear();
        consumed.clear();
    }

    public void refresh() {
        reset();
        if (!current()) return;
        Video v=getVideo();
        options=new SponsorOptions(getContext());
        rules=new SponsorRules(getContext());
        sourceTitle=v.getSourceTitle();
        author=v.getAuthor();
        profile=new SponsorProfiles(getContext(),channelId,author);
        boolean enabled=profile.enabled() && !v.isLive && !v.isUpcoming;
        getPlayer().setButtonState(R.id.action_content_block,enabled?PlayerUI.BUTTON_ON:PlayerUI.BUTTON_OFF);
        // Offline playback cannot acquire new channel metadata. Use the active profile defaults.
        if (v.playDownload && v.offlineSegments!=null) allowUnknownChannel=true;
        if (!enabled || waitingForChannelId()) return;
        Set<String> categories=profile.categories();
        extras.clear();extras.addAll(SponsorCatalog.extraCategories(getContext()));
        categories.addAll(extras);
        if(!options.on("chapter") && profile.choice("chapter")!=ACTION_DO_NOTHING)categories.remove("chapter");
        // An empty category query requests server defaults instead of no segments.
        if (categories.isEmpty()) return;
        boolean cached=v.playDownload && v.offlineSegments!=null;
        if (cached && !v.offlineSkipsAvailable && v.offlineSegments.isEmpty()) {
            lookupFailed=true;
            source="No offline segments saved. Refresh offline SponsorBlock segments in Downloads.";
            return;
        }
        final int token=generation;
        fetching=true;
        source=cached ? "Cached SponsorBlock data" : "Community data from "+
                SponsorServiceOptions.base(getContext());
        Set<String> lookup=SponsorProfiles.lookupCategories(categories,options.on("manualFull"));
        request=(cached ?
                io.reactivex.Observable.just(v.offlineSegments) : mMediaItemService.getSponsorSegmentsObserve(videoId,lookup))
            .observeOn(io.reactivex.android.schedulers.AndroidSchedulers.mainThread())
            .subscribe(items -> {
                if (token!=generation || !current()) return;
                fetching=false;
                segments.clear();
                if (items!=null) for (SponsorSegment s:items) {
                    if (s==null || !lookup.contains(s.getCategory()) || !SegmentClock.valid(s,getPlayer().getDurationMs())) continue;
                    boolean classification="full".equals(s.getAction()) &&
                            ("sponsor".equals(s.getCategory()) || "selfpromo".equals(s.getCategory()));
                    if (!classification && !categories.contains(s.getCategory())) continue;
                    if (s.getUuid()!=null && SponsorServiceOptions.hidden(getContext(),s.getUuid())) remembered.add(s.getUuid());
                    if (classification) classifications.add(s);
                    if (categories.contains(s.getCategory())) segments.add(s);
                }
                Collections.sort(segments,(x,y)->Long.compare(x.getStartMs(),y.getStartMs()));
                prepare();
            }, error -> {
                if (token!=generation) return;
                fetching=false;
                lookupFailed=true;
                Log.d(TAG,"Segment information unavailable");
            }, ()->{ if (token==generation) fetching=false; });
    }

    public String segmentSource() {return source==null?"SponsorBlock community data":source;}

    // Missing metadata keeps automatic actions suspended until the user explicitly
    // opts into defaults. Cached videos use the available local fields.
    public boolean waitingForChannel() {
        return waitingForChannelId() || !allowUnknownChannel && profile!=null &&
                (rules.needsTitle() && TextUtils.isEmpty(sourceTitle) || rules.needsAuthor() && TextUtils.isEmpty(author));
    }

    private boolean waitingForChannelId() {
        return !allowUnknownChannel && profile!=null && (profile.needsChannel() || TextUtils.isEmpty(channelId) && rules.needsChannel());
    }

    public void useDefaultsForPlayback() {
        if (!current() || !waitingForChannel() || !profile.enabled()) return;
        allowUnknownChannel=true;
        refresh();
    }

    public boolean isFetching() { return fetching; }
    public boolean didLookupFail() { return lookupFailed; }
    public String channel() { return channelId; }
    public List<SponsorSegment> getSegments() { return new ArrayList<>(segments); }

    /** Submission checks include disabled categories, hidden segments and all supported actions. */
    public Single<List<SponsorSegment>> submissionSegments(String id, String category) {
        return submissionSegments(id, Collections.singleton(category));
    }

    public Single<List<SponsorSegment>> submissionSegments(String id, java.util.Set<String> categories) {
        return Single.defer(() -> mMediaItemService.getSponsorSegmentsObserve(id, categories)
                .firstOrError()).timeout(10, java.util.concurrent.TimeUnit.SECONDS);
    }
    public boolean isHidden(SponsorSegment item) { return item.getUuid()!=null && (remembered.contains(item.getUuid()) || hidden.contains(item.getUuid())); }
    public void toggleHidden(SponsorSegment item) {
        if (!current() || !segments.contains(item) || item.getUuid()==null) return;
        if (!remembered.remove(item.getUuid()) && !hidden.remove(item.getUuid())) hidden.add(item.getUuid());
        prepare();
    }

    private static String key(SponsorSegment item) {
        if (!TextUtils.isEmpty(item.getUuid())) return item.getUuid();
        return item.getCategory()+":"+item.getStartMs()+":"+item.getEndMs();
    }

    private void prepare() {
        hasMarkers=false;
        automatic.clear();
        prompts.clear();
        mutes.clear();
        presentation.clear();
        if (!current() || profile==null) return;
        if (waitingForChannel()) {
            handler.removeCallbacks(check);
            if (pendingPrompt!=null) closePrompt();
            restoreVolume();
            point=null;
            getPlayer().setSponsorMarkers(null);
            sendChapters();
            return;
        }
        long length=getPlayer().getDurationMs();
        markerDuration=length;
        if (length>0) {
            for (int i=segments.size()-1;i>=0;i--)
                if (!SegmentClock.valid(segments.get(i),length)) segments.remove(i);
        }
        notices.clear();
        point=null;
        boolean manual=false;
        if(options.on("manualFull"))for(SponsorSegment s:classifications)
            if(!isHidden(s) && SegmentClock.valid(s,length))manual=true;
        List<SeekBarSegment> markers=new ArrayList<>();
        for (SponsorSegment s:segments) {
            if (isHidden(s)) continue;
            int action=profile.playbackAction(s);
            boolean extra=extras.contains(s.getCategory());
            boolean chapter="chapter".equals(s.getAction());
            if(extra)action=ACTION_DO_NOTHING;
            if(action==SponsorProfiles.IGNORE || "full".equals(s.getAction()) ||
                    "mute".equals(s.getAction()) && !options.on("mute"))continue;
            if(SponsorOptions.POINT.equals(s.getCategory()) && "poi".equals(s.getAction()) && point==null &&
                    !profile.markersOnly() && profile.choice(SponsorOptions.POINT)==SponsorProfiles.INHERIT &&
                    options.highlight(getSponsorBlockData())>=2 && !highlightHandled)point=s;
            boolean ruleMarker=false;
            if(!extra && !profile.markersOnly() && (chapter || SponsorProfiles.seekable(s)) &&
                    s.getEndMs()>s.getStartMs() && s.getEndMs()-s.getStartMs()>=profile.minimum()){
                int resolved=rules.evaluate(s,channelId,author,sourceTitle,length,action);
                // An explicit Marker only rule overrides a hidden category marker.
                ruleMarker=resolved==ACTION_DO_NOTHING && action!=ACTION_DO_NOTHING;
                action=resolved;
                if(action==SponsorProfiles.IGNORE)continue;
                if(action==ACTION_SKIP_ONLY || action==ACTION_SKIP_WITH_TOAST){
                    if(manual)action=ACTION_SHOW_DIALOG;
                    else if("mute".equals(s.getAction()))action=SponsorProfiles.MUTE;
                }
            }
            presentation.add(s);
            if(action==ACTION_SKIP_WITH_TOAST)notices.add(s);
            if (length>0 && (extra || ruleMarker || profile.marker(s.getCategory()) || chapter)) {
                SeekBarSegment mark=new SeekBarSegment();
                mark.startProgress=s.getStartMs()/(float)length;
                mark.endProgress=chapter?mark.startProgress:Math.min(1,s.getEndMs()/(float)length);
                mark.color=SponsorCategoryIcons.color(getContext(),s.getCategory());
                markers.add(mark);
            }
            if (profile.once() && consumed.contains(key(s))) continue;
            if (action==ACTION_SHOW_DIALOG) prompts.add(s);
            else if (action==SponsorProfiles.MUTE) mutes.add(s);
            else if (action==ACTION_SKIP_ONLY || action==ACTION_SKIP_WITH_TOAST) automatic.add(s);
        }
        if (pendingPrompt!=null && !prompts.contains(pendingPrompt)) closePrompt();
        confirmedMutes.retainAll(prompts);
        hasMarkers=!markers.isEmpty();
        getPlayer().setSponsorMarkers(markers);
        sendChapters();
        schedule(0);
    }

    private void sendChapters(){
        SuggestionsController suggestions=getController(SuggestionsController.class);
        if(suggestions==null)return;
        List<com.liskovsoft.mediaserviceinterfaces.data.ChapterItem> items=new ArrayList<>();
        for(SponsorSegment s:presentation){
            if(isHidden(s) || "full".equals(s.getAction()) || !("chapter".equals(s.getAction()) || chapterView()))continue;
            items.add(new com.liskovsoft.mediaserviceinterfaces.data.ChapterItem(){
                public String getTitle(){return TextUtils.isEmpty(s.getDescription())?category(s):s.getDescription();}
                public long getStartTimeMs(){return s.getStartMs();}
                public String getCardImageUrl(){return null;}
            });
        }
        suggestions.sponsorChapters(items);
    }
    private void schedule(long ms) {
        handler.removeCallbacks(check);
        if (profile==null || !current()) return;
        if (!automatic.isEmpty() || !mutes.isEmpty() || !prompts.isEmpty()
                || point!=null || promptEnd>=0 || segmentMuted || previewUntil>=0 || markerDuration<=0 && !segments.isEmpty())
            handler.postDelayed(check,ms);
        // A positive duration can still change after the initial track selection.
        // Keep marker fractions current even when no playback action is pending.
        else if (hasMarkers) handler.postDelayed(check,1000);
    }

    @Override public void onPlay() { schedule(0); }
    @Override public void onPause() { schedule(0); }
    @Override public void onSpeedChanged(float speed) { schedule(0); }
    @Override public void onSeekEnd() { schedule(0); }
    @Override public void onPlayEnd() { handler.removeCallbacks(check);confirmedMutes.clear();restoreVolume();closePrompt(); }

    private static SponsorSegment inside(List<SponsorSegment> list,long position) {
        for (SponsorSegment s:list) {
            if (s.getStartMs()>position) break;
            if (SegmentClock.contains(s,position)) return s;
        }
        return null;
    }

    private static long until(List<SponsorSegment> list,long position,long boundary) {
        for (SponsorSegment s:list) {
            if (s.getStartMs()>position) return Math.min(boundary,s.getStartMs()-position);
            if (s.getEndMs()>position) boundary=Math.min(boundary,s.getEndMs()-position);
        }
        return boundary;
    }

    private boolean editing;
    public void editing(boolean value) {
        editing=value;
        if (value) {
            handler.removeCallbacks(check);
            restoreVolume();
            closePrompt();
            previewUntil=-1;
        } else schedule(0);
    }

    public String currentLabel(long pos){
        if(options==null || !options.on("label") || profile==null || !profile.enabled())return "";
        for(SponsorSegment s:presentation)if(!isHidden(s) && !"full".equals(s.getAction()) && SegmentClock.contains(s,pos)){
            String name="chapter".equals(s.getAction())?s.getDescription():category(s);
            if(!TextUtils.isEmpty(name))return "  ·  "+(name.length()>24?name.substring(0,23)+"…":name);
        }
        return "";
    }
    public boolean chapterView(){return options!=null && options.on("segments");}
    private void jump(SponsorSegment item,int token){
        if(token!=generation || !current() || !profile.enabled() || editing || isHidden(item) ||
                getPlayer().getPositionMs()>=item.getStartMs())return;
        undoAt=getPlayer().getPositionMs();undoEnd=item.getStartMs();
        getPlayer().seekPrecisely(undoEnd);
    }
    private boolean checkHighlight(long pos,long length){
        if(point==null)return false;
        SponsorSegment item=point;
        point=null;highlightHandled=true;
        if(!SponsorOptions.canJump(pos,item.getStartMs(),length,getVideo().isRemote) || previewUntil>=0 || replayUntil>=0)return false;
        int token=generation;
        if(options.highlight(getSponsorBlockData())==3){jump(item,token);schedule(60);return true;}
        if(getActivity()!=null && getActivity().hasWindowFocus() && !getPlayer().isInPIPMode() &&
                !AppDialogPresenter.instance(getContext()).isDialogShown()){
            question=new YourTubeDialog.Builder(getActivity()).setTitle("Jump to highlight?")
                .setPositiveButton("Jump",(dialog,i)->jump(item,token)).setNegativeButton("Keep watching",null).show();
            android.app.Dialog shown=question;
            handler.postDelayed(()->{if(shown.isShowing())shown.dismiss();},7000);
        }
        return false;
    }

    private void watch() {
        if (editing) return;
        if (!current() || profile==null || !profile.enabled()) {reset();return;}
        long length=getPlayer().getDurationMs();
        if (length<=0) {restoreVolume();schedule(250);return;}
        if (markerDuration!=length) {prepare();return;}
        long pos=getPlayer().getPositionMs();
        if (promptEnd>=0 && (pos<promptStart || pos>=promptEnd)) closePrompt();
        if (replayUntil>=0 && (pos>=replayUntil || pos<lastStart)) replayUntil=-1;
        if (lastEnd>=0 && (pos<lastStart || pos>=lastEnd)) lastStart=lastEnd=-1;
        if (previewUntil>=0 && (pos<previewStart || pos>=previewUntil)) previewUntil=-1;
        SegmentClock.expireApprovals(confirmedMutes,pos);
        boolean shouldMute=!confirmedMutes.isEmpty() || inside(mutes,pos)!=null;
        if (!getPlayer().isPlaying()) {
            if (segmentMuted && !shouldMute) restoreVolume();
            schedule(250);
            return;
        }
        if(checkHighlight(pos,length))return;
        if (previewUntil>=0 || replayUntil>=0) {
            restoreVolume();
            schedule(SegmentClock.delay(Math.max(previewUntil,replayUntil)-pos,getPlayer().getSpeed()));
            return;
        }
        if (shouldMute) {
            if (!segmentMuted) {
                getPlayer().setSegmentMuted(true);
                segmentMuted=true;
            }
        } else restoreVolume();

        SponsorSegment skip=inside(automatic,pos);
        if (skip!=null && lastEnd<0) {
            long target=SegmentClock.endOfRun(automatic,pos,length);
            if (target>pos) {
                execute(skip,target,true);
                schedule(25);
                return;
            }
        }
        SponsorSegment ask=SegmentClock.firstUnconfirmed(prompts,pos,confirmedMutes);
        // Ask first never grants permission to skip or mute while the UI is unavailable.
        if (ask!=null && lastEnd<0 && promptEnd<0 &&
                !getPlayer().isInPIPMode() && !Utils.isScreenOff(getContext()) && !isEmbedPlayer()) {
            confirm(ask);
        }
        long distance=until(automatic,pos,until(mutes,pos,until(prompts,pos,Long.MAX_VALUE)));
        if (promptEnd>pos) distance=Math.min(distance,promptEnd-pos);
        schedule(promptEnd>=0?Math.min(100,SegmentClock.delay(distance,getPlayer().getSpeed())):
                SegmentClock.delay(distance,getPlayer().getSpeed()));
    }

    private void restoreVolume() {
        if (segmentMuted && getPlayer()!=null) getPlayer().setSegmentMuted(false);
        segmentMuted=false;
    }

    private void execute(SponsorSegment s,long end,boolean automaticSkip) {
        if (!current() || !segments.contains(s) || profile==null || !profile.enabled()) return;
        long pos=getPlayer().getPositionMs();
        long length=getPlayer().getDurationMs();
        if (!SegmentClock.contains(s,pos) || !SegmentClock.valid(s,length)) return;
        long target=length>0?Math.min(end,length):end;
        if (target<=pos) return;
        SponsorSegment notice=automaticSkip ? SegmentClock.firstNotice(automatic,notices,pos,target) : null;
        lastStart=s.getStartMs();
        lastEnd=target;
        undoAt=lastStart;
        undoEnd=target;
        restoreVolume();
        getPlayer().seekPrecisely(target);
        android.util.Log.d("YourTubeTiming","startDeltaMs="+(pos-lastStart)+" speed="+getPlayer().getSpeed());
        profile.record(target-pos);
        if(!getVideo().playDownload && s.getUuid()!=null && pos-s.getStartMs()<=500 && target>=s.getEndMs() && reported.add(s.getUuid()))
            SponsorServiceOptions.report(getContext(),s.getUuid(),videoId);
        if (profile.once()) {
            for (SponsorSegment item:automatic) {
                if (item.getEndMs()<=target && item.getEndMs()>pos) consumed.add(key(item));
            }
            consumed.add(key(s));
            removeConsumed(automatic);
            removeConsumed(prompts);
        }
        closePrompt();
        if (notice!=null) MessageHelpers.showMessage(getContext(),"SponsorBlock · "+category(notice)+" skipped");
    }

    private void removeConsumed(List<SponsorSegment> items) {
        for (int i=items.size()-1;i>=0;i--) if (consumed.contains(key(items.get(i)))) items.remove(i);
    }

    private long undoEnd;
    public boolean canUndo() { return current() && undoAt>=0; }
    public void undo() {
        if (!canUndo()) return;
        lastStart=undoAt;
        lastEnd=replayUntil=undoEnd;
        getPlayer().seekPrecisely(undoAt);
        undoAt=-1;
        schedule(20);
    }

    /** Preview user-selected ranges without automatically skipping the draft or its neighbours. */
    public void preview(long start,long until) {
        if (!current()) return;
        confirmedMutes.clear();
        previewStart=Math.max(0,start);
        previewUntil=until;
        restoreVolume();
        closePrompt();
        getPlayer().seekPrecisely(Math.max(0,start));
        schedule(30);
    }

    public void endPreview() { previewUntil=-1; schedule(0); }

    private String category(SponsorSegment s) {
        Integer label=getSponsorBlockData().getLocalizedRes(s.getCategory());
        return label==null?s.getCategory():getContext().getString(label);
    }

    private void confirm(SponsorSegment s) {
        AppDialogPresenter dialog=AppDialogPresenter.instance(getContext());
        if (dialog.isDialogShown() || getPlayer().isSuggestionsShown() ||
                getActivity()==null || !getActivity().hasWindowFocus()) return;
        int token=generation;
        pendingPrompt=s;
        promptStart=s.getStartMs();
        promptEnd=s.getEndMs();
        getPlayer().showControls(false);
        boolean mute=SponsorSegment.ACTION_MUTE.equals(s.getAction());
        String label=mute?getContext().getString(R.string.yourtube_mute)+" · "+category(s):
                getContext().getString(R.string.confirm_segment_skip,category(s));
        dialog.appendSingleButton(UiOptionItem.from(label,option->{
            if (token!=generation || pendingPrompt!=s || !current() || !profile.enabled() ||
                    !SegmentClock.contains(s,getPlayer().getPositionMs())) return;
            if (mute) {
                confirmedMutes.add(s);
                closePrompt();
                schedule(0);
            } else execute(s,s.getEndMs(),false);
        }));
        // The media clock above expires this dialog even if speed or playback state changes.
        dialog.setCloseTimeoutMs(0);
        dialog.enableTransparent(true);
        dialog.enableOverlay(true);
        dialog.enableExpandable(false);
        dialog.setId(CONTENT_BLOCK_ID);
        // A short segment may expire while the dialog activity is still starting.
        // closeDialog() cannot dismiss a pending view until it has been attached.
        dialog.setOnStart(()->{
            if (dialog.getId()!=CONTENT_BLOCK_ID) return;
            if (token!=generation || pendingPrompt!=s || !current() || !profile.enabled() ||
                    !SegmentClock.contains(s,getPlayer().getPositionMs())) dialog.closeDialog();
        });
        dialog.showDialog(getContext().getString(R.string.content_block_provider));
    }

    private void closePrompt() {
        if (promptEnd<0) return;
        pendingPrompt=null;
        promptStart=promptEnd=-1;
        AppDialogPresenter dialog=AppDialogPresenter.instance(getContext());
        if (dialog.isDialogShown() && dialog.getId()==CONTENT_BLOCK_ID) dialog.closeDialog();
    }

    @Override public void onButtonClicked(int id, int state) {
        if (id!=R.id.action_content_block || !current()) return;
        if (profile!=null && profile.enabled()) {
            long position=getPlayer().getPositionMs();
            for (SponsorSegment s:segments) {
                if (s.getStartMs()>position) break;
                if (SponsorProfiles.seekable(s) && !isHidden(s) && SegmentClock.contains(s,position)) {
                    execute(s,s.getEndMs(),false);
                    return;
                }
            }
        }
        if (!canChangeSettings()) return;
        getSponsorBlockData().setSponsorBlockEnabled(state!=PlayerUI.BUTTON_ON);
        getSponsorBlockData().stopExcludingChannel(channelId);
        refresh();
    }

    private boolean canChangeSettings() {
        return !getGeneralData().isChildModeEnabled() && getGeneralData().getSettingsPassword()==null;
    }

    @Override public void onButtonLongClicked(int id,int state) {
        if (id==R.id.action_content_block && canChangeSettings()) SponsorBlockSettingsPresenter.instance(getContext()).show(this::refresh);
    }
}
