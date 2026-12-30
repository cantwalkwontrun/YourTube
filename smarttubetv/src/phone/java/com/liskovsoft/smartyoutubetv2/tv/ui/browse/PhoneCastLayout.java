package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Activity;
import android.graphics.Color;
import android.view.Gravity;
import android.widget.*;
import static com.liskovsoft.smartyoutubetv2.tv.ui.browse.PhoneUi.BG;

/** Positions the cast player, details and expanded queue as the window resizes. */
@android.annotation.SuppressLint("ViewConstructor")
final class PhoneCastLayout extends LinearLayout {
    interface QueueWidth {void resize(int width);}

    final PhonePlayerOverlay player;
    final ImageView artwork;
    final FrameLayout controls;
    final LinearLayout status;
    private final TextView elapsed;
    private final TimelineSeek progress;
    private final ImageView toggle,skip;
    private final FrameLayout.LayoutParams centered,next,compactPlay,compactNext;
    private final FrameLayout watchPane;
    private final LinearLayout queuePane;
    private final QueueWidth queueWidth;
    private ScrollView content;
    private PhoneQueueBar queueBar;

    PhoneCastLayout(Activity host,FrameLayout watchPane,LinearLayout queuePane,QueueWidth queueWidth,
                    TextView elapsed,TimelineSeek progress,ImageView toggle,ImageView skip){
        super(host);
        this.watchPane=watchPane;
        this.queuePane=queuePane;
        this.queueWidth=queueWidth;
        this.elapsed=elapsed;
        this.progress=progress;
        this.toggle=toggle;
        this.skip=skip;
        status=PhoneUi.row(host,Color.TRANSPARENT);
        // Keep the controls and artwork together while the details scroll independently.
        player=new PhonePlayerOverlay(host){
            @Override protected void onMeasure(int w,int h){
                int width=MeasureSpec.getSize(w);
                int desired=Math.max(dp(160),width*9/16);
                int height=MeasureSpec.getMode(h)==MeasureSpec.UNSPECIFIED?desired:Math.min(desired,MeasureSpec.getSize(h));
                FrameLayout.LayoutParams stamp=(FrameLayout.LayoutParams)elapsed.getLayoutParams();
                stamp.bottomMargin=Math.min(dp(40),Math.max(dp(24),height/2-dp(51)));
                super.onMeasure(w,MeasureSpec.makeMeasureSpec(height,MeasureSpec.EXACTLY));
            }
        };
        player.setBackgroundColor(Color.BLACK);
        artwork=new ImageView(host);
        artwork.setContentDescription("TV video artwork");
        artwork.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        artwork.setScaleType(ImageView.ScaleType.FIT_CENTER);
        player.addView(artwork,0,new FrameLayout.LayoutParams(-1,-1));
        controls=player.castControls(progress);
        centered=new FrameLayout.LayoutParams(dp(52),dp(52),Gravity.CENTER);
        compactPlay=new FrameLayout.LayoutParams(dp(48),dp(48),Gravity.TOP|Gravity.START);
        compactPlay.setMarginStart(dp(48));
        compactNext=new FrameLayout.LayoutParams(dp(48),dp(48),Gravity.TOP|Gravity.START);
        compactNext.setMarginStart(dp(96));
        controls.addView(toggle,centered);
        PhonePlayerOverlay.shadeButton(toggle);
        next=new FrameLayout.LayoutParams(dp(48),dp(48),Gravity.CENTER);
        next.leftMargin=dp(76);
        controls.addView(skip,next);
        PhonePlayerOverlay.shadeButton(skip);
        elapsed.setSingleLine(true);
        elapsed.setIncludeFontPadding(false);
        elapsed.setPadding(dp(14),0,dp(14),0);
        FrameLayout.LayoutParams time=new FrameLayout.LayoutParams(-1,dp(24),Gravity.BOTTOM);
        time.bottomMargin=dp(40);
        controls.addView(elapsed,time);
        progress.setThumbTintList(android.content.res.ColorStateList.valueOf(PhoneTimeline.RED));
        progress.setPadding(dp(12),dp(12),dp(12),0);
        controls.addView(progress,new FrameLayout.LayoutParams(-1,dp(48),Gravity.BOTTOM));
        setBackgroundColor(BG);
        setFitsSystemWindows(true);
        addView(player,new LayoutParams(-1,-2));
        addView(watchPane,new LayoutParams(-1,0,1));
        addView(queuePane,new LayoutParams(-1,0,1));
    }

