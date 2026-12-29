package com.liskovsoft.smartyoutubetv2.tv.ui.playback;

import android.app.Dialog;
import android.graphics.*;
import android.graphics.drawable.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import android.util.TypedValue;
import android.animation.ObjectAnimator;
import static android.view.KeyEvent.*;
import static android.view.ViewGroup.LayoutParams.*;
import com.google.android.exoplayer2.*;
import com.liskovsoft.mediaserviceinterfaces.data.SponsorSegment;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.controllers.SponsorBlockController;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.PlaybackPresenter;
import com.liskovsoft.smartyoutubetv2.common.prefs.*;
import com.liskovsoft.smartyoutubetv2.common.utils.YourTubeMotion;
import com.liskovsoft.smartyoutubetv2.common.utils.YourTubeDialog;
import com.liskovsoft.smartyoutubetv2.tv.R;
import io.reactivex.android.schedulers.AndroidSchedulers;
import io.reactivex.disposables.Disposable;
import java.util.*;
import java.util.List;

/** One activity, one playback engine and one explicitly confirmed submission per session. */
final class SegmentStudio extends Dialog {
    private static final int WHITE=Color.WHITE, MINT=0xff69efba, GREY=0xffc3cbd8, DARK=0xff0d121b;
    private static final int[] FRAMES={1,5,10,20,50,100}, SECONDS={1,5,10,30,60};
    private static final String[] RULES={
        "Paid promotion. Include the segue if it makes a clean cut. Keep relevant commentary. A banner alone isn’t a skip.",
        "Unpaid promotion of a product, service or the creator’s own work. Keep discussion relevant to the main topic.",
        "The creator received special access to the subject. Apply a label to the video as a whole.",
        "Requests to subscribe, like or comment. Keep useful viewer instructions and genuine discussion.",
        "Choose the single moment that delivers the main promise of the title. Avoid giving away the outcome early.",
        "Repeated opening graphics or a break animation. Keep introductions that explain the topic.",
        "Closing credits or end screens. Keep any remaining content, including material after the credits.",
        "A preview or recap of other material. Keep information needed to follow this video.",
        "Opening greetings or a teaser hook. Keep the actual introduction to the subject.",
        "A separable tangent or joke. Avoid removing context, opinions or the main entertainment.",
        "Mark a distinct topic. Use a concise, neutral title in the video’s language. Submission may require permission.",
        "Non-music in a music video. Keep all of the song, including instrumental passages."
    };
    private final PlaybackActivity host;
    private final PlaybackFragment player;
    private final SimpleExoPlayer engine;
    private final SponsorBlockController controller;
    private final PlaybackPresenter presenter;
    private final SponsorContributions store;
    private final String video;
    private final long length,original;
    private final boolean playing;
    private final PlaybackParameters parameters;
    private final StudioFrames frames;
    private final FrameLayout root;
    private final View surface;
    private final ViewGroup.LayoutParams normal;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final float unit;
    private final boolean mobile;
    private FrameLayout.LayoutParams mobileVideo;
    private StudioDrafts drafts;
    private SponsorDraft draft;
    private Runnable back;
    private Disposable request;
    private ObjectAnimator pulse;
    private boolean closed,sending,editing,timing,fine,end,slow,held,waiting,verified,preview,loop,watch,all,cut,started;
    private int step,category,previewIndex;
    private int pressedOkKey;
    private long us,deadline,last,begin,finish,mark,stop,downAt=-1;
    private final Deque<Long> undo=new ArrayDeque<>(),redo=new ArrayDeque<>();
    private TextView clock,details,steps,caption;
    private Ruler ruler;
    private LinearLayout body,buttons;
    private View focus;
    private SponsorDraft sample;
    private final List<SponsorSegment> community=new ArrayList<>();
    private final Runnable pulseTick=this::tick;

    SegmentStudio(PlaybackActivity host,PlaybackFragment player,SponsorBlockController controller) {
        super(host,android.R.style.Theme_Material_NoActionBar_Fullscreen);
        this.host=host;this.player=player;this.controller=controller;
        mobile="app.yourtube.mobile".equals(host.getPackageName());
        presenter=PlaybackPresenter.instance(host);
        engine=player.editorPlayer();
        video=player.getVideo().videoId;
        store=new SponsorContributions(host,video);
        original=engine.getCurrentPosition();length=player.getDurationMs();
        playing=engine.getPlayWhenReady();parameters=engine.getPlaybackParameters();
        frames=new StudioFrames(engine.getVideoFormat()==null?-1:engine.getVideoFormat().frameRate);
        surface=host.findViewById(R.id.surface_root);
        normal=surface.getLayoutParams();
        android.util.DisplayMetrics metrics=host.getResources().getDisplayMetrics();
        unit=Math.min(metrics.widthPixels/1280f,metrics.heightPixels/720f);
        root=new FrameLayout(host);
        Window window=getWindow();
        window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        setContentView(root);
        setCanceledOnTouchOutside(false);
        setOnDismissListener(d->{if (!closed) close(true,false);});
    }

    void open() {
        try {drafts=store.load();} catch(Exception broken) {
            new YourTubeDialog.Builder(host).setTitle("Unreadable local draft")
                .setMessage("Keep this draft or permanently discard it?")
                .setNegativeButton("Keep",null).setPositiveButton("Discard",(d,i)->store.discard()).show();
            return;
        }
        host.studio=this;
        // Pause first so the cast sender sees the genuine pause, never the preview.
        engine.setPlayWhenReady(false);
        presenter.setEditorInterrupt(this::interrupted);
        controller.editing(true);
        player.hideControlsOverlay(false);
        engine.setPlaybackParameters(PlaybackParameters.DEFAULT);
        engine.setVideoFrameMetadataListener(frames);
        host.getScreensaverManager().disableChecked();
        host.getScreensaverManager().setBlocked(true);
        community.addAll(controller.getSegments());
        show();
        getWindow().setLayout(MATCH_PARENT,MATCH_PARENT);
        if (drafts.items.isEmpty()) fresh();
        else {
            draft=drafts.current();
            boolean changed=drafts.duration!=0 && drafts.duration!=length;
            if (changed) drafts.previews.clear();
            drafts.duration=length;
            page(0,"Local drafts",changed?"Video duration changed":"Continue editing?",
                    drafts.items.size()+" saved   ·   "+SponsorDraft.label(draft.category)+"   ·   "+draft.range()+
                    (changed?"\nCheck both boundaries and preview again.":""),()->close(true,false));
            button("Continue",this::resumeDraft);
            button("All drafts",this::list);
            button("Discard…",this::discard);
            button("Exit",()->close(true,false));
        }
        handler.post(pulseTick);
    }

