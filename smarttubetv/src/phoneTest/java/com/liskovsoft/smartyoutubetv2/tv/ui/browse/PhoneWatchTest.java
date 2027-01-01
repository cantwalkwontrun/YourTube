package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import com.liskovsoft.mediaserviceinterfaces.data.MediaGroup;
import com.liskovsoft.mediaserviceinterfaces.data.ItemGroup;
import com.liskovsoft.youtubeapi.channelgroups.models.ItemImpl;
import com.liskovsoft.youtubeapi.playlistgroups.PlaylistGroupServiceImpl;
import com.liskovsoft.sharedutils.rx.RxHelper;
import com.liskovsoft.mediaserviceinterfaces.data.MediaItem;
import com.liskovsoft.mediaserviceinterfaces.data.MediaItemMetadata;
import com.liskovsoft.youtubeapi.service.data.YouTubeMediaGroup;
import com.liskovsoft.youtubeapi.service.data.YouTubeMediaItem;
import com.liskovsoft.youtubeapi.service.data.YouTubeMediaItemMetadata;
import com.liskovsoft.smartyoutubetv2.common.R.string;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.OptionCategory;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.UiOptionItem;
import android.app.Activity;
import com.google.android.exoplayer2.audio.AudioFocusManager;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Playlist;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.controllers.*;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.manager.PlayerConstants;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.PlaybackPresenter;
import com.liskovsoft.smartyoutubetv2.common.app.views.PlaybackView;
import com.liskovsoft.smartyoutubetv2.common.exoplayer.selector.FormatItem;
import com.liskovsoft.smartyoutubetv2.common.prefs.*;
import android.app.Application;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.TextView;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.tv.ui.playback.PlaybackActivity;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.util.ReflectionHelpers;
import org.json.JSONObject;
import java.lang.reflect.*;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28,application=Application.class,qualifiers="w360dp-h740dp-port-mdpi")
public class PhoneWatchTest {
    private PhoneScreen screen;
    private PlaybackActivity host;

    private PhoneQueueActions queueActions(PhoneScreen target){
        return ReflectionHelpers.getField(target,"queueActions");
    }

    private PhoneWatch watchUi(){
        return ReflectionHelpers.getField(screen,"watchUi");
    }

    private PhonePlayerOverlay player;
    private FrameLayout surface;

    @Before public void create() throws Exception {
        prepare(Robolectric.buildActivity(PlaybackActivity.class).get());
    }

    private void prepare(PlaybackActivity activity) throws Exception {
        host=activity;
        surface=new FrameLayout(host);
        host.getWindow().setContentView(surface);
        Constructor<PhoneScreen> ctor=PhoneScreen.class.getDeclaredConstructor(Activity.class);
        ctor.setAccessible(true);
        screen=ctor.newInstance(host);
        Field video=PhoneScreen.class.getDeclaredField("videoSurface");
        video.setAccessible(true);
        video.set(screen,surface);
        host.addContentView(screen,new FrameLayout.LayoutParams(-1,-1));
        player=(PhonePlayerOverlay)screen.getChildAt(1);
        bind(false,false);
    }

    @Test public void downloadsQueueStartsAtTappedRowAndRestoresStreamingOrder(){
        Playlist list=Playlist.instance();
        list.clear();
        try{
            Video stream=Video.from("abcdefghij1");
            list.setCurrent(stream);
            Video a=Video.from("abcdefghij2"),b=Video.from("abcdefghij3"),c=Video.from("abcdefghij4");
            for(Video v:new Video[]{a,b,c}){
                v.playDownload=true;v.downloadOwner="owner";v.offlineSegments=new java.util.ArrayList<>();
            }
            list.openDownloads(java.util.Arrays.asList(a,b,c),b);
            assertEquals(2,list.currentPosition());
            assertSame(a,list.getPrevious());
            assertSame(c,list.getNext());
            assertTrue(list.editQueueRow(list.orderRevision(),2,c.videoId,-1));
            assertSame(b,list.getCurrent());
            assertSame(c,list.getPrevious());
            Video inserted=Video.from("abcdefghij5");
            assertTrue(list.schedule(inserted,true));
            Video selected=list.selectQueueRow(list.orderRevision(),list.currentPosition(),inserted.videoId);
            assertSame(inserted,selected);
            list.beforePlayback(selected);
            list.setCurrent(selected);
            assertTrue(list.inDownloads());
            assertSame(b,list.getPrevious());
            list.beforePlayback(stream);
            assertSame(stream,list.getCurrent());
            assertEquals(1,list.queueSize());
        }finally{list.clear();}
    }

    @Test public void downloadOverlayDistinguishesQueuedAndUnknownSize(){
        DownloadOverlay overlay=new DownloadOverlay(host,-1);
        assertEquals("Queued",overlay.getContentDescription());
        overlay.update(-2);
        assertEquals("Downloading",overlay.getContentDescription());
        overlay.update(42);
        assertEquals("Downloading 42%",overlay.getContentDescription());
        overlay.update(new PhoneDownloads.Progress(PhoneDownloads.Stage.COMBINE,42));
        assertEquals("Combining 42%",overlay.getContentDescription());
        overlay.update(new PhoneDownloads.Progress(PhoneDownloads.Stage.SAVE,-2));
        assertEquals("Saving…",overlay.getContentDescription());
        assertFalse(overlay.isClickable());
    }

    @Test public void queueBubbleIsTextOnlyAndReplacesPreviousFeedback(){
        Activity activity=Robolectric.buildActivity(Activity.class).setup().get();
        View root=activity.findViewById(android.R.id.content);
        PhoneNotice.queue(activity,"Added to queue");
        TextView added=root.findViewWithTag("phone.notice");
        assertNotNull(added.getBackground());
        assertEquals("Added to queue",added.getText());
        for(android.graphics.drawable.Drawable icon:added.getCompoundDrawables())assertNull(icon);
        PhoneNotice.queue(activity,"Removed from queue");
        assertNull(added.getParent());
        TextView removed=root.findViewWithTag("phone.notice");
        assertEquals("Removed from queue",removed.getText());
        assertFalse(removed.isClickable());
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(3,java.util.concurrent.TimeUnit.SECONDS);
        assertNull(removed.getParent());
    }

    @Test public void localDownloadSurvivesTvRecoveryUntilExplicitCast() throws Exception {
        NearbyLink previous=NearbyLink.current();
        NearbyLink phone=ReflectionHelpers.callConstructor(NearbyLink.class,
                ReflectionHelpers.ClassParameter.from(android.content.Context.class,host));
        ReflectionHelpers.setField(phone,"phone",true);
        ReflectionHelpers.setStaticField(NearbyLink.class,"link",phone);
        try{
            Method accept=NearbyLink.class.getDeclaredMethod("accept",JSONObject.class,JSONObject.class);
            accept.setAccessible(true);
            JSONObject state=new JSONObject().put("protocol",2).put("receiver","tv").put("casting",true)
                    .put("queue",new org.json.JSONArray()).put("available",true);
            Video file=Video.from("abcdefghijk");
            file.playDownload=true;
            java.util.Queue<JSONObject> commands=ReflectionHelpers.getField(phone,"commands");
            advance(10);
            accept.invoke(phone,state,null);
            ReflectionHelpers.setField(phone,"online",true);
            assertTrue(NearbyLink.castDownload(file));
            assertEquals("open",commands.remove().getString("action"));
            ReflectionHelpers.setField(phone,"online",false);
            assertFalse(NearbyLink.castDownload(file));
            assertTrue(commands.isEmpty());
            assertTrue(PhoneScreen.localMediaAllowed());
            accept.invoke(phone,state,null);
            ReflectionHelpers.setField(phone,"online",true);
            assertTrue(PhoneScreen.localMediaAllowed());
            NearbyLink.command("connect",null,0);
            JSONObject connect=commands.element();
            accept.invoke(phone,state.put("ack",connect.getString("op")),connect);
            assertTrue(NearbyLink.casting());
        }finally{ReflectionHelpers.setStaticField(NearbyLink.class,"link",previous);}
    }

    @Test public void staleRemoteQueueActionUsesTheSameThemedBubble(){
        Activity activity=Robolectric.buildActivity(Activity.class).setup().get();
        NearbyLink previous=NearbyLink.current();
        NearbyLink phone=ReflectionHelpers.callConstructor(NearbyLink.class,
                ReflectionHelpers.ClassParameter.from(android.content.Context.class,activity));
        ReflectionHelpers.setField(phone,"phone",true);
        ReflectionHelpers.setStaticField(NearbyLink.class,"link",phone);
        PhoneNotice.foreground(activity);
        try{
            NearbyLink.openRow(Video.from("abcdefghijk"));
            TextView notice=activity.findViewById(android.R.id.content).findViewWithTag("phone.notice");
            assertEquals("Queue changed. Choose the video again.",notice.getText());
            assertNotNull(notice.getBackground());
            assertNull(notice.getCompoundDrawables()[0]);
            PhoneNotice.background(activity);
            assertFalse(PhoneNotice.queue(activity.getApplicationContext(),"Background"));
            assertSame(notice,activity.findViewById(android.R.id.content).findViewWithTag("phone.notice"));
        }finally{
            PhoneNotice.background(activity);
            ReflectionHelpers.setStaticField(NearbyLink.class,"link",previous);
        }
    }

    @Test public void queueBubbleFitsShortCastWindow(){
        Activity activity=Robolectric.buildActivity(Activity.class).setup().get();
        android.app.Dialog page=new android.app.Dialog(activity);
        page.setOwnerActivity(activity);
        page.setContentView(new FrameLayout(activity));
        page.show();
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
        PhoneNotice.queueWindow(page);
        try{
            View root=page.findViewById(android.R.id.content);
            int width=View.MeasureSpec.makeMeasureSpec(320,View.MeasureSpec.EXACTLY);
            int height=View.MeasureSpec.makeMeasureSpec(128,View.MeasureSpec.EXACTLY);
            root.measure(width,height);
            root.layout(0,0,320,128);
            PhoneNotice.queue(activity,"Removed from queue");
            root.measure(width,height);
            root.layout(0,0,320,128);
            TextView bubble=root.findViewWithTag("phone.notice");
            assertNotNull(bubble);
            assertTrue(bubble.getTop()>=0 && bubble.getBottom()<=root.getHeight());
            assertTrue(bubble.getHeight()>=bubble.getLineHeight()+bubble.getPaddingTop()+bubble.getPaddingBottom());
            PhoneNotice.removed(activity,()->{});
            PhoneNotice.show(activity,"Saved");
            root.measure(width,height);
            root.layout(0,0,320,128);
            TextView undo=root.findViewWithTag("phone.notice");
            TextView saved=root.findViewWithTag("phone.notice.secondary");
            String bounds="root="+root.getWidth()+"x"+root.getHeight()+" pad="+root.getPaddingTop()+","+root.getPaddingBottom()+
                    " saved="+saved.getTop()+".."+saved.getBottom()+" h="+saved.getMeasuredHeight()+" lh="+saved.getLineHeight()+" lines="+saved.getLineCount()+
                    " undo="+undo.getTop()+".."+undo.getBottom()+" h="+undo.getMeasuredHeight()+" lh="+undo.getLineHeight()+" lines="+undo.getLineCount()+
                    " width="+undo.getWidth()+" sp="+undo.getTextSize()+" chars="+undo.getText().length();
            assertTrue(bounds,saved.getTop()>=0 && saved.getBottom()<=undo.getTop());
            int line=saved.getLineHeight()+saved.getPaddingTop()+saved.getPaddingBottom();
            assertTrue("Saved height "+saved.getHeight()+", needs "+line+", Undo top "+undo.getTop(),saved.getHeight()>=line);
            assertTrue(undo.getBottom()<=128 && undo.getHeight()>=48);
        }finally{
            PhoneNotice.queueWindow(null);
            page.dismiss();
        }
    }

    @Test public void playlistPillClearsDockedAndTranslatedFloatingPlayers(){
        Activity activity=Robolectric.buildActivity(Activity.class).setup().get();
        FrameLayout content=new FrameLayout(activity);
        activity.setContentView(content);
        View root=activity.findViewById(android.R.id.content);
        View dock=new View(activity), floating=new View(activity);
        dock.setTag(PhoneNotice.DOCKED_PLAYER);
        floating.setTag(PhoneNotice.FLOATING_PLAYER);
        content.addView(dock,new FrameLayout.LayoutParams(-1,180,android.view.Gravity.BOTTOM));
        content.addView(floating,new FrameLayout.LayoutParams(160,120));
        floating.setTranslationY(430);
        int width=View.MeasureSpec.makeMeasureSpec(360,View.MeasureSpec.EXACTLY);
        int height=View.MeasureSpec.makeMeasureSpec(800,View.MeasureSpec.EXACTLY);
        for(boolean visible:new boolean[]{false,true}){
            floating.setVisibility(visible?View.VISIBLE:View.GONE);
            root.measure(width,height);
            root.layout(0,0,360,800);
            PhoneNotice.show(activity,"Saved to Music",()->{});
            root.measure(width,height);
            root.layout(0,0,360,800);
            TextView pill=root.findViewWithTag("phone.notice");
            assertTrue(pill.getHeight()>0 && pill.getTop()>=0);
            float playerTop=visible?floating.getY():dock.getY();
            assertTrue("pill="+pill.getBottom()+" player="+playerTop+" shown="+dock.isShown()+" floating="+visible+
                    " margin="+((FrameLayout.LayoutParams)pill.getLayoutParams()).bottomMargin,pill.getBottom()<playerTop);
            assertSame(root,pill.getParent());
            pill.performClick();
        }
        activity.finish();
    }

    @Test @Config(qualifiers="+night")
    public void darkThemeAppliesToQueueAndActionablePlaylistFeedback(){
        Activity activity=Robolectric.buildActivity(Activity.class).setup().get();
        View root=activity.findViewById(android.R.id.content);
        PhoneNotice.queue(activity,"Added to queue");
        TextView first=root.findViewWithTag("phone.notice");
        assertEquals(0xfffafafa,first.getCurrentTextColor());
        assertEquals(0xff323236,((android.graphics.drawable.GradientDrawable)first.getBackground()).getColor().getDefaultColor());
        boolean[] changed={false};
        PhoneNotice.show(activity,"Saved to Watch Later",()->changed[0]=true);
        TextView next=root.findViewWithTag("phone.notice");
        assertNull(first.getParent());
        assertEquals(first.getCurrentTextColor(),next.getCurrentTextColor());
        assertEquals(0xff323236,((android.graphics.drawable.GradientDrawable)next.getBackground()).getColor().getDefaultColor());
        next.performClick();
        assertTrue(changed[0]);
        assertNull(next.getParent());
    }

    @Test @Config(qualifiers="+notnight")
    public void lightThemeUsesDarkTextOnLightPill(){
        Activity activity=Robolectric.buildActivity(Activity.class).setup().get();
        PhoneNotice.show(activity,"Saved in Downloads");
        TextView text=activity.findViewById(android.R.id.content).findViewWithTag("phone.notice");
        assertEquals("Saved in Downloads",text.getText());
        assertEquals(0xff171717,text.getCurrentTextColor());
        assertEquals(0xfff1f1f1,((android.graphics.drawable.GradientDrawable)text.getBackground()).getColor().getDefaultColor());
        assertNull(text.getCompoundDrawables()[0]);
        PhoneNotice.show(activity,"Another message");
        assertNull(text.getParent());
    }

    @Test public void channelPillOnlyShowsTheSubscribedIconWhenSubscribed(){
        PhoneChannelHeader header=new PhoneChannelHeader(host,false,false);
        header.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        header.subscription(true,v->{});
        header.measure(View.MeasureSpec.makeMeasureSpec(360,View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0,View.MeasureSpec.UNSPECIFIED));
        header.layout(0,0,360,header.getMeasuredHeight());
        TextView pill=(TextView)header.getChildAt(3);
        pill.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        assertEquals("Subscribed",pill.getText().toString());
        assertNotNull(pill.getCompoundDrawablesRelative()[2]);
        assertEquals(pill.getPaddingStart(),pill.getPaddingEnd());
        int iconWidth=pill.getCompoundDrawablesRelative()[2].getBounds().width();
        int iconLeft=pill.getWidth()-pill.getPaddingEnd()-iconWidth;
        float textWidth=android.text.Layout.getDesiredWidth(pill.getText(),pill.getPaint());
        assertEquals(pill.getCompoundDrawablePadding(),iconLeft-pill.getPaddingStart()-textWidth,2f);
        assertEquals(1,pill.getLineCount());
        assertEquals(0,pill.getLayout().getEllipsisCount(0));
        assertEquals(pill.getCompoundDrawablePadding(),iconLeft-pill.getCompoundPaddingLeft()-pill.getLayout().getLineRight(0),2f);
        assertTrue(pill.getPaddingStart()>40);
        header.subscription(false,v->{});
        assertEquals("Subscribe",pill.getText().toString());
        assertNull(pill.getCompoundDrawablesRelative()[2]);
        assertEquals(pill.getCompoundPaddingStart(),pill.getCompoundPaddingEnd());
    }

    @Test public void channelHeaderKeepsTheSelectedCreatorAcrossBackAndRendersDetails(){
        PhonePages pages=new PhonePages();
        PhonePages.Page creator=pages.visit(4,"UCsample");
        creator.channel=new PhoneChannelHeader.Data("UCsample","First creator",null,false);
        PhoneChannelHeader header=new PhoneChannelHeader(host,false,false);
        header.bind(creator.channel);
        ViewGroup identity=(ViewGroup)header.getChildAt(1);
        ViewGroup labels=(ViewGroup)identity.getChildAt(1);
        android.widget.TextView title=(android.widget.TextView)labels.getChildAt(0);
        assertEquals("First creator",title.getText().toString());
        assertEquals(View.GONE,header.getChildAt(2).getVisibility());
        assertNull(pages.visit(4,"UCsecond").channel);
        assertSame(creator,pages.back(0));
        Class<?> type=com.liskovsoft.googleapi.youtubedata3.impl.ItemMetadata.class;
        creator.channel.profile=(com.liskovsoft.googleapi.youtubedata3.impl.ItemMetadata)
                Proxy.newProxyInstance(type.getClassLoader(),new Class[]{type},(proxy,method,args)->{
                    switch(method.getName()){
                        case "getTitle":return "Full name";
                        case "getChannelHandle":return "@sample";
                        case "getSubscriberCount":return 4890000L;
                        case "getVideoCount":return 1L;
                        case "getDescription":return "About this channel";
                        default:return null;
                    }
                });
        header.bind(creator.channel);
        assertEquals("Full name",title.getText().toString());
        assertEquals("@sample\n4.89M subscribers  ·  1 video",((android.widget.TextView)labels.getChildAt(1)).getText().toString());
        assertEquals(View.VISIBLE,header.getChildAt(2).getVisibility());
        assertTrue(((ViewGroup)header.getChildAt(2)).getChildAt(0).isClickable());
        header.measure(View.MeasureSpec.makeMeasureSpec(360,View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0,View.MeasureSpec.UNSPECIFIED));
        TextView summary=(TextView)((ViewGroup)header.getChildAt(2)).getChildAt(0);
        assertEquals("About this channel …more",summary.getText().toString());
        assertEquals(1,summary.getLineCount());
    }

    @Test public void channelFromWatchKeepsActionsAndUploadsReachable() throws Exception {
        PhonePages pages=ReflectionHelpers.getField(screen,"pages");
        PhonePages.Page channel=pages.visit(4,"UCabcdefghijklmnopqrstuv");
        channel.channel=new PhoneChannelHeader.Data(channel.query,"Channel with a long display name",null,true);
        PhoneChannelHeader creator=new PhoneChannelHeader(host,true,false);
        creator.bind(channel.channel);
        creator.subscription(true,v->{});
        ViewGroup panel=ReflectionHelpers.getField(screen,"channelPanel");
        ReflectionHelpers.setField(screen,"channelHeader",creator);
        panel.addView(creator,-1,-2);
        panel.setVisibility(View.VISIBLE);
        screen.channelUi.channelToolbar(channel);
        ViewGroup header=ReflectionHelpers.getField(screen,"header");
        View transport=ReflectionHelpers.getField(screen,"transport");
        View scroll=ReflectionHelpers.getField(screen,"scroll");
        for(int[] size:new int[][]{{360,800},{320,500},{176,580},{800,336},{360,336},{360,800}}){
            layout(size[0],size[1]);
            assertEquals(View.VISIBLE,header.getVisibility());
            assertEquals(View.GONE,transport.getVisibility());
            assertTrue(scroll.getHeight()>=48);
            assertTrue(player.getHeight()>=126);
            assertTrue(find(header,"Channel options").isClickable());
            assertTrue(find(header,"Back").isClickable());
            assertTrue(find(header,"Search").isClickable());
            View strip=header.getChildAt(0);
            assertTrue(((ViewGroup)strip).getChildAt(0).getWidth()>=192);
        }
        Playlist queue=Playlist.instance();
        queue.clear();
        try{
            queue.restoreTail(java.util.Collections.singletonList(Video.from("zyxwvutsrqp")));
            ReflectionHelpers.callInstanceMethod(screen,"queue");
            layout(800,336);
            assertTrue(find(screen,"Expand queue").performClick());
            layout(800,336);
            assertTrue(player.getHeight()>=126);
            View rows=ReflectionHelpers.getField(screen,"queueScroll");
            assertTrue(rows.getHeight()>=48);
            checkNextAboveSpeed();
            layout(320,240);
            checkNextAboveSpeed();
            assertTrue(rows.getHeight()>=48);
            assertTrue(find(screen,"Collapse queue").performClick());
            layout(360,800);
            assertEquals(View.VISIBLE,header.getVisibility());
            assertTrue(panel.getHeight()>0);
        }finally{queue.clear();}
        assertTrue(find(player,"Player settings").performClick());
        android.app.Dialog menu=org.robolectric.shadows.ShadowDialog.getLatestDialog();
        assertTrue(find(menu.getWindow().getDecorView(),"Back to video details").performClick());
        layout(360,800);
        assertNull(ReflectionHelpers.getField(screen,"channelHeader"));
        assertEquals(View.GONE,header.getVisibility());
        assertEquals(View.VISIBLE,transport.getVisibility());
    }

