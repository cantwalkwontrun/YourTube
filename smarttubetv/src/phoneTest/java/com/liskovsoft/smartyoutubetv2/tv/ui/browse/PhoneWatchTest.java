package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import com.liskovsoft.mediaserviceinterfaces.data.MediaGroup;
import com.liskovsoft.smartyoutubetv2.common.R.string;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.OptionCategory;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.UiOptionItem;
import android.app.Activity;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Playlist;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.controllers.*;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.manager.PlayerConstants;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.PlaybackPresenter;
import com.liskovsoft.smartyoutubetv2.common.app.views.PlaybackView;
import com.liskovsoft.smartyoutubetv2.common.exoplayer.selector.FormatItem;
import com.liskovsoft.smartyoutubetv2.common.prefs.*;
import android.app.Application;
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
        host=Robolectric.buildActivity(PlaybackActivity.class).get();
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

    @Test public void briefNoticeIsPlainHalfOpacityText(){
        Activity activity=Robolectric.buildActivity(Activity.class).setup().get();
        PhoneNotice.show(activity,"Saved in Downloads");
        TextView text=activity.findViewById(android.R.id.content).findViewWithTag("phone.notice");
        assertEquals("Saved in Downloads",text.getText());
        assertEquals(0x80ffffff,text.getCurrentTextColor());
        assertNull(text.getBackground());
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
                    .put("position",61000).put("duration",120000).put("playing",true);
            accept.invoke(phone,state,null);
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
            assertNotNull(find(root,"Pause"));
            JSONObject next=new JSONObject(state.toString()).put("position",62000).put("playing",false);
            accept.invoke(phone,next,null);
            refresh.invoke(page,NearbyLink.state());
            assertTrue(page.isShowing());
            assertNotNull(find(root,"1:02 / 2:00"));
            assertNotNull(find(root,"Play"));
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
            find(root,"Back").performClick();
            assertFalse(page.isShowing());
        }finally{page.dismiss();}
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
        }finally{prefs.setProfileData(key,saved);}
    }

    @Test public void creatorAndActionsUseCompactTouchTargets(){
        View details=screen.getChildAt(2);
        assertNull(find(details,"Settings"));
        View identity=find(details,"Open channel Channel");
        assertTrue(identity.isClickable());
        assertTrue(identity.getClipToOutline());
        assertEquals(34,identity.getWidth());
        View creator=find(details,"Channel");
        assertSame(find(details,"more...").getParent().getParent(),creator.getParent());
        assertTrue(((View)creator.getParent()).getTop()<((View)identity.getParent()).getTop());
        assertTrue(creator.getWidth()>0 && creator.isClickable());
        assertNull(find(details,"Join"));
        assertNull(find(details,"Download"));
        View comments=find(details,"Comments");
        View discussion=(View)comments.getParent();
        assertTrue(discussion.isClickable() && discussion.isFocusable());
        assertFalse(comments.isFocusable());
        assertTrue(discussion.getHeight()>=48);
        int previous=identity.getLeft();
        for(String name:new String[]{"Subscribe","Like","Dislike","Share","More options"}){
            View action=find(details,name);
            assertSame(identity.getParent(),action.getParent());
            assertTrue(action.getLeft()>previous);
            if(name.equals("Dislike") || name.equals("Share") || name.equals("More options"))assertEquals(38,action.getLeft()-previous);
            previous=action.getLeft();
            assertTrue(name,action instanceof android.widget.ImageView);
            assertTrue(name,action.getWidth()>=38 && action.getHeight()>=48);
            assertEquals(name,action.getTooltipText());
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
                assertEquals(100,row.getHeight());
                assertEquals(row.getChildAt(1).getTop(),row.getChildAt(2).getTop());
                assertEquals(row.getChildAt(1).getBottom(),row.getChildAt(2).getBottom());
                assertEquals(32,row.getChildAt(0).getWidth());
                assertTrue(row.getChildAt(0).getPaddingStart()>row.getChildAt(0).getPaddingEnd());
                assertTrue(row.getChildAt(1).getWidth()>=96);
                assertNotNull(find(row,"Like Video "+i));
                assertNotNull(find(row,"Dislike Video "+i));
                assertNotNull(find(row,"Reorder Video "+i));
                assertTrue(row.getChildAt(1).getLeft()>row.getChildAt(0).getLeft());
            }
            for(int height:new int[]{800,380}){
                layout(1280,height);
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
            assertFalse(find(menu.getWindow().getDecorView(),"Sharing unavailable").isEnabled());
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
            collapse.release();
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
            collapse.release();
            float visible = surface.getTranslationY();
            assertTrue(visible > 0);
            collapse.drag(20);
            assertEquals(visible + 20, surface.getTranslationY(), .01f);
            // The second swipe's total distance is measured from the new touch.
            collapse.drag(130);
            assertEquals(visible + 130, surface.getTranslationY(), .01f);
            assertArrayEquals(new int[]{0, 0}, calls);
            collapse.release();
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
            collapse.release();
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