    private boolean valid() {
        return !closed && !host.isFinishing() && !host.isDestroyed() && player.editorPlayer()==engine &&
            player.getVideo()!=null && video.equals(player.getVideo().videoId) && store.sameProfile() &&
            !GeneralData.instance(host).isChildModeEnabled() && GeneralData.instance(host).getSettingsPassword()==null &&
            Math.abs(length-player.getDurationMs())<=1000;
    }

    void interrupted() {
        if (closed) return;
        if (!sending && drafts!=null && !drafts.items.isEmpty()) save();
        close(false,false);
        if (!host.isFinishing()) toast("Editor closed. Reopen SponsorBlock on the original video to continue.");
    }

    private void close(boolean restore,boolean current) {
        if (closed) return;
        closed=true;
        handler.removeCallbacksAndMessages(null);
        if (pulse!=null) pulse.cancel();
        if (request!=null) request.dispose();
        surface.setLayoutParams(normal);
        if (player.editorPlayer()==engine) {
            engine.clearVideoFrameMetadataListener(frames);
            player.setSegmentMuted(false);
            engine.setPlayWhenReady(false);
            engine.setPlaybackParameters(parameters);
            if (!current && video.equals(player.getVideo()!=null?player.getVideo().videoId:null)
                    && engine.getPlaybackState()!=Player.STATE_IDLE) seek(original);
        }
        host.studio=null;
        presenter.setEditorInterrupt(null);
        controller.editing(false);
        host.getScreensaverManager().setBlocked(false);
        if (restore && player.editorPlayer()==engine) {
            engine.setPlayWhenReady(playing);
            if (!playing && current) presenter.onPause();
        }
        if (!restore || !playing) host.getScreensaverManager().enableChecked();
        dismiss();
    }

    private boolean save() {
        if (store.save(drafts)) return true;
        toast("Couldn’t save the draft. Check free space or your profile.");
        return false;
    }