    @Test public void channelResizesWithoutLosingThePinnedIdentityOrPendingAction(){
        PhoneChannelHeader header=new PhoneChannelHeader(host,true,false);
        PhoneChannelHeader.Data data=new PhoneChannelHeader.Data("UCtest","Example channel",null,false);
        data.profile=(com.liskovsoft.googleapi.youtubedata3.impl.ItemMetadata)
                Proxy.newProxyInstance(getClass().getClassLoader(),new Class[]{com.liskovsoft.googleapi.youtubedata3.impl.ItemMetadata.class},
                        (proxy,method,args)->{
                            switch(method.getName()){
                                case "getTitle":return "Example channel";
                                case "getBannerUrl":return "android.resource://android/"+android.R.drawable.ic_media_play;
                                case "getChannelHandle":return "@example";
                                case "getSubscriberCount":return 100L;
                                case "getVideoCount":return 1L;
                                case "getDescription":return "About our channel";
                                default:return null;
                            }
                        });
        header.bind(data);
        header.subscription(true,v->{});
        ViewGroup panel=org.robolectric.util.ReflectionHelpers.getField(screen,"channelPanel");
        org.robolectric.util.ReflectionHelpers.setField(screen,"channelHeader",header);
        panel.addView(header,-1,-2);
        panel.setVisibility(View.VISIBLE);
        layout(360,800);
        View banner=header.getChildAt(0),identity=header.getChildAt(1),about=header.getChildAt(2);
        TextView button=(TextView)header.getChildAt(3);
        assertEquals(View.VISIBLE,banner.getVisibility());
        assertEquals(View.VISIBLE,about.getVisibility());
        button.setEnabled(false);
        assertTrue(header.changingSubscription());
        assertFalse(header.canChangeSubscription(true));
        layout(800,360);
        assertEquals(View.GONE,banner.getVisibility());
        assertEquals(View.GONE,about.getVisibility());
        assertSame(identity,button.getParent());
        assertTrue(header.getHeight()>0 && header.getHeight()<=120);
        assertNotNull(find(header,"Example channel"));
        assertFalse(button.isEnabled());
        assertEquals("Unsubscribing…",button.getText().toString());
        assertNull(button.getCompoundDrawablesRelative()[2]);
        layout(360,800);
        assertSame(header,button.getParent());
        assertEquals(View.VISIBLE,banner.getVisibility());
        assertEquals(View.VISIBLE,about.getVisibility());
        assertFalse(button.isEnabled());
        button.setEnabled(true);
        assertTrue(header.canChangeSubscription(true));
        assertEquals("Subscribed",button.getText().toString());
        assertNotNull(button.getCompoundDrawablesRelative()[2]);
        header.subscription(false,v->{});
        button.setEnabled(false);
        assertEquals("Subscribing…",button.getText().toString());
        button.setEnabled(true);
        assertEquals("Subscribe",button.getText().toString());
    }

    @Test public void historyRowsKeepIconsAndMoveTheCheckAfterSelection(){
        PhoneOptions options=new PhoneOptions(host);
        String title=host.getString(string.header_history);
        String on=host.getString(string.enable_history),off=host.getString(string.disable_history);
        boolean[] changed={false};
        OptionCategory group=OptionCategory.from(0,OptionCategory.TYPE_RADIO_LIST,title,java.util.Arrays.asList(
                UiOptionItem.from(on,item->{},true),UiOptionItem.from(off,item->changed[0]=true,false)));
        options.show(java.util.Collections.singletonList(group),"General",false,false,false,0);
        android.widget.TextView row=optionRow(options,0);
        assertNotNull(row.getCompoundDrawablesRelative()[0]);
        assertEquals(title+"\n"+on,row.getText().toString());
        row.performClick();
        assertNotNull(optionRow(options,0).getCompoundDrawablesRelative()[2]);
        assertNull(optionRow(options,1).getCompoundDrawablesRelative()[2]);
        assertNotNull(optionRow(options,1).getCompoundDrawablesRelative()[0]);
        optionRow(options,1).performClick();
        assertTrue(changed[0]);
        assertEquals(title+"\n"+off,optionRow(options,0).getText().toString());
        optionRow(options,0).performClick();
        assertNotNull(optionRow(options,1).getCompoundDrawablesRelative()[2]);
        assertNull(optionRow(options,0).getCompoundDrawablesRelative()[2]);
    }
    private android.widget.TextView optionRow(PhoneOptions options,int index){
        ViewGroup sheet=(ViewGroup)options.getChildAt(0);
        ViewGroup scroll=(ViewGroup)sheet.getChildAt(1);
        return (android.widget.TextView)((ViewGroup)scroll.getChildAt(0)).getChildAt(index);
    }

    @Test public void playlistDestinationFollowsRequestOrderWithinEachProfile(){
        assertTrue(PlaylistSave.rememberSave("test-A",2));
        assertFalse(PlaylistSave.rememberSave("test-A",1));
        assertTrue(PlaylistSave.rememberSave("test-B",1));
        assertTrue(PlaylistSave.rememberSave("test-A",2));
    }

    @Test public void stoppingWhileDuckedRestoresVolumeForTheNextVideo(){
        float[] volume={1f};
        AudioFocusManager focus=new AudioFocusManager(host,new AudioFocusManager.PlayerControl(){
            public void executePlayerCommand(int command){}
            public void setVolumeMultiplier(float level){volume[0]=level;}
        });
        focus.setAudioAttributes(com.google.android.exoplayer2.audio.AudioAttributes.DEFAULT,true,
                com.google.android.exoplayer2.Player.STATE_READY);
        android.media.AudioManager.OnAudioFocusChangeListener listener=ReflectionHelpers.callInstanceMethod(focus,"getFocusListener");
        listener.onAudioFocusChange(android.media.AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK);
        assertTrue(volume[0]<1f);
        focus.handleStop();
        assertEquals(1f,volume[0],0f);
        listener.onAudioFocusChange(android.media.AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK);
        focus.handlePrepare(true);
        assertEquals(1f,focus.getVolumeMultiplier(),0f);
        assertEquals(1f,volume[0],0f);
        focus.handleStop();
    }

    @Test public void historyRefreshKeepsTheProfileParent() throws Exception {
        PhonePages pages=ReflectionHelpers.getField(screen,"pages");
        PhonePages.Page profile=pages.visit(PhoneTabs.PROFILE,"");
        pages.fromProfile(3);
        ReflectionHelpers.setField(screen,"page",3);
        screen.navigationUi.selectPage(3);
        assertSame(profile,pages.back(0));
    }

    @Test public void doubleTapAcrossCenterDoesNotSeek(){
        long[] position={30000};
        attachSeekPlayer(position);
        try{
            player.reveal(false);
            long start=android.os.SystemClock.uptimeMillis();
            for(int i=0;i<2;i++){
                long time=start+120*i;
                for(int action:new int[]{MotionEvent.ACTION_DOWN,MotionEvent.ACTION_UP}){
                    MotionEvent event=MotionEvent.obtain(time,time+action*20,action,player.getWidth()/2f+(i==0?-4:4),80,0);
                    player.dispatchTouchEvent(event);
                    event.recycle();
                }
            }
            assertEquals(30000L,position[0]);
        }finally{PlaybackPresenter.instance(host).setView(null);}
    }

    @Test public void signedOutHistoryOffersSignInInsteadOfRetry() throws Exception {
        screen.navigationUi.show(3,"");
        ViewGroup feed=org.robolectric.util.ReflectionHelpers.getField(screen,"feed");
        assertEquals(2,feed.getChildCount());
        assertEquals("Sign in to see your YouTube watch history.",((android.widget.TextView)feed.getChildAt(0)).getText().toString());
        assertEquals("Sign in to YouTube",((android.widget.TextView)feed.getChildAt(1)).getText().toString());
        assertTrue(feed.getChildAt(1).isClickable());
    }

    @Test public void historyAppendsWithoutRecreatingOriginalRow() throws Exception {
        Field items=PhoneScreen.class.getDeclaredField("videos"),container=PhoneScreen.class.getDeclaredField("feed");
        items.setAccessible(true);
        container.setAccessible(true);
        java.util.List<Video> videos=(java.util.List<Video>)items.get(screen);
        ViewGroup list=(ViewGroup)container.get(screen);
        View first=null;
        for(int i=0;i<3;i++) {
            Video v=Video.from("abcdefghij"+i);
            v.title="Sample";
            v.cardImageUrl="android.resource://android/"+android.R.drawable.ic_media_play;
            videos.add(v);
            screen.historyUi.renderHistory();
            assertEquals(i+1,list.getChildCount());
            if(i==0)first=list.getChildAt(0);
            else assertSame(first,list.getChildAt(0));
        }
    }

    // The presenter has a weak reference. Stand in for the Activity holding its fragment.
    private PlaybackView attachedPlayer;

    private PlaybackView attachPlayer(InvocationHandler handler){
        attachedPlayer=(PlaybackView)Proxy.newProxyInstance(PlaybackView.class.getClassLoader(),
                new Class[]{PlaybackView.class},handler);
        PlaybackPresenter.instance(host).setView(attachedPlayer);
        return attachedPlayer;
    }

    @Test public void autoplaySwitchChangesPlaybackModeAndSurvivesControlRebuild() throws Exception {
        PlayerData data=PlayerData.instance(host);
        PlayerTweaksData tweaks=PlayerTweaksData.instance(host);
        int previous=data.getPlaybackMode();
        boolean enabled=tweaks.isPlayerButtonEnabled(PlayerTweaksData.PLAYER_BUTTON_REPEAT_MODE);
        try{
            tweaks.setPlayerButtonEnabled(PlayerTweaksData.PLAYER_BUTTON_REPEAT_MODE);
            data.setPlaybackMode(PlayerConstants.PLAYBACK_MODE_PAUSE);
            attachSeekPlayer(new long[]{10000});
            bind(false,false);
            PhoneAutoplay toggle=(PhoneAutoplay)find(screen,PlayerUIController.AUTOPLAY_LABEL);
            assertFalse(toggle.isChecked());
            toggle.performClick();
            assertEquals(PlayerConstants.PLAYBACK_MODE_ALL,data.getPlaybackMode());
            bind(false,false);
            toggle=(PhoneAutoplay)find(screen,PlayerUIController.AUTOPLAY_LABEL);
            assertTrue(toggle.isChecked());
            toggle.performClick();
            assertEquals(PlayerConstants.PLAYBACK_MODE_PAUSE,data.getPlaybackMode());
        }finally{
            PlaybackPresenter.instance(host).setView(null);
            data.setPlaybackMode(previous);
            if(!enabled)tweaks.setPlayerButtonDisabled(PlayerTweaksData.PLAYER_BUTTON_REPEAT_MODE);
        }
    }

    @Test public void childModeStopsAtPlaylistEndEvenWithStaleAutoplay() throws Exception {
        GeneralData general=GeneralData.instance(host);
        PlayerData data=PlayerData.instance(host);
        PlayerTweaksData tweaks=PlayerTweaksData.instance(host);
        int previous=data.getPlaybackMode();
        boolean enabled=tweaks.isPlayerButtonEnabled(PlayerTweaksData.PLAYER_BUTTON_REPEAT_MODE);
        try {
            tweaks.setPlayerButtonEnabled(PlayerTweaksData.PLAYER_BUTTON_REPEAT_MODE);
            data.setPlaybackMode(PlayerConstants.PLAYBACK_MODE_LIST);
            bind(false,false);
            assertNull(find(screen,PlayerUIController.AUTOPLAY_LABEL));
            data.setPlaybackMode(PlayerConstants.PLAYBACK_MODE_ALL);
            bind(false,false);
            View stale=find(screen,PlayerUIController.AUTOPLAY_LABEL);
            assertNotNull(stale);
            tweaks.setPlayerButtonDisabled(PlayerTweaksData.PLAYER_BUTTON_REPEAT_MODE);
            bind(false,false);
            assertNull(find(screen,PlayerUIController.AUTOPLAY_LABEL));
            tweaks.setPlayerButtonEnabled(PlayerTweaksData.PLAYER_BUTTON_REPEAT_MODE);
            assertTrue(general.setSettingsPassword("mock"));
            assertTrue(general.setChildModeEnabled(true));
            bind(false,false);
            assertNull(find(screen,PlayerUIController.AUTOPLAY_LABEL));

            int[] stops={0};
            PlaybackView view=attachPlayer((proxy,method,args)->{
                if(method.getName().equals("setPlayWhenReady") && Boolean.FALSE.equals(args[0]))stops[0]++;
                if(method.getReturnType()==boolean.class)return false;
                if(method.getReturnType()==long.class)return 10000L;
                if(method.getReturnType()==int.class)return 0;
                return null;
            });
            stale.performClick();
            assertEquals(PlayerConstants.PLAYBACK_MODE_ALL,data.getPlaybackMode());
            PlaybackPresenter presenter=PlaybackPresenter.instance(host);
            Video current=Video.from("abcdefghijk");
            Field video=PlaybackPresenter.class.getDeclaredField("mVideo");
            video.setAccessible(true);
            video.set(presenter,new java.lang.ref.WeakReference<>(current));
            Playlist.instance().clear();
            Playlist.instance().setCurrent(current);
            SuggestionsController suggestions=presenter.getController(SuggestionsController.class);
            Field recommendation=SuggestionsController.class.getDeclaredField("mNextSectionVideo");
            recommendation.setAccessible(true);
            recommendation.set(suggestions,Video.from("zyxwvutsrqp"));
            assertNull(suggestions.getNext());
            VideoLoaderController loader=presenter.getController(VideoLoaderController.class);
            loader.onInit();
            assertTrue(general.isChildModeEnabled());
            assertSame(current,loader.getVideo());
            assertSame(view,loader.getPlayer());
            loader.onNextClicked();
            assertEquals(1,stops[0]);
            loader.onPlayEnd();
            assertEquals(2,stops[0]);
            assertSame(view,presenter.getPlayer());

            Video queued=Video.from("abcdefghij2");
            Playlist.instance().add(current);
            Playlist.instance().setCurrent(current);
            Playlist.instance().add(queued);
            assertSame(queued,suggestions.getNext());
        } finally {
            Playlist.instance().clear();
            general.setChildModeEnabled(false);
            general.setSettingsPassword(null);
            if(!enabled)tweaks.setPlayerButtonDisabled(PlayerTweaksData.PLAYER_BUTTON_REPEAT_MODE);
            data.setPlaybackMode(previous);
        }
    }

    @Test public void captionSelectionPersistsAndToggleRestoresLanguage(){
        FormatItem language=FormatItem.fromLanguage("fr");
        FormatItem[] selected={null};
        int[] cc={0};
        PlaybackView view=attachPlayer((proxy,method,args)->{
            switch(method.getName()){
                case "getSubtitleFormats":return java.util.Arrays.asList(FormatItem.SUBTITLE_NONE,language);
                case "setFormat":selected[0]=(FormatItem)args[0];break;
                case "setButtonState":cc[0]=(int)args[1];break;
            }
            if(method.getReturnType()==boolean.class)return false;
            return null;
        });
        PlayerUIController ui=PlaybackPresenter.instance(host).getController(PlayerUIController.class);
        int button=com.liskovsoft.smartyoutubetv2.common.R.id.lb_control_closed_captioning;
        ui.selectSubtitle(language);
        assertEquals(1,cc[0]);
        assertEquals(language,PlayerData.instance(host).getLastSubtitleFormat());
        ui.onButtonClicked(button,cc[0]);
        assertEquals(0,cc[0]);
        assertEquals(FormatItem.SUBTITLE_NONE,selected[0]);
        ui.onButtonClicked(button,cc[0]);
        assertEquals(1,cc[0]);
        assertEquals(language,selected[0]);
        assertSame(view,ui.getPlayer());
    }

    @Test public void advancingPlaybackDismissesThePreviousDescription(){
        android.app.Dialog sheet=new android.app.Dialog(host);
        sheet.show();
        screen.playerWindow.descriptionSheet=new java.lang.ref.WeakReference<>(sheet);
        screen.discussionUi.watchId="abcdefghijk";
        Video next=Video.from("abcdefghij2");
        next.title="Next";
        next.author="Channel";
        screen.watchPage.watchDetails(next);
        assertFalse(sheet.isShowing());
        assertNull(screen.playerWindow.descriptionSheet);
    }

    private void bind(boolean live, boolean offline) throws Exception {
        Video video=Video.from("abcdefghijk");
        video.title="Test title";
        video.author="Channel";
        video.isLive=live;
        video.playDownload=offline;
        screen.transportUi.controls(false,video);
        layout(360,740);
    }