    private int dp(int value){return PhoneUi.dp(getContext(),value);}

    void addDetails(ScrollView content,PhoneQueueBar queueBar){
        this.content=content;
        this.queueBar=queueBar;
        watchPane.addView(content,new FrameLayout.LayoutParams(-1,-1,Gravity.START));
        content.setClipToPadding(false);
        FrameLayout.LayoutParams bar=new FrameLayout.LayoutParams(-1,-2,Gravity.BOTTOM|Gravity.END);
        bar.setMargins(dp(8),0,dp(8),dp(8));
        watchPane.addView(queueBar,bar);
    }

    private void sizeDetails(int width,int height){
        if(content==null || content.getVisibility()==GONE)return;
        int inset=0;
        if(queueBar.getVisibility()==VISIBLE){
            queueBar.showIconOnly(height<dp(120));
            queueBar.measure(MeasureSpec.makeMeasureSpec(Math.max(0,width-dp(16)),MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(0,MeasureSpec.UNSPECIFIED));
            inset=queueBar.getMeasuredHeight()+dp(16);
        }
        // Even a compact player can leave just one row in a very short window.
        // Share that row with the queue instead of covering the entire scroll area.
        boolean beside=inset>0 && height<dp(120);
        FrameLayout.LayoutParams bar=(FrameLayout.LayoutParams)queueBar.getLayoutParams();
        // Keep the options and title of a recommendation reachable beside the queue.
        bar.width=beside?dp(48):-1;
        content.getLayoutParams().width=beside?Math.max(0,width-dp(64)):-1;
        content.setPadding(0,0,0,beside?0:inset);
    }

    @Override protected void onMeasure(int w,int h){
        int width=MeasureSpec.getSize(w)-getPaddingLeft()-getPaddingRight();
        int height=MeasureSpec.getSize(h)-getPaddingTop()-getPaddingBottom();
        boolean inQueue=queuePane.getVisibility()==VISIBLE;
        boolean comments=content!=null && content.getVisibility()==GONE;
        boolean pinned=!inQueue && queueBar!=null && queueBar.getVisibility()==VISIBLE;
        boolean compact=height<dp(232) || pinned && height<dp(280) && width<dp(520);
        // Collapse, play, next, chapters, cast and options each need a full target.
        boolean singleRow=compact && width>=6*dp(48);
        boolean split=!compact && width>=dp(520) && width>height;
        setOrientation(split?HORIZONTAL:VERTICAL);
        // A shallow multi-window viewport must still leave room to scroll the details.
        elapsed.setVisibility(compact?GONE:VISIBLE);
        boolean narrow=compact && !singleRow;
        int controlGravity=(narrow?Gravity.BOTTOM:Gravity.TOP)|Gravity.START;
        if(compactPlay.gravity!=controlGravity || compact!=(toggle.getLayoutParams()==compactPlay)){
            status.setVisibility(singleRow?INVISIBLE:VISIBLE);
            compactPlay.gravity=compactNext.gravity=controlGravity;
            compactPlay.setMarginStart(narrow?0:dp(48));
            compactNext.setMarginStart(narrow?dp(48):dp(96));
            toggle.setLayoutParams(compact?compactPlay:centered);
            skip.setLayoutParams(compact?compactNext:next);
            FrameLayout.LayoutParams track=(FrameLayout.LayoutParams)progress.getLayoutParams();
            track.setMarginStart(narrow?dp(96):0);
            progress.setLayoutParams(track);
        }
        LayoutParams picture=(LayoutParams)player.getLayoutParams();
        picture.width=split?Math.min(width-dp(240),Math.min(width*57/100,height*16/9)):-1;
        if(compact)picture.height=dp(96);
        else picture.height=split?-2:Math.min(Math.max(dp(160),width*9/16),Math.max(dp(152),height/2));
        picture.gravity=Gravity.CENTER_VERTICAL;
        // Let an open queue or comments list use the full height in shallow windows.
        player.setVisibility((inQueue || comments) && !split && height-picture.height<dp(162)?GONE:VISIBLE);
        if(inQueue && split)picture.width=Math.min(picture.width,width-dp(288));
        if(inQueue)queueWidth.resize(split?width-picture.width:width);
        else sizeDetails(split?width-picture.width:width,split?height:height-picture.height);
        LayoutParams details=(LayoutParams)(inQueue?queuePane:watchPane).getLayoutParams();
        details.width=split?0:-1;
        details.height=split?-1:0;
        super.onMeasure(w,h);
    }
}