    private void toast(String s) {Toast.makeText(host,s,Toast.LENGTH_LONG).show();}
    private int px(int n) {return Math.round(n*unit);}
    private GradientDrawable box(int colour,int radius) {
        GradientDrawable shape=new GradientDrawable();
        shape.setColor(colour);shape.setCornerRadius(px(radius));return shape;
    }
    private TextView text(String value,int size,int colour) {
        TextView t=new TextView(host);
        t.setText(value);t.setTextColor(colour);
        if(mobile)t.setTextSize(size>=26?19:15);
        else t.setTextSize(TypedValue.COMPLEX_UNIT_PX,px(size));
        if (size>=25) t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setGravity(Gravity.CENTER_VERTICAL);
        return t;
    }
    private LinearLayout line(boolean vertical) {
        LinearLayout l=new LinearLayout(host);
        l.setOrientation(vertical?LinearLayout.VERTICAL:LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }
    private void add(View view,int x,int y,int w,int h) {
        FrameLayout.LayoutParams lp=new FrameLayout.LayoutParams(px(w),px(h));
        lp.leftMargin=px(x);lp.topMargin=px(y);root.addView(view,lp);
    }
    private ImageView logo() {
        ImageView icon=new ImageView(host);icon.setImageResource(R.drawable.yt_sponsor);return icon;
    }
    private void layoutVideo(boolean small) {
        if (!small) {surface.setLayoutParams(normal);return;}
        if(mobile && mobileVideo!=null){surface.setLayoutParams(mobileVideo);return;}
        FrameLayout.LayoutParams lp=new FrameLayout.LayoutParams(px(608),px(342),Gravity.TOP|Gravity.CENTER_HORIZONTAL);
        lp.topMargin=px(15);surface.setLayoutParams(lp);
    }
    private void screen(int n,boolean small,Runnable previousScreen) {
        if (pulse!=null) pulse.cancel();
        if (request!=null) {request.dispose();request=null;}
        back=previousScreen;
        touchTiming=timing=slow=preview=held=waiting=false;
        engine.setPlayWhenReady(false);
        player.setSegmentMuted(false);
        root.removeAllViews();
        root.setVisibility(View.VISIBLE);
        root.setBackgroundColor(small?Color.TRANSPARENT:0xb0090d14);
        if(mobile){
            focus=null;
            caption=text("",19,WHITE);
            body=line(true);
            body.setPadding(dp(16),dp(12),dp(16),dp(16));
            mobilePanel(body,small);
            if(!sending){
                LinearLayout header=line(false);
                body.addView(header,MATCH_PARENT,WRAP_CONTENT);
                touchButton(header,"Back",this::onBackPressed);
                TextView title=text(n>0?"Step "+n+" / 7":"YourTube",20,MINT);
                title.setGravity(Gravity.CENTER);
                header.addView(title,new LinearLayout.LayoutParams(0,WRAP_CONTENT,1));
                touchButton(header,"Exit",this::exit);
            }
            YourTubeMotion.enter(body,dp(6));
            return;
        }
        layoutVideo(small);
        if (small) {
            View left=new View(host),right=new View(host),bottom=new View(host);
            for (View v:new View[]{left,right,bottom}) v.setBackgroundColor(DARK);
            add(left,0,0,336,720);add(right,944,0,336,720);add(bottom,0,357,1280,363);
            add(text(SponsorDraft.label(draft.category),23,MINT),48,127,278,78);
            add(text(SponsorDraft.actionLabel(draft.action),21,WHITE),48,204,250,60);
            add(text("Hold OK for full screen.\nRelease to return.",20,GREY),984,123,266,132);
        }
        add(logo(),47,25,42,42);
        add(text("SponsorBlock",27,WHITE),102,23,225,48);
        add(text(n>0?"Segment editor    "+n+" / 7":"YourTube",21,WHITE),977,23,270,48);
        focus=null;
        body=line(true);
        body.setGravity(Gravity.TOP);
        body.setBackground(box(YourTubeAppearance.get(host).highContrast?Color.BLACK:0xfa101620,23));
        body.setPadding(px(32),px(22),px(32),px(22));
        if (small) add(body,44,369,1192,276); else add(body,134,110,1012,491);
        YourTubeMotion.enter(body,px(12));
        caption=text("← →  Choose      OK  Select      Back  Previous                                      Hold Back to exit",19,WHITE);
        add(caption,54,656,1180,48);
    }
    private void page(int n,String label,String title,String message,Runnable previousScreen) {
        screen(n,false,previousScreen);
        if(mobile){
            body.addView(text(label,21,MINT));
            body.addView(text(title,36,WHITE));
            TextView description=text(message,23,GREY);
            description.setPadding(0,dp(12),0,dp(16));
            body.addView(description);
            actions();
            return;
        }
        body.addView(text(label,21,MINT),MATCH_PARENT,px(47));
        body.addView(text(title,36,WHITE),MATCH_PARENT,px(75));
        ScrollView scroll=new ScrollView(host);
        scroll.addView(text(message,23,GREY));
        body.addView(scroll,new LinearLayout.LayoutParams(MATCH_PARENT,0,1));
        actions();
    }
    private void actions() {
        if(mobile){buttons=line(true);body.addView(buttons,MATCH_PARENT,WRAP_CONTENT);return;}
        HorizontalScrollView bar=new HorizontalScrollView(host);
        bar.setHorizontalScrollBarEnabled(false);
        buttons=line(false);
        bar.addView(buttons);
        body.addView(bar,MATCH_PARENT,px(73));
    }
    private TextView choice(String label,Runnable run) {
        TextView t=text(label,20,WHITE);
        t.setFocusable(true);t.setClickable(true);t.setSingleLine(true);
        if(mobile){
            t.setSingleLine(false);
            t.setMinHeight(dp(48));
            t.setPadding(dp(12),dp(8),dp(12),dp(8));
        }else t.setPadding(px(18),0,px(18),0);
        t.setBackground(box(0xff232b39,15));
        t.setOnFocusChangeListener((v,f)->{
            t.setBackground(box(f?WHITE:0xff232b39,15));t.setTextColor(f?DARK:WHITE);
            if(f) YourTubeMotion.select(t);
        });
        t.setOnClickListener(v->{if (valid()) run.run();else interrupted();});
        return t;
    }
    private void button(String label,Runnable run) {
        TextView t=choice(label,run);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(mobile?MATCH_PARENT:WRAP_CONTENT,mobile?WRAP_CONTENT:px(55));
        lp.setMargins(px(6),px(6),px(6),px(6));buttons.addView(t,lp);
        if (focus==null) {focus=t;t.requestFocus();}
    }
    private void fresh() {
        draft=new SponsorDraft();
        editing=false;
        category=0;
        drafts.duration=length;
        categories();
    }
    private void categories() {
        screen(1,false,this::exit);
        if(mobile){
            body.addView(text("What are you marking?",30,WHITE));
            actions();
            for(int i=0;i<SponsorDraft.CATEGORIES.length;i++){
                int selection=i;
                button(SponsorDraft.LABELS[i],()->{
                    ImageView qr=new ImageView(host);
                    qr.setImageResource(R.drawable.sb_guidelines);
                    qr.setAdjustViewBounds(true);
                    qr.setMaxHeight(dp(160));
                    qr.setContentDescription("SponsorBlock submission guidelines");
                    new YourTubeDialog.Builder(host).setTitle(SponsorDraft.LABELS[selection])
                        .setMessage(RULES[selection]+"\n\nKeep the cut natural and check for existing segments.\nwiki.sponsor.ajay.app/w/Guidelines")
                        .setView(qr).setPositiveButton("Continue",(dialog,which)->{if(valid())choose(selection);})
                        .setNegativeButton("Back",null).show();
                });
            }
            return;
        }
        FrameLayout.LayoutParams lp=(FrameLayout.LayoutParams)body.getLayoutParams();
        lp.width=px(1180);lp.leftMargin=px(50);lp.height=px(530);lp.topMargin=px(93);
        body.setLayoutParams(lp);
        body.setOrientation(LinearLayout.HORIZONTAL);
        ScrollView scroller=new ScrollView(host);
        LinearLayout options=line(true);
        scroller.addView(options);
        body.addView(scroller,px(387),MATCH_PARENT);
        LinearLayout info=line(true);info.setPadding(px(26),0,px(26),0);
        body.addView(info,new LinearLayout.LayoutParams(0,MATCH_PARENT,1));
        TextView name=text("",28,WHITE),rules=text("",21,GREY);
        info.addView(text("SUBMISSION RULES",18,MINT),MATCH_PARENT,px(48));
        info.addView(name,MATCH_PARENT,px(88));
        info.addView(rules,MATCH_PARENT,px(283));
        info.addView(text("OK   Continue  →",22,MINT),MATCH_PARENT,px(55));
        LinearLayout code=line(true);
        body.addView(code,px(225),MATCH_PARENT);
        ImageView qr=new ImageView(host);
        qr.setImageResource(R.drawable.sb_guidelines);
        qr.getDrawable().setFilterBitmap(false);
        qr.setContentDescription("Official SponsorBlock submission guidelines");
        code.addView(qr,px(216),px(216));
        code.addView(text("Scan for the full guidelines",21,WHITE),MATCH_PARENT,px(96));
        code.addView(text("wiki.sponsor.ajay.app\n/w/Guidelines",17,GREY),MATCH_PARENT,px(80));
        caption.setText(getContext().getString(R.string.yt_ui_category));
        for (int i=0;i<SponsorDraft.CATEGORIES.length;i++) {
            int index=i;
            TextView t=choice(SponsorDraft.LABELS[i],()->choose(index));
            t.setSingleLine(false);t.setMaxLines(2);
            View.OnFocusChangeListener colour=t.getOnFocusChangeListener();
            t.setOnFocusChangeListener((v,f)->{
                colour.onFocusChange(v,f);
                if (f) {
                    category=index;name.setText(SponsorDraft.LABELS[index]);
                    rules.setText(getContext().getString(R.string.yt_ui_cut_rules,RULES[index]));
                }
            });
            LinearLayout.LayoutParams item=new LinearLayout.LayoutParams(MATCH_PARENT,px(65));
            item.setMargins(px(5),px(5),px(5),px(5));options.addView(t,item);
        }
        options.getChildAt(category).requestFocus();
    }

    private void choose(int index) {
        category=index;
        String key=SponsorDraft.CATEGORIES[index];
        String[] choices=SponsorDraft.actions(key);
        if (choices.length==1) {select(key,choices[0]);return;}
        screen(1,false,this::categories);
        body.addView(text(SponsorDraft.label(key),22,MINT),MATCH_PARENT,mobile?WRAP_CONTENT:px(51));
        body.addView(text("What should happen during playback?",33,WHITE),MATCH_PARENT,mobile?WRAP_CONTENT:px(78));
        for (String choice:choices) {
            String label=choice.equals("skip")?"Skip   ·   Jump past the whole section":
                choice.equals("mute")?"Mute   ·   Silence the audio and keep the picture":
                "Label the whole video   ·   Don’t skip or mute anything";
            TextView t=choice(label,()->select(key,choice));
            LinearLayout.LayoutParams item=new LinearLayout.LayoutParams(MATCH_PARENT,mobile?WRAP_CONTENT:px(74));
            item.setMargins(px(6),px(8),px(6),px(8));body.addView(t,item);
            if (focus==null) {focus=t;t.requestFocus();}
        }
        caption.setText(getContext().getString(R.string.yt_ui_action));
    }

    private void select(String key,String action) {
        if (!editing) {drafts.items.add(draft);drafts.index=drafts.items.size()-1;}
        invalidatePreview();
        draft.category=key;draft.action=action;
        if (!"chapter".equals(action)) draft.description="";
        if (draft.point()) draft.end=-1;
        if (draft.full()) draft.start=draft.end=-1;
        editing=true;
        save();
        resumeDraft();
    }
    private void resumeDraft() {
        editing=true;
        category=Math.max(0,Arrays.asList(SponsorDraft.CATEGORIES).indexOf(draft.category));
        if (draft.full()) review();
        else if (draft.start<0) boundary(false,false,original);
        else if (!draft.point() && draft.end<=draft.start) boundary(true,false,draft.start);
        else if (draft.action.equals("chapter") && draft.description.trim().isEmpty()) chapter();
        else review();
    }
    private void invalidatePreview() { drafts.previews.remove(draft.previewKey(length)); }
    private void chapter() {
        EditText input=new EditText(host);input.setSingleLine(true);input.setText(draft.description);
        input.setHint("Short, neutral chapter title");
        new YourTubeDialog.Builder(host).setTitle("Chapter title").setView(input)
            .setBackAction(this::review).setNegativeButton("Back",(d,i)->review())
            .setPositiveButton("Apply",(d,i)->{
                if (!valid()) return;
                invalidatePreview();draft.description=input.getText().toString().trim();save();review();
            }).show();
        input.requestFocus();
    }

    private void boundary(boolean lastBoundary,boolean precise,long ms) {
        end=lastBoundary;fine=precise;
        boolean sameFrame=timing && verified && ms==time() && frames.renderedUs()==us;
        screen((end?4:2)+(fine?1:0),true,()->{
            if (fine) boundary(end,false,time());
            else if (draft.error(length)==null) review();
            else if (end) boundary(false,true,draft.start);
            else if (SponsorDraft.actions(draft.category).length>1) choose(category);
            else categories();
        });
        timing=true;step=fine?0:2;undo.clear();redo.clear();
        String label=draft.point()?"Highlight":end?"End":"Start";
        String what=draft.action.equals("skip")?(end?"First frame to keep":"First frame to skip"):label+" frame";
        LinearLayout heading=line(false);
        heading.addView(text(fine?what:"Find the "+label.toLowerCase(Locale.UK),27,WHITE),new LinearLayout.LayoutParams(0,px(45),1));
        clock=text("",32,MINT);heading.addView(clock);
        body.addView(heading);
        details=text("",18,GREY);body.addView(details,MATCH_PARENT,px(34));
        ruler=new Ruler();body.addView(ruler,MATCH_PARENT,px(78));
        steps=text("",21,WHITE);body.addView(steps,MATCH_PARENT,px(48));
        caption.setText(getContext().getString(R.string.yt_ui_move_help,fine?"Set "+label:"Refine",fine?"Step slowly":"Fine step"));
        if (mobile) touchMarkers(label);
        if (sameFrame) updateTime();
        else move(ms*1000);
    }

    private int dp(int size){return Math.round(size*host.getResources().getDisplayMetrics().density);}
    private TextView touchButton(LinearLayout row,String label,Runnable run){
        TextView t=choice(label,run);
        t.setTextSize(15);
        t.setGravity(Gravity.CENTER);
        t.setSingleLine(false);
        t.setPadding(dp(4),dp(6),dp(4),dp(6));
        t.setMinHeight(dp(48));
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,WRAP_CONTENT,1);
        lp.setMargins(dp(3),dp(3),dp(3),dp(3));
        row.addView(t,lp);
        return t;
    }
    private void mobilePanel(LinearLayout content,boolean videoVisible){
        ScrollView panel=new ScrollView(host);
        panel.setBackgroundColor(DARK);
        panel.addView(content,MATCH_PARENT,WRAP_CONTENT);
        root.addView(panel,MATCH_PARENT,MATCH_PARENT);
        if(!videoVisible){layoutVideo(false);return;}
        View.OnLayoutChangeListener resize=(v,l,t,r,b,ol,ot,or,ob)->{
            if(r-l!=or-ol || b-t!=ob-ot)resizePreview(panel,r-l,b-t);
        };
        root.addOnLayoutChangeListener(resize);
        panel.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener(){
            public void onViewAttachedToWindow(View v){}
            public void onViewDetachedFromWindow(View v){root.removeOnLayoutChangeListener(resize);}
        });
        android.util.DisplayMetrics metrics=host.getResources().getDisplayMetrics();
        resizePreview(panel,root.getWidth()>0?root.getWidth():metrics.widthPixels,
                root.getHeight()>0?root.getHeight():metrics.heightPixels);
    }
    private void resizePreview(View panel,int width,int height){
        boolean wide=width>height;
        int w=wide?width/2:Math.min(width,height*16/27);
        int h=Math.min(height,w*9/16);
        mobileVideo=new FrameLayout.LayoutParams(w,h,wide?Gravity.START|Gravity.CENTER_VERTICAL:Gravity.TOP|Gravity.CENTER_HORIZONTAL);
        if(!held)surface.setLayoutParams(mobileVideo);
        FrameLayout.LayoutParams bounds=new FrameLayout.LayoutParams(MATCH_PARENT,MATCH_PARENT);
        if(wide)bounds.leftMargin=w;else bounds.topMargin=h;
        panel.setLayoutParams(bounds);
    }
    private void touchMarkers(String label){
        // Keep the frame visible. Use a scrollable panel beside it on wide screens.
        body.removeAllViews();
        LinearLayout content=body;
        TextView heading=text((fine?"Refine ":"Find ")+label.toLowerCase(Locale.UK)+"  ·  "+SponsorDraft.label(draft.category),22,WHITE);
        heading.setTextSize(16);
        content.addView(heading);
        clock=text("",30,MINT);clock.setTextSize(23);content.addView(clock);
        ruler=new Ruler();content.addView(ruler,MATCH_PARENT,dp(50));
        LinearLayout moveRow=line(false);content.addView(moveRow,MATCH_PARENT,WRAP_CONTENT);
        touchButton(moveRow,"Earlier",()->{slow=false;shift(-1);});
        steps=touchButton(moveRow,"Step",()->{
            slow=false;
            int[] values=fine?FRAMES:SECONDS;
            String[] labels=new String[values.length];
            for(int i=0;i<values.length;i++)labels[i]=values[i]+(fine?(values[i]==1?" frame":" frames"):" s");
            new YourTubeDialog.Builder(host).setTitle("Step size").setItems(labels,(dialog,i)->{
                if(valid() && timing){step=i;updateTime();}
            }).setNegativeButton("Cancel",null).show();
        });
        touchButton(moveRow,"Later",()->{slow=false;shift(1);});
        LinearLayout commit=line(false);content.addView(commit,MATCH_PARENT,WRAP_CONTENT);
        if(fine)touchButton(commit,"Slow / pause",()->{slow=!slow;updateTime();});
        touchButton(commit,fine?"Set "+label.toLowerCase(Locale.UK):"Refine frame",this::commitMarker).setTextColor(MINT);
        details=text("",18,GREY);details.setTextSize(14);content.addView(details);
        LinearLayout other=line(false);content.addView(other,MATCH_PARENT,WRAP_CONTENT);
        touchButton(other,"Back",back);
        touchButton(other,"More",this::options);
        touchButton(other,"Exit",this::exit);
        touchTiming=true;
    }
    private boolean touchTiming;
    private long time() {return Math.round(us/1000d);}
    private void seek(long ms) {
        SeekParameters old=engine.getSeekParameters();
        engine.setSeekParameters(SeekParameters.EXACT);
        try {engine.seekTo(Math.max(0,Math.min(length-1,ms)));}
        finally {engine.setSeekParameters(old);}
    }
    private void move(long target) {
        us=Math.max(0,Math.min(length*1000,target));
        verified=false;waiting=true;frames.reset();
        deadline=SystemClock.uptimeMillis()+1800;
        seek(us/1000);
        updateTime();
    }
    private void updateTime() {
        clock.setText(SponsorDraft.compactTime(time()));
        String speed=frames.fps>0?String.format(Locale.UK,"%.3f fps",frames.fps):"Rate unknown";
        if (frames.fps>=1) speed+=String.format(Locale.UK,"  ·  %.2f ms/frame",frames.interval()/1000d);
        String status=waiting?"Locating frame…":verified?"Decoder timestamp":us==length*1000?"End of video":"Estimated";
        details.setText(getContext().getString(R.string.yt_ui_details,speed,status,(slow?"Play, Pause or Stop to freeze":
            touchTiming?"Tap the step size to change it":fine?"Hold ← or → to repeat":"Choose a rough point, then press OK"),(end?"    ·    Start "+SponsorDraft.compactTime(draft.start):"")));
        StringBuilder options=new StringBuilder(fine?"Frames     ":"Seconds     ");
        int[] values=fine?FRAMES:SECONDS;
        for(int i=0;i<values.length;i++) options.append(i==step?"[ "+values[i]+" ]":values[i]).append("     ");
        if(touchTiming)steps.setText(fine?getContext().getResources().getQuantityString(R.plurals.yt_ui_frames,values[step],values[step]):getContext().getString(R.string.yt_ui_seconds,values[step]));
        else steps.setText(getContext().getString(R.string.yt_ui_step_options,options,fine?"OK   Set marker":"OK   Refine frame"));
        ruler.invalidate();
    }

    private void shift(int direction) {
        if (fine && waiting && SystemClock.uptimeMillis()<deadline-1250) return;
        long target=fine?frames.step(us,direction*FRAMES[step]):us+direction*SECONDS[step]*1000000L;
        if (undo.size()>=100) undo.removeLast();
        undo.push(us);redo.clear();
        move(target);
    }
    private void history(Deque<Long> from,Deque<Long> to) {
        if (from.isEmpty()) return;
        to.push(us);move(from.pop());
    }
    private void options() {
        slow=false;
        new YourTubeDialog.Builder(host).setTitle("Adjust marker")
            .setItems(new String[]{"Undo movement","Redo movement","Start of video","End of video","Enter exact time","Previous step","Save or exit"},(dialog,index)->{
                if (!valid()) return;
                if (index==0) history(undo,redo);
                else if (index==1) history(redo,undo);
                else if (index==2 || index==3) {undo.push(us);redo.clear();move(index==2?0:length*1000);}
                else if (index==4) {
                    EditText input=new EditText(host);
                    input.setSingleLine(true);input.setText(SponsorDraft.time(time()));
                    new YourTubeDialog.Builder(host).setTitle("Time   ·   H:MM:SS.mmm").setView(input)
                        .setPositiveButton("Go",(d,i)->{
                            if (!valid()) return;
                            long value=SponsorDraft.parse(input.getText().toString().trim());
                            if (value<0 || value>length) {toast("Enter a time within the video.");return;}
                            undo.push(us);redo.clear();move(value*1000);
                        }).setNegativeButton("Cancel",null).show();
                    input.requestFocus();
                } else if (index==5) back.run(); else exit();
            }).setNegativeButton("Keep editing",null).show();
    }

    private void commitMarker() {
        slow=false;
        if (!fine) {boundary(end,true,time());return;}
        if (waiting) {toast("Wait for the frame to load.");return;}
        if (end && time()<=draft.start) {toast("End must be after the start.");return;}
        if (!end && time()>=length) {toast("Choose a frame before the end.");return;}
        if ((end?draft.end:draft.start)!=time()) invalidatePreview();
        if (end) draft.end=time();
        else {
            draft.start=time();
            if (draft.end<=draft.start) draft.end=-1;
        }
        save();resumeDraft();
    }

    private final class Ruler extends View {
        final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        Ruler() {super(host);}
        private void bar(Canvas c,float left,float right,int y,int h,int col) {
            paint.setColor(col);
            c.drawRect(left,px(y),Math.max(left+px(3),right),px(y+h),paint);
        }
        @Override protected void onDraw(Canvas c) {
            float w=getWidth(),x=w*time()/length;
            if (timing && fine) {
                bar(c,end?0:w/2,end?w/2:w,3,32,0xff215c50);
                for(int i=0;i<=20;i++) bar(c,w*i/20,w*i/20,i%5==0?3:12,i%5==0?32:14,i==10?WHITE:GREY);
                bar(c,w/2-px(2),w/2+px(2),0,39,WHITE);
            } else if (!timing && !draft.full() && draft.start>=0) {
                // A short skip may occupy less than one pixel on the full-video ruler.
                long left=Math.max(0,draft.start-5000),right=Math.min(length,draft.to()+5000);
                float scale=w/Math.max(1L,right-left);
                float a=(draft.start-left)*scale,b=(draft.to()-left)*scale;
                bar(c,0,w,14,14,0xff435366);
                bar(c,a,b,14,14,MINT);
                bar(c,Math.max(0,a-px(3)),a+px(3),3,35,WHITE);
                bar(c,Math.max(0,b-px(3)),b+px(3),3,35,WHITE);
                if (preview) c.drawCircle((time()-left)*scale,px(21),px(10),paint);
            }
            bar(c,0,w,53,10,0xff515e72);
            for(SponsorSegment s:community) if (s!=null) bar(c,w*s.getStartMs()/length,w*s.getEndMs()/length,53,10,com.liskovsoft.smartyoutubetv2.common.utils.SponsorCategoryIcons.color(host,s.getCategory()));
            for(SponsorDraft item:drafts.items) if (!item.full() && item.start>=0) {
                float a=w*item.start/length,b=w*item.to()/length;
                if (item==draft && timing) {if (end) b=x;else a=x;}
                if (item==draft && !item.point() && b>=a && b-a<px(14)) {
                    float centre=(a+b)/2;
                    a=Math.max(0,centre-px(7));b=Math.min(w,centre+px(7));
                }
                bar(c,a,b,53,10,com.liskovsoft.smartyoutubetv2.common.utils.SponsorCategoryIcons.color(host,item.category,true));
                bar(c,a,a,44,28,WHITE);
                if (b>a) bar(c,b,b,44,28,WHITE);
            }
            if (timing || preview) {paint.setColor(WHITE);c.drawCircle(x,px(58),px(8),paint);}
        }
    }

    private void review() {
        screen(6,true,this::list);
        boolean approved=drafts.previews.contains(draft.previewKey(length));
        body.addView(text(approved?"✓   Preview complete":"Review your markers",27,WHITE),MATCH_PARENT,mobile?WRAP_CONTENT:px(43));
        body.addView(text(draft.range()+(draft.full()||draft.point()?"":"    ·    "+SponsorDraft.compactTime(draft.end-draft.start))+
            "      Green: draft    ·    Purple: community",19,GREY),MATCH_PARENT,mobile?WRAP_CONTENT:px(35));
        ruler=new Ruler();body.addView(ruler,MATCH_PARENT,mobile?dp(54):px(78));actions();
        if (approved) button("Review submission",this::list);
        button(approved?"Preview again":"Preview",()->preview(false,false));
        if (!draft.full()) button("Edit start",()->boundary(false,true,Math.max(0,draft.start)));
        if (!draft.full() && !draft.point()) {
            button("Edit end",()->boundary(true,true,draft.end<0?draft.start:draft.end));
            button("Watch section",()->preview(true,false));
        }
        button("More…",this::more);
    }
    private void more() {
        page(6,"Edit draft",SponsorDraft.label(draft.category),draft.range()+"\n"+draft.description,this::review);
        if ("chapter".equals(draft.action)) button("Title",this::chapter);
        button("Category or behaviour",this::categories);
        button("All drafts",this::list);
        button("Discard…",this::discard);
        button("Exit",this::exit);
    }
    private void list() {
        if (drafts.items.isEmpty()) {fresh();return;}
        draft=drafts.current();
        category=Arrays.asList(SponsorDraft.CATEGORIES).indexOf(draft.category);
        editing=true;
        screen(7,false,this::exit);
        body.addView(text("Review drafts   ·   "+drafts.items.size(),30,WHITE),MATCH_PARENT,mobile?WRAP_CONTENT:px(58));
        ScrollView scroller=new ScrollView(host);
        LinearLayout rows=line(true);scroller.addView(rows);
        if(mobile)body.addView(scroller,MATCH_PARENT,WRAP_CONTENT);
        else body.addView(scroller,new LinearLayout.LayoutParams(MATCH_PARENT,0,1));
        for (int i=0;i<drafts.items.size();i++) {
            int index=i;
            SponsorDraft item=drafts.items.get(i);
            String status=drafts.previews.contains(item.previewKey(length))?"✓ Previewed":"Preview required";
            TextView row=choice(SponsorDraft.label(item.category)+"   ·   "+item.range()+"   ·   "+status,()->{
                drafts.index=index;draft=item;resumeDraft();
            });
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(MATCH_PARENT,mobile?WRAP_CONTENT:px(62));
            lp.setMargins(px(6),px(6),px(6),px(6));rows.addView(row,lp);
        }
        actions();
        if (drafts.uncertain) button("Check status",this::check);
        else if (drafts.ready(length)) button("Review & send",this::check);
        else button("Preview all",()->preview(false,true));
        button("Add another",this::fresh);
        if (drafts.ready(length)) button("Preview all",()->preview(false,true));
        button("Exit",this::exit);
        if (!drafts.ready(length)) rows.getChildAt(drafts.index).requestFocus();
        caption.setText(getContext().getString(R.string.yt_ui_draft));
    }

    private void preview(boolean raw,boolean every) {
        all=every;watch=raw;loop=false;
        previewIndex=all?0:drafts.index;
        startPreview();
    }
    private void startPreview() {
        sample=drafts.items.get(previewIndex);
        String error=sample.error(length);
        if (error!=null || drafts.conflict(sample) || (!sample.full() && !sample.point() &&
                sample.start==0 && sample.end==length && !"chapter".equals(sample.action))) {
            toast(error!=null?error:"Check for overlapping drafts or a whole-video skip.");
            drafts.index=previewIndex;draft=sample;resumeDraft();return;
        }
        draft=sample;
        drafts.index=previewIndex;
        category=Arrays.asList(SponsorDraft.CATEGORIES).indexOf(draft.category);
        screen(6,true,()->{drafts.index=previewIndex;review();});
        preview=true;started=cut=false;
        begin=sample.full()?0:watch?sample.start:Math.max(0,sample.start-5000);
        finish=sample.full()?Math.min(length,10000):watch?sample.end:Math.min(length,sample.to()+5000);
        mark=sample.from();stop=sample.to();
        clock=text("",26,WHITE);body.addView(clock,MATCH_PARENT,mobile?WRAP_CONTENT:px(49));
        details=text("",20,GREY);body.addView(details,MATCH_PARENT,mobile?WRAP_CONTENT:px(43));
        ruler=new Ruler();body.addView(ruler,MATCH_PARENT,mobile?dp(54):px(69));actions();
        button(loop?"Loop on":"Loop off",()->{
            loop=!loop;((TextView)focus).setText(loop?"Loop on":"Loop off");
        });
        if("app.yourtube.mobile".equals(host.getPackageName()))
            button("Play / pause",()->engine.setPlayWhenReady(!engine.getPlayWhenReady()));
        button("Start again",this::startPreview);
        button("Edit",back);
        caption.setText(getContext().getString(R.string.yt_ui_preview_help));
        seek(begin);
        last=begin;
        engine.setPlayWhenReady(true);
    }

    private void previewTick() {
        if(!preview)return;
        long now=engine.getCurrentPosition();
        if (engine.getPlaybackState()!=Player.STATE_READY && engine.getPlaybackState()!=Player.STATE_ENDED) {
            clock.setText(getContext().getString(R.string.yt_ui_loading_preview));return;
        }
        if (!started) {
            if (Math.abs(now-begin)>1500) {toast("Preview position changed. Please replay.");back.run();return;}
            started=true;
        }
        if (now<last-200 || now>last+1800) {toast("Preview interrupted. Please replay.");back.run();return;}
        last=now;
        if (!watch && !sample.full() && !cut && now>=mark) {
            // A stalled callback may have jumped over the entire cut. Never
            // mark that as heard/seen, or seek backwards to an expired end.
            if (missedWindow(sample.action,now,stop)) {
                engine.setPlayWhenReady(false);
                preview=false;
                toast("Preview missed the segment. Please replay it.");
                back.run();
                return;
            }
            cut=true;
            if ("skip".equals(sample.action)) {
                if (stop>=length) {completePreview();return;}
                seek(stop);last=stop;return;
            }
            if ("mute".equals(sample.action)) player.setSegmentMuted(true);
        }
        if (cut && now>=stop && "mute".equals(sample.action)) player.setSegmentMuted(false);
        us=now*1000;ruler.invalidate();
        clock.setText(getContext().getString(R.string.yt_ui_preview_clock,watch?"Watch section":all?"Preview "+(previewIndex+1)+" / "+drafts.items.size():"Preview",SponsorDraft.compactTime(now)));
        details.setText(getContext().getString(R.string.yt_ui_preview_details,SponsorDraft.actionLabel(sample.action),sample.range(),sample.full()?"Label only":now<mark?"Before":now>=stop?"After":"In segment"));
        if (now>=finish || engine.getPlaybackState()==Player.STATE_ENDED) {
            if (now+150<finish || (!watch && !sample.full() && !cut)) {toast("Preview incomplete");back.run();}
            else completePreview();
        }
    }
    static boolean missedWindow(String action,long now,long end){
        return now>=end && ("mute".equals(action) || "skip".equals(action));
    }
    private void completePreview() {
        engine.setPlayWhenReady(false);
        player.setSegmentMuted(false);
        if (!watch) {
            drafts.previews.add(sample.previewKey(length));
            save();
        }
        if (loop) {startPreview();return;}
        if (all && ++previewIndex<drafts.items.size()) {startPreview();return;}
        if (all) list();else review();
    }

    private void tick() {
        if (!valid()) {interrupted();return;}
        if (preview) previewTick();
        else if (timing) {
            long now=SystemClock.uptimeMillis();
            if (waiting) {
                long pts=frames.renderedUs();
                if (pts>=0 && Math.abs(pts-us)<Math.max(2*frames.interval(),90000) && us!=length*1000) {
                    us=pts;waiting=false;verified=true;
                } else if (now>=deadline || us==length*1000) waiting=false;
                if (!waiting) {updateTime();deadline=now+220;}
            } else if (slow && now>=deadline) {
                if (us>=length*1000) slow=false;
                else {undo.push(us);if (undo.size()>100) undo.removeLast();redo.clear();move(frames.step(us,1));}
            }
        }
        if (!closed) handler.postDelayed(pulseTick,preview?16:timing?32:250);
    }

    private void check() {
        if (!drafts.uncertain && !drafts.ready(length)) {toast("Preview every draft first.");return;}
        if (!save()) return;
        page(7,"Read-only check","Checking SponsorBlock…","Checking the current video for matching or overlapping submissions.",this::list);
        button("Cancel",this::list);
        request=controller.submissionSegments(video,new HashSet<>(Arrays.asList(SponsorDraft.CATEGORIES)))
            .subscribeOn(io.reactivex.schedulers.Schedulers.io()).observeOn(AndroidSchedulers.mainThread())
            .subscribe(this::checked,e->{
                if (!valid()) return;
                page(7,"Drafts kept","Couldn’t check submissions","No submission was sent. Check your connection and try again.",this::list);
                button("Retry check",this::check);button("Back",this::list);
            });
    }
    private void checked(List<SponsorSegment> records) {
        if (!valid()) return;
        community.clear();community.addAll(records);
        if (records==null) {toast("Check unavailable. Drafts kept.");list();return;}
        StringBuilder warnings=new StringBuilder();
        boolean blocked=false;
        for (SponsorDraft item:drafts.items) for (SponsorSegment other:records) {
            if (other==null) continue;
            long a=other.getStartMs(),b=other.getEndMs();
            boolean match=item.matches(other.getCategory(),other.getAction(),a,b);
            if (warnings.length()==0 && other.getVideoDurationMs()>0 && Math.abs(other.getVideoDurationMs()-length)>1000) {
                warnings.append("Video duration differs from community data. Verify your markers.\n");
            }
            boolean overlap=!item.full() && !item.point() && a<item.end && b>item.start;
            if (!match && !overlap) continue;
            blocked|=match || (other.isLocked() && item.category.equals(other.getCategory()));
            warnings.append(match?"Existing match":other.isLocked()?"Locked overlap":"Overlap")
                .append("   ·   ").append(SponsorDraft.label(other.getCategory())).append("\nCommunity   ")
                .append(SponsorDraft.segmentTime(other.getAction(),a,b)).append("\nYour draft   ").append(item.range()).append("\n");
        }
        if (blocked || warnings.length()>0 || drafts.uncertain) {
            page(7,"Check before sending",blocked?"Existing submission found":drafts.uncertain?"Delivery still unconfirmed":"Compare the timing",
                warnings.length()>0?warnings.toString():"No matching segment is visible yet. It may take time to appear. Do not retry until you have checked.",this::list);
            button("Review drafts",this::list);
            if (!blocked && !drafts.uncertain) button("Continue to review",this::confirm);
            if (!blocked && drafts.uncertain) button("I checked · reset status",()->{drafts.uncertain=false;save();list();});
            button("Exit",this::exit);
        } else confirm();
    }

    private void confirm() {
        if (!drafts.ready(length)) {list();return;}
        StringBuilder message=new StringBuilder();
        for (SponsorDraft item:drafts.items) message.append(SponsorDraft.label(item.category)).append("   ·   ")
                .append(SponsorDraft.actionLabel(item.action)).append("   ·   ").append(item.range())
                .append("  ").append(item.description).append("\n");
        message.append("\nSponsorBlock receives your video ID and private contributor ID. Contributions are public under a pseudonym.");
        page(7,"✓   Preview complete","Submit publicly to SponsorBlock?",message.toString(),this::list);
        button("Back to drafts",this::list);
        button("Submit "+drafts.items.size()+" now",this::send);
    }
    private void send() {
        if (sending || !valid() || !drafts.ready(length)) return;
        drafts.uncertain=true;
        if (!save()) {drafts.uncertain=false;return;}
        drafts.uncertain=false;
        sending=true;
        page(7,"SponsorBlock","Submitting…","Waiting for confirmation. No automatic retries.",()->toast("Waiting for SponsorBlock"));
        ImageView icon=logo();body.addView(icon,px(110),px(110));
        if (YourTubeMotion.enabled(root)) {
            pulse=ObjectAnimator.ofFloat(icon,View.ALPHA,1f,.22f,1f);
            pulse.setDuration(1400);pulse.setRepeatCount(ObjectAnimator.INFINITE);pulse.start();
        }
        store.publish(drafts,length,(ok,message)->host.runOnUiThread(()->{
            sending=false;
            if (!valid()) return;
            if (ok) {
                drafts=new StudioDrafts();
                controller.refresh();
                page(7,"✓   Submission accepted","Add another segment?",message,this::returnToPlayer);
                button("Add another",this::fresh);button("Return to player",this::returnToPlayer);
            } else {
                drafts.uncertain=message.startsWith("Result unknown");
                save();
                page(7,"Drafts kept","Submission not confirmed",message,this::list);
                button("Check status",this::check);button("Review drafts",this::list);button("Exit",this::exit);
            }
        }));
    }

    private void discard() {
        page(0,"Local draft","Discard this draft?",draft.range()+"\nThis removes only the selected local draft.",this::list);
        button("Keep",this::list);
        button("Discard",()->{
            int index=drafts.index;
            SponsorDraft removed=drafts.items.remove(index);
            drafts.index=Math.max(0,index-1);
            if (!save()) {drafts.items.add(index,removed);drafts.index=index;list();return;}
            if (drafts.items.isEmpty()) returnToPlayer();else list();
        });
    }
    private void exit() {
        if (sending) {toast("Waiting for SponsorBlock");return;}
        if (drafts.items.isEmpty()) {
            if (engine.getCurrentPosition()==original) close(true,false); else returnToPlayer();
            return;
        }
        boolean marker=timing;
        boolean wasFine=fine,wasEnd=end;
        long value=time();
        Runnable stay=marker?()->boundary(wasEnd,wasFine,value):this::list;
        page(0,mobile?"Drafts on this device":"Drafts on this TV","Leave the editor?",marker?"Your confirmed markers will be saved. The unconfirmed frame is not a marker.":"Keep your drafts for this video and continue later.",stay);
        button("Save and exit",()->{if (save()) returnToPlayer();});
        button("Continue editing",stay);
        if (editing) button("Discard draft…",this::discard);
    }
    private void returnToPlayer() {
        page(0,"Playback","Where should playback resume?","Your original speed and play state will be restored.",()->close(true,false));
        button("Original   "+SponsorDraft.compactTime(original),()->close(true,false));
        button("Current   "+SponsorDraft.compactTime(engine.getCurrentPosition()),()->close(true,true));
    }

    private long backPressedAt=-1;

    @Override public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        YourTubeDialog.dialogFocus(this,focused);
        if (!focused) backPressedAt=downAt=-1;
    }

    @Override protected void onStop() {
        YourTubeDialog.dialogFocus(this,false);
        super.onStop();
    }

    @Override public void onBackPressed() {
        if (closed || back==null) return;
        if (!valid()) {interrupted();return;}
        if (held) {
            held=false;
            downAt=-1;
            root.setVisibility(View.VISIBLE);
            layoutVideo(true);
            return;
        }
        slow=false;
        back.run();
    }

    @Override public boolean dispatchKeyEvent(KeyEvent event) {
        int key=event.getKeyCode();
        boolean ok=key==KEYCODE_DPAD_CENTER || key==KEYCODE_ENTER || key==KEYCODE_NUMPAD_ENTER;
        boolean play=key==KEYCODE_MEDIA_PLAY || key==KEYCODE_MEDIA_PLAY_PAUSE;
        boolean pause=key==KEYCODE_MEDIA_PAUSE || key==KEYCODE_MEDIA_STOP;
        boolean up=event.getAction()==KeyEvent.ACTION_UP;
        if (closed) return true;
        if (!valid()) {interrupted();return true;}
        if (key==KEYCODE_BACK || key==KEYCODE_ESCAPE || key==KEYCODE_BUTTON_B) {
            if (event.getAction()==KeyEvent.ACTION_DOWN && event.getRepeatCount()==0)
                backPressedAt=event.getEventTime();
            if (up) {
                long started=backPressedAt;
                backPressedAt=-1;
                if (!event.isCanceled() && started>=0) {
                    if (event.getEventTime()-started>550) exit();
                    else onBackPressed();
                }
            }
            return true;
        }
        if (ok) {
            if (!up) {
                if (event.getAction()!=KeyEvent.ACTION_DOWN) return true;
                if (event.getRepeatCount()==0) {
                    pressedOkKey=key;
                    downAt=event.getEventTime();
                }
                if (downAt<0 || pressedOkKey!=key) return true;
                if ((timing || preview) && event.getEventTime()-downAt>450 && !held) {
                    held=true;root.setVisibility(View.INVISIBLE);layoutVideo(false);
                }
                return true;
            }
            // Cast can send separate downTime values for press and release.
            if (pressedOkKey!=key) return true;
            long started=downAt;
            downAt=-1;
            if (held) {held=false;root.setVisibility(View.VISIBLE);layoutVideo(true);return true;}
            if (event.isCanceled() || started<0 || event.getEventTime()<started) return true;
            if (timing) commitMarker();
            else if (getCurrentFocus()!=null) getCurrentFocus().performClick();
            return true;
        }
        if (play || pause) {
            if (!up && event.getRepeatCount()==0) {
                if (preview) engine.setPlayWhenReady(play && !engine.getPlayWhenReady());
                else if (timing) {
                    if (!fine && play) boundary(end,true,time());
                    slow=play && !slow;updateTime();
                }
            }
            return true;
        }
        if (timing) {
            if (key==KEYCODE_VOLUME_DOWN || key==KEYCODE_VOLUME_UP || key==KEYCODE_VOLUME_MUTE) return super.dispatchKeyEvent(event);
            if (up) return true;
            slow=false;
            if (key==KEYCODE_DPAD_LEFT || key==KEYCODE_DPAD_RIGHT) shift(key==KEYCODE_DPAD_LEFT?-1:1);
            else if (key==KEYCODE_DPAD_UP || key==KEYCODE_DPAD_DOWN) {
                if (key==KEYCODE_DPAD_DOWN && step==0 && event.getRepeatCount()==0) {
                    options();
                    return true;
                }
                step=Math.max(0,Math.min((fine?FRAMES:SECONDS).length-1,step+(key==KEYCODE_DPAD_UP?1:-1)));
                updateTime();
            } else if (key==KEYCODE_MENU || key==KEYCODE_INFO) options();
            else if (key==KEYCODE_MEDIA_REWIND) history(undo,redo);
            else if (key==KEYCODE_MEDIA_FAST_FORWARD) history(redo,undo);
            else return super.dispatchKeyEvent(event);
            return true;
        }
        return super.dispatchKeyEvent(event);
    }
}