    private void layout(int w,int h){
        screen.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));
        screen.layout(0,0,w,h);
    }

    private android.app.Dialog castPage() throws Exception {
        return screen.castingUi.new CastPage();
    }

    public static class CountingPlayer extends PlaybackActivity {
        int minimized,handoffs;
        boolean split;
        int pipEntries;
        @Override public boolean isInMultiWindowMode(){return split;}
        @Override public boolean enterPictureInPictureMode(android.app.PictureInPictureParams params){
            pipEntries++;
            return true;
        }
        @Override public boolean returnToBrowserForCast(){handoffs++;return true;}
        @Override public void minimizeFromPhone(){minimized++;}
    }

    @Test public void switchingSplitPaneKeepsVideoAndLeavingFullWindowStillEntersPip() throws Exception {
        CountingPlayer activity=Robolectric.buildActivity(CountingPlayer.class).get();
        prepare(activity);
        org.robolectric.Shadows.shadowOf(host.getPackageManager()).setSystemFeature("android.software.picture_in_picture",true);
        PlayerData.instance(host).setHomePip(GeneralData.instance(host),true);
        attachPlayer((proxy,method,args)->{
            if(method.getReturnType()==boolean.class)return true;
            if(method.getReturnType()==long.class)return 0L;
            if(method.getReturnType()==int.class)return 0;
            if(method.getReturnType()==float.class)return 1f;
            return null;
        });
        activity.split=true;
        layout(360,360);
        activity.onUserLeaveHint();
        assertEquals(0,activity.pipEntries);
        activity.split=false;
        layout(360,740);
        activity.onUserLeaveHint();
        assertEquals(1,activity.pipEntries);
    }

    private void pull(View frame,int x,int y,int dx,int dy,int end){
        long start=android.os.SystemClock.uptimeMillis();
        int[] actions={MotionEvent.ACTION_DOWN,MotionEvent.ACTION_MOVE,end};
        for(int i=0;i<actions.length;i++){
            MotionEvent event=MotionEvent.obtain(start,start+i*180,actions[i],x+dx*i/2f,y+dy*i/2f,0);
            frame.dispatchTouchEvent(event);
            event.recycle();
        }
    }

    @Test public void localChaptersSeekTheCurrentVideoAndHideWhenCleared()throws Exception{
        Video current=Video.from("abcdefghijk");
        current.title="Sample";
        long[] position={1000};
        attachSeekPlayer(position,current);
        PlaybackPresenter presenter=PlaybackPresenter.instance(host);
        SuggestionsController suggestions=presenter.getController(SuggestionsController.class);
        Object previous=ReflectionHelpers.getField(presenter,"mVideo");
        ReflectionHelpers.setField(presenter,"mVideo",new java.lang.ref.WeakReference<>(current));
        try{
            JSONObject data=new JSONObject().put("timelineRev",1).put("timeline",new JSONObject()
                    .put("chapters",new org.json.JSONArray("[[0,'Intro'],[15789,'Second']]")));
            ReflectionHelpers.setField(suggestions,"mChapters",NearbyTimeline.from(data).chapters);
            ReflectionHelpers.setField(suggestions,"mChapterOwner",current);
            screen.transportUi.updateControls(false, current, new JSONObject());
            View chapters=find(screen,"Chapters");
            assertEquals(View.VISIBLE,chapters.getVisibility());
            chapters.performClick();
            android.app.Dialog sheet=org.robolectric.shadows.ShadowDialog.getLatestDialog();
            find(sheet.getWindow().getDecorView(),"0:15  Second").performClick();
            assertEquals(15789,position[0]);
            chapters.performClick();
            sheet=org.robolectric.shadows.ShadowDialog.getLatestDialog();
            ReflectionHelpers.setField(suggestions,"mChapters",null);
            find(sheet.getWindow().getDecorView(),"0:00  Intro").performClick();
            assertEquals(15789,position[0]);
            screen.transportUi.updateControls(false, current, new JSONObject());
            assertEquals(View.GONE,chapters.getVisibility());
        }finally{
            ReflectionHelpers.setField(suggestions,"mChapterOwner",null);
            ReflectionHelpers.setField(suggestions,"mChapters",null);
            ReflectionHelpers.setField(presenter,"mVideo",previous);
            presenter.setView(null);
        }
    }

    private void attachSeekPlayer(long[] position){attachSeekPlayer(position,null);}
    private void attachSeekPlayer(long[] position,Video video){
        attachPlayer((proxy,method,args)->{
            if(method.getName().equals("getVideo"))return video;
            if(method.getName().equals("getPositionMs"))return position[0];
            if(method.getName().equals("getDurationMs"))return 120000L;
            if(method.getName().equals("getSpeed"))return PlayerData.instance(host).getSpeed();
            if(method.getName().equals("setPositionMs"))position[0]=(Long)args[0];
            if(method.getReturnType()==boolean.class)return false;
            if(method.getReturnType()==long.class)return 0L;
            if(method.getReturnType()==int.class)return 0;
            return null;
        });
    }

    @Test public void canceledPairDoesNotKeepThePreviousPlayer(){
        long[] position={30000};
        try{
            player.reveal(false);
            long start=android.os.SystemClock.uptimeMillis();
            for(int i=0;i<4;i++){
                if(i==2)attachSeekPlayer(position);
                long time=start+i*120+(i>=2?600:0);
                for(int action:new int[]{MotionEvent.ACTION_DOWN,i==1?MotionEvent.ACTION_CANCEL:MotionEvent.ACTION_UP}){
                    MotionEvent event=MotionEvent.obtain(time,time+action*20,action,30,80,0);
                    player.dispatchTouchEvent(event);
                    event.recycle();
                }
            }
            assertEquals(20000L,position[0]);
        }finally{PlaybackPresenter.instance(host).setView(null);}
    }

    @Test public void localDoubleTapShowsOnlyTheDistanceActuallySkipped(){
        long[] position={3000};
        attachSeekPlayer(position);
        try{
            player.reveal(false);
            long start=android.os.SystemClock.uptimeMillis();
            for(int tap=0;tap<2;tap++){
                long time=start+tap*120;
                for(int action:new int[]{MotionEvent.ACTION_DOWN,MotionEvent.ACTION_UP}){
                    MotionEvent event=MotionEvent.obtain(time,time+action*20,action,30,80,0);
                    player.dispatchTouchEvent(event);
                    event.recycle();
                }
            }
            assertEquals(0L,position[0]);
            assertEquals("3 seconds",ReflectionHelpers.getField(player,"seekLabel"));
            assertFalse((Boolean)ReflectionHelpers.getField(player,"forward"));
        }finally{PlaybackPresenter.instance(host).setView(null);}
    }

    private void seekTouch(View frame,long down,int action,float x){
        MotionEvent touch=MotionEvent.obtain(down,android.os.SystemClock.uptimeMillis(),action,x,86,0);
        try{frame.dispatchTouchEvent(touch);}finally{touch.recycle();}
    }
    private void advance(long millis){
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(millis,java.util.concurrent.TimeUnit.MILLISECONDS);
    }
    private long secondPress(View frame,float x){
        Object info=ReflectionHelpers.getField(frame,"mAttachInfo");
        ReflectionHelpers.setField(info,"mWindowVisibility",View.VISIBLE);
        ReflectionHelpers.setField(info,"mHasWindowFocus",true);
        long first=android.os.SystemClock.uptimeMillis();
        seekTouch(frame,first,MotionEvent.ACTION_DOWN,x);
        advance(30);
        seekTouch(frame,first,MotionEvent.ACTION_UP,x);
        advance(90);
        long down=android.os.SystemClock.uptimeMillis();
        seekTouch(frame,down,MotionEvent.ACTION_DOWN,x);
        return down;
    }
    @Test public void fullScreenFlickCrossingSlopOnlyOnReleaseAdjustsBrightnessWithoutSeeking(){
        ((ViewGroup)screen.getParent()).removeView(screen);
        android.app.Dialog window=new android.app.Dialog(host);
        window.setContentView(screen);
        window.show();
        long[] position={30000};
        try{
            advance(1);
            layout(360,740);
            find(player,"Full screen").performClick();
            layout(740,360);
            attachSeekPlayer(position,Video.from("abcdefghij1"));
            player.reveal(false);
            host.getWindow().getAttributes().screenBrightness=.5f;
            long down=secondPress(player,40);
            seekTouch(player,down,MotionEvent.ACTION_MOVE,41);
            float releaseY=86+player.getHeight()/3f;
            MotionEvent up=MotionEvent.obtain(down,down+20,MotionEvent.ACTION_UP,40,releaseY,0);
            try{player.dispatchTouchEvent(up);}finally{up.recycle();}
            assertEquals(30000L,position[0]);
            assertEquals(.05f,host.getWindow().getAttributes().screenBrightness,.001f);
        }finally{window.dismiss();PlaybackPresenter.instance(host).setView(null);}
    }
    @Test public void holdSecondTapRepeatsUntilReleaseWithoutExtraJump(){
        ((ViewGroup)screen.getParent()).removeView(screen);
        android.app.Dialog window=new android.app.Dialog(host);
        window.setContentView(screen);
        window.show();
        long[] position={30000};
        try{
            advance(1);
            layout(360,740);
            attachSeekPlayer(position);
            player.reveal(false);
            long down=secondPress(player,320);
            advance(android.view.ViewConfiguration.getLongPressTimeout()+10);
            assertEquals(40000,position[0]);
            advance(PhoneGestures.HOLD_INTERVAL_MS);
            assertEquals(50000,position[0]);
            assertEquals("20 seconds",ReflectionHelpers.getField(player,"seekLabel"));
            seekTouch(player,down,MotionEvent.ACTION_UP,320);
            advance(1200);
            assertEquals(50000,position[0]);
        }finally{window.dismiss();PlaybackPresenter.instance(host).setView(null);}
    }
    @Test public void fullScreenKeepsUnfoldedOrientation(){
        layout(760,840);
        int orientation=host.getRequestedOrientation();
        screen.playerWindow.fullScreen(true);
        assertEquals(orientation,host.getRequestedOrientation());
        screen.playerWindow.fullScreen(false);
        assertEquals(orientation,host.getRequestedOrientation());
    }

    @Test public void cancelledTimelineDragNeverSeeks(){
        long[] position={30000};
        attachSeekPlayer(position);
        try{
            View bar=find(player,"Playback position");
            assertNotNull(bar);
            bar.setEnabled(true);
            bar.layout(0,0,360,48);
            ((android.widget.SeekBar)bar).setProgress(2500);
            for(int end:new int[]{MotionEvent.ACTION_CANCEL,MotionEvent.ACTION_UP}){
                long start=android.os.SystemClock.uptimeMillis();
                for(int action:new int[]{MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE,end}){
                    MotionEvent e=MotionEvent.obtain(start,start+10,action,action==MotionEvent.ACTION_DOWN?10:300,24,0);
                    try{bar.dispatchTouchEvent(e);}finally{e.recycle();}
                }
                if(end==MotionEvent.ACTION_CANCEL){
                    assertEquals(30000,position[0]);
                    assertEquals(2500,((android.widget.SeekBar)bar).getProgress());
                }
                else assertTrue(position[0]>80000);
            }
        }finally{PlaybackPresenter.instance(host).setView(null);}
    }

    @Test public void holdDuringVisibleCueRewindsAndCancelStopsImmediately(){
        ((ViewGroup)screen.getParent()).removeView(screen);
        android.app.Dialog window=new android.app.Dialog(host);
        window.setContentView(screen);
        window.show();
        long[] position={30000};
        try{
            advance(1);
            layout(360,740);
            attachSeekPlayer(position);
            player.reveal(false);
            long down=secondPress(player,30);
            advance(30);
            player.layout(0,0,0,0); // transient relayout during fold must not reverse a rewind
            seekTouch(player,down,MotionEvent.ACTION_UP,30);
            assertEquals(20000,position[0]);
            advance(400);
            layout(360,740);
            down=android.os.SystemClock.uptimeMillis();
            seekTouch(player,down,MotionEvent.ACTION_DOWN,30);
            advance(android.view.ViewConfiguration.getLongPressTimeout()+10);
            assertEquals(10000,position[0]);
            seekTouch(player,down,MotionEvent.ACTION_CANCEL,30);
            advance(1200);
            assertEquals(10000,position[0]);
        }finally{window.dismiss();PlaybackPresenter.instance(host).setView(null);}
    }
    @Test public void slowSwipeFromVideoMinimizesOnceEvenWithoutBrowserAnimation() throws Exception {
        CountingPlayer activity=Robolectric.buildActivity(CountingPlayer.class).get();
        prepare(activity);
        assertTrue(player.getHeight()>100);
        int x=player.getWidth()/2,y=player.getHeight()/2;
        pull(player,x,y,0,24,MotionEvent.ACTION_UP);
        pull(player,x,y,0,98,MotionEvent.ACTION_CANCEL);
        pull(player,x,y,100,30,MotionEvent.ACTION_UP);
        assertEquals(0,activity.minimized);
        pull(player,x,y,0,98,MotionEvent.ACTION_UP);
        assertEquals(1,activity.minimized);
        player.reveal(false);
        pull(player,x,player.getHeight()-8,0,95,MotionEvent.ACTION_UP);
        assertEquals(2,activity.minimized);
    }

    @Test public void shortPullAndFastFlickWorkWithoutStealingSidewaysOrReversedSwipes() {
        PhoneVideoFrame frame=new PhoneVideoFrame(host);
        frame.layout(0,0,360,204);
        int[] result={0,0};
        frame.onPull(new PhoneVideoFrame.Pull(){
            public boolean enabled(){return true;}
            public void drag(float distance){}
            public void finish(boolean minimise){result[minimise?0:1]++;}
        });
        pull(frame,90,50,90,34,MotionEvent.ACTION_UP);
        assertArrayEquals(new int[]{0,0},result);
        pull(frame,90,50,37,46,MotionEvent.ACTION_UP);
        assertArrayEquals(new int[]{1,0},result);
        dragVideo(frame,26,28,42);
        assertArrayEquals(new int[]{2,0},result);
        dragVideo(frame,108,58,240);
        assertArrayEquals(new int[]{2,1},result);
        pull(frame,90,50,48,48,MotionEvent.ACTION_UP);
        assertArrayEquals(new int[]{3,1},result);
        dragVideo(frame,12,28,40,400);
        assertArrayEquals(new int[]{4,1},result);
        dragVideo(frame,12,28,360,400);
        assertArrayEquals(new int[]{4,2},result);
    }

    private void dragVideo(View frame,int first,int last,int duration){
        dragVideo(frame,first,last,duration,0);
    }

    private void dragVideo(View frame,int first,int last,int duration,int hold){
        long start=android.os.SystemClock.uptimeMillis();
        int[] actions={MotionEvent.ACTION_DOWN,MotionEvent.ACTION_MOVE,MotionEvent.ACTION_UP};
        int[] distance={0,first,last};
        for(int i=0;i<actions.length;i++){
            MotionEvent event=MotionEvent.obtain(start,start+(i==0?0:hold)+i*duration/2,actions[i],120,70+distance[i],0);
            frame.dispatchTouchEvent(event);
            event.recycle();
        }
    }

    @Test public void castArtTracksTheFingerShrinksAndRestoresOnCancel() throws Exception {
        AppPrefs prefs=AppPrefs.instance(host);
        String saved=prefs.getProfileData(YourTubeAppearance.KEY);
        float scale=android.animation.ValueAnimator.getDurationScale();
        android.app.Dialog page=castPage();
        try{
            prefs.setProfileData(YourTubeAppearance.KEY,"{\"reduceMotion\":false}");
            org.robolectric.shadows.ShadowValueAnimator.setDurationScale(1f);
            page.show();
            View frame=(View)find(page.getWindow().getDecorView(),"TV video artwork").getParent();
            ViewGroup root=(ViewGroup)frame.getParent();
            root.measure(View.MeasureSpec.makeMeasureSpec(360,View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(740,View.MeasureSpec.EXACTLY));
            root.layout(0,0,360,740);
            long time=android.os.SystemClock.uptimeMillis();
            for(int action:new int[]{MotionEvent.ACTION_DOWN,MotionEvent.ACTION_MOVE,MotionEvent.ACTION_CANCEL}){
                MotionEvent event=MotionEvent.obtain(time,time+(action==MotionEvent.ACTION_DOWN?0:90),
                        action,90,action==MotionEvent.ACTION_DOWN?80:150,0);
                frame.dispatchTouchEvent(event);
                event.recycle();
                if(action==MotionEvent.ACTION_MOVE){
                    assertEquals(70f,frame.getTranslationY(),1f);
                    assertTrue(frame.getScaleX()<1f && frame.getScaleX()>.5f);
                    assertEquals(frame.getScaleX(),frame.getScaleY(),0f);
                }
            }
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(320,java.util.concurrent.TimeUnit.MILLISECONDS);
            assertEquals(0f,frame.getTranslationY(),0f);
            assertEquals(1f,frame.getScaleX(),0f);
            assertEquals(255,root.getBackground().getAlpha());
            assertTrue(page.isShowing());
        }finally{
            page.dismiss();
            prefs.setProfileData(YourTubeAppearance.KEY,saved);
            org.robolectric.shadows.ShadowValueAnimator.setDurationScale(scale);
        }
    }

    @Test public void newerDialogNoticeReplacesOlderActivityNotice(){
        Activity activity=Robolectric.buildActivity(Activity.class).setup().get();
        assertTrue(PhoneNotice.queue(activity,"Added"));
        android.app.Dialog dialog=new android.app.Dialog(activity);
        dialog.setOwnerActivity(activity);
        dialog.show();
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
        PhoneNotice.queueWindow(dialog);
        try{
            assertTrue(PhoneNotice.queue(activity,"Removed"));
            assertNull(activity.findViewById(android.R.id.content).findViewWithTag("phone.notice"));
        }finally{PhoneNotice.queueWindow(null);dialog.dismiss();}
    }

    @Test public void castDialogCanRestoreQueueFeedbackWithoutActivityFocus() throws Exception {
        android.app.Dialog page=castPage();
        page.setOwnerActivity(host);
        page.show();
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
        PhoneNotice.queueWindow(page);
        try{
            assertTrue(page.findViewById(android.R.id.content).isAttachedToWindow());
            PhoneNotice.background(host);
            page.onWindowFocusChanged(true);
            assertTrue(PhoneNotice.queue(host.getApplicationContext(),"Added to queue"));
            TextView text=page.findViewById(android.R.id.content).findViewWithTag("phone.notice");
            assertEquals("Added to queue",text.getText());

        }finally{
            PhoneNotice.background(host);
            PhoneNotice.queueWindow(null);
            page.dismiss();
        }
    }

    @Test public void castSwipeMinimizesFromVideoButNotSeekBarOrCanceledDrag() throws Exception {
        android.app.Dialog page=castPage();
        page.show();
        try{
            View frame=(View)find(page.getWindow().getDecorView(),"TV video artwork").getParent();
            ViewGroup panes=(ViewGroup)frame.getParent();
            panes.measure(View.MeasureSpec.makeMeasureSpec(360,View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(740,View.MeasureSpec.EXACTLY));
            panes.layout(0,0,360,740);
            pull(frame,180,frame.getHeight()-18,0,90,MotionEvent.ACTION_UP);
            assertTrue(page.isShowing());
            pull(frame,180,100,0,98,MotionEvent.ACTION_CANCEL);
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(250,java.util.concurrent.TimeUnit.MILLISECONDS);
            assertEquals(0f,panes.getTranslationY(),0f);
            pull(frame,180,100,0,18,MotionEvent.ACTION_UP);
            assertTrue(page.isShowing());
            pull(frame,180,100,0,98,MotionEvent.ACTION_UP);
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(300,java.util.concurrent.TimeUnit.MILLISECONDS);
            assertFalse(page.isShowing());
        }finally{page.dismiss();}
    }

    @Test public void castAcceptedDuringPipReturnsToBrowserOnceWhenFocused() throws Exception {
        CountingPlayer activity=Robolectric.buildActivity(CountingPlayer.class).get();
        prepare(activity);
        ((ViewGroup)screen.getParent()).removeView(screen);
        android.app.Dialog window=new android.app.Dialog(activity);
        window.setContentView(screen);
        window.show();
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
        Object info=ReflectionHelpers.getField(screen,"mAttachInfo");
        ReflectionHelpers.setField(info,"mWindowVisibility",View.VISIBLE);
        ReflectionHelpers.setField(info,"mHasWindowFocus",true);
        NearbyLink previous=NearbyLink.current();
        NearbyLink phone=ReflectionHelpers.callConstructor(NearbyLink.class,
                ReflectionHelpers.ClassParameter.from(android.content.Context.class,host));
        try{
            ReflectionHelpers.setStaticField(NearbyLink.class,"link",phone);
            for(String flag:new String[]{"online","casting","compatible"})ReflectionHelpers.setField(phone,flag,true);
            Runnable tick=screen.transportUi.tick;
            ReflectionHelpers.setField(screen,"inPip",true);
            tick.run();
            assertEquals(0,activity.handoffs);
            ReflectionHelpers.setField(screen,"inPip",false);
            assertTrue(screen.hasWindowFocus());
            tick.run();
            tick.run();
            assertEquals(1,activity.handoffs);
            ReflectionHelpers.setField(phone,"castSession",new Object());
            tick.run();
            assertEquals(2,activity.handoffs);
        }finally{window.dismiss();ReflectionHelpers.setStaticField(NearbyLink.class,"link",previous);}
    }

    @Test public void nowPlayingOpensLiveQueueAndReturnsToDetailsWithoutLeavingCast() throws Exception {
        checkNowPlayingQueue(false);
    }

    @Test public void nowPlayingQueueOpensChannelAbovePlayer() throws Exception {
        checkNowPlayingQueue(true);
    }

    private void checkNowPlayingQueue(boolean openChannel) throws Exception {
        NearbyLink previous=NearbyLink.current();
        NearbyLink stub=ReflectionHelpers.callConstructor(NearbyLink.class,
                ReflectionHelpers.ClassParameter.from(android.content.Context.class,host));
        io.reactivex.functions.Function<? super io.reactivex.Scheduler,? extends io.reactivex.Scheduler> scheduler=
                io.reactivex.plugins.RxJavaPlugins.getIoSchedulerHandler();
        android.app.Dialog page=null;
        try{
            io.reactivex.schedulers.TestScheduler worker=new io.reactivex.schedulers.TestScheduler();
            io.reactivex.plugins.RxJavaPlugins.setIoSchedulerHandler(s->worker);
            ReflectionHelpers.setStaticField(NearbyLink.class,"link",stub);
            for(String flag:new String[]{"online","casting","compatible"})ReflectionHelpers.setField(stub,flag,true);
            ReflectionHelpers.setField(stub,"castSession",new Object());
            JSONObject current=new JSONObject().put("id","abcdefghij1").put("title","Current").put("index",0);
            JSONObject next=new JSONObject().put("id","abcdefghij2").put("title","Next title").put("index",1)
                    .put("channel","UCtest");
            JSONObject state=new JSONObject().put("current",current).put("receiver","tv").put("fullQueue",true)
                    .put("queuePosition",1).put("revision",1L).put("queue",new org.json.JSONArray().put(current));
            ReflectionHelpers.setField(stub,"state",state);
            Video target=Video.from("abcdefghij1");
            ReflectionHelpers.setField(screen,"queueCurrent",target);
            ReflectionHelpers.callInstanceMethod(screen,"queue");
            screen.castingUi.castNowPlaying(target);
            page=ReflectionHelpers.getField(screen,"castPage");
            ViewGroup root=ReflectionHelpers.getField(page,"root");
            ViewGroup dock=ReflectionHelpers.getField(screen,"dock");
            android.view.ViewParent original=dock.getParent();
            if(!openChannel){
                VideoTimestamps.Seek timestamp=ReflectionHelpers.callInstanceMethod(page,"timestampSeek");
                java.util.Queue<JSONObject> commands=ReflectionHelpers.getField(stub,"commands");
                timestamp.to(482000L);
                JSONObject command=commands.remove();
                assertEquals("seek",command.getString("action"));
                assertEquals(482000L,command.getLong("value"));
                ReflectionHelpers.setField(stub,"state",new JSONObject(state.toString()).put("revision",2L));
                timestamp.to(398000L);
                assertTrue(commands.isEmpty());
                ReflectionHelpers.setField(stub,"state",state);
            }
            PhoneQueueBar bar=ReflectionHelpers.getField(page,"queueBar");
            assertEquals(View.GONE,bar.getVisibility());
            state.getJSONArray("queue").put(next);
            state.put("revision",2L);
            ReflectionHelpers.callInstanceMethod(screen,"queue");
            assertSame(bar,find(root,"Expand TV queue, 1 of 2"));
            assertSame(ReflectionHelpers.getField(page,"watchPane"),bar.getParent());
            assertNotNull(find(bar,"Next: Next title"));
            assertEquals(View.VISIBLE,bar.getVisibility());
            assertTrue(bar.performClick());
            assertNotSame(original,dock.getParent());
            assertNotNull(find(root,"Queue options"));
            assertNotNull(find(root,"Next title"));
            if(openChannel){
                assertTrue(find(root,"Options for Next title").performClick());
                android.app.Dialog menu=org.robolectric.shadows.ShadowDialog.getLatestDialog();
                assertTrue(find(menu.getWindow().getDecorView(),"Go to channel").performClick());
                assertFalse(page.isShowing());
                assertEquals(4,(int)ReflectionHelpers.getField(screen,"page"));
                assertSame(original,dock.getParent());
                return;
            }
            for(int[] size:new int[][]{{360,740},{600,320},{1024,600},{320,245},{360,740}}){
                root.measure(View.MeasureSpec.makeMeasureSpec(size[0],View.MeasureSpec.EXACTLY),
                        View.MeasureSpec.makeMeasureSpec(size[1],View.MeasureSpec.EXACTLY));
                root.layout(0,0,size[0],size[1]);
                View rows=ReflectionHelpers.getField(screen,"queueScroll");
                assertTrue(rows.getHeight()>=48);
                assertTrue(find(dock,"Next title").getWidth()>0);
            }
            page.onBackPressed();
            assertTrue(page.isShowing());
            assertSame(original,dock.getParent());
            assertSame(bar,find(root,"Expand TV queue, 1 of 2"));
            assertSame(ReflectionHelpers.getField(page,"watchPane"),bar.getParent());
            assertNotNull(find(bar,"Next: Next title"));
            bar.performClick();
            find(root,"Collapse queue").performClick();
            assertSame(original,dock.getParent());
            bar.performClick();
            pull(dock,160,25,0,92,MotionEvent.ACTION_UP);
            advance(300);
            assertSame(original,dock.getParent());
            assertTrue(page.isShowing());
            bar.performClick();
            state.put("queue",new org.json.JSONArray().put(current)).put("revision",3L);
            ReflectionHelpers.callInstanceMethod(screen,"queue");
            assertSame(original,dock.getParent());
            assertEquals(View.GONE,bar.getVisibility());
            state.getJSONArray("queue").put(next);
            state.put("revision",4L);
            for(int i=2;i<300;i++)state.getJSONArray("queue").put(new JSONObject().put("id","abcdefghij2").put("index",i));
            ReflectionHelpers.callInstanceMethod(screen,"queue");
            assertEquals("Expand TV queue, 1 of 300",bar.getContentDescription());
            assertEquals(0,((ViewGroup)ReflectionHelpers.getField(screen,"queueRows")).getChildCount());
            state.put("queue",new org.json.JSONArray().put(current).put(next)).put("revision",5L);
            ReflectionHelpers.callInstanceMethod(screen,"queue");
            bar.performClick();
            ReflectionHelpers.setField(stub,"castSession",new Object());
            ReflectionHelpers.callInstanceMethod(page,"refresh",ReflectionHelpers.ClassParameter.from(JSONObject.class,state));
            assertFalse(page.isShowing());
            assertSame(original,dock.getParent());
            java.util.Queue<JSONObject> commands=ReflectionHelpers.getField(stub,"commands");
            assertTrue(commands.isEmpty());
        }finally{
            if(page!=null)page.dismiss();
            ReflectionHelpers.setStaticField(NearbyLink.class,"link",previous);
            io.reactivex.plugins.RxJavaPlugins.setIoSchedulerHandler(scheduler);
        }
    }

    @Test public void fastLoadsNeverFlashAndDelayedStatusCannotHideRetry(){
        android.widget.FrameLayout parent=new android.widget.FrameLayout(host);
        android.app.Dialog window=new android.app.Dialog(host);
        window.setContentView(parent);
        window.show();
        try{
            advance(1);
            assertTrue(parent.isAttachedToWindow());
            View removed=new View(host),waiting=new View(host),retry=new View(host);
            for(View view:new View[]{removed,waiting,retry}){
                parent.addView(view,40,40);
                PhoneMotion.revealIfPending(view);
            }
            advance(100);
            assertEquals(View.INVISIBLE,waiting.getVisibility());
            parent.removeView(removed);
            retry.setVisibility(View.VISIBLE);
            advance(140);
            assertEquals(View.INVISIBLE,removed.getVisibility());
            assertEquals(View.VISIBLE,waiting.getVisibility());
            assertEquals(1f,retry.getAlpha(),0f);
            advance(200);
            assertEquals(1f,waiting.getAlpha(),0f);
        }finally{window.dismiss();}
    }

    @Test public void onlyCommentsHeaderPullClosesAndListKeepsScroll() throws Exception {
        android.app.Dialog page=castPage();
        android.widget.LinearLayout card=new android.widget.LinearLayout(host);
        ReflectionHelpers.setField(page,"discussionCard",card);
        try{
            ReflectionHelpers.callInstanceMethod(page,"openDiscussionPanel");
            ViewGroup panel=ReflectionHelpers.getField(page,"commentsPanel");
            ViewGroup threads=ReflectionHelpers.getField(page,"threads");
            threads.addView(new View(host),320,1800);
            int size=View.MeasureSpec.EXACTLY;
            panel.measure(View.MeasureSpec.makeMeasureSpec(360,size),View.MeasureSpec.makeMeasureSpec(480,size));
            panel.layout(0,0,360,480);
            android.widget.ScrollView list=(android.widget.ScrollView)threads.getParent();
            list.scrollTo(0,320);
            pull(list,100,30,0,140,MotionEvent.ACTION_UP);
            assertTrue(list.getScrollY()<320);
            list.scrollTo(0,0);
            pull(list,100,30,0,140,MotionEvent.ACTION_UP);
            assertEquals(View.VISIBLE,panel.getVisibility());
            assertEquals(0f,panel.getTranslationY(),0f);
            pull(panel.getChildAt(0),60,20,0,120,MotionEvent.ACTION_UP);
            assertEquals(View.GONE,panel.getVisibility());
            ReflectionHelpers.callInstanceMethod(page,"openDiscussionPanel");
            assertEquals(0f,panel.getTranslationY(),0f);
            assertTrue(find(panel,"Close comments").performClick());
            assertEquals(View.GONE,panel.getVisibility());
        }finally{page.dismiss();}
    }

    private static void resizeCast(View view,int width,int height){
        view.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(height,View.MeasureSpec.EXACTLY));
        view.layout(0,0,width,height);
    }

    @Test public void shallowCastWindowKeepsDetailsAndCommentsScrollable() throws Exception {
        PhoneCasting.CastPage page=screen.castingUi.new CastPage();
        try{
            PhoneCastLayout root=ReflectionHelpers.getField(page,"root");
            android.widget.ScrollView content=ReflectionHelpers.getField(page,"content");
            ViewGroup body=ReflectionHelpers.getField(page,"body");
            android.widget.LinearLayout card=new android.widget.LinearLayout(host);
            View preview=new View(host);
            preview.setTag("first");
            card.addView(preview,-1,64);
            body.addView(new View(host),-1,1200);
            body.addView(card,-1,-2);
            ReflectionHelpers.setField(page,"discussionCard",card);
            PhoneQueueBar bar=ReflectionHelpers.getField(page,"queueBar");
            screen.castCount="1/2";
            bar.bindCast(screen.castCount,null);
            page.updateQueueBar();
            for(int height:new int[]{152,232,280,740}){
                resizeCast(root,360,height);
                assertEquals(View.VISIBLE,root.player.getVisibility());
                assertTrue(bar.getWidth()>0 && bar.getHeight()>=48);
                assertTrue(content.getWidth()>=240);
                assertEquals(height==152?48:344,bar.getWidth());
                assertTrue(content.getRight()<=bar.getLeft() || bar.getTop()>=48);
                content.scrollTo(0,2000);
                int bottom=content.getScrollY();
                assertTrue(bottom>0);
                ReflectionHelpers.callInstanceMethod(page,"openDiscussionPanel");
                resizeCast(root,360,height);
                View threads=ReflectionHelpers.getField(page,"threads");
                assertTrue(((View)threads.getParent()).getHeight()>=80);
                assertEquals(height<300?View.GONE:View.VISIBLE,root.player.getVisibility());
                assertEquals(View.GONE,content.getVisibility());
                assertEquals(View.GONE,bar.getVisibility());
                page.onBackPressed();
                resizeCast(root,360,height);
                assertEquals(View.VISIBLE,root.player.getVisibility());
                assertEquals(View.VISIBLE,content.getVisibility());
                assertEquals(View.VISIBLE,bar.getVisibility());
                assertEquals(bottom,content.getScrollY());
            }
            // When a fold changes the description height, Back should still reveal comments.
            body.addView(new View(host),-1,900);
            resizeCast(root,360,740);
            content.scrollTo(0,card.getTop()-70);
            ReflectionHelpers.callInstanceMethod(page,"openDiscussionPanel");
            body.getChildAt(0).getLayoutParams().height=1500;
            resizeCast(root,320,600);
            page.onBackPressed();
            resizeCast(root,320,600);
            assertEquals(70,card.getTop()-content.getScrollY());

            java.util.List<Video> related=ReflectionHelpers.getField(page,"related");
            Video recommendation=Video.from("suggestion1");
            recommendation.title="Related video";
            recommendation.cardImageUrl="android.resource://android/"+android.R.drawable.ic_media_play;
            related.add(recommendation);
            ViewGroup suggestions=ReflectionHelpers.getField(page,"recommendations");
            body.addView(suggestions,-1,-2);
            ((Runnable)ReflectionHelpers.getField(page,"appendRows")).run();
            resizeCast(root,320,152);
            PhoneCards.CompactVideoRow row=(PhoneCards.CompactVideoRow)suggestions.getChildAt(0);
            assertTrue(row.labels.getChildAt(0).getWidth()>0);
            assertTrue(row.getChildAt(2).getRight()<=row.getWidth());
            View chapters=ReflectionHelpers.getField(page,"chapterButton");
            View next=ReflectionHelpers.getField(page,"skip");
            chapters.setVisibility(View.VISIBLE);
            resizeCast(root,260,232);
            assertTrue(next.getTop()>=chapters.getBottom());
        }finally{page.dismiss();}
    }

    @Test public void expandedCommentsHideEvenLatePreviewsAndRestoreOnCollapse() throws Exception {
        android.app.Dialog page=castPage();
        CommentPreview preview=new CommentPreview(host,false,false);
        android.widget.LinearLayout card=preview.box;
        android.widget.LinearLayout parent=new android.widget.LinearLayout(host);
        parent.addView(card);
        ReflectionHelpers.setField(page,"discussionCard",card);
        Method expand=page.getClass().getDeclaredMethod("setDiscussionExpanded",boolean.class);
        expand.setAccessible(true);
        Class<?> type=com.liskovsoft.mediaserviceinterfaces.data.CommentItem.class;
        Object comment=java.lang.reflect.Proxy.newProxyInstance(type.getClassLoader(),new Class[]{type},(o,m,a)->
                "getMessage".equals(m.getName())?"First comment":null);
        try{
            expand.invoke(page,true);
            preview.show((com.liskovsoft.mediaserviceinterfaces.data.CommentItem)comment);
            assertEquals(12,card.getChildAt(1).getPaddingStart());
            assertEquals(View.GONE,card.getChildAt(1).getVisibility());
            expand.invoke(page,false);
            assertEquals(View.VISIBLE,card.getChildAt(1).getVisibility());
            expand.invoke(page,true);
            assertEquals(View.INVISIBLE,card.getChildAt(1).getVisibility());
            assertEquals(View.VISIBLE,card.getChildAt(0).getVisibility());
        }finally{page.dismiss();}
    }

    @Test public void castTitleKeepsCompleteLabelsAndSupportsActualShortTitles(){
        String full="A Story Of Tomorrow";
        assertEquals(full,PhonePlaybackState.castTitle("id",full,"Of"));
        assertEquals(full,PhonePlaybackState.castTitle("id","of",full));
        assertEquals(full,PhonePlaybackState.castTitle("id","id",full));
        assertEquals(full,PhonePlaybackState.castTitle("id",full,"  "));
        assertEquals("Of",PhonePlaybackState.castTitle("id",null,"Of"));
        assertEquals("Of",PhonePlaybackState.castTitle("id","Of","Of"));
        assertEquals("Of",PhonePlaybackState.castTitle("id","Of","Office"));
        assertEquals("Office Of Tomorrow",PhonePlaybackState.castTitle("id","Of","Office Of Tomorrow"));
        assertEquals("Art",PhonePlaybackState.castTitle("id","Art","Cartography"));
        assertEquals("Custom title",PhonePlaybackState.castTitle("id","Custom title","Original title"));
    }

    @Test public void castPageSurvivesProgressUpdatesAndClosesWhenTvChanges() throws Exception {
        NearbyLink previous=NearbyLink.current();
        NearbyLink phone=ReflectionHelpers.callConstructor(NearbyLink.class,
                ReflectionHelpers.ClassParameter.from(android.content.Context.class,host));
        ReflectionHelpers.setStaticField(NearbyLink.class,"link",phone);
        android.app.Dialog page=null;
        try{
            Method accept=NearbyLink.class.getDeclaredMethod("accept",JSONObject.class,JSONObject.class);
            accept.setAccessible(true);
            JSONObject state=new JSONObject().put("protocol",2).put("receiver","tv").put("casting",true)
                    .put("queue",new org.json.JSONArray()).put("current",new JSONObject().put("id","abcdefghijk"))
                    .put("position",61000).put("duration",120000).put("playing",true)
                    .put("queuePosition",1).put("revision",7);
            ReflectionHelpers.setField(phone,"online",true);
            accept.invoke(phone,state,null);
            screen.castTransport=screen.castingUi.new CastTransport();
            page=castPage();
            // Pre-bind the current video so refreshing the clock never requests metadata.
            ReflectionHelpers.setField(page,"video",Video.from("abcdefghijk"));
            Method refresh=page.getClass().getDeclaredMethod("refresh",JSONObject.class);
            refresh.setAccessible(true);
            page.show();
            refresh.invoke(page,NearbyLink.state());
            assertTrue(page.isShowing());
            View root=page.getWindow().getDecorView();
            assertNotNull(find(root,"1:01 / 2:00"));
            View art=find(root,"TV video artwork");
            assertNotNull(art);
            for(int width:new int[]{320,600}){
                View videoFrame=(View)art.getParent();
                measureUnboundedHeight(videoFrame,width);
                assertEquals(width*9/16,art.getMeasuredHeight());
                assertEquals(width,art.getMeasuredWidth());
            }
            assertTrue(find(root,"Playback position") instanceof android.widget.SeekBar);
            View frame=(View)art.getParent();
            ViewGroup panes=(ViewGroup)frame.getParent();
            for(int[] size:new int[][]{{320,280},{320,292},{568,280},{360,740},{1024,600},{320,152},{200,200},{200,152},{320,480}}){
                panes.measure(View.MeasureSpec.makeMeasureSpec(size[0],View.MeasureSpec.EXACTLY),
                        View.MeasureSpec.makeMeasureSpec(size[1],View.MeasureSpec.EXACTLY));
                panes.layout(0,0,size[0],size[1]);
                assertTrue(panes.getChildAt(1).getHeight()>=(size[1]<232?48:Math.min(140,size[1]-152)));
                assertTrue(panes.getChildAt(1).getWidth()>=Math.min(size[0],220));
                View next=find(frame,"Next");
                View cast=find(frame,"Cast controls and remote");
                assertTrue(next.getTop()>=cast.getBottom() || next.getRight()<=cast.getLeft());
                assertTrue(find(frame,"Pause").getRight()<=find(frame,"Next").getLeft());
                View stamp=find(frame,"1:01 / 2:00");
                if(stamp!=null && stamp.getVisibility()==View.VISIBLE)
                    assertTrue(stamp.getTop()>=find(frame,"Pause").getBottom());
                View track=find(frame,"Playback position");
                assertTrue(track.getBottom()<=frame.getHeight());
                assertTrue(track.getTop()>=next.getBottom() || track.getLeft()>=next.getRight());
            }
            assertNotNull(find(root,"Pause"));
            ViewGroup slot=(ViewGroup)find(root,"Cast controls and remote");
            assertTrue((Boolean)ReflectionHelpers.getField(slot.getChildAt(0),"connected"));
            java.util.Queue<JSONObject> commands=ReflectionHelpers.getField(phone,"commands");
            advance(0); // Attach the dialog before advancing its auto-hide timer.
            Object info=ReflectionHelpers.getField(frame,"mAttachInfo");
            ReflectionHelpers.setField(info,"mWindowVisibility",View.VISIBLE);
            // The simulated dialog starts in keyboard mode, which keeps focused controls visible.
            ReflectionHelpers.setField(info,"mInTouchMode",true);
            assertTrue(frame.isInTouchMode());
            View chrome=(View)find(frame,"Pause").getParent();
            assertTrue(find(frame,"Pause").getBackground() instanceof android.graphics.drawable.GradientDrawable);
            advance(2000);
            refresh.invoke(page,NearbyLink.state());
            advance(1010);
            assertEquals("Show player controls",frame.getContentDescription());
            advance(300);
            assertEquals(View.INVISIBLE,chrome.getVisibility());
            assertTrue(art.isShown());
            long tapTime=android.os.SystemClock.uptimeMillis();
            seekTouch(frame,tapTime,MotionEvent.ACTION_DOWN,frame.getWidth()/2f);
            seekTouch(frame,tapTime,MotionEvent.ACTION_UP,frame.getWidth()/2f);
            advance(550);
            assertEquals(View.VISIBLE,chrome.getVisibility());
            assertTrue("Tapping hidden Pause should only reveal controls",commands.isEmpty());
            long start=android.os.SystemClock.uptimeMillis();
            for(int x:new int[]{40,300,300,300}){
                for(int tap=0;tap<2;tap++){
                    long time=start+tap*130;
                    for(int action:new int[]{MotionEvent.ACTION_DOWN,MotionEvent.ACTION_UP}){
                        MotionEvent event=MotionEvent.obtain(time,time+action*30,action,x,90,0);
                        frame.dispatchTouchEvent(event);
                        event.recycle();
                    }
                }
                JSONObject command=(JSONObject)commands.toArray()[commands.size()-1];
                assertEquals("seek",command.getString("action"));
                assertEquals(41000L+commands.size()*10000L,command.getLong("value"));
                assertEquals("10 seconds",ReflectionHelpers.getField(frame,"seekLabel"));
                assertEquals(x>160,(boolean)ReflectionHelpers.getField(frame,"forward"));
                start+=700;
            }
            assertEquals(4,commands.size());
            commands.clear();
            refresh.invoke(page,new JSONObject(state.toString()).put("queuePosition",2));
            assertNull(ReflectionHelpers.getField(frame,"seekLabel"));
            refresh.invoke(page,state);
            java.util.concurrent.BlockingQueue<JSONObject> pending=ReflectionHelpers.getField(phone,"commands");
            while(pending.remainingCapacity()>1)pending.add(new JSONObject().put("action","pause"));
            assertFalse(NearbyLink.transport(state,"seek",30000L));
            assertEquals(1,pending.remainingCapacity());
            commands.clear();
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(900,java.util.concurrent.TimeUnit.MILLISECONDS);
            assertNull(ReflectionHelpers.getField(frame,"seekLabel"));
            // A drag on the second touch must cancel a pending seek.
            for(int action:new int[]{MotionEvent.ACTION_DOWN,MotionEvent.ACTION_UP}){
                MotionEvent tap=MotionEvent.obtain(start,start+action*30,action,40,90,0);
                frame.dispatchTouchEvent(tap);
                tap.recycle();
            }
            for(int action:new int[]{MotionEvent.ACTION_DOWN,MotionEvent.ACTION_MOVE,MotionEvent.ACTION_CANCEL}){
                MotionEvent drag=MotionEvent.obtain(start+130,start+130+action*20,action,40,action==0?90:145,0);
                frame.dispatchTouchEvent(drag);
                drag.recycle();
            }
            assertTrue(commands.isEmpty());
            assertNull(ReflectionHelpers.getField(frame,"seekLabel"));
            assertTrue(page.isShowing());
            JSONObject next=new JSONObject(state.toString()).put("position",62000).put("playing",false);
            accept.invoke(phone,next,null);
            refresh.invoke(page,NearbyLink.state());
            assertTrue(page.isShowing());
            assertNotNull(find(root,"1:02 / 2:00"));
            assertNotNull(find(root,"Play"));
            advance(3400);
            assertEquals(View.VISIBLE,chrome.getVisibility());
            long held=secondPress(frame,40);
            advance(android.view.ViewConfiguration.getLongPressTimeout()+PhoneGestures.HOLD_INTERVAL_MS+10);
            assertEquals("Wait for the receiver before repeating",1,commands.size());
            assertEquals(52000,commands.remove().getLong("value"));
            accept.invoke(phone,new JSONObject(next.toString()).put("position",52000),null);
            advance(PhoneGestures.HOLD_INTERVAL_MS);
            assertEquals(42000,commands.remove().getLong("value"));
            seekTouch(frame,held,MotionEvent.ACTION_UP,40);
            advance(900);
            assertTrue(commands.isEmpty());
            ReflectionHelpers.setField(screen,"castPage",page);
            find(root,"Video options").performClick();
            android.app.Dialog options=ReflectionHelpers.getField(page,"videoOptions");
            assertNotNull(options);
            assertTrue(options.isShowing());
            accept.invoke(phone,new JSONObject(next.toString()).put("receiver","replacement"),null);
            refresh.invoke(page,NearbyLink.state());
            assertFalse(page.isShowing());
            assertFalse(options.isShowing());
        }finally{
            ReflectionHelpers.setStaticField(NearbyLink.class,"link",previous);
            if(page!=null)page.dismiss();
        }
    }

    private YouTubeMediaItem suggestion(String id){
        YouTubeMediaItem item=new YouTubeMediaItem();
        item.setVideoId(id);
        item.setTitle("Related "+id);
        item.setAuthor("A channel");
        ReflectionHelpers.setField(item,"mMediaItemType",MediaItem.TYPE_VIDEO);
        return item;
    }

    private void renderCastDetails(android.app.Dialog page,MediaItemMetadata metadata) throws Exception {
        Video video=Video.from("abcdefghij1");
        video.title="Test cast video";
        video.author="Creator";
        ReflectionHelpers.setField(page,"video",video);
        android.widget.LinearLayout body=ReflectionHelpers.getField(page,"body");
        PhoneWatch.WatchInfo info=watchUi().new WatchInfo(body,video,()->{});
        Method details=page.getClass().getDeclaredMethod("details",MediaItemMetadata.class,PhoneWatch.WatchInfo.class);
        details.setAccessible(true);
        details.invoke(page,metadata,info);
    }

    private ViewGroup renderRelated(android.app.Dialog page,MediaItemMetadata metadata) throws Exception {
        page.show();
        renderCastDetails(page,metadata);
        return ReflectionHelpers.getField(page,"recommendations");
    }

    @Test public void castRelatedRowsFollowCommentsAndOpenOnlyOnCurrentTv() throws Exception {
        NearbyLink previous=NearbyLink.current();
        NearbyLink stub=ReflectionHelpers.callConstructor(NearbyLink.class,
                ReflectionHelpers.ClassParameter.from(android.content.Context.class,host));
        ReflectionHelpers.setStaticField(NearbyLink.class,"link",stub);
        android.app.Dialog page=null;
        try{
            for(String flag:new String[]{"online","casting","compatible"})ReflectionHelpers.setField(stub,flag,true);
            ReflectionHelpers.setField(stub,"castSession",new Object());
            JSONObject current=new JSONObject().put("id","abcdefghij1");
            ReflectionHelpers.setField(stub,"state",new JSONObject().put("current",current).put("receiver","tv"));
            page=castPage();
            ReflectionHelpers.setField(screen,"castPage",page);
            YouTubeMediaItemMetadata data=new YouTubeMediaItemMetadata();
            YouTubeMediaGroup group=new YouTubeMediaGroup(MediaGroup.TYPE_SUGGESTIONS);
            YouTubeMediaItem upcoming=suggestion("abcdefghij5");
            upcoming.setUpcoming(true);
            group.setMediaItems(java.util.Arrays.asList(null,upcoming,suggestion("abcdefghij1"),suggestion("abcdefghij2"),
                    suggestion("abcdefghij2"),suggestion("abcdefghij3")));
            data.setSuggestions(java.util.Arrays.asList(null,group,group));
            ViewGroup rows=renderRelated(page,data);
            assertEquals(2,rows.getChildCount());
            ViewGroup body=(ViewGroup)rows.getParent();
            assertNotNull(find(body.getChildAt(body.indexOfChild(rows)-1),"Comments unavailable for this video"));
            ViewGroup first=(ViewGroup)rows.getChildAt(0);
            assertEquals("abcdefghij2",first.getTag());
            assertNotNull(find(first,"Related abcdefghij2"));
            for(int width:new int[]{320,360,600}){
                measureUnboundedHeight(rows,width);
                int thumb=first.getChildAt(0).getMeasuredWidth();
                assertEquals(Math.min(176,width*37/100),thumb);
                assertEquals(thumb*9/16,first.getChildAt(0).getMeasuredHeight());
                assertEquals(48,find(first,"Options for Related abcdefghij2").getMeasuredWidth());
            }
            java.util.Queue<JSONObject> commands=ReflectionHelpers.getField(stub,"commands");
            first.performClick();
            assertEquals("open",commands.remove().getString("action"));
            current.put("id","abcdefghij4");
            first.performClick();
            assertTrue(commands.isEmpty());
            page.dismiss();
            assertEquals(0,rows.getChildCount());
        }finally{
            if(page!=null)page.dismiss();
            ReflectionHelpers.setStaticField(NearbyLink.class,"link",previous);
        }
    }

    @Test public void castRelatedFallbackWorksWithHiddenCommentsAndHonoursDisabledSuggestions() throws Exception {
        String key="mobile.v1.hideChat";
        AppPrefs prefs=AppPrefs.instance(host);
        String original=prefs.getProfileData(key);
        PlayerTweaksData tweaks=PlayerTweaksData.instance(host);
        boolean disabled=tweaks.isSuggestionsDisabled();
        android.app.Dialog page=castPage();
        try{
            prefs.setProfileData(key,"1");
            tweaks.setSuggestionsDisabled(false);
            YouTubeMediaItemMetadata data=new YouTubeMediaItemMetadata();
            YouTubeMediaItem next=suggestion("abcdefghij2");
            next.setUpcoming(true);
            data.setNextVideo(next);
            assertNull(renderRelated(page,data).getParent());
            page.dismiss();
            page=castPage();
            next.setUpcoming(false);
            YouTubeMediaGroup shelf=new YouTubeMediaGroup(MediaGroup.TYPE_SUGGESTIONS);
            YouTubeMediaItem upcoming=suggestion(next.getVideoId());
            upcoming.setUpcoming(true);
            shelf.setMediaItems(java.util.Collections.singletonList(upcoming));
            data.setSuggestions(java.util.Collections.singletonList(shelf));
            assertNull("Compact Next cannot restore an excluded shelf entry",renderRelated(page,data).getParent());
            page.dismiss();
            page=castPage();
            data.setNextVideo(suggestion("abcdefghij3"));
            ViewGroup rows=renderRelated(page,data);
            assertEquals(1,rows.getChildCount());
            assertNull(find(page.getWindow().getDecorView(),"Comments"));
            page.dismiss();
            page=castPage();
            tweaks.setSuggestionsDisabled(true);
            assertNull(renderRelated(page,data).getParent());
        }finally{
            page.dismiss();
            tweaks.setSuggestionsDisabled(disabled);
            prefs.setProfileData(key,original==null?"0":original);
        }
    }

    @Test public void castPageShowsDescriptionAndDisabledCommentsAndReturnsOnBack() throws Exception {
        android.app.Dialog page=castPage();
        page.show();
        try{
            Class<?> metadata=com.liskovsoft.mediaserviceinterfaces.data.MediaItemMetadata.class;
            Object data=Proxy.newProxyInstance(metadata.getClassLoader(),new Class[]{metadata},
                    (proxy,method,args)->"getDescription".equals(method.getName())?"Video summary":null);
            renderCastDetails(page,(MediaItemMetadata)data);
            View root=page.getWindow().getDecorView();
            TextView description=(TextView)find(root,"Video summary");
            View panel=(View)description.getParent();
            assertEquals(View.GONE,panel.getVisibility());
            View toggle=find(root,"Description  ·  Show less");
            assertTrue(find(root,"more").performClick());
            assertEquals(View.VISIBLE,panel.getVisibility());
            assertEquals(Integer.MAX_VALUE,description.getMaxLines());
            toggle.performClick();
            assertEquals(View.GONE,panel.getVisibility());
            assertTrue(find(root,"Test cast video").performClick());
            assertEquals(View.VISIBLE,panel.getVisibility());
            View heading=find(root,"Comments");
            View unavailable=find(root,"Comments unavailable for this video");
            assertNotNull(unavailable);
            assertEquals(12,heading.getPaddingStart());
            assertEquals(heading.getPaddingStart(),unavailable.getPaddingStart());
            ViewGroup.MarginLayoutParams margins=(ViewGroup.MarginLayoutParams)
                    ((View)heading.getParent()).getLayoutParams();
            assertEquals(12,margins.topMargin);
            assertEquals(margins.topMargin,margins.bottomMargin);
            assertNull(find(root,"Comment on YouTube…"));
            assertNull(find(root,"Back"));
            find(root,"Collapse player").performClick();
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(300,java.util.concurrent.TimeUnit.MILLISECONDS);
            assertFalse(page.isShowing());
        }finally{page.dismiss();}
    }

    @Test public void discussionSettingsKeepReadingControlsWithoutAnExternalCommentAction() throws Exception {
        String title="Comments and live chat";
        PhoneSettingIndex index=new PhoneSettingIndex();
        index.add(title,"");
        assertTrue(index.matches(title,"Compact comments"));
        assertTrue(index.matches(title,"Discussion button"));
        assertFalse(index.matches(title,"Comment on YouTube"));
        screen.settingsUi.chatSettings();
        android.app.Dialog menu=org.robolectric.shadows.ShadowDialog.getLatestDialog();
        try{
            View root=menu.getWindow().getDecorView();
            assertNotNull(find(root,"Discussion button"));
            assertNotNull(find(root,"Compact comments"));
            assertNull(find(root,"Comment on YouTube"));
        }finally{menu.dismiss();}
    }

    @Test public void castWatchRespectsHiddenDiscussion() throws Exception {
        String key="mobile.v1.hideChat";
        AppPrefs prefs=AppPrefs.instance(host);
        String original=prefs.getProfileData(key);
        android.app.Dialog page=castPage();
        try{
            prefs.setProfileData(key,"1");
            page.show();
            Class<?> metadata=com.liskovsoft.mediaserviceinterfaces.data.MediaItemMetadata.class;
            Object data=Proxy.newProxyInstance(metadata.getClassLoader(),new Class[]{metadata},
                    (proxy,method,args)->"getDescription".equals(method.getName())?"Video summary":null);
            renderCastDetails(page,(MediaItemMetadata)data);
            View root=page.getWindow().getDecorView();
            assertNotNull(find(root,"Video summary"));
            assertNull(find(root,"Comments"));
            assertNull(find(root,"Comments unavailable for this video"));
        }finally{
            page.dismiss();
            prefs.setProfileData(key,original==null?"0":original);
        }
    }

    private View find(View view,String name){
        if(name.contentEquals(String.valueOf(view.getContentDescription())) ||
                view instanceof TextView && name.contentEquals(((TextView)view).getText()))return view;
        if(view instanceof ViewGroup){
            ViewGroup parent=(ViewGroup)view;
            for(int i=0;i<parent.getChildCount();i++){
                View child=find(parent.getChildAt(i),name);
                if(child!=null)return child;
            }
        }
        return null;
    }

    @Test public void downloadHandleKeepsChannelAccessibleWithoutAnAuthor() throws Exception {
        Video offline=Video.from("abcdefghij3");
        offline.title="An offline video";
        offline.playDownload=true;
        offline.channelId="UCexample";
        offline.downloadHandle="@creator";
        screen.transportUi.controls(false,offline);
        layout(320,580);
        View creator=find(screen.getChildAt(2),"@creator");
        assertNotNull(creator);
        assertTrue(creator.isClickable());
        assertEquals(View.VISIBLE,creator.getVisibility());
        assertTrue(creator.getWidth()>0);
    }

    @Test public void watchLayoutKeepsVideoClearAndMetadataBelow(){
        assertEquals(0,player.getTop());
        assertEquals(202,player.getHeight());
        assertEquals(player.getHeight(),surface.getLayoutParams().height);
        for(String label:new String[]{"Pause","Next","Full screen","Closed captions","Player settings","Playback position","SponsorBlock"})
            assertNotNull(label,find(player,label));
        for(String label:new String[]{"Test title","Channel","Share","Subscribe","Comments","Like","Dislike","More options"}){
            assertNotNull(label,find(screen.getChildAt(2),label));
            assertNull(find(player,label));
        }
    }

    @Test public void toolbarWhitespaceStillBelongsToPlayerGestures(){
        layout(720,1100);
        boolean[] touched={false};
        player.setOnTouchListener((v,event)->{touched[0]=true;return true;});
        pull(player,100,20,0,0,MotionEvent.ACTION_UP);
        assertTrue(touched[0]);
    }

    @Test public void narrowPlayerKeepsCollapseAndSettingsReachable(){
        for(int width:new int[]{360,240,200,320}){
            layout(width,740);
            for(String name:new String[]{"Collapse player","Player settings","Next"}){
                View control=find(player,name);
                android.graphics.Rect bounds=new android.graphics.Rect();
                control.getDrawingRect(bounds);
                player.offsetDescendantRectToMyCoords(control,bounds);
                assertTrue(name+" "+bounds+" at "+width,bounds.left>=0 && bounds.right<=width);
                assertTrue(name,bounds.width()>=48 && bounds.height()>=48);
            }
        }
    }

    @Test public void shortPlayerKeepsNextAboveSpeed(){
        layout(320,240);
        checkNextAboveSpeed();
    }
    private void checkNextAboveSpeed(){
        View next=find(player,"Next");
        View speed=find(player,"Playback speed "+PlayerData.instance(host).getSpeed());
        android.graphics.Rect upper=new android.graphics.Rect(),lower=new android.graphics.Rect();
        next.getDrawingRect(upper);
        speed.getDrawingRect(lower);
        player.offsetDescendantRectToMyCoords(next,upper);
        player.offsetDescendantRectToMyCoords(speed,lower);
        assertFalse(upper+" overlaps "+lower,android.graphics.Rect.intersects(upper,lower));
        View timeline=find(player,"Playback position");
        timeline.getDrawingRect(lower);
        player.offsetDescendantRectToMyCoords(timeline,lower);
        assertTrue(upper+" overlaps timeline "+lower,upper.bottom<=lower.top);
    }

    @Test public void savingHiddenShortcutKeepsItsParent() throws Exception {
        PhonePages pages=ReflectionHelpers.getField(screen,"pages");
        PhonePages.Page parent=pages.visit(PhoneTabs.PROFILE,"");
        pages.fromProfile(PhoneTabs.SHORTS);
        ReflectionHelpers.setField(screen,"page",PhoneTabs.SHORTS);
        PhoneTabs tabs=new PhoneTabs("");
        assertEquals(-1,tabs.index(PhoneTabs.SHORTS));
        ReflectionHelpers.setField(screen,"navigation",tabs);
        screen.navigationUi.applyTabs(new PhoneTabs(tabs.save()));
        assertEquals(PhoneTabs.SHORTS,pages.current.number);
        assertSame(parent,pages.back(0));
    }

    @Test public void playerActionsNeverShareTapsWithTimelineOrNext() throws Exception {
        AppPrefs prefs=AppPrefs.instance(host);
        String key="mobile.v1.compactPlayer", saved=prefs.getProfileData(key);
        try{
            for(String compact:new String[]{"0","1"}){
                prefs.setProfileData(key,compact);
                bind(false,false);
                View speed=find(player,"Playback speed "+PlayerData.instance(host).getSpeed());
                View full=find(player,"Full screen"), next=find(player,"Next");
                View seek=find(player,"Playback position");
                View[] received={null};
                for(View action:new View[]{speed,full,next,seek}){
                    action.setOnTouchListener((v,event)->{
                        if(event.getActionMasked()==android.view.MotionEvent.ACTION_DOWN)received[0]=v;
                        return true;
                    });
                }
                for(int width:new int[]{320,360}){
                    layout(width,740);
                    for(View action:new View[]{speed,full,next,seek}){
                        received[0]=null;
                        float x=action.getWidth()*(action==next?.8f:.5f);
                        float y=action==seek?4:action.getHeight()-4;
                        for(View v=action;v!=player;v=(View)v.getParent()){
                            x+=v.getX();
                            y+=v.getY();
                        }
                        for(int phase:new int[]{android.view.MotionEvent.ACTION_DOWN,android.view.MotionEvent.ACTION_UP}){
                            android.view.MotionEvent event=android.view.MotionEvent.obtain(0,phase,phase,x,y,0);
                            try{player.dispatchTouchEvent(event);}finally{event.recycle();}
                        }
                        assertSame(action.getContentDescription().toString(),action,received[0]);
                        if(action!=seek || width==360)assertTrue(action.getHeight()>=48);
                    }
                }
            }
        }finally{prefs.setProfileData(key,saved==null?"0":saved);}
    }

    @Test public void watchPillsKeepTheirInsetsInsideTheTouchTarget() throws Exception {
        View details=screen.getChildAt(2);
        View ratings=(View)find(details,"Like").getParent();
        assertEquals(48,ratings.getHeight());
        assertEquals(0,ratings.getPaddingTop());
        for(String name:new String[]{"Share","Save","Subscribe"}){
            View chip=find(details,name);
            assertEquals(name,ratings.getHeight(),chip.getHeight());
            assertTrue(name,chip.getPaddingStart()>=12 && chip.getPaddingEnd()>=12);
        }
        TextView button=(TextView)find(details,"Subscribe");
        watchUi().followStyle(button,true);
        assertEquals(18,button.getCompoundDrawablesRelative()[2].getBounds().width());
        assertTrue(button.getPaddingEnd()>=12);
        watchUi().followStyle(button,false);
        assertNull(button.getCompoundDrawablesRelative()[2]);
        assertTrue(button.getPaddingStart()>=12);
    }
    @Test public void creatorIsInBylineAndSubscriptionSharesScrollableActions(){
        View details=screen.getChildAt(2);
        assertNull(find(details,"Settings"));
        View identity=find(details,"Open channel Channel");
        assertTrue(identity.isClickable());
        assertTrue(identity.getClipToOutline());
        assertEquals(36,identity.getWidth());
        View creator=find(details,"Channel");
        assertSame(identity.getParent(),find(details,"Subscribe").getParent());
        assertSame(identity.getParent(),find(details,"Share").getParent());
        assertSame(creator.getParent(),find(details,"more").getParent());
        android.graphics.Rect byline=new android.graphics.Rect(),avatar=new android.graphics.Rect();
        creator.getDrawingRect(byline);
        identity.getDrawingRect(avatar);
        ((ViewGroup)details).offsetDescendantRectToMyCoords(creator,byline);
        ((ViewGroup)details).offsetDescendantRectToMyCoords(identity,avatar);
        assertTrue(byline.bottom<=avatar.top);
        assertEquals(2,((TextView)find(details,"Test title")).getMaxLines());
        assertTrue(creator.getWidth()>0 && creator.isClickable());
        assertNull(find(details,"Join"));
        assertNull(find(details,"Download"));
        View comments=find(details,"Comments");
        View discussion=(View)comments.getParent();
        assertTrue(discussion.isClickable() && discussion.isFocusable());
        assertFalse(comments.isFocusable());
        assertTrue(discussion.getHeight()>=48);
        View rail=(View)find(details,"Share").getParent();
        assertTrue(rail.getParent() instanceof android.widget.HorizontalScrollView);
        assertTrue(rail.getTop()>=0);
        assertSame(find(details,"Like").getParent(),find(details,"Dislike").getParent());
        assertSame(rail,find(details,"Like").getParent().getParent());
        for(String name:new String[]{"Subscribe","Like","Dislike","Share","Save","More options"}){
            View action=find(details,name);
            assertTrue(name,action.isClickable());
            assertTrue(name+" "+action.getWidth()+"x"+action.getHeight(),
                    action.getWidth()>=48 && action.getHeight()>=48);
            assertEquals(name,action.getTooltipText());
        }
        layout(320,740);
        assertTrue(creator.getWidth()>0);
        assertTrue(identity.getRight()<=find(details,"Subscribe").getLeft());
    }

    private void assertQueueTitleAligned(ViewGroup row,String title){
        View text=find(row,title);
        android.graphics.Rect bounds=new android.graphics.Rect();
        text.getDrawingRect(bounds);
        row.offsetDescendantRectToMyCoords(text,bounds);
        assertEquals(row.getChildAt(1).getTop(),bounds.top);
    }

    @Test public void tvQueueKeepsCompactRowsAndToolsWithoutNowPlayingLabel() throws Exception {
        ((ViewGroup)screen.getParent()).removeView(screen);
        android.app.Dialog window=new android.app.Dialog(host);
        window.setContentView(screen);
        window.show();
        advance(1);
        assertTrue(screen.isAttachedToWindow());
        NearbyLink previous=NearbyLink.current();
        NearbyLink stub=ReflectionHelpers.callConstructor(NearbyLink.class,
                ReflectionHelpers.ClassParameter.from(android.content.Context.class,host));
        ReflectionHelpers.setStaticField(NearbyLink.class,"link",stub);
        try{
            for(String flag:new String[]{"online","casting","compatible"})ReflectionHelpers.setField(stub,flag,true);
            JSONObject current=new JSONObject().put("id","abcdefghij1").put("title","Current title").put("index",0);
            JSONObject next=new JSONObject().put("id","abcdefghij2").put("title","Next title").put("index",1);
            ReflectionHelpers.setField(stub,"state",new JSONObject().put("current",current).put("receiver","tv")
                    .put("fullQueue",true).put("revision",1L).put("queuePosition",1).put("queue",new org.json.JSONArray().put(current).put(next)));
            ReflectionHelpers.setField(screen,"queueCurrent",Video.from("abcdefghij1"));
            screen.queueUi.expandQueue(true);
            layout(360,740);
            ViewGroup dock=ReflectionHelpers.getField(screen,"dock");
            assertNotNull(find(dock,"TV queue"));
            assertNotNull(find(dock,"Queue options"));
            assertNull(find(dock,"Now playing"));
            assertNull(find(dock,"Now playing, description and comments"));
            ViewGroup rows=ReflectionHelpers.getField(screen,"queueRows");
            assertQueueTitleAligned((ViewGroup)rows.getChildAt(0),"Current title");
            assertQueueTitleAligned((ViewGroup)rows.getChildAt(1),"Next title");
            assertNull(find(rows,"Like Current title"));
            assertNull(find(rows,"Dislike Next title"));
            find(dock,"Queue options").performClick();
            android.app.Dialog menu=org.robolectric.shadows.ShadowDialog.getLatestDialog();
            View save=find(menu.getWindow().getDecorView(),"Save as playlist");
            assertNotNull(((TextView)save).getCompoundDrawablesRelative()[0]);
            assertEquals((String)ReflectionHelpers.getField(screen,"owner"),(String)ReflectionHelpers.callInstanceMethod(screen,"sessionOwner"));
            assertTrue(save.performClick());
            advance(1);
            android.app.Dialog editor=org.robolectric.shadows.ShadowDialog.getLatestDialog();
            assertNotSame(menu,editor);
            assertNotNull(find(editor.getWindow().getDecorView(),"New private playlist"));
            editor.dismiss();
            find(dock,"Queue options").performClick();
            menu=org.robolectric.shadows.ShadowDialog.getLatestDialog();
            NearbyLink.state().put("revision",2L);
            find(menu.getWindow().getDecorView(),"Save as playlist").performClick();
            advance(1);
            assertSame(menu,org.robolectric.shadows.ShadowDialog.getLatestDialog());
        }finally{
            window.dismiss();
            ReflectionHelpers.setStaticField(NearbyLink.class,"link",previous);
        }
    }

    @Test public void clearTvQueueRequiresTheSessionThatOpenedConfirmation() throws Exception {
        checkCastClearConfirmation("Clear queue","clearQueue");
    }

    @Test public void clearUpcomingRequiresTheSessionThatOpenedConfirmation() throws Exception {
        checkCastClearConfirmation("Clear upcoming videos","clearUpcoming");
    }

    private void checkCastClearConfirmation(String option,String action) throws Exception {
        NearbyLink previous=NearbyLink.current();
        NearbyLink stub=ReflectionHelpers.callConstructor(NearbyLink.class,
                ReflectionHelpers.ClassParameter.from(android.content.Context.class,host));
        try{
            ReflectionHelpers.setStaticField(NearbyLink.class,"link",stub);
            for(String flag:new String[]{"online","casting","compatible"})ReflectionHelpers.setField(stub,flag,true);
            ReflectionHelpers.setField(stub,"castSession",new Object());
            JSONObject current=new JSONObject().put("id","abcdefghij1").put("title","Current").put("index",0);
            JSONObject next=new JSONObject().put("id","abcdefghij2").put("title","Next").put("index",1);
            ReflectionHelpers.setField(stub,"state",new JSONObject().put("receiver","tv").put("revision",7L)
                    .put("clearQueue",true).put("clearUpcoming",true).put("fullQueue",true)
                    .put("current",current).put("queuePosition",1).put("queue",new org.json.JSONArray().put(current).put(next)));
            ReflectionHelpers.setField(screen,"queueCurrent",Video.from("abcdefghij1"));
            screen.queueUi.expandQueue(true);
            java.util.Queue<JSONObject> commands=ReflectionHelpers.getField(stub,"commands");
            for(boolean replaceSession:new boolean[]{false,true}){
                find(screen,"Queue options").performClick();
                android.app.Dialog menu=org.robolectric.shadows.ShadowDialog.getLatestDialog();
                find(menu.getWindow().getDecorView(),option).performClick();
                android.app.Dialog confirm=org.robolectric.shadows.ShadowDialog.getLatestDialog();
                assertNotSame(menu,confirm);
                // The same TV can reconnect without changing its queue revision.
                if(replaceSession)ReflectionHelpers.setField(stub,"castSession",new Object());
                assertTrue(find(confirm.getWindow().getDecorView(),"Clear").performClick());
                if(!replaceSession){
                    JSONObject sent=commands.remove();
                    assertEquals(action,sent.getString("action"));
                    assertEquals(7L,sent.getLong("value"));
                }
                assertTrue(commands.isEmpty());
            }
        }finally{
            ReflectionHelpers.setStaticField(NearbyLink.class,"link",previous);
        }
    }

    @Test public void completeQueueSharesRowLayoutAndCanMovePlayingVideo() throws Exception {
        com.liskovsoft.smartyoutubetv2.common.app.models.data.Playlist list=
            com.liskovsoft.smartyoutubetv2.common.app.models.data.Playlist.instance();
        list.clear();
        try{
            for(int i=0;i<6;i++){
                Video v=Video.from("abcdefghij"+i);
                v.title="Video "+i;
                list.schedule(v,false);
            }
            Video playing=list.getAll().get(3);
            list.setCurrent(playing);
            screen.queueUi.expandQueue(true);
            screen.queueUi.expandQueue(false);
            layout(640,240);
            View scroll=ReflectionHelpers.getField(screen,"scroll");
            assertTrue("Watch area "+scroll.getHeight(),scroll.getHeight()>=48);
            checkNextAboveSpeed();
            screen.queueUi.expandQueue(true);
            layout(360,740);
            Field field=PhoneScreen.class.getDeclaredField("queueRows");
            field.setAccessible(true);
            ViewGroup rows=(ViewGroup)field.get(screen);
            assertEquals(6,rows.getChildCount());
            assertNotNull(find(screen,"4/6"));
            for(int i=0;i<6;i++){
                ViewGroup row=(ViewGroup)rows.getChildAt(i);
                assertEquals(rows.getChildAt(0).getHeight(),row.getHeight());
                assertEquals(row.getChildAt(1).getHeight()+10,row.getHeight());
                assertNull(find(row,"Like Video "+i));
                assertNull(find(row,"Dislike Video "+i));
                assertEquals(row.getChildAt(1).getWidth()*9/16,row.getChildAt(1).getHeight());
                assertQueueTitleAligned(row,"Video "+i);
                assertTrue(row.getChildAt(2).getHeight()>=row.getChildAt(1).getHeight());
                assertEquals(32,row.getChildAt(0).getWidth());
                assertTrue(row.getChildAt(0).getPaddingStart()>row.getChildAt(0).getPaddingEnd());
                assertTrue(row.getChildAt(1).getWidth()>=96);
                assertNotNull(find(row,"Reorder Video "+i));
                assertTrue(row.getChildAt(1).getLeft()>row.getChildAt(0).getLeft());
            }
            layout(320,240);
            checkNextAboveSpeed();
            applyPlayerInsets(0,0);
            layout(320,240);
            checkNextAboveSpeed();
            assertEquals(View.GONE,((View)find(player,"Collapse player").getParent()).getVisibility());
            assertTrue(((View)rows.getParent()).getHeight()>0);
            layout(320,172);
            assertTrue("Queue height "+((View)rows.getParent()).getHeight(),((View)rows.getParent()).getHeight()>=48);
            layout(320,390);
            checkNextAboveSpeed();
            assertEquals(View.VISIBLE,((View)find(player,"Collapse player").getParent()).getVisibility());
            layout(640,336);
            checkNextAboveSpeed();
            for(int height:new int[]{800,380}){
                layout(1280,height);
                checkNextAboveSpeed();
                assertTrue(((View)rows.getParent()).getHeight()>=rows.getChildAt(0).getHeight());
            }
            for(int width:new int[]{800,320,360}){
                layout(width,900);
                ViewGroup resized=(ViewGroup)rows.getChildAt(0);
                assertEquals(Math.min(184,width*37/100),resized.getChildAt(1).getWidth());
                assertTrue(resized.getChildAt(2).getWidth()>=130);
                assertQueueTitleAligned(resized,"Video 0");
            }
            layout(360,740);
            assertNotNull(find(screen,"Current video"));
            assertNotNull(find(screen,"Repeat queue"));
            assertNotNull(find(screen,"Shuffle upcoming videos"));
            find(screen,"Queue options").performClick();
            android.app.Dialog menu=org.robolectric.shadows.ShadowDialog.getLatestDialog();
            assertNotNull(find(menu.getWindow().getDecorView(),"Save as playlist"));
            assertNotNull(find(menu.getWindow().getDecorView(),"Add to playlist"));
            assertNull(find(menu.getWindow().getDecorView(),"Sharing unavailable"));
            assertNull(find(menu.getWindow().getDecorView(),"Download unavailable for queues"));
            assertNotNull(find(menu.getWindow().getDecorView(),"Clear queue"));
            menu.dismiss();
            find(screen,"Options for current video").performClick();
            View sheet=org.robolectric.shadows.ShadowDialog.getLatestDialog().getWindow().getDecorView();
            assertNotNull(find(sheet,"Save to Watch later"));
            find(sheet,"Move to top").performClick();
            assertSame(playing,list.getCurrent());
            assertEquals(1,list.currentPosition());
            assertEquals("abcdefghij0",list.getNext().videoId);
        }finally{list.clear();}
    }

    @Test public void floatingQueueBarHandlesSwipesWithoutOpeningTwice() throws Exception {
        int[] opens={0};
        PhoneQueueBar bar=new PhoneQueueBar(host,PhoneQueueBar.Placement.FLOATING,false,()->opens[0]++);
        org.json.JSONArray entries=new org.json.JSONArray().put(new JSONObject().put("title","First"))
                .put(new JSONObject().put("title","Second"));
        JSONObject state=new JSONObject().put("queue",entries).put("fullQueue",true).put("queuePosition",2);
        bar.bindCast("2/2",new PhonePlaybackState.Queue(state,null,false,null));
        assertNotNull(find(bar,"Last video: Second"));
        state.put("loopQueue",true);
        bar.bindCast("2/2",new PhonePlaybackState.Queue(state,null,false,null));
        assertNotNull(find(bar,"Next: First"));
        // Android posts clicks to the attached window. Drain them before counting opens.
        android.app.Dialog window=new android.app.Dialog(host);
        window.setContentView(bar,new ViewGroup.LayoutParams(320,-2));
        window.show();
        try{
            advance(32);
            assertTrue(bar.isAttachedToWindow());
            assertTrue(bar.getWidth()>180 && bar.getHeight()>52);
            pull(bar,100,30,80,0,MotionEvent.ACTION_UP);
            pull(bar,100,30,0,80,MotionEvent.ACTION_UP);
            pull(bar,100,30,0,-80,MotionEvent.ACTION_CANCEL);
            advance(32);
            assertEquals(0,opens[0]);

            // A drag back to its starting point must not become a tap.
            long down=android.os.SystemClock.uptimeMillis();
            int[] actions={MotionEvent.ACTION_DOWN,MotionEvent.ACTION_MOVE,MotionEvent.ACTION_UP};
            for(int i=0;i<actions.length;i++){
                MotionEvent event=MotionEvent.obtain(down,down+i*40,actions[i],100,i==1?8:40,0);
                try{bar.dispatchTouchEvent(event);}finally{event.recycle();}
            }
            advance(32);
            assertEquals(0,opens[0]);

            // Release inside the bar so a missed ACTION_CANCEL would also post a click.
            pull(bar,100,52,0,-48,MotionEvent.ACTION_UP);
            advance(32);
            assertEquals(1,opens[0]);
            pull(bar,100,30,0,0,MotionEvent.ACTION_UP);
            advance(32);
            assertEquals(2,opens[0]);
        }finally{window.dismiss();}
    }

    @Test public void singleWaitingItemCanBeOpened() throws Exception {
        Playlist list=Playlist.instance();
        list.clear();
        try {
            list.restoreTail(java.util.Collections.singletonList(Video.from("zyxwvutsrqp")));
            Method queue=PhoneScreen.class.getDeclaredMethod("queue");
            queue.setAccessible(true);
            queue.invoke(screen);
            layout(360,740);
            assertNotNull(find(screen,"Expand queue"));
        } finally {list.clear();}
    }

    @Test public void finalVideoQueueIsPinnedAndExpandsUnderVideo() throws Exception {
        Video playing=Video.from("abcdefghijk");
        playing.title="Test title";
        Field current=PhoneScreen.class.getDeclaredField("queueCurrent");
        current.setAccessible(true);
        current.set(screen,playing);
        Method queue=PhoneScreen.class.getDeclaredMethod("queue");
        queue.setAccessible(true);
        queue.invoke(screen);
        layout(360,740);
        assertNull(find(screen,"Expand queue"));
        Field nav=PhoneScreen.class.getDeclaredField("nav");nav.setAccessible(true);
        assertEquals(View.GONE,((View)nav.get(screen)).getVisibility());
        com.liskovsoft.smartyoutubetv2.common.app.models.data.Playlist queueList=
            com.liskovsoft.smartyoutubetv2.common.app.models.data.Playlist.instance();
        queueList.clear();
        try {
        queueList.schedule(Video.from("zyxwvutsrqp"),false);
        queueList.schedule(playing,false);
        queueList.setCurrent(playing);
        queue.invoke(screen);
        layout(360,740);
        assertTrue(find(screen,"Expand queue") instanceof PhoneQueueBar);
        assertTrue(find(screen,"Last video: Test title") instanceof QueueTitleView);
        Field field=PhoneScreen.class.getDeclaredField("dock");
        field.setAccessible(true);
        View dock=(View)field.get(screen);
        assertEquals(740, dock.getBottom()+((View)dock.getParent()).getTop());
        find(screen,"Expand queue").performClick();
        layout(360,740);
        assertEquals(player.getBottom(),dock.getTop()+((View)dock.getParent()).getTop());
        assertNotNull(find(screen,"Collapse queue"));
        find(screen,"Options for current video").performClick();
        android.app.Dialog options=org.robolectric.shadows.ShadowDialog.getLatestDialog();
        View sheet=options.getWindow().getDecorView();
        for(String action:new String[]{"Save to playlist","Download video","Share"})assertNotNull(action,find(sheet,action));
        assertNotNull(find(sheet,"Move up"));
        assertNull(find(sheet,"Remove from queue"));
        options.dismiss();
        View grip=((ViewGroup)dock).getChildAt(0);
        assertEquals(5,grip.getTop());
        assertEquals(4,grip.getHeight());
        assertEquals(dock.getWidth()/2,grip.getLeft()+grip.getWidth()/2);
        assertTrue(PhoneScreen.back(host));
        layout(360,740);
        assertNotNull(find(screen,"Expand queue"));
        }finally{queueList.clear();}
    }

    @Test public void bottomBarIsHiddenInPlayer() throws Exception {
        screen.navigationUi.tabs();
        layout(360,740);
        Field field=PhoneScreen.class.getDeclaredField("nav");
        field.setAccessible(true);
        ViewGroup bar=(ViewGroup)field.get(screen);
        assertEquals(5,bar.getChildCount());
        assertEquals(View.GONE,bar.getVisibility());
        for(String name:new String[]{"Home","Subscriptions","Playlist","History","Downloads"}){
            ViewGroup target=(ViewGroup)find(bar,name);
            assertNotNull(name,target);
            assertEquals(name,target.getTooltipText());
            assertEquals(1,target.getChildCount());
            assertTrue(target.getChildAt(0) instanceof android.widget.ImageView);
            assertTrue(target.isClickable());
        }
    }

    @Test public void videoSurfaceTracksAsymmetricInsetsThroughFoldAndPip(){
        applyPlayerInsets(24,8);
        assertPlayerBounds(280,740,24,8);
        assertPlayerBounds(800,720,24,8);
        // Moving the navigation bar to the opposite edge leaves the video height unchanged.
        applyPlayerInsets(8,24);
        assertPlayerBounds(800,720,8,24);
        PhoneScreen.pip(host,true);
        layout(320,180);
        FrameLayout.LayoutParams pip=(FrameLayout.LayoutParams)surface.getLayoutParams();
        assertEquals(0,pip.leftMargin);
        assertEquals(0,pip.rightMargin);
        assertEquals(0,pip.topMargin);
        assertEquals(ViewGroup.LayoutParams.MATCH_PARENT,pip.height);
        PhoneScreen.pip(host,false);
        assertPlayerBounds(800,720,8,24);
        assertPlayerBounds(280,740,8,24);
    }

    private void applyPlayerInsets(int left,int right){
        screen.dispatchApplyWindowInsets(new androidx.core.view.WindowInsetsCompat.Builder()
                .setSystemWindowInsets(androidx.core.graphics.Insets.of(left,20,right,12))
                .build().toWindowInsets());
    }

    private void assertPlayerBounds(int width,int height,int left,int right){
        layout(width,height);
        FrameLayout.LayoutParams video=(FrameLayout.LayoutParams)surface.getLayoutParams();
        assertEquals(left,video.leftMargin);
        assertEquals(right,video.rightMargin);
        assertEquals(20,video.topMargin);
        assertEquals(video.leftMargin,player.getLeft());
        assertEquals(width-video.rightMargin,player.getRight());
        assertEquals(video.topMargin,player.getTop());
        assertEquals(video.height,player.getHeight());
    }

    @Test public void fullScreenAndBackRestoreOriginalWindowAndOrientation(){
        int original=host.getRequestedOrientation();
        find(player,"Full screen").performClick();
        layout(740,360);
        assertEquals(360,player.getHeight());
        assertEquals(View.GONE,screen.getChildAt(2).getVisibility());
        assertNotNull(find(player,"Exit full screen"));
        assertTrue(PhoneScreen.back(host));
        layout(360,740);
        assertEquals(original,host.getRequestedOrientation());
        assertEquals(202,player.getHeight());
        assertEquals(View.VISIBLE,screen.getChildAt(2).getVisibility());
        assertNotNull(find(player,"Full screen"));
    }

    @Test public void touchExplorationAllowsManualHideAndSuppressesTimeout(){
        android.view.accessibility.AccessibilityManager manager=
                (android.view.accessibility.AccessibilityManager)host.getSystemService(Activity.ACCESSIBILITY_SERVICE);
        org.robolectric.Shadows.shadowOf(manager).setTouchExplorationEnabled(true);
        try{
            player.playing(true);
            player.performClick();
            assertEquals("Show player controls",player.getContentDescription());
            player.performClick();
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(4,java.util.concurrent.TimeUnit.SECONDS);
            assertEquals("Hide player controls",player.getContentDescription());
        }finally{org.robolectric.Shadows.shadowOf(manager).setTouchExplorationEnabled(false);}
    }

    @Test public void heldTimelineDefersAutoHideAndPauseRevealsControls(){
        Activity activity=Robolectric.buildActivity(Activity.class).setup().get();
        PhonePlayerOverlay overlay=new PhonePlayerOverlay(activity);
        activity.setContentView(overlay);
        overlay.playing(true);
        android.view.MotionEvent down=android.view.MotionEvent.obtain(0,0,android.view.MotionEvent.ACTION_DOWN,10,10,0);
        overlay.dispatchTouchEvent(down);
        down.recycle();
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(4,java.util.concurrent.TimeUnit.SECONDS);
        assertEquals("Hide player controls",overlay.getContentDescription());
        android.view.MotionEvent cancel=android.view.MotionEvent.obtain(0,4000,android.view.MotionEvent.ACTION_CANCEL,10,10,0);
        overlay.dispatchTouchEvent(cancel);
        cancel.recycle();
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(4,java.util.concurrent.TimeUnit.SECONDS);
        assertEquals("Show player controls",overlay.getContentDescription());
        overlay.playing(false);
        assertEquals("Hide player controls",overlay.getContentDescription());
    }

    @Test public void hiddenDownloadDoesNotKeepAnimating() throws Exception {
        com.liskovsoft.smartyoutubetv2.common.prefs.AppPrefs prefs=com.liskovsoft.smartyoutubetv2.common.prefs.AppPrefs.instance(org.robolectric.RuntimeEnvironment.getApplication());
        String key=com.liskovsoft.smartyoutubetv2.common.prefs.YourTubeAppearance.KEY;
        String saved=prefs.getProfileData(key);
        float scale=android.animation.ValueAnimator.getDurationScale();
        try{
            prefs.setProfileData(key,"{\"reduceMotion\":false}");
            checkDownloadVisibility();
        }finally{
            prefs.setProfileData(key,saved);
            org.robolectric.shadows.ShadowValueAnimator.setDurationScale(scale);
        }
    }
    private void checkDownloadVisibility() throws Exception {
        Activity activity=Robolectric.buildActivity(Activity.class).setup().get();
        FrameLayout holder=new FrameLayout(activity);
        DownloadOverlay icon=new DownloadOverlay(activity,42);
        holder.addView(icon);
        activity.setContentView(holder);
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
        assertTrue(icon.isAttachedToWindow());
        assertTrue(icon.isShown());
        // Robolectric's attached window starts GONE even after Activity.setup().
        Object info=org.robolectric.util.ReflectionHelpers.getField(icon,"mAttachInfo");
        org.robolectric.util.ReflectionHelpers.setField(info,"mWindowVisibility",View.VISIBLE);
        org.robolectric.shadows.ShadowValueAnimator.setDurationScale(1f);
        icon.dispatchWindowVisibilityChanged(View.VISIBLE);
        assertTrue(com.liskovsoft.smartyoutubetv2.common.utils.YourTubeMotion.enabled(icon));
        java.lang.reflect.Field field=DownloadOverlay.class.getDeclaredField("cycle");
        field.setAccessible(true);
        android.animation.ValueAnimator cycle=(android.animation.ValueAnimator)field.get(icon);
        assertTrue(cycle.isStarted());
        holder.setVisibility(View.GONE);
        assertFalse(cycle.isStarted());
        holder.setVisibility(View.VISIBLE);
        assertTrue(cycle.isStarted());
        icon.update(-1);
        assertFalse(cycle.isStarted());
    }

    @Test public void fadingPlayerControlsCannotReceiveTaps(){
        PhonePlayerOverlay overlay=new PhonePlayerOverlay(host);
        host.setContentView(overlay);
        overlay.layout(0,0,360,200);
        overlay.reveal(false);
        android.view.MotionEvent down=android.view.MotionEvent.obtain(0,0,0,50,50,0);
        try{
            assertTrue(overlay.onInterceptTouchEvent(down));
            overlay.reveal(true);
            assertFalse(overlay.onInterceptTouchEvent(down));
        }finally{down.recycle();}
    }

    @Test public void playlistMenuOnlyTargetsTheOpenedListAndTheDisplayedRow() throws Exception {
        PhonePages pages=ReflectionHelpers.getField(screen,"pages");
        java.util.List<Video> rows=ReflectionHelpers.getField(screen,"videos");
        Video row=Video.from("abcdefghijk");
        row.playlistId="PL0123456789abcdef0123456789abcdef";
        rows.add(row);
        YouTubeMediaItem playlist=new YouTubeMediaItem();
        playlist.setChannelId("VLWL");
        playlist.setTitle("Watch Later");
        PhonePages.Page page=pages.visit(6,"",playlist,null);
        ReflectionHelpers.setField(screen,"page",6);
        screen.videoActions.more(row);
        android.app.Dialog menu=org.robolectric.shadows.ShadowDialog.getLatestDialog();
        View sheet=menu.getWindow().getDecorView();
        View remove=find(sheet,"Remove from Watch later");
        assertNotNull(remove);
        assertNotNull(((TextView)remove).getCompoundDrawablesRelative()[0]);
        assertNull(find(sheet,PlaylistSave.WATCH_LATER));
        assertNotNull(find(sheet,"Save to playlist"));
        menu.dismiss();

        playlist.setChannelId(null);
        playlist.setPlaylistId(row.playlistId);
        page.playlistTitle="Road trip";
        screen.videoActions.more(row);
        menu=org.robolectric.shadows.ShadowDialog.getLatestDialog();
        sheet=menu.getWindow().getDecorView();
        assertNotNull(find(sheet,"Remove from Road trip"));
        assertNotNull(find(sheet,PlaylistSave.WATCH_LATER));
        menu.dismiss();
        assertNull(PhonePlaylistEdit.removalId(page,Video.from(row.videoId),rows));
        playlist.setChannelId("VLWL");
        assertNull(PhonePlaylistEdit.removalId(page,row,rows));
        playlist.setChannelId(null);
        playlist.setPlaylistId(null);
        assertNull(PhonePlaylistEdit.removalId(page,row,rows));
        playlist.setPlaylistId("RDabcdefghijk");
        assertNull(PhonePlaylistEdit.removalId(page,row,rows));
        playlist.setPlaylistId("LL");
        playlist.setChannelId("VLLL");
        page.playlistTitle=null;
        screen.videoActions.more(row);
        menu=org.robolectric.shadows.ShadowDialog.getLatestDialog();
        assertNotNull(find(menu.getWindow().getDecorView(),"Remove from Liked videos"));
        assertNull(find(menu.getWindow().getDecorView(),"Remove like"));
        menu.dismiss();
        assertNull(PhonePlaylistEdit.removalId(pages.visit(0,""),row,rows));
    }

    @Test public void tappingRemoveEditsOnlyTheChosenLocalPlaylist() throws Exception {
        org.robolectric.android.controller.ActivityController<Activity> controller=Robolectric.buildActivity(Activity.class).setup();
        io.reactivex.Scheduler previous=ReflectionHelpers.getStaticField(RxHelper.class,"sCachedScheduler");
        io.reactivex.functions.Function<? super io.reactivex.Scheduler,? extends io.reactivex.Scheduler> previousIo=
                io.reactivex.plugins.RxJavaPlugins.getIoSchedulerHandler();
        io.reactivex.schedulers.TestScheduler worker=new io.reactivex.schedulers.TestScheduler();
        YouTubeMediaItem item=suggestion("abcdefghijk");
        ItemGroup.Item entry=ItemImpl.fromMediaItem(item);
        ItemGroup target=PlaylistGroupServiceImpl.newPlaylist("test-list-01","Study",entry);
        ItemGroup other=PlaylistGroupServiceImpl.newPlaylist("test-list-02","Study",entry);
        try{
            PlaylistGroupServiceImpl.addPlaylistGroup(target);
            PlaylistGroupServiceImpl.addPlaylistGroup(other);
            Activity browse=controller.get();
            Constructor<PhoneScreen> ctor=PhoneScreen.class.getDeclaredConstructor(Activity.class);
            ctor.setAccessible(true);
            PhoneScreen idle=ctor.newInstance(browse);
            browse.setContentView(idle);
            PhonePages pages=ReflectionHelpers.getField(idle,"pages");
            YouTubeMediaItem playlist=new YouTubeMediaItem();
            playlist.setPlaylistId(target.getId());
            playlist.setTitle(target.getTitle());
            pages.visit(6,"",playlist,null);
            ReflectionHelpers.setField(idle,"page",6);
            Video row=Video.from(item);
            java.util.List<Video> videos=ReflectionHelpers.getField(idle,"videos");
            java.util.Set<String> ids=ReflectionHelpers.getField(idle,"ids");
            videos.add(row);
            ids.add(row.videoId);
            ReflectionHelpers.setStaticField(RxHelper.class,"sCachedScheduler",worker);
            io.reactivex.plugins.RxJavaPlugins.setIoSchedulerHandler(original->worker);
            idle.videoActions.more(row);
            View sheet=org.robolectric.shadows.ShadowDialog.getLatestDialog().getWindow().getDecorView();
            find(sheet,"Remove from Study").performClick();
            assertTrue(target.contains(row.videoId));
            assertEquals(1,videos.size());
            worker.triggerActions();
            org.robolectric.shadows.ShadowLooper.shadowMainLooper().idle();
            assertFalse(target.contains(row.videoId));
            assertTrue(other.contains(row.videoId));
            assertTrue(videos.isEmpty());
        }finally{
            io.reactivex.plugins.RxJavaPlugins.setIoSchedulerHandler(previousIo);
            ReflectionHelpers.setStaticField(RxHelper.class,"sCachedScheduler",previous);
            PlaylistGroupServiceImpl.removePlaylistGroup(target.getId());
            PlaylistGroupServiceImpl.removePlaylistGroup(other.getId());
            controller.pause().stop().destroy();
        }
    }

    @Test public void confirmedPlaylistRemovalUpdatesOnlyItsListAndHandlesTheLastRow() throws Exception {
        PhonePages pages=ReflectionHelpers.getField(screen,"pages");
        Video row=Video.from("abcdefghijk");
        row.title="One";
        YouTubeMediaItem playlist=new YouTubeMediaItem();
        playlist.setPlaylistId("WL");
        PhonePages.Page watchLater=pages.visit(6,"",playlist,null);
        watchLater.items.add(row);
        YouTubeMediaItem second=new YouTubeMediaItem();
        second.setPlaylistId("PL0123456789abcdef0123456789abcdef");
        PhonePages.Page other=pages.visit(6,"",second,null);
        other.items.add(row);
        ReflectionHelpers.setField(screen,"page",6);
        java.util.List<Video> rows=ReflectionHelpers.getField(screen,"videos");
        java.util.Set<String> ids=ReflectionHelpers.getField(screen,"ids");
        rows.add(row);
        ids.add(row.videoId);
        screen.videoActions.playlistRowRemoved(watchLater,"WL",row);
        assertTrue(watchLater.items.isEmpty());
        assertSame(row,other.items.get(0));
        assertSame(row,rows.get(0));
        assertTrue(ids.contains(row.videoId));
        screen.videoActions.playlistRowRemoved(other,second.getPlaylistId(),row);
        assertTrue(other.items.isEmpty());
        assertTrue(rows.isEmpty());
        assertTrue(ids.isEmpty());
        assertNotNull(find(screen,"No videos in this playlist"));
    }

    @Test public void aResaveMovesOnlyTheSelectedVideoInTheOpenList() {
        Video first=Video.from("abcdefghij1"), next=Video.from("abcdefghij2"), last=Video.from("abcdefghij3");
        java.util.List<Video> rows=new java.util.ArrayList<>(java.util.Arrays.asList(first,next,last,Video.from(next.videoId)));
        PhonePlaylistEdit.moveToEnd(rows,next.videoId);
        PhonePlaylistEdit.moveToEnd(rows,next.videoId);
        assertEquals(3,rows.size());
        assertSame(first,rows.get(0));
        assertSame(last,rows.get(1));
        assertSame(next,rows.get(2));
    }

    @Test public void uploadAgeIsDirectEvenBeforeChannelMetadataAndSecondaryActionsHaveBack() throws Exception {
        Video video=Video.from("abcdefghijk");
        video.title="Example";
        screen.videoActions.more(video);
        View sheet=org.robolectric.shadows.ShadowDialog.getLatestDialog().getWindow().getDecorView();
        assertNotNull(find(sheet,"Filter by upload age"));
        assertNotNull(find(sheet,"Add to queue"));
        assertNotNull(find(sheet,"Save to playlist"));
        assertNull(find(sheet,"Report"));
        find(sheet,"More options  ›").performClick();
        View nested=org.robolectric.shadows.ShadowDialog.getLatestDialog().getWindow().getDecorView();
        assertNotNull(find(nested,"Report"));
        assertNull(find(nested,"Filter by upload age"));
        find(nested,"Back").performClick();
        android.app.Dialog restored=org.robolectric.shadows.ShadowDialog.getLatestDialog();
        assertNotNull(find(restored.getWindow().getDecorView(),"Filter by upload age"));
        find(restored.getWindow().getDecorView(),"More options  ›").performClick();
        org.robolectric.shadows.ShadowDialog.getLatestDialog().onBackPressed();
        restored=org.robolectric.shadows.ShadowDialog.getLatestDialog();
        assertNotNull(find(restored.getWindow().getDecorView(),"Filter by upload age"));
        restored.dismiss();
    }

    @Test public void downloadsAndLiveStreamsOnlyOfferApplicableActions() throws Exception {
        bind(true,false);
        assertNull(find(screen,"Download"));
        assertNotNull(find(screen,"Live chat"));
        find(screen,"More options").performClick();
        android.app.Dialog menu=org.robolectric.shadows.ShadowDialog.getLatestDialog();
        View sheet=menu.getWindow().getDecorView();
        assertNull(find(sheet,"Download"));
        assertNotNull(find(sheet,"Save to Watch later"));
        assertNotNull(find(sheet,"Save to playlist"));
        assertNotNull(find(sheet,"Report"));
        assertNotNull(find(sheet,"Filter by upload age"));
        menu.dismiss();
        bind(false,true);
        find(screen,"More options").performClick();
        menu=org.robolectric.shadows.ShadowDialog.getLatestDialog();
        assertNotNull(find(menu.getWindow().getDecorView(),"Downloaded"));
        menu.dismiss();
        assertNull(find(player,"Next"));
        assertNull(find(screen,"Comments"));
    }

    @Test public void autoplayHasNativeSwitchStateAndTogglesOncePerTap(){
        PhoneAutoplay button=new PhoneAutoplay(host);
        org.junit.Assert.assertEquals("android.widget.Switch",button.getAccessibilityClassName());
        button.performClick();
        org.junit.Assert.assertTrue(button.isChecked());
        button.performClick();
        org.junit.Assert.assertFalse(button.isChecked());
    }

    @Test public void reducedMotionKeepsDragActionsAndSettlesImmediately() throws Exception {
        AppPrefs prefs=AppPrefs.instance(host);
        String before=prefs.getProfileData(YourTubeAppearance.KEY);
        try{
            prefs.setProfileData(YourTubeAppearance.KEY,"{\"reduceMotion\":true}");
            View sheet=new View(host);
            sheet.setAlpha(.6f);
            sheet.setTranslationY(42);
            assertEquals(42,PhoneMotion.grab(sheet),0);
            assertEquals(1,sheet.getAlpha(),0);
            int[] calls={0,0};
            PhoneMotion.settle(sheet,0,200,()->calls[0]++);
            assertEquals(0,sheet.getTranslationY(),0);
            assertEquals(1,calls[0]);
            surface.layout(0,0,360,200);
            PhoneCollapse collapse=new PhoneCollapse(screen,surface,player,sheet,
                    new android.graphics.Rect(100,500,280,600),()->calls[1]++,()->calls[0]++);
            collapse.drag(180);
            assertEquals(1,surface.getScaleX(),0);
            collapse.finish(true);
            assertArrayEquals(new int[]{2,1},calls);
        }finally{prefs.setProfileData(YourTubeAppearance.KEY,before);}
    }

    @Test public void playerMenuReturnsToDetailsAndOffersTheRightDiscussion() throws Exception {
        Field field=PhoneScreen.class.getDeclaredField("scroll");
        field.setAccessible(true);
        android.widget.ScrollView scroll=(android.widget.ScrollView)field.get(screen);
        ViewGroup watch=(ViewGroup)scroll.getChildAt(0);
        watch.addView(new View(host),-1,1500);
        layout(360,740);
        scroll.scrollTo(0,700);
        assertTrue(scroll.getScrollY()>0);
        find(player,"Player settings").performClick();
        android.app.Dialog menu=org.robolectric.shadows.ShadowDialog.getLatestDialog();
        assertNotNull(find(menu.getWindow().getDecorView(),"Comments"));
        find(menu.getWindow().getDecorView(),"Back to video details").performClick();
        assertEquals(0,scroll.getScrollY());
        assertFalse(menu.isShowing());
        bind(true,false);
        find(player,"Player settings").performClick();
        menu=org.robolectric.shadows.ShadowDialog.getLatestDialog();
        assertNotNull(find(menu.getWindow().getDecorView(),"Live chat"));
        menu.dismiss();
        bind(false,true);
        find(player,"Player settings").performClick();
        menu=org.robolectric.shadows.ShadowDialog.getLatestDialog();
        assertNull(find(menu.getWindow().getDecorView(),"Comments"));
        assertNull(find(menu.getWindow().getDecorView(),"Live chat"));
        menu.dismiss();
    }

    @Test public void miniDoubleTapExpandsOnce(){
        java.util.concurrent.atomic.AtomicInteger expanded=new java.util.concurrent.atomic.AtomicInteger();
        PhoneMini mini=new PhoneMini(host,expanded::incrementAndGet);
        View panel=mini.getChildAt(0);
        panel.layout(0,0,220,120);
        for(int i=0;i<2;i++){
            long now=1000+120*i;
            panel.dispatchTouchEvent(android.view.MotionEvent.obtain(now,now,0,110,48,0));
            panel.dispatchTouchEvent(android.view.MotionEvent.obtain(now,now+40,1,110,48,0));
            assertEquals(i,expanded.get());
        }
    }

    @Test public void watchedActionHasDedicatedIcon(){
        assertEquals(com.liskovsoft.smartyoutubetv2.tv.R.drawable.yt_mark_watched,MenuIcons.resolve(host,"Mark as watched"));
    }

    @Test public void narrowWatchBylineKeepsMoreReachableWithLongCreator(){
        Video current=Video.from("abcdefghij1");
        current.title="Video";
        current.author="A creator with a very long channel name that must truncate";
        current.likeCount="3.3k";
        current.secondTitle="4.3k views · 55 minutes ago";
        android.widget.LinearLayout parent=new android.widget.LinearLayout(host);
        parent.setOrientation(android.widget.LinearLayout.VERTICAL);
        PhoneWatch.WatchInfo info=watchUi().new WatchInfo(parent,current,()->{});
        info.description(v->{});
        for(int width:new int[]{200,240,320,360}){
            measureUnboundedHeight(parent,width);
            parent.layout(0,0,width,parent.getMeasuredHeight());
            assertTrue(info.creator.getWidth()>0);
            assertTrue(info.stats.getWidth()>0);
            assertTrue(info.stats.getRight()<=info.more.getLeft());
            assertTrue(info.more.getWidth()>0 && info.more.getRight()<=width);
        }
    }

    @Test public void tabletKeepsMoreBesideStatsAndActionsAtEdges(){
        layout(800,1200);
        View details=screen.getChildAt(2);
        View more=find(details,"more");
        android.view.ViewGroup stats=(android.view.ViewGroup)more.getParent();
        assertEquals(stats.getChildAt(1).getRight(),more.getLeft());
        assertTrue(stats.getWidth()<400);
        View identity=find(details,"Open channel Channel");
        assertTrue(identity.getLeft()<32);
        View menu=find(details,"More options");
        assertTrue(((View)menu.getParent()).getWidth()-menu.getRight()<32);
    }

    @Test public void cardsUseHoursAfter59Minutes(){
        assertEquals("1:06:16",HomeLayoutPolicy.runtimeBadge("66:16",0));
        assertEquals("LIVE",HomeLayoutPolicy.runtimeBadge("LIVE",0));
    }

    @Test public void queueBarsRiseAndFallIndependently(){
        int directions=0;
        for(long time=0;time<3000;time+=16){
            int mask=0;
            for(int bar=0;bar<3;bar++){
                float value=PlayingBars.level(bar,time);
                assertTrue(value>0 && value<=1);
                if(value<PlayingBars.level(bar,time+16))mask|=1<<bar;
            }
            directions|=1<<mask;
        }
        assertEquals(255,directions);
    }
    private static void measureUnboundedHeight(View line,int width){
        line.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0,View.MeasureSpec.UNSPECIFIED));
    }

    @Test public void downloadsSearchSelectionAndMenusStayScoped() throws Exception {
        Field entries=PhoneScreen.class.getDeclaredField("downloads");
        entries.setAccessible(true);
        java.util.List<Video> list=(java.util.List<Video>)entries.get(screen);
        for(int i=0;i<2;i++){
            Video v=Video.from("abcdefghij"+i);
            v.title=i==0?"First video":"Second video";
            v.author=i==0?"Sample creator":"Another creator";
            v.playDownload=true;
            v.offlineSegments=new java.util.ArrayList<>();
            v.cardImageUrl="android.resource://android/"+android.R.drawable.ic_media_play;
            list.add(v);
        }
        Field page=PhoneScreen.class.getDeclaredField("page"), first=PhoneScreen.class.getDeclaredField("first");
        page.setAccessible(true);first.setAccessible(true);
        page.setInt(screen,PhoneTabs.DOWNLOADS);first.setBoolean(screen,false);
        screen.downloadPageUi.downloadsToolbar();
        screen.downloadPageUi.renderDownloads();
        layout(360,740);
        View original=find(screen,"Reorder First video");
        assertNotNull(original);
        ViewGroup firstLine=(ViewGroup)original.getParent();
        ViewGroup secondLine=(ViewGroup)find(screen,"Reorder Second video").getParent();
        View thumb=firstLine.getChildAt(1);
        for(int width:new int[]{800,260,800}){
            measureUnboundedHeight(firstLine,width);
            assertEquals(width==800?176:104,thumb.getMeasuredWidth());
            assertEquals(thumb.getMeasuredWidth()*9/16,thumb.getMeasuredHeight());
            assertTrue(firstLine.getChildAt(2).getMeasuredWidth()>=76);
            assertEquals(48,firstLine.getChildAt(3).getMeasuredWidth());
        }
        layout(360,740);
        assertEquals(thumb.getWidth()*9/16,thumb.getHeight());
        assertEquals(thumb.getTop(),firstLine.getChildAt(2).getTop());
        View handle=secondLine.getChildAt(0);
        dragDownload(handle,-2*secondLine.getHeight());
        assertEquals("Second video",list.get(0).title);
        layout(360,740);
        dragDownload(handle,secondLine.getHeight());
        assertEquals("First video",list.get(0).title);
        assertNull(find(screen,"Your downloads"));
        find(screen,"Options for First video").performClick();
        android.app.Dialog menu=org.robolectric.shadows.ShadowDialog.getLatestDialog();
        for(String action:new String[]{"Play next in queue","Add to queue","Save to Watch later","Save to playlist","Delete download"})
            assertNotNull(action,find(menu.getWindow().getDecorView(),action));
        menu.dismiss();
        find(screen,"Search downloads").performClick();
        Field search=PhoneScreen.class.getDeclaredField("searchInput");search.setAccessible(true);
        ((android.widget.EditText)search.get(screen)).setText("SAMPLE");
        assertNull(find(screen,"Second video"));
        assertSame(original,find(screen,"Reorder First video"));
        assertNotNull(find(screen,"First video"));
        find(screen,"Download options").performClick();
        find(org.robolectric.shadows.ShadowDialog.getLatestDialog().getWindow().getDecorView(),"Delete all downloads").performClick();
        android.app.Dialog confirm=org.robolectric.shadows.ShadowDialog.getLatestDialog();
        assertNotNull(find(confirm.getWindow().getDecorView(),"Delete all downloads (2) from this device?"));
        find(confirm.getWindow().getDecorView(),"Cancel").performClick();
        find(screen,"Download options").performClick();
        find(org.robolectric.shadows.ShadowDialog.getLatestDialog().getWindow().getDecorView(),"Select downloads").performClick();
        assertFalse(find(screen,"Delete selected downloads").isEnabled());
        find(screen,"Select First video").performClick();
        assertNotNull(find(screen,"1 selected"));
        find(screen,"Delete selected downloads").performClick();
        confirm=org.robolectric.shadows.ShadowDialog.getLatestDialog();
        assertNotNull(find(confirm.getWindow().getDecorView(),"Delete download from this device?\nFirst video"));
        confirm.dismiss();
    }
    private void dragDownload(View grip,int distance){
        for(int action:new int[]{0,2,1}){
            android.view.MotionEvent event=android.view.MotionEvent.obtain(0,100,action,16,
                    grip.getHeight()/2f+(action==0?0:distance),0);
            assertTrue(grip.dispatchTouchEvent(event));
            event.recycle();
        }
    }

    @Test public void chatCancelsThePendingFeedReconnect() throws Exception {
        screen.feedLoader.connectionProblem(true);
        PhoneOffline connection=org.robolectric.util.ReflectionHelpers.getField(screen,"connection");
        assertEquals(View.VISIBLE,connection.banner.getVisibility());
        PhoneScreen.chat(host,new com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.ChatReceiverImpl());
        assertTrue((Boolean)org.robolectric.util.ReflectionHelpers.getField(screen,"chatOpen"));
        assertEquals(View.GONE,connection.banner.getVisibility());
        assertFalse((Boolean)org.robolectric.util.ReflectionHelpers.getField(screen,"waitingForNetwork"));
    }

    @Test public void shuffleAfterClosingPlayerIncludesBothVisibleRows() throws Exception {
        Playlist list=Playlist.instance();
        list.clear();
        try {
            Activity browse=Robolectric.buildActivity(Activity.class).setup().get();
            Constructor<PhoneScreen> ctor=PhoneScreen.class.getDeclaredConstructor(Activity.class);
            ctor.setAccessible(true);
            PhoneScreen idle=ctor.newInstance(browse);
            Video a=Video.from("abcdefghij1"),b=Video.from("abcdefghij2");
            a.title="First"; b.title="Second";
            list.setCurrent(a);
            list.schedule(b,false);
            idle.queueUi.expandQueue(true);
            assertNull(find(idle,"Current video"));
            View shuffle=find(idle,"Shuffle upcoming videos");
            assertTrue(shuffle.isEnabled());
            shuffle.performClick();
            assertSame(b,list.getAll().get(0));
            assertSame(a,list.getAll().get(1));
            assertNull(list.getCurrent());
        } finally { list.clear(); }
    }

    @Test @SuppressWarnings("unchecked")
    public void castButtonsAndScrubberOnlyControlTheRenderedOccurrence() throws Exception {
        // A passive link lets the test inject a TV reply between render and click.
        Constructor<NearbyLink> ctor=NearbyLink.class.getDeclaredConstructor(android.content.Context.class);
        ctor.setAccessible(true);
        NearbyLink stub=ctor.newInstance(host);
        Field link=NearbyLink.class.getDeclaredField("link"),state=NearbyLink.class.getDeclaredField("state"),
                pending=NearbyLink.class.getDeclaredField("commands");
        link.setAccessible(true);
        state.setAccessible(true);
        pending.setAccessible(true);
        for(String name:new String[]{"online","casting","compatible"}){
            Field flag=NearbyLink.class.getDeclaredField(name);
            flag.setAccessible(true);
            flag.setBoolean(stub,true);
        }
        java.util.Queue<org.json.JSONObject> queue=(java.util.Queue<org.json.JSONObject>)pending.get(stub);
        Object old=link.get(null);
        try {
            link.set(null,stub);
            Video a=Video.from("abcdefghij1");
            a.title="A";
            org.json.JSONObject first=new org.json.JSONObject().put("current",new org.json.JSONObject().put("id",a.videoId))
                    .put("queuePosition",1).put("receiver","tv").put("revision",7).put("playing",true).put("duration",60000);
            state.set(stub,first);
            screen.transportUi.updateControls(true, a, first);
            // The TV paused after the bar rendered, just as the connected watch screen opened.
            ReflectionHelpers.setField(stub,"castSession",new Object());
            android.app.Dialog page=castPage();
            try{
                page.show();
                ReflectionHelpers.setField(page,"video",a);
                Method refresh=page.getClass().getDeclaredMethod("refresh",JSONObject.class);
                refresh.setAccessible(true);
                JSONObject paused=new JSONObject(first.toString()).put("playing",false);
                paused.put("timelineRev",1).put("timeline",new JSONObject()
                        .put("marks",new org.json.JSONArray("[[0.25,0.3,-65536]]"))
                        .put("chapters",new org.json.JSONArray("[[0,'Intro'],[30000,'Part two']]")));
                state.set(stub,paused);
                FeedOptions opts=ReflectionHelpers.getField(screen,"options");
                opts.markers=true;
                screen.transportUi.updateControls(true, a, paused);
                refresh.invoke(page,paused);
                View root=page.getWindow().getDecorView();
                View loading = find(root, "Loading on TV");
                assertEquals(View.GONE, loading.getVisibility());
                JSONObject stalled = new JSONObject(paused.toString()).put("playing", true)
                        .put("buffering", true).put("bufferPercent", 40);
                state.set(stub, stalled);
                refresh.invoke(page, stalled);
                assertEquals(View.VISIBLE, loading.getVisibility());
                assertNotNull(find(root, "Pause"));
                state.set(stub, paused);
                refresh.invoke(page, paused);
                assertNotNull(find(root, "Play"));
                View bar=find(screen,"Playback position"),full=find(root,"Playback position");
                assertSame(NearbyTimeline.from(paused).marks,ReflectionHelpers.getField(bar,"marks"));
                assertSame(NearbyTimeline.from(paused).marks,ReflectionHelpers.getField(full,"marks"));
                opts.markers=false;
                screen.transportUi.updateControls(true, a, paused);
                refresh.invoke(page,paused);
                assertTrue(((java.util.List<?>)ReflectionHelpers.getField(bar,"marks")).isEmpty());
                assertTrue(((java.util.List<?>)ReflectionHelpers.getField(full,"marks")).isEmpty());
                opts.markers=true;
                View chapters=find(root,"Chapters");
                assertEquals(View.VISIBLE,chapters.getVisibility());
                chapters.performClick();
                android.app.Dialog picker=org.robolectric.shadows.ShadowDialog.getLatestDialog();
                find(picker.getWindow().getDecorView(),"0:30  Part two").performClick();
                JSONObject chapter=queue.remove();
                assertEquals("seek",chapter.getString("action"));
                assertEquals(30000,chapter.getLong("value"));
                chapters.performClick();
                picker=org.robolectric.shadows.ShadowDialog.getLatestDialog();
                state.set(stub,new JSONObject(paused.toString()).put("queuePosition",2));
                find(picker.getWindow().getDecorView(),"0:00  Intro").performClick();
                assertTrue(queue.isEmpty());
                state.set(stub,paused);
                find(root,"Play").performClick();
                assertEquals("play",queue.remove().getString("action"));
                android.widget.SeekBar scrub=(android.widget.SeekBar)find(root,"Playback position");
                android.widget.SeekBar.OnSeekBarChangeListener change=ReflectionHelpers.getField(scrub,"mOnSeekBarChangeListener");
                change.onStartTrackingTouch(scrub);
                scrub.setProgress(4000);
                JSONObject changed=new JSONObject(first.toString()).put("queuePosition",2);
                state.set(stub,changed);
                refresh.invoke(page,changed);
                change.onStopTrackingTouch(scrub);
                assertTrue(queue.isEmpty());
                change.onStartTrackingTouch(scrub);
                JSONObject live=new JSONObject(changed.toString()).put("duration",0);
                state.set(stub,live);
                refresh.invoke(page,live);
                assertFalse(scrub.isEnabled());
                // Disabled widgets can lose ACTION_UP and never call onStopTrackingTouch.
                changed.put("position",30000);
                state.set(stub,changed);
                refresh.invoke(page,changed);
                assertTrue(scrub.isEnabled());
                assertEquals(5000,scrub.getProgress());
                assertTrue(queue.isEmpty());
                screen.transportUi.updateControls(true, a, changed);
                change.onProgressChanged(scrub,5500,true);
                JSONObject keyboard=queue.remove();
                assertEquals("seek",keyboard.getString("action"));
                assertEquals(33000,keyboard.getLong("value"));
            }finally{
                page.dismiss();
                state.set(stub,first);
                screen.transportUi.updateControls(true, a, first);
            }
            View next=find(screen,"Next"),pause=find(screen,"Pause");
            android.widget.SeekBar seek=(android.widget.SeekBar)find(screen,"Playback position");
            android.widget.SeekBar.OnSeekBarChangeListener listener=
                    org.robolectric.util.ReflectionHelpers.getField(seek,"mOnSeekBarChangeListener");
            seek.setProgress(5000);
            listener.onStartTrackingTouch(seek);
            org.json.JSONObject progress=new org.json.JSONObject(first.toString()).put("position",7000);
            state.set(stub,progress);
            screen.transportUi.updateControls(true, a, progress);
            assertSame(seek,find(screen,"Playback position"));
            listener.onStopTrackingTouch(seek);
            org.json.JSONObject jump=queue.remove();
            assertEquals("seek",jump.getString("action"));
            assertEquals(30000,jump.getLong("value"));
            pause.performClick();
            assertSame(pause,find(screen,"Play"));
            // A passive refresh while the first receipt is pending must not undo the tap.
            screen.transportUi.updateControls(true, a, progress);
            pause.performClick();
            assertSame(pause,find(screen,"Pause"));
            assertEquals("pause",queue.remove().getString("action"));
            assertEquals("play",queue.remove().getString("action"));
            assertTrue(queue.isEmpty());
            next.performClick();
            assertEquals("next",queue.remove().getString("action"));

            listener.onStartTrackingTouch(seek);
            org.json.JSONObject duplicate=new org.json.JSONObject(first.toString()).put("queuePosition",2).put("revision",8);
            state.set(stub,duplicate);
            next.performClick();
            pause.performClick();
            listener.onStopTrackingTouch(seek);
            listener.onProgressChanged(seek,5000,true);
            assertTrue(queue.isEmpty());

            // A drag begun on the stale UI must stay bound to the old occurrence even through repaint.
            listener.onStartTrackingTouch(seek);
            screen.transportUi.updateControls(true, a, duplicate);
            assertSame(next,find(screen,"Next"));
            assertSame(seek,find(screen,"Playback position"));
            listener.onStopTrackingTouch(seek);
            assertTrue(queue.isEmpty());
            next.performClick();
            assertEquals(2,queue.remove().getInt("at"));
            // A reply that pauses playback must never turn the still-visible Pause into Play.
            state.set(stub,new org.json.JSONObject(duplicate.toString()).put("playing",false));
            pause.performClick();
            assertEquals("pause",queue.remove().getString("action"));
            state.set(stub,new org.json.JSONObject(duplicate.toString()).put("current",new org.json.JSONObject().put("id","abcdefghij2")));
            pause.performClick();
            next.performClick();
            assertTrue(queue.isEmpty());
        } finally {link.set(null,old);}
    }

    @Test public void onlySettingsSpeedSelectionSwitchesToAGlobalDefault() throws Exception {
        PlayerData data=PlayerData.instance(host);
        data.setSpeedPerChannelEnabled(true);
        find(player,"Playback speed "+data.getSpeed()).performClick();
        android.app.Dialog choices=org.robolectric.shadows.ShadowDialog.getLatestDialog();
        assertTrue(find(choices.getWindow().getDecorView(),data.getSpeed()+"×").isSelected());
        find(choices.getWindow().getDecorView(),"1.25×").performClick();
        assertEquals(1.25f,data.getSpeed(),0f);
        assertTrue(data.isSpeedPerChannelEnabled());
        assertFalse(data.isAllSpeedEnabled());

        data.setSpeed("first",1.75f);
        screen.settingsUi.settings();
        android.app.Dialog pages=org.robolectric.shadows.ShadowDialog.getLatestDialog();
        try {
            pages.getWindow().getDecorView().findViewWithTag("Playback speed").performClick();
            choices=org.robolectric.shadows.ShadowDialog.getLatestDialog();
            assertTrue(data.isSpeedPerChannelEnabled());
            find(choices.getWindow().getDecorView(),"1.5×").performClick();
            assertTrue(data.isAllSpeedEnabled());
            assertFalse(data.isSpeedPerChannelEnabled());
            assertEquals(1.5f,data.getSpeed("first"),0f);
            data.beforeProfileChange();
            data.onProfileChanged();
            assertTrue(data.isAllSpeedEnabled());
            assertEquals(1.5f,data.getSpeed("second"),0f);
            data.setSpeedPerChannelEnabled(true);
            assertEquals(1.75f,data.getSpeed("first"),0f);
        } finally {
            choices.dismiss();
            pages.dismiss();
        }
    }

    @Test public void refocusPreservesOlderHistoryEvenAtTheEndOfTheList(){
        PhonePages pages=org.robolectric.util.ReflectionHelpers.getField(screen,"pages");
        PhonePages.Page history=pages.visit(3,"");
        org.robolectric.util.ReflectionHelpers.setField(screen,"page",3);
        MediaGroup cursor=(MediaGroup)Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class[]{MediaGroup.class},(p,m,a)->null);
        MediaGroup next=(MediaGroup)Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class[]{MediaGroup.class},(p,m,a)->null);
        history.historyLoaded(null,cursor);
        assertTrue(history.shouldRefreshHistory(false));
        java.util.List<Video> videos=org.robolectric.util.ReflectionHelpers.getField(screen,"videos");
        ViewGroup feed=org.robolectric.util.ReflectionHelpers.getField(screen,"feed");
        for(int i=0;i<2;i++){
            Video video=Video.from("abcdefghij"+i);
            video.cardImageUrl="android.resource://android/"+android.R.drawable.ic_media_play;
            videos.add(video);
        }
        io.reactivex.schedulers.TestScheduler worker=new io.reactivex.schedulers.TestScheduler();
        io.reactivex.functions.Function<? super io.reactivex.Scheduler,? extends io.reactivex.Scheduler> previous=
                io.reactivex.plugins.RxJavaPlugins.getIoSchedulerHandler();
        try{
            io.reactivex.plugins.RxJavaPlugins.setIoSchedulerHandler(s->worker);
            history.historyLoaded(cursor,next);
            screen.onWindowFocusChanged(true);
            assertNull(org.robolectric.util.ReflectionHelpers.getField(screen,"loading"));
            assertSame(next,history.historyCursor);
            View older=feed.getChildAt(1);
            assertEquals("abcdefghij1",older.getTag());
            history.historyLoaded(next,null);
            screen.onWindowFocusChanged(true);
            assertNull(org.robolectric.util.ReflectionHelpers.getField(screen,"loading"));
            assertSame(older,feed.getChildAt(1));
            assertEquals(2,feed.getChildCount());
            pages.visit(0,"");
            assertFalse(pages.visit(3,"").shouldRefreshHistory(false));
            assertTrue(history.shouldRefreshHistory(true));
            history.historyLoaded(null,cursor);
            assertTrue(history.shouldRefreshHistory(false));
        }finally{
            io.reactivex.plugins.RxJavaPlugins.setIoSchedulerHandler(previous);
        }
    }

    @Test public void olderHistoryCancelsThePendingFirstPageRefresh() throws Exception {
        PhonePages pages=org.robolectric.util.ReflectionHelpers.getField(screen,"pages");
        PhonePages.Page destination=pages.visit(3,"");
        destination.searched=true;
        destination.historyCursor=(com.liskovsoft.mediaserviceinterfaces.data.MediaGroup)
                Proxy.newProxyInstance(getClass().getClassLoader(),
                        new Class[]{com.liskovsoft.mediaserviceinterfaces.data.MediaGroup.class},(p,m,a)->null);
        Field loading=PhoneScreen.class.getDeclaredField("loading");
        loading.setAccessible(true);
        io.reactivex.schedulers.TestScheduler worker=new io.reactivex.schedulers.TestScheduler();
        io.reactivex.plugins.RxJavaPlugins.setIoSchedulerHandler(s->worker);
        try {
            screen.historyUi.refreshRecentHistory(destination);
            io.reactivex.disposables.Disposable first=(io.reactivex.disposables.Disposable)loading.get(screen);
            assertFalse(first.isDisposed());
            screen.historyUi.loadHistory(destination);
            assertTrue(first.isDisposed());
            assertFalse(((io.reactivex.disposables.Disposable)loading.get(screen)).isDisposed());
        } finally {
            io.reactivex.disposables.Disposable current=(io.reactivex.disposables.Disposable)loading.get(screen);
            if(current!=null)current.dispose();
            io.reactivex.plugins.RxJavaPlugins.reset();
        }
    }

    @Test public void collapseWithTrailingNoticeSurvivesWindowHide() {
        AppPrefs prefs = AppPrefs.instance(host);
        String saved = prefs.getProfileData(YourTubeAppearance.KEY);
        float scale = android.animation.ValueAnimator.getDurationScale();
        try {
            prefs.setProfileData(YourTubeAppearance.KEY, "{\"reduceMotion\":false}");
            org.robolectric.shadows.ShadowValueAnimator.setDurationScale(1f);
            surface.layout(0, 0, 360, 200);
            android.view.ViewGroup parent = (android.view.ViewGroup) surface.getParent();
            int[] calls = {0, 0, 0};
            View notice = new View(host) {
                @Override protected void onWindowVisibilityChanged(int visibility) {
                    if (visibility == GONE) calls[2]++;
                }
            };
            parent.addView(notice);
            int original = parent.getChildCount();
            parent.dispatchWindowVisibilityChanged(View.GONE);
            assertEquals(1, calls[2]);
            parent.dispatchWindowVisibilityChanged(View.VISIBLE);
            PhoneCollapse collapse = new PhoneCollapse(screen, surface, player, new View(host),
                    new android.graphics.Rect(100, 500, 280, 600), () -> calls[0]++, () -> {
                        calls[1]++;
                        ReflectionHelpers.setField(screen.playerWindow, "transition", null);
                    });
            ReflectionHelpers.setField(screen.playerWindow, "transition", collapse);
            collapse.drag(160);
            collapse.finish(true);
            org.robolectric.shadows.ShadowLooper main = org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper());
            main.idleFor(400, java.util.concurrent.TimeUnit.MILLISECONDS);
            assertEquals(original + 1, parent.getChildCount());
            parent.dispatchWindowVisibilityChanged(View.GONE);
            assertArrayEquals(new int[]{1, 1, 2}, calls);
            PhoneCollapse next = new PhoneCollapse(screen, surface, player, new View(host),
                    new android.graphics.Rect(100, 500, 280, 600), () -> fail(), () -> {});
            next.drag(80);
            collapse.reset();
            assertArrayEquals(new int[]{1, 1, 2}, calls);
            main.idleFor(700, java.util.concurrent.TimeUnit.MILLISECONDS);
            assertEquals(80f, surface.getTranslationY(), .01f);
            assertEquals(original + 1, parent.getChildCount());
            next.reset();
            main.idle();
            assertEquals(original, parent.getChildCount());
            assertArrayEquals(new int[]{1, 1, 2}, calls);
        } finally {
            prefs.setProfileData(YourTubeAppearance.KEY, saved);
            org.robolectric.shadows.ShadowValueAnimator.setDurationScale(scale);
        }
    }

    @Test public void regrabbingPlayerContinuesFromVisiblePositionAndMinimizesOnce() {
        AppPrefs prefs = AppPrefs.instance(host);
        String saved = prefs.getProfileData(YourTubeAppearance.KEY);
        float scale = android.animation.ValueAnimator.getDurationScale();
        try {
            prefs.setProfileData(YourTubeAppearance.KEY, "{\"reduceMotion\":false}");
            org.robolectric.shadows.ShadowValueAnimator.setDurationScale(1f);
            surface.layout(0, 0, 360, 200);
            int[] calls = {0, 0};
            PhoneCollapse collapse = new PhoneCollapse(screen, surface, player, new View(host),
                    new android.graphics.Rect(100, 500, 280, 600), () -> calls[0]++, () -> calls[1]++);
            collapse.drag(50);
            collapse.finish(false);
            float visible = surface.getTranslationY();
            assertTrue(visible > 0);
            collapse.drag(20);
            assertEquals(visible + 20, surface.getTranslationY(), .01f);
            // The second swipe's total distance is measured from the new touch.
            collapse.drag(130);
            assertEquals(visible + 130, surface.getTranslationY(), .01f);
            assertArrayEquals(new int[]{0, 0}, calls);
            collapse.finish(true);
            collapse.drag(-500);
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(
                    400, java.util.concurrent.TimeUnit.MILLISECONDS);
            assertEquals(1, calls[0]);
            collapse.reset();
            assertArrayEquals(new int[]{1, 1}, calls);
        } finally {
            prefs.setProfileData(YourTubeAppearance.KEY, saved);
            org.robolectric.shadows.ShadowValueAnimator.setDurationScale(scale);
        }
    }

    @Test public void backWhilePlayerSpringsBackStillMinimizesOnce() {
        AppPrefs prefs = AppPrefs.instance(host);
        String saved = prefs.getProfileData(YourTubeAppearance.KEY);
        float scale = android.animation.ValueAnimator.getDurationScale();
        try {
            prefs.setProfileData(YourTubeAppearance.KEY, "{\"reduceMotion\":false}");
            org.robolectric.shadows.ShadowValueAnimator.setDurationScale(1f);
            surface.layout(0, 0, 360, 200);
            int[] calls = {0, 0};
            PhoneCollapse collapse = new PhoneCollapse(screen, surface, player, new View(host),
                    new android.graphics.Rect(100, 500, 280, 600), () -> calls[0]++, () -> calls[1]++);
            collapse.drag(50);
            collapse.finish(false);
            collapse.finish(true);
            collapse.finish(true);
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(
                    400, java.util.concurrent.TimeUnit.MILLISECONDS);
            assertEquals(1, calls[0]);
            collapse.reset();
            assertEquals(1, calls[1]);
        } finally {
            prefs.setProfileData(YourTubeAppearance.KEY, saved);
            org.robolectric.shadows.ShadowValueAnimator.setDurationScale(scale);
        }
    }

    @Test public void resumingTvControlsPausesLocalFallbackEvenWhenTvIsIdle() throws Exception {
        boolean[] ready={true};
        PlaybackView view=attachPlayer((proxy,method,args)->{
            if("getPlayWhenReady".equals(method.getName()))return ready[0];
            if("setPlayWhenReady".equals(method.getName()))ready[0]=(Boolean)args[0];
            if(method.getReturnType()==boolean.class)return false;
            if(method.getReturnType()==long.class)return 0L;
            if(method.getReturnType()==int.class)return 0;
            return null;
        });
        try {
            assertTrue(view.getPlayWhenReady());
            android.widget.ScrollView scroll=ReflectionHelpers.getField(screen,"scroll");
            ReflectionHelpers.setField(scroll,"mScrollY",640);
            screen.transportUi.controls(true,null);
            assertEquals(0,scroll.getScrollY());
            View nav=ReflectionHelpers.getField(screen,"nav");
            assertEquals(View.VISIBLE,nav.getVisibility());
            assertFalse(view.getPlayWhenReady());
        } finally {PlaybackPresenter.instance(host).setView(null);}
    }

    @Test public void clearUpcomingCannotExpandToHistoryIfPlayerStopsDuringConfirmation() throws Exception {
        Playlist list=Playlist.instance();
        list.clear();
        try{
            Video a=Video.from("abcdefghij1"),b=Video.from("abcdefghij2"),c=Video.from("abcdefghij3");
            list.setCurrent(a);
            list.setCurrent(b);
            list.schedule(c,false);
            long revision=list.orderRevision();
            screen.queueUi.expandQueue(true);
            find(screen,"Queue options").performClick();
            find(org.robolectric.shadows.ShadowDialog.getLatestDialog().getWindow().getDecorView(),"Clear upcoming videos").performClick();
            android.app.Dialog confirm=org.robolectric.shadows.ShadowDialog.getLatestDialog();
            // Model loss of local playback while the browse dialog remains open.
            org.robolectric.util.ReflectionHelpers.setField(screen,"playback",null);
            find(confirm.getWindow().getDecorView(),"Clear").performClick();
            assertEquals(revision,list.orderRevision());
            assertSame(a,list.getPrevious());
            assertSame(b,list.getCurrent());
            assertSame(c,list.getNext());
        } finally { list.clear(); }
    }

    @Test public void settingsClearUpcomingRejectsAChangedQueue() throws Exception {
        Playlist list=Playlist.instance();
        list.clear();
        try{
            Video a=Video.from("abcdefghij1"),b=Video.from("abcdefghij2"),c=Video.from("abcdefghij3");
            list.setCurrent(a);
            list.schedule(b,false);
            queueActions(screen).queueSettings();
            find(org.robolectric.shadows.ShadowDialog.getLatestDialog().getWindow().getDecorView(),"Clear upcoming videos on phone").performClick();
            android.app.Dialog confirm=org.robolectric.shadows.ShadowDialog.getLatestDialog();
            list.schedule(c,true);
            long revision=list.orderRevision();
            find(confirm.getWindow().getDecorView(),"Clear playlist").performClick();
            assertEquals(revision,list.orderRevision());
            assertSame(a,list.getCurrent());
            assertSame(c,list.getNext());
            assertEquals(3,list.queueSize());
        } finally { list.clear(); }
    }

    @Test public void playNextAfterClosingPlayerUsesTheFirstVisiblePosition() throws Exception {
        Playlist list=Playlist.instance();
        list.clear();
        try{
            Activity browse=Robolectric.buildActivity(Activity.class).setup().get();
            Constructor<PhoneScreen> ctor=PhoneScreen.class.getDeclaredConstructor(Activity.class);
            ctor.setAccessible(true);
            PhoneScreen idle=ctor.newInstance(browse);
            Video a=Video.from("abcdefghij1"),b=Video.from("abcdefghij2"),c=Video.from("abcdefghij3");
            list.setCurrent(a);
            list.schedule(b,false);
            queueActions(idle).schedule(c,true);
            assertNull(list.getCurrent());
            assertEquals(java.util.Arrays.asList(c,a,b),list.getAll());
        } finally { list.clear(); }
    }

    @Test public void savedQueueUsesVisibleIdleRowsAndRejectsInterveningChanges() throws Exception {
        Playlist list=Playlist.instance();
        list.clear();
        try {
            Activity browse=Robolectric.buildActivity(Activity.class).setup().get();
            Constructor<PhoneScreen> ctor=PhoneScreen.class.getDeclaredConstructor(Activity.class);
            ctor.setAccessible(true);
            PhoneScreen idle=ctor.newInstance(browse);
            Video a=Video.from("abcdefghij1"),b=Video.from("abcdefghij2"),c=Video.from("abcdefghij3");
            list.setCurrent(a);
            list.schedule(b,false);
            queueActions(idle).savedQueue(4);
            View save=org.robolectric.shadows.ShadowDialog.getLatestDialog().getWindow().getDecorView();
            assertNotNull(find(save,"Save 2 videos on this phone?"));
            find(save,"Replace saved playlist").performClick();
            list.clear();
            list.setCurrent(c);
            queueActions(idle).savedQueue(5);
            View stale=org.robolectric.shadows.ShadowDialog.getLatestDialog().getWindow().getDecorView();
            list.schedule(a,false);
            long revision=list.orderRevision();
            find(stale,"Restore 2 videos").performClick();
            assertEquals(revision,list.orderRevision());
            assertSame(c,list.getCurrent());
            assertSame(a,list.getNext());
            queueActions(idle).savedQueue(5);
            View restore=org.robolectric.shadows.ShadowDialog.getLatestDialog().getWindow().getDecorView();
            find(restore,"Restore 2 videos").performClick();
            assertNull(list.getCurrent());
            assertEquals(2,list.queueSize());
            assertEquals(a.videoId,list.getAll().get(0).videoId);
            assertEquals(b.videoId,list.getAll().get(1).videoId);
        } finally { list.clear(); }
    }

    @Test public void resumingCastCancelsPendingLocalPlayBeforeTheEngineStarts() throws Exception {
        PlaybackPresenter presenter=PlaybackPresenter.instance(host);
        VideoStateController state=presenter.getController(VideoStateController.class);
        Video video=Video.from("abcdefghij1");
        video.incognito=true;
        Field current=PlaybackPresenter.class.getDeclaredField("mVideo");
        current.setAccessible(true);
        Object old=current.get(presenter);
        current.set(presenter,new java.lang.ref.WeakReference<>(video));
        try {
            state.onNewVideo(video);
            presenter.onPlayClicked();
            assertEquals(Boolean.TRUE, org.robolectric.util.ReflectionHelpers.getField(state,"pendingPlay"));
            screen.transportUi.controls(true,null);
            assertEquals(Boolean.FALSE, org.robolectric.util.ReflectionHelpers.getField(state,"pendingPlay"));
        } finally {
            state.onFinish();
            current.set(presenter,old);
        }
    }
}
