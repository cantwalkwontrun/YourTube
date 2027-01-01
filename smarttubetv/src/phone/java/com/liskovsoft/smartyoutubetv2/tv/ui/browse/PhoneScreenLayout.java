package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Activity;
import android.os.Build;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.View.MeasureSpec;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.LinearLayout.LayoutParams;
import android.widget.ScrollView;
import com.liskovsoft.smartyoutubetv2.common.utils.MenuScrollView;
import com.liskovsoft.smartyoutubetv2.common.utils.YourTubeMotion;
import com.liskovsoft.smartyoutubetv2.tv.R;

import static android.view.View.GONE;
import static android.view.View.LAYOUT_DIRECTION_RTL;
import static android.view.View.VISIBLE;
import static com.liskovsoft.smartyoutubetv2.tv.ui.browse.PhoneUi.RED;

/** Creates the responsive screen views and reserves space before each measure. */
final class PhoneScreenLayout {
    private final PhoneScreen rootScreen;

    PhoneScreenLayout(PhoneScreen rootScreen){
        this.rootScreen=rootScreen;
    }

    HorizontalScrollView strip(HorizontalScrollView strip,LinearLayout content){
        strip.setFillViewport(true);
        strip.setHorizontalScrollBarEnabled(false);
        strip.addView(content,-2,-1);
        return strip;
    }

