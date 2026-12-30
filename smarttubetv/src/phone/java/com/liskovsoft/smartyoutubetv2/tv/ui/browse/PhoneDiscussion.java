package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Activity;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.TextView;
import com.liskovsoft.mediaserviceinterfaces.data.CommentItem;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.controllers.ChatController;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.controllers.CommentsController;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.PlaybackPresenter;
import com.liskovsoft.smartyoutubetv2.common.prefs.AccountsData;
import com.liskovsoft.smartyoutubetv2.tv.R;
import com.liskovsoft.smartyoutubetv2.tv.ui.playback.PlaybackActivity;

import static android.view.View.FOCUS_DOWN;
import static android.view.View.FOCUS_UP;
import static com.liskovsoft.smartyoutubetv2.tv.ui.browse.PhoneUi.INK;

/** Live chat and commenter profile navigation. */
final class PhoneDiscussion {
    private final PhoneScreen rootScreen;
    PhoneCommentProfile commenter;

    PhoneDiscussion(PhoneScreen rootScreen){
        this.rootScreen=rootScreen;
    }

    com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.ChatReceiver chatReceiver;
    void closeChat(boolean restorePrevious){
        rootScreen.chatOpen=false;
        if(chatReceiver!=null){
            chatReceiver.setCallback(null);
            chatReceiver=null;
            ChatController live=rootScreen.presenter.getController(ChatController.class);
            if(live!=null)live.closeTemporaryChat();
        }
        if(restorePrevious && rootScreen.pages.current!=null && rootScreen.isAttachedToWindow() && !rootScreen.host.isFinishing())rootScreen.navigationUi.display(rootScreen.pages.current);
    }
    void openChat(){
        rootScreen.feedLoader.clearConnectionProblem();
        if(rootScreen.loading!=null)rootScreen.loading.dispose();
        rootScreen.branding.dispose();
        if(rootScreen.playlists!=null)rootScreen.playlists.dispose();
        rootScreen.searchUi.closeSearch(false);
        rootScreen.navigationUi.rememberPage();rootScreen.restore=null;rootScreen.feed.setGravity(Gravity.TOP);
        rootScreen.channelUi.hideChannels();
        rootScreen.feedWindow.resetCards();rootScreen.chatOpen=true;rootScreen.page=5;rootScreen.query="";rootScreen.navigationUi.tabs();rootScreen.feed.removeAllViews();rootScreen.videos.clear();
        rootScreen.button(rootScreen.feed,"Live chat - Close",()->closeChat(true));
        com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.ChatReceiver activeChat=chatReceiver;
        activeChat.setCallback(new com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.ChatReceiver.Callback(){
            private void scrollChat(int direction){
                rootScreen.scroll.post(()->{
                    if(rootScreen.chatOpen && chatReceiver==activeChat && rootScreen.isAttachedToWindow())
                        rootScreen.scroll.fullScroll(direction);
                });
            }
            @Override public void onChatItem(com.liskovsoft.mediaserviceinterfaces.data.ChatItem item){
                rootScreen.post(()->{
                    if(!rootScreen.chatOpen || item==null || chatReceiver!=activeChat || !rootScreen.isAttachedToWindow())return;
                    boolean follow=!rootScreen.scroll.canScrollVertically(1);
                    if(rootScreen.feed.getChildCount()>120)rootScreen.feed.removeViewAt(1);
                    TextView line=rootScreen.label(item.getAuthorName()+"  ·  "+item.getMessage(),15,INK);
                    line.setMaxLines(8);rootScreen.feed.addView(line,-1,-2);
                    if(follow)scrollChat(FOCUS_DOWN);
                });
            }
            @Override public void onClosed(boolean failed){
                rootScreen.post(()->{
                    if(!rootScreen.chatOpen || chatReceiver!=activeChat || !rootScreen.isAttachedToWindow())return;
                    if(!failed)rootScreen.feed.addView(rootScreen.label("Live chat ended",15,INK),1);
                    else rootScreen.button(rootScreen.feed,"Live chat disconnected - Retry",()->{
                        if(!rootScreen.chatOpen || chatReceiver!=activeChat)return;
                        ChatController live=rootScreen.presenter.getController(ChatController.class);
                        if(live!=null)live.openTemporaryChat();
                    });
                    scrollChat(failed?FOCUS_DOWN:FOCUS_UP);
                });
            }
        });
    }
    void discuss(){
        if(rootScreen.chatOpen){closeChat(true);return;}
        if(chatReceiver!=null){openChat();return;}
        int chat=com.liskovsoft.smartyoutubetv2.common.R.id.action_chat;
        ChatController live=rootScreen.presenter.getController(ChatController.class);
        CommentsController comments=rootScreen.presenter.getController(CommentsController.class);
        if(live!=null && live.openTemporaryChat())return;
        if(comments!=null)comments.onButtonClicked(chat,0);
    }
    void showCommentAuthor(Activity activity,View source,CommentItem item){
        if(commenter!=null && commenter.isShowing() || activity.isFinishing() || activity.isDestroyed())return;
        String scope=rootScreen.owner;
        PhoneCommentProfile.Route route=new PhoneCommentProfile.Route(){
            public boolean active(){
                return source.isAttachedToWindow() && rootScreen.isAttachedToWindow() && !rootScreen.host.isFinishing() && !rootScreen.host.isDestroyed()
                        && rootScreen.lockPanel==null && scope.equals(rootScreen.owner) && scope.equals(rootScreen.sessionOwner()) && AccountsData.instance(rootScreen.host).isPasswordAccepted();
            }
            public void open(PhoneChannelHeader.Data data){
                if(!active())return;
                if(activity!=rootScreen.host)activity.finish();
                if(rootScreen.castPage!=null)rootScreen.castPage.dismiss();
                PhoneScreen home=PhoneScreen.browser.get();
                if(rootScreen.playback!=null && home!=null && home.isAttachedToWindow() && !home.host.isFinishing()
                        && rootScreen.owner.equals(home.owner) && !NearbyLink.casting()){
                    home.navigationUi.show(4,data.id,data);
                    if(rootScreen.fullScreen)rootScreen.playerWindow.fullScreen(false);
                    // Closing the profile returns focus here and cancels any pending swipe animation.
                    rootScreen.playback.minimizeFromPhone();
                }else rootScreen.navigationUi.show(4,data.id,data);
            }
        };
        if(!route.active())return;
        PhoneCommentProfile sheet=new PhoneCommentProfile(activity,source,item,route);
        commenter=sheet;
        sheet.setOnDismissListener(d->{if(commenter==sheet)commenter=null;});
        sheet.show();
    }

    String watchId;

    static void commentAuthor(View portrait,CommentItem item){
        if(!(portrait.getContext() instanceof Activity))return;
        Activity activity=(Activity)portrait.getContext();
        portrait.setContentDescription(TextUtils.isEmpty(item.getAuthorName())?activity.getString(R.string.yt_author_profile):
                activity.getString(R.string.yt_author_named_profile,item.getAuthorName()));
        PhoneMotion.responsive(portrait);
        portrait.setOnClickListener(source->{
            PhoneScreen screen=PhoneScreen.find(activity);
            // Local comments can live in a separate dialog activity above the player.
            if(screen==null){
                android.content.Context player=PlaybackPresenter.instance(activity).getContext();
                if(player instanceof PlaybackActivity)screen=PhoneScreen.find((PlaybackActivity)player);
            }
            if(screen==null)screen=PhoneScreen.browser.get();
            if(screen!=null)screen.discussionUi.showCommentAuthor(activity,source,item);
        });
    }

    void detach(){
        if(chatReceiver!=null){
            chatReceiver.setCallback(null);
            ChatController live=rootScreen.presenter.getController(ChatController.class);
            if(live!=null)live.detachChat(chatReceiver);
            chatReceiver=null;
        }
    }
}
