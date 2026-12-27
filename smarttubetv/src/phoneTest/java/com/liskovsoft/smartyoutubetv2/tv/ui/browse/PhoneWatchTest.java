package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import com.liskovsoft.mediaserviceinterfaces.data.MediaGroup;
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
    private PhonePlayerOverlay player;
    private Method controls;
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
        controls=PhoneScreen.class.getDeclaredMethod("controls",boolean.class,Video.class);
        controls.setAccessible(true);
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
        }finally{
            PhoneNotice.queueWindow(null);
            page.dismiss();
        }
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
        assertEquals(pill.getCompoundPaddingStart(),pill.getCompoundPaddingEnd());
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
        Method select=PhoneScreen.class.getDeclaredMethod("selectPage",int.class);
        select.setAccessible(true);
        select.invoke(screen,3);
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
        Method show=PhoneScreen.class.getDeclaredMethod("show",int.class,String.class);
        show.setAccessible(true);
        show.invoke(screen,3,"");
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
        Method render=PhoneScreen.class.getDeclaredMethod("renderHistory");
        render.setAccessible(true);
        View first=null;
        for(int i=0;i<3;i++) {
            Video v=Video.from("abcdefghij"+i);
            v.title="Sample";
            v.cardImageUrl="android.resource://android/"+android.R.drawable.ic_media_play;
            videos.add(v);
            render.invoke(screen);
            assertEquals(i+1,list.getChildCount());
            if(i==0)first=list.getChildAt(0);
            else assertSame(first,list.getChildAt(0));
        }
    }

    private PlaybackView attachPlayer(InvocationHandler handler){
        PlaybackView view=(PlaybackView)Proxy.newProxyInstance(PlaybackView.class.getClassLoader(),
                new Class[]{PlaybackView.class},handler);
        PlaybackPresenter.instance(host).setView(view);
        return view;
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

    private void bind(boolean live, boolean offline) throws Exception {
        Video video=Video.from("abcdefghijk");
        video.title="Test title";
        video.author="Channel";
        video.isLive=live;
        video.playDownload=offline;
        controls.invoke(screen,false,video);
        layout(360,740);
    }

    private void layout(int w,int h){
        screen.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));
        screen.layout(0,0,w,h);
    }

    private android.app.Dialog castPage() throws Exception {
        Class<?> type=Class.forName(PhoneScreen.class.getName()+"$CastPage");
        Constructor<?> ctor=type.getDeclaredConstructor(PhoneScreen.class);
        ctor.setAccessible(true);
        return (android.app.Dialog)ctor.newInstance(screen);
    }

    public static class CountingPlayer extends PlaybackActivity {
        int minimized,handoffs;
        @Override public boolean returnToBrowserForCast(){handoffs++;return true;}
        @Override public void minimizeFromPhone(){minimized++;}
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

    private void attachSeekPlayer(long[] position){
        attachPlayer((proxy,method,args)->{
            if(method.getName().equals("getPositionMs"))return position[0];
            if(method.getName().equals("getDurationMs"))return 120000L;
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
            seekTouch(player,down,MotionEvent.ACTION_UP,30);
            assertEquals(20000,position[0]);
            advance(400);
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
            Runnable tick=ReflectionHelpers.getField(screen,"tick");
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
            Constructor<?> transport=Class.forName(PhoneScreen.class.getName()+"$CastTransport").getDeclaredConstructor(PhoneScreen.class);
            transport.setAccessible(true);
            ReflectionHelpers.setField(screen,"castTransport",transport.newInstance(screen));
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

    @Test public void castPageShowsDescriptionAndDisabledCommentsAndReturnsOnBack() throws Exception {
        android.app.Dialog page=castPage();
        page.show();
        try{
            Class<?> type=page.getClass();
            Class<?> metadata=com.liskovsoft.mediaserviceinterfaces.data.MediaItemMetadata.class;
            Object data=Proxy.newProxyInstance(metadata.getClassLoader(),new Class[]{metadata},
                    (proxy,method,args)->"getDescription".equals(method.getName())?"Video summary":null);
            java.lang.reflect.Method details=type.getDeclaredMethod("details",metadata);
            details.setAccessible(true);
            details.invoke(page,data);
            View root=page.getWindow().getDecorView();
            TextView description=(TextView)find(root,"Video summary");
            assertEquals(3,description.getMaxLines());
            find(root,"Description  ·  Show more").performClick();
            assertEquals(Integer.MAX_VALUE,description.getMaxLines());
            find(root,"Description  ·  Show less").performClick();
            assertEquals(3,description.getMaxLines());
            assertNotNull(find(root,"Comments unavailable for this video"));
            assertNull(find(root,"Back"));
            find(root,"Collapse player").performClick();
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(300,java.util.concurrent.TimeUnit.MILLISECONDS);
            assertFalse(page.isShowing());
        }finally{page.dismiss();}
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
            Method details=page.getClass().getDeclaredMethod("details",metadata);
            details.setAccessible(true);
            details.invoke(page,data);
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
        Method apply=PhoneScreen.class.getDeclaredMethod("applyTabs",PhoneTabs.class);
        apply.setAccessible(true);
        apply.invoke(screen,new PhoneTabs(tabs.save()));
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
        java.lang.reflect.Method style=PhoneScreen.class.getDeclaredMethod("followStyle",TextView.class,boolean.class);
        style.setAccessible(true);
        style.invoke(screen,button,true);
        assertEquals(18,button.getCompoundDrawablesRelative()[2].getBounds().width());
        assertTrue(button.getPaddingEnd()>=12);
        style.invoke(screen,button,false);
        assertNull(button.getCompoundDrawablesRelative()[2]);
        assertTrue(button.getPaddingStart()>=12);
    }
    @Test public void creatorAndSubscriptionShareOneRowAboveScrollableActions(){
        View details=screen.getChildAt(2);
        assertNull(find(details,"Settings"));
        View identity=find(details,"Open channel Channel");
        assertTrue(identity.isClickable());
        assertTrue(identity.getClipToOutline());
        assertEquals(36,identity.getWidth());
        View creator=find(details,"Channel");
        assertSame(identity.getParent(),creator.getParent());
        assertSame(creator.getParent(),find(details,"Subscribe").getParent());
        assertTrue(((View)find(details,"more...").getParent().getParent()).getTop()<((View)identity.getParent()).getTop());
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
        assertTrue(creator.getRight()<=find(details,"Subscribe").getLeft());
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
            Method expand=PhoneScreen.class.getDeclaredMethod("expandQueue",boolean.class);
            expand.setAccessible(true);
            expand.invoke(screen,true);
            layout(360,740);
            Field field=PhoneScreen.class.getDeclaredField("queueRows");
            field.setAccessible(true);
            ViewGroup rows=(ViewGroup)field.get(screen);
            assertEquals(6,rows.getChildCount());
            assertNotNull(find(screen,"4/6"));
            for(int i=0;i<6;i++){
                ViewGroup row=(ViewGroup)rows.getChildAt(i);
                assertEquals(rows.getChildAt(0).getHeight(),row.getHeight());
                assertEquals(120,row.getHeight());
                assertEquals(48,find(row,"Like Video "+i).getHeight());
                assertEquals(48,find(row,"Dislike Video "+i).getWidth());
                assertEquals(row.getChildAt(1).getWidth()*9/16,row.getChildAt(1).getHeight());
                // The thumbnail stays 16:9 and is centered beside the larger touch targets.
                assertEquals(row.getHeight()/2,row.getChildAt(1).getTop()+row.getChildAt(1).getHeight()/2,1);
                assertTrue(row.getChildAt(2).getHeight()>=row.getChildAt(1).getHeight());
                assertEquals(32,row.getChildAt(0).getWidth());
                assertTrue(row.getChildAt(0).getPaddingStart()>row.getChildAt(0).getPaddingEnd());
                assertTrue(row.getChildAt(1).getWidth()>=96);
                assertNotNull(find(row,"Like Video "+i));
                assertNotNull(find(row,"Dislike Video "+i));
                assertNotNull(find(row,"Reorder Video "+i));
                assertTrue(row.getChildAt(1).getLeft()>row.getChildAt(0).getLeft());
            }
            layout(320,240);
            checkNextAboveSpeed();
            layout(320,390);
            checkNextAboveSpeed();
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
            }
            layout(360,740);
            assertNotNull(find(screen,"Current video"));
            assertNotNull(find(screen,"Repeat queue"));
            assertNotNull(find(screen,"Shuffle upcoming videos"));
            find(screen,"Queue options").performClick();
            android.app.Dialog menu=org.robolectric.shadows.ShadowDialog.getLatestDialog();
            assertNotNull(find(menu.getWindow().getDecorView(),"Save to playlist"));
            assertNull(find(menu.getWindow().getDecorView(),"Sharing unavailable"));
            assertNull(find(menu.getWindow().getDecorView(),"Download unavailable for queues"));
            assertNotNull(find(menu.getWindow().getDecorView(),"Clear queue"));
            menu.dismiss();
            find(screen,"Options for current video").performClick();
            View sheet=org.robolectric.shadows.ShadowDialog.getLatestDialog().getWindow().getDecorView();
            assertNotNull(find(sheet,"Add to Watch later"));
            find(sheet,"Move to top").performClick();
            assertSame(playing,list.getCurrent());
            assertEquals(1,list.currentPosition());
            assertEquals("abcdefghij0",list.getNext().videoId);
        }finally{list.clear();}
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
        assertNotNull(find(screen,"Last video: Test title"));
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
        Method tabs=PhoneScreen.class.getDeclaredMethod("tabs");
        tabs.setAccessible(true);
        tabs.invoke(screen);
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

    @Test public void uploadAgeIsDirectEvenBeforeChannelMetadataAndSecondaryActionsHaveBack() throws Exception {
        Video video=Video.from("abcdefghijk");
        video.title="Example";
        Method more=PhoneScreen.class.getDeclaredMethod("more",Video.class);
        more.setAccessible(true);
        more.invoke(screen,video);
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
        assertNotNull(find(sheet,"Add to Watch later"));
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

    @Test public void tabletKeepsMoreBesideStatsAndActionsAtEdges(){
        layout(800,1200);
        View details=screen.getChildAt(2);
        View more=find(details,"more...");
        android.view.ViewGroup stats=(android.view.ViewGroup)more.getParent();
        assertEquals(stats.getChildAt(0).getRight(),more.getLeft());
        assertTrue(stats.getWidth()<400);
        View identity=find(details,"Open channel Channel");
        assertTrue(identity.getLeft()<32);
        View menu=find(details,"More options");
        assertTrue(((View)menu.getParent()).getWidth()-menu.getRight()<32);
    }

    @Test public void playbackAndCardsUseHoursAfter59Minutes(){
        assertEquals("0:07",PhoneScreen.clock(7000));
        assertEquals("59:59",PhoneScreen.clock(3599999));
        assertEquals("1:00:00",PhoneScreen.clock(3600000));
        assertEquals("1:06:16",PhoneScreen.clock(3976000));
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
        for(String name:new String[]{"downloadsToolbar","renderDownloads"}){
            Method render=PhoneScreen.class.getDeclaredMethod(name);render.setAccessible(true);render.invoke(screen);
        }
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
        Method problem=PhoneScreen.class.getDeclaredMethod("connectionProblem",boolean.class);
        problem.setAccessible(true);
        problem.invoke(screen,true);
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
            Method expand=PhoneScreen.class.getDeclaredMethod("expandQueue",boolean.class);
            expand.setAccessible(true);
            expand.invoke(idle,true);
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
            Method render=PhoneScreen.class.getDeclaredMethod("updateControls",String.class,boolean.class,Video.class,org.json.JSONObject.class);
            render.setAccessible(true);
            render.invoke(screen,"A",true,a,first);
            // The TV paused after the bar rendered, just as the connected watch screen opened.
            ReflectionHelpers.setField(stub,"castSession",new Object());
            android.app.Dialog page=castPage();
            try{
                page.show();
                ReflectionHelpers.setField(page,"video",a);
                Method refresh=page.getClass().getDeclaredMethod("refresh",JSONObject.class);
                refresh.setAccessible(true);
                JSONObject paused=new JSONObject(first.toString()).put("playing",false);
                state.set(stub,paused);
                refresh.invoke(page,paused);
                View root=page.getWindow().getDecorView();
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
                render.invoke(screen,"A",true,a,changed);
                change.onProgressChanged(scrub,5500,true);
                JSONObject keyboard=queue.remove();
                assertEquals("seek",keyboard.getString("action"));
                assertEquals(33000,keyboard.getLong("value"));
            }finally{
                page.dismiss();
                state.set(stub,first);
                render.invoke(screen,"A",true,a,first);
            }
            View next=find(screen,"Next"),pause=find(screen,"Pause");
            android.widget.SeekBar seek=(android.widget.SeekBar)find(screen,"Playback position");
            android.widget.SeekBar.OnSeekBarChangeListener listener=
                    org.robolectric.util.ReflectionHelpers.getField(seek,"mOnSeekBarChangeListener");
            seek.setProgress(5000);
            listener.onStartTrackingTouch(seek);
            org.json.JSONObject progress=new org.json.JSONObject(first.toString()).put("position",7000);
            state.set(stub,progress);
            render.invoke(screen,"A",true,a,progress);
            assertSame(seek,find(screen,"Playback position"));
            listener.onStopTrackingTouch(seek);
            org.json.JSONObject jump=queue.remove();
            assertEquals("seek",jump.getString("action"));
            assertEquals(30000,jump.getLong("value"));
            pause.performClick();
            assertSame(pause,find(screen,"Play"));
            // A passive refresh while the first receipt is pending must not undo the tap.
            render.invoke(screen,"A",true,a,progress);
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
            render.invoke(screen,"A",true,a,duplicate);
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
        Method settings=PhoneScreen.class.getDeclaredMethod("settings");
        settings.setAccessible(true);
        settings.invoke(screen);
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
        Method refresh=PhoneScreen.class.getDeclaredMethod("refreshRecentHistory",PhonePages.Page.class);
        Method append=PhoneScreen.class.getDeclaredMethod("loadHistory",PhonePages.Page.class);
        refresh.setAccessible(true);
        append.setAccessible(true);
        Field loading=PhoneScreen.class.getDeclaredField("loading");
        loading.setAccessible(true);
        io.reactivex.schedulers.TestScheduler worker=new io.reactivex.schedulers.TestScheduler();
        io.reactivex.plugins.RxJavaPlugins.setIoSchedulerHandler(s->worker);
        try {
            refresh.invoke(screen,destination);
            io.reactivex.disposables.Disposable first=(io.reactivex.disposables.Disposable)loading.get(screen);
            assertFalse(first.isDisposed());
            append.invoke(screen,destination);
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
                        ReflectionHelpers.setField(screen, "transition", null);
                    });
            ReflectionHelpers.setField(screen, "transition", collapse);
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
            controls.invoke(screen,true,null);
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
            Method expand=PhoneScreen.class.getDeclaredMethod("expandQueue",boolean.class);
            expand.setAccessible(true);
            expand.invoke(screen,true);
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
            Method settings=PhoneScreen.class.getDeclaredMethod("queueSettings");
            settings.setAccessible(true);
            settings.invoke(screen);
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
            Method schedule=PhoneScreen.class.getDeclaredMethod("schedule",Video.class,boolean.class);
            schedule.setAccessible(true);
            schedule.invoke(idle,c,true);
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
            Method saved=PhoneScreen.class.getDeclaredMethod("savedQueue",int.class);
            saved.setAccessible(true);
            Video a=Video.from("abcdefghij1"),b=Video.from("abcdefghij2"),c=Video.from("abcdefghij3");
            list.setCurrent(a);
            list.schedule(b,false);
            saved.invoke(idle,4);
            View save=org.robolectric.shadows.ShadowDialog.getLatestDialog().getWindow().getDecorView();
            assertNotNull(find(save,"Save 2 videos on this phone?"));
            find(save,"Replace saved playlist").performClick();
            list.clear();
            list.setCurrent(c);
            saved.invoke(idle,5);
            View stale=org.robolectric.shadows.ShadowDialog.getLatestDialog().getWindow().getDecorView();
            list.schedule(a,false);
            long revision=list.orderRevision();
            find(stale,"Restore 2 videos").performClick();
            assertEquals(revision,list.orderRevision());
            assertSame(c,list.getCurrent());
            assertSame(a,list.getNext());
            saved.invoke(idle,5);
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
            controls.invoke(screen,true,null);
            assertEquals(Boolean.FALSE, org.robolectric.util.ReflectionHelpers.getField(state,"pendingPlay"));
        } finally {
            state.onFinish();
            current.set(presenter,old);
        }
    }
}