    /** Watch pages scroll the metadata, leaving playback fixed. Browsing uses direct feed children. */
    void bindFeed(){
        ScrollView scroll=rootScreen.scroll;
        PhoneFeedLayout feed=rootScreen.feed;
        scroll.setBackgroundColor(PhoneUi.BG);
        feed.setBackgroundColor(PhoneUi.BG);
        feed.setGravity(Gravity.TOP);
        scroll.setFillViewport(true);
        if(rootScreen.playback==null)scroll.addView(feed,-1,-2);
        else {
            LinearLayout watch=rootScreen.row();
            watch.setOrientation(LinearLayout.VERTICAL);
            watch.addView(rootScreen.transport,-1,-2);
            watch.addView(feed,-1,-2);
            scroll.addView(watch,-1,-2);
        }
        feed.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->rootScreen.feedWindow.prepareMoreCards());
        scroll.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->{
            if(b-t>ob-ot)rootScreen.feedWindow.prepareMoreCards();
        });
    }

    LinearLayout toolbar(Activity a){
        // Keep every action reachable on a narrow cover screen, including the
        // optional update and profile buttons. On wider screens the logo flexes.
        LinearLayout top=rootScreen.standardHeader=new LinearLayout(rootScreen.host){
            @Override protected void onMeasure(int width,int height){
                if(MeasureSpec.getMode(width)==MeasureSpec.UNSPECIFIED){
                    int visible=0;
                    for(int i=0;i<getChildCount();i++)if(getChildAt(i).getVisibility()!=GONE)visible++;
                    width=MeasureSpec.makeMeasureSpec(visible*rootScreen.dp(48)+rootScreen.dp(44),MeasureSpec.EXACTLY);
                }
                super.onMeasure(width,height);
            }
        };
        top.setGravity(Gravity.CENTER_VERTICAL);
        ImageView logo=new ImageView(a);logo.setImageResource(R.mipmap.yourtube_wordmark);
        logo.setScaleType(ImageView.ScaleType.FIT_START);logo.setPadding(rootScreen.dp(14),rootScreen.dp(10),0,rootScreen.dp(10));
        logo.setContentDescription("YourTube Home");
        // Enter can return keyboard focus to the first button. Keep the wordmark transparent.
        if(Build.VERSION.SDK_INT>=26)logo.setDefaultFocusHighlightEnabled(false);
        logo.setOnFocusChangeListener((v,focused)->{
            if(YourTubeMotion.enabled(v))v.animate().scaleX(focused?1.035f:1f).scaleY(focused?1.035f:1f)
                    .setDuration(150).setInterpolator(YourTubeMotion.SETTLE).start();
            else {v.animate().cancel();v.setScaleX(1f);v.setScaleY(1f);}
        });
        PhoneMotion.responsive(logo);logo.setOnClickListener(v->rootScreen.navigationUi.browse(0));
        top.addView(logo,new LayoutParams(0,rootScreen.dp(50),1));
        rootScreen.settingsUi.updateIcon=rootScreen.icon(R.drawable.phone_tab_downloads,"Update available",rootScreen.settingsUi::appUpdates);
        rootScreen.settingsUi.updateIcon.setColorFilter(RED);
        rootScreen.settingsUi.updateIcon.setVisibility(GONE);
        top.addView(rootScreen.settingsUi.updateIcon,rootScreen.dp(48),rootScreen.dp(48));
        rootScreen.action(top,R.drawable.phone_search,"Search",()->{
            if(rootScreen.searchInput!=null && rootScreen.channelStrip!=null && rootScreen.searchInput.getTag()==rootScreen.channelStrip)rootScreen.searchUi.closeSearch();
            rootScreen.searchUi.search();
        });
        rootScreen.castSlot=rootScreen.castingUi.castButton(rootScreen.cast);
        top.addView(rootScreen.castSlot,rootScreen.dp(48),rootScreen.dp(48));
        if(rootScreen.playback==null){
            rootScreen.profileShortcut=rootScreen.icon(R.drawable.phone_profile,"Profile",()->rootScreen.navigationUi.browse(PhoneTabs.PROFILE));
            rootScreen.profileShortcut.setColorFilter(null);
            top.addView(rootScreen.profileShortcut,rootScreen.dp(48),rootScreen.dp(48));
        }
        rootScreen.action(top,R.drawable.yt_settings,"Settings",rootScreen.settingsUi::settings);
        return top;
    }

    ScrollView feedScroll(Activity a){
        return new ScrollView(a){
            // A wider window can fit more cards than have been inflated. Retry
            // after the next batch unless the user has scrolled in the meantime.
            private PhonePages.Position waiting;
            private int clampedY;
            @Override protected void onLayout(boolean changed,int l,int t,int r,int b){
                if(waiting!=null && waiting==rootScreen.restore && getScrollY()!=clampedY)rootScreen.restore=null;
                waiting=null;
                // A height change or new batch can unclamp a previously constrained anchor.
                if(rootScreen.restore==null && rootScreen.resizeAnchor!=null && rootScreen.resizeScroll==getScrollY() && !rootScreen.first)
                    rootScreen.restore=rootScreen.resizeAnchor;
                super.onLayout(changed,l,t,r,b);
                if(rootScreen.restore!=null && !rootScreen.first){
                    int y=rootScreen.restore.resolve(rootScreen.feed)+(rootScreen.restore.id==null?0:rootScreen.feed.getTop());
                    boolean resizing=rootScreen.restore==rootScreen.resizeAnchor;
                    scrollTo(0,y);
                    if(resizing)rootScreen.resizeScroll=getScrollY();
                    if(y>getScrollY() && !rootScreen.pendingCards.isEmpty()){
                        clampedY=getScrollY();
                        waiting=rootScreen.restore;
                        rootScreen.feedWindow.prepareMoreCards();
                    }else rootScreen.restore=null;
                }
                rootScreen.feedWindow.scheduleArtwork();
                rootScreen.feedWindow.prepareEarlierRows();
            }
            @Override protected void onScrollChanged(int x,int y,int oldX,int oldY){
                super.onScrollChanged(x,y,oldX,oldY);
                rootScreen.feedWindow.scheduleArtwork();
                if(y>oldY)rootScreen.feedWindow.prepareMoreCards();
                else if(y<oldY)rootScreen.feedWindow.prepareEarlierRows();
            }
        };
    }

    HomePull pullToRefresh(){
        return rootScreen.playback==null?new HomePull(rootScreen.scroll,new HomePull.Home(){
            public boolean visible(){return rootScreen.page==0 && rootScreen.query.isEmpty() && rootScreen.searchPanel.getVisibility()!=VISIBLE;}
            public boolean loading(){return rootScreen.loading!=null && !rootScreen.loading.isDisposed();}
            public boolean handleOfflinePull(){
                if(!PhoneOffline.disconnected(rootScreen.host))return false;
                if(rootScreen.loading!=null)rootScreen.loading.dispose();
                // Pull at the top supersedes a previous footer retry.
                if(rootScreen.footer!=null){rootScreen.feed.removeView(rootScreen.footer);rootScreen.footer=null;}
                rootScreen.feedWindow.retryFeedEnd=false;
                rootScreen.feedLoader.connectionProblem(true);
                return true;
            }
            public void reload(){rootScreen.feedLoader.refreshHome();}
            public int tab(){return !rootScreen.downloadPageUi.selectingDownloads && rootScreen.query.isEmpty()?rootScreen.navigation.index(rootScreen.page):-1;}
            public int tabCount(){return rootScreen.navigation.size();}
            public void selectTab(int target){rootScreen.navigationUi.show(rootScreen.navigation.page(target),"");}
        }):null;
    }

    QueueDock dock(){
        return new QueueDock(rootScreen.host){
            @Override boolean isOpen(){return rootScreen.expanded;}
            @Override boolean canSwipe(float y){
                return !rootScreen.queueUi.holdingQueueRow && (!rootScreen.expanded || y<rootScreen.queueScroll.getTop() || !rootScreen.queueScroll.canScrollVertically(-1));
            }
            @Override void showQueue(boolean open){
                rootScreen.queueUi.showDock(open);
            }
            @Override int collapsedHeight(){return rootScreen.castCount!=null?0:rootScreen.dp(56)+rootScreen.dp(1);}
            @Override int expandedHeight(){
                return rootScreen.queueScroll.getLayoutParams().height==0?getHeight()+rootScreen.scroll.getHeight():
                        rootScreen.dp(113)+rootScreen.queueScroll.getLayoutParams().height;
            }
            @Override void revealFeed(){rootScreen.scroll.setVisibility(VISIBLE);}
        };
    }

    ScrollView queueScroll(){
        return new MenuScrollView(rootScreen.host){
            @Override protected void onLayout(boolean changed,int left,int top,int right,int bottom){
                // Preserve the visible row, including its fractional offset, as thumbnails resize.
                View firstRow=rootScreen.queueRows.getChildAt(0);
                boolean refreshed=rootScreen.queueUi.pendingQueueOffset>=0;
                int before=refreshed?rootScreen.queueUi.pendingRowHeight:firstRow==null?0:firstRow.getHeight();
                int offset=refreshed?rootScreen.queueUi.pendingQueueOffset:getScrollY();
                super.onLayout(changed,left,top,right,bottom);
                int after=firstRow==null?0:firstRow.getHeight();
                if(before>0 && after>0 && before!=after)offset=Math.round(offset*(float)after/before);
                if(refreshed || before!=after)scrollTo(0,offset);
                if(refreshed){
                    rootScreen.queueUi.pendingQueueOffset=-1;
                    post(rootScreen.queueUi::visibleDetails);
                }
            }
            @Override protected void onScrollChanged(int x,int y,int oldX,int oldY){
                super.onScrollChanged(x,y,oldX,oldY);
                if(rootScreen.queueScroll!=null)rootScreen.queueUi.visibleDetails();
            }
            private View grip;
            @Override public boolean dispatchTouchEvent(MotionEvent event){
                int action=event.getActionMasked();
                if(action==MotionEvent.ACTION_DOWN){
                    grip=null;
                    android.graphics.Rect hit=new android.graphics.Rect();
                    int[] origin=new int[2];
                    getRootView().getLocationOnScreen(origin);
                    for(int i=0;i<rootScreen.queueRows.getChildCount();i++){
                        ViewGroup row=(ViewGroup)rootScreen.queueRows.getChildAt(i);
                        View handle=row.getChildAt(0);
                        if(handle!=null && handle.getTag() instanceof QueueDrag &&
                                handle.getGlobalVisibleRect(hit)){
                            // Preserve the original drag target while narrowing the visible gutter.
                            if(handle.getLayoutDirection()==LAYOUT_DIRECTION_RTL)hit.left=hit.right-rootScreen.dp(48);
                            else hit.right=hit.left+rootScreen.dp(48);
                            if(!hit.contains((int)event.getRawX()-origin[0],(int)event.getRawY()-origin[1]))continue;
                            grip=handle;
                            break;
                        }
                    }
                    rootScreen.queueUi.holdingQueueRow=grip!=null;
                }
                if(grip==null)return super.dispatchTouchEvent(event);
                // Keep one target for the full gesture even when rows translate
                // across the finger or the enclosing scroll view wants to pan.
                ((QueueDrag)grip.getTag()).onTouch(grip,event);
                if(action==MotionEvent.ACTION_UP || action==MotionEvent.ACTION_CANCEL){
                    grip=null;
                    rootScreen.queueUi.holdingQueueRow=false;
                    if(rootScreen.queueUi.queueUpdatePending){
                        rootScreen.queueUi.queueUpdatePending=false;
                        post(rootScreen.queueUi::queue);
                    }
                }
                return true;
            }
            @Override protected void onDetachedFromWindow(){
                if(grip!=null)((QueueDrag)grip.getTag()).reset();
                grip=null;
                rootScreen.queueUi.holdingQueueRow=false;
                rootScreen.queueUi.queueUpdatePending=false;
                super.onDetachedFromWindow();
            }
        };
    }

    LinearLayout tabs(){
        // Keep all optional tabs reachable in narrow windows without shrinking touch targets.
        return new LinearLayout(rootScreen.host){
            @Override protected void onMeasure(int width,int height){
                int min=rootScreen.dp(48)*getChildCount();
                if(MeasureSpec.getMode(width)==MeasureSpec.UNSPECIFIED)
                    width=MeasureSpec.makeMeasureSpec(min,MeasureSpec.EXACTLY);
                super.onMeasure(width,height);
            }
        };
    }

    HorizontalScrollView tabStrip(){
        return new HorizontalScrollView(rootScreen.host){
            private View last;
            @Override protected void onLayout(boolean changed,int l,int t,int r,int b){
                super.onLayout(changed,l,t,r,b);
                for(int i=0;i<rootScreen.nav.getChildCount();i++){
                    View tab=rootScreen.nav.getChildAt(i);
                    if(!tab.isSelected())continue;
                    if(changed || tab!=last){
                        int x=Math.min(tab.getLeft(),Math.max(getScrollX(),tab.getRight()-getWidth()));
                        scrollTo(x,0);
                    }
                    last=tab;
                    break;
                }
            }
        };
    }

    void prepareMeasure(int widthSpec,int heightSpec){
        int width=Math.max(0,MeasureSpec.getSize(widthSpec)-rootScreen.getPaddingLeft()-rootScreen.getPaddingRight());
        int usable=MeasureSpec.getSize(heightSpec)-rootScreen.getPaddingTop()-rootScreen.getPaddingBottom();
        if(rootScreen.playback!=null){
            // Below 300 dp the queue, video controls and a tappable row need
            // the toolbar's space. Restore it on resize or queue dismissal.
            boolean tight=usable<rootScreen.dp(300) && rootScreen.dock.getVisibility()==VISIBLE && rootScreen.dock.getChildCount()>0;
            rootScreen.header.setVisibility(!rootScreen.fullScreen && !rootScreen.inPip && (rootScreen.remotePlayer || rootScreen.channelHeader!=null && !tight)?VISIBLE:GONE);
            rootScreen.transport.setVisibility(rootScreen.channelHeader!=null && !rootScreen.remotePlayer?GONE:VISIBLE);
        }
        if(rootScreen.channelHeader!=null && width>0){
            // Keep uploads reachable alongside the player, keyboard or miniplayer.
            int reserve=rootScreen.playback!=null?rootScreen.dp(176):rootScreen.dp(80);
            if(rootScreen.getResources().getConfiguration().fontScale>1.3f)reserve+=rootScreen.dp(100);
            if(rootScreen.searchPanel.getVisibility()==VISIBLE)reserve+=rootScreen.dp(112);
            rootScreen.channelHeader.fit(width,Math.max(1,usable-reserve));
        }
        if(!rootScreen.queueUi.queueOnCastPage())rootScreen.queueUi.sizeQueue(width);
        // A fold can change the column count repeatedly before the window settles.
        // Retain the original card, even when it moves into the second column.
        if(width>0 && rootScreen.feed.getWidth()>0 && width!=rootScreen.feed.getWidth() && rootScreen.restore==null && !rootScreen.first &&
                rootScreen.playback==null && !rootScreen.chatOpen && (rootScreen.scroll.getScrollY()>0 || rootScreen.resizeAnchor!=null)){
            if(rootScreen.resizeAnchor==null || rootScreen.resizeScroll!=rootScreen.scroll.getScrollY())rootScreen.resizeAnchor=rootScreen.navigationUi.capturePosition();
            rootScreen.restore=rootScreen.resizeAnchor;
        }
        if(rootScreen.videoSurface!=null && rootScreen.spacer!=null){
            int height=MeasureSpec.getSize(heightSpec)-rootScreen.getPaddingTop()-rootScreen.getPaddingBottom();
            int childWidth=MeasureSpec.makeMeasureSpec(Math.max(0,width),MeasureSpec.EXACTLY);
            int top=rootScreen.header.getVisibility()==VISIBLE?rootScreen.dp(52):0;
            int used=top+rootScreen.dp(PhoneNavigation.NAV_HEIGHT_DP);
            rootScreen.channelPanel.getLayoutParams().height=LayoutParams.WRAP_CONTENT;
            for(int i=0;i<2;i++){
                View panel=i==0?rootScreen.searchPanel:rootScreen.channelPanel;
                if(panel.getVisibility()==GONE)continue;
                panel.measure(childWidth,MeasureSpec.makeMeasureSpec(0,MeasureSpec.UNSPECIFIED));
                used+=panel.getMeasuredHeight();
            }
            boolean typing=rootScreen.searchPanel.getVisibility()==VISIBLE;
            int room=PhoneScreen.videoHeight(width,height,used+rootScreen.dp(typing?120:136));
            int videoHeight=rootScreen.fullScreen?height:rootScreen.remotePlayer?0:
                    typing && room<rootScreen.dp(160)?0:Math.min(height,Math.max(room,Math.min(rootScreen.dp(176),height-used-rootScreen.dp(72))));
            // Two action rows, the centre transport and timeline need 174 dp.
            // On the watch page there is no bottom navigation to reserve.
            if(rootScreen.channelHeader==null && !typing && !rootScreen.expanded && !rootScreen.fullScreen && !rootScreen.remotePlayer && rootScreen.nav.getVisibility()==GONE){
                int free=height-top-rootScreen.dp(48);
                if(!rootScreen.inPip && rootScreen.dock.getVisibility()==VISIBLE && rootScreen.dock.getChildCount()>0){
                    rootScreen.dock.measure(childWidth,MeasureSpec.makeMeasureSpec(0,MeasureSpec.UNSPECIFIED));
                    free-=rootScreen.dock.getMeasuredHeight();
                }
                videoHeight=Math.min(Math.max(rootScreen.dp(176),videoHeight),Math.max(0,free));
            }
            if(rootScreen.channelHeader!=null && !rootScreen.fullScreen && !rootScreen.remotePlayer && !rootScreen.inPip && !typing && !rootScreen.expanded){
                // The local player has no navigation bar. Give its controls two
                // rows plus the seek target, leaving room for a collapsed queue.
                int free=height-used+rootScreen.dp(PhoneNavigation.NAV_HEIGHT_DP);
                if(rootScreen.dock.getVisibility()==VISIBLE && rootScreen.dock.getChildCount()>0){
                    rootScreen.dock.measure(childWidth,MeasureSpec.makeMeasureSpec(0,MeasureSpec.UNSPECIFIED));
                    free-=rootScreen.dock.getMeasuredHeight();
                }
                if(free<rootScreen.dp(174)){
                    free+=rootScreen.channelPanel.getMeasuredHeight();
                    rootScreen.channelPanel.getLayoutParams().height=0;
                }
                videoHeight=Math.min(Math.max(rootScreen.dp(126),videoHeight),Math.max(0,free-rootScreen.dp(48)));
            }
            if(rootScreen.expanded && !rootScreen.fullScreen && !rootScreen.queueUi.queueOnCastPage() && rootScreen.queueScroll.getParent()==rootScreen.dock && rootScreen.queueScroll.getLayoutParams().height==0){
                int chrome=rootScreen.dock.getPaddingTop()+rootScreen.dock.getPaddingBottom();
                for(int i=0;i<rootScreen.dock.getChildCount();i++){
                    View child=rootScreen.dock.getChildAt(i);
                    if(child==rootScreen.queueScroll || child.getVisibility()==GONE)continue;
                    LayoutParams lp=(LayoutParams)child.getLayoutParams();
                    if(lp.height<0)child.measure(childWidth,MeasureSpec.makeMeasureSpec(0,MeasureSpec.UNSPECIFIED));
                    chrome+=(lp.height>=0?lp.height:child.getMeasuredHeight())+lp.topMargin+lp.bottomMargin;
                }
                int fixed=used-(rootScreen.nav.getVisibility()==GONE?rootScreen.dp(PhoneNavigation.NAV_HEIGHT_DP):0);
                if(rootScreen.channelHeader!=null && height-fixed-chrome<rootScreen.dp(174)){
                    fixed-=rootScreen.channelPanel.getMeasuredHeight();
                    rootScreen.channelPanel.getLayoutParams().height=0;
                }
                int available=Math.max(0,height-fixed-chrome);
                // Keep a whole queue row when the two control rows fit. In shorter
                // panes leave a tappable row and at least one transport row plus seek.
                int row=Math.max(rootScreen.dp(48),Math.min(rootScreen.queueUi.queueHeight(),available-rootScreen.dp(126)));
                // Below this height the expanded queue takes over the pane until collapsed.
                int roomForPlayer=available<rootScreen.dp(78)+rootScreen.dp(48)?0:available-row;
                videoHeight=Math.min(roomForPlayer,Math.max(rootScreen.dp(176),videoHeight));
            }
            rootScreen.spacer.getLayoutParams().height=Math.max(0,videoHeight);
            int inset=rootScreen.inPip || rootScreen.fullScreen?0:top+rootScreen.getPaddingTop();
            int size=rootScreen.inPip || rootScreen.fullScreen?LayoutParams.MATCH_PARENT:Math.max(0,videoHeight);
            FrameLayout.LayoutParams params=(FrameLayout.LayoutParams)rootScreen.videoSurface.getLayoutParams();
            int left=rootScreen.inPip || rootScreen.fullScreen?0:rootScreen.getPaddingLeft();
            int right=rootScreen.inPip || rootScreen.fullScreen?0:rootScreen.getPaddingRight();
            if(params.height!=size || params.topMargin!=inset || params.leftMargin!=left || params.rightMargin!=right){
                params.height=size;
                params.topMargin=inset;
                params.leftMargin=left;
                params.rightMargin=right;
                rootScreen.videoSurface.setLayoutParams(params);
            }
        }
        // The sheet shares height with the header, search, channel bar and transport.
        boolean hideBrowseHeader=false;
        if(rootScreen.playback==null){
            rootScreen.transport.getLayoutParams().height=LayoutParams.WRAP_CONTENT;
            rootScreen.channelPanel.getLayoutParams().height=LayoutParams.WRAP_CONTENT;
            rootScreen.searchPanel.getLayoutParams().height=LayoutParams.WRAP_CONTENT;
        }
        boolean hideNav=false;
        if(rootScreen.expanded && rootScreen.queueScroll.getParent()==rootScreen.dock && rootScreen.queueScroll.getLayoutParams().height>0
                && MeasureSpec.getMode(heightSpec)!=MeasureSpec.UNSPECIFIED){
            int remaining=MeasureSpec.getSize(heightSpec)-rootScreen.getPaddingTop()-rootScreen.getPaddingBottom()-rootScreen.dp(114);
            int w=MeasureSpec.makeMeasureSpec(Math.max(0,MeasureSpec.getSize(widthSpec)-rootScreen.getPaddingLeft()-rootScreen.getPaddingRight()),MeasureSpec.EXACTLY);
            for(int i=0;i<rootScreen.getChildCount();i++){
                View child=rootScreen.getChildAt(i);
                LayoutParams lp=(LayoutParams)child.getLayoutParams();
                if(child==rootScreen.dock || (rootScreen.playback==null && (child==rootScreen.header || child==rootScreen.navStrip)) || child.getVisibility()==GONE || lp.weight>0)continue;
                if(lp.height<0)child.measure(w,MeasureSpec.makeMeasureSpec(0,MeasureSpec.UNSPECIFIED));
                remaining-=(lp.height>=0?lp.height:child.getMeasuredHeight())+lp.topMargin+lp.bottomMargin;
            }
            // Keep queue rows reachable when the cast controls consume the landscape feed space.
            if(rootScreen.playback==null){
                remaining-=rootScreen.navStrip.getLayoutParams().height;
                // In short landscape windows the channel strip can consume the entire
                // scrollable area. Restore its natural height on the next measure.
                if(remaining<rootScreen.dp(48) && rootScreen.channelPanel.getVisibility()==VISIBLE){
                    remaining+=rootScreen.channelPanel.getMeasuredHeight();
                    rootScreen.channelPanel.getLayoutParams().height=0;
                }
                if(remaining<rootScreen.dp(48) && rootScreen.searchPanel.getVisibility()==VISIBLE){
                    remaining+=rootScreen.searchPanel.getMeasuredHeight();
                    rootScreen.searchPanel.getLayoutParams().height=0;
                }
                if(remaining<rootScreen.dp(48)){
                    remaining+=rootScreen.navStrip.getLayoutParams().height;
                    hideNav=true;
                }
                // On a very shallow split screen a second transport can crowd out every row.
                // The queue close button restores the transport without interrupting playback.
                if(remaining<rootScreen.dp(48) && rootScreen.transport.getVisibility()==VISIBLE){
                    remaining+=rootScreen.transport.getMeasuredHeight();
                    rootScreen.transport.getLayoutParams().height=0;
                }
                int bar=rootScreen.header.getLayoutParams().height;
                hideBrowseHeader=remaining-bar<rootScreen.dp(48);
                if(!hideBrowseHeader)remaining-=bar;
            }
            int preview=Math.min(rootScreen.dp(36),Math.max(0,remaining-rootScreen.queueUi.queueHeight()));
            int available=Math.min(MeasureSpec.getSize(heightSpec)/2,Math.max(0,remaining-preview));
            rootScreen.queueScroll.getLayoutParams().height=Math.max(1,Math.min(available,rootScreen.queueUi.queueHeight()*rootScreen.queueRows.getChildCount()));
            rootScreen.queueScroll.setVisibility(available>0?VISIBLE:GONE);
        }
        if(rootScreen.playback==null){
            rootScreen.header.setVisibility(hideBrowseHeader?GONE:VISIBLE);
            rootScreen.navigationUi.showNav(!hideNav);
        }
    }

    boolean collapseChannelPanel(){
        // On a shallow split screen a wrapped cast bar can use the last
        // available row. About remains available through the channel menu.
        if(rootScreen.channelHeader!=null && !rootScreen.expanded && !rootScreen.fullScreen && !rootScreen.inPip && rootScreen.scroll.getMeasuredHeight()<rootScreen.dp(48)
                && rootScreen.channelPanel.getMeasuredHeight()>0 && (rootScreen.playback==null || rootScreen.remotePlayer || rootScreen.searchPanel.getVisibility()==VISIBLE)){
            rootScreen.channelPanel.getLayoutParams().height=0;
            return true;
        }
        return false;
    }

}
