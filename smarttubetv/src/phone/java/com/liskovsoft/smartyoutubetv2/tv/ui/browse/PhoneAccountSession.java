package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import com.bumptech.glide.Glide;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Playlist;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.settings.AccountSettingsPresenter;
import com.liskovsoft.smartyoutubetv2.common.app.views.PlaybackView;
import com.liskovsoft.smartyoutubetv2.common.prefs.AccountsData;
import java.util.Objects;

import static android.view.View.GONE;
import static android.view.View.VISIBLE;
import static android.widget.LinearLayout.VERTICAL;

/** Protects the active account and resets shared state when the profile changes. */
final class PhoneAccountSession {
    private final PhoneScreen rootScreen;

    PhoneAccountSession(PhoneScreen rootScreen){
        this.rootScreen=rootScreen;
    }

    boolean checkLock(){
        boolean locked=!AccountsData.instance(rootScreen.host).isPasswordAccepted();
        if(!locked){
            if(rootScreen.lockPanel==null)return false;
            PhoneDownloads.initialise(rootScreen.host);
            // Focus dispatch walks a snapshot of the parent's child count.
            // Removing this sibling here can make Android visit a null slot.
            View panel=rootScreen.lockPanel;
            ViewGroup parent=(ViewGroup)panel.getParent();
            panel.setVisibility(GONE);
            if(parent!=null)new android.os.Handler(android.os.Looper.getMainLooper()).post(()->{
                if(panel.getParent()==parent)parent.removeView(panel);
            });
            rootScreen.lockPanel=null;
            rootScreen.setVisibility(VISIBLE);
            rootScreen.navigationUi.display(rootScreen.pages.visit(rootScreen.navigation.page(0),""));
            return true;
        }
        PhoneDownloads.revokeStaleNotices();
        rootScreen.profileUi.closeWatchTime();
        if(rootScreen.discussionUi.commenter!=null)rootScreen.discussionUi.commenter.dismiss();
        if(rootScreen.lockPanel!=null)return true;
        if(rootScreen.castingUi.remoteCard!=null)rootScreen.castingUi.remoteCard.dismiss();
        if(rootScreen.castPage!=null)rootScreen.castPage.dismiss();
        NearbyLink.stop();
        if(rootScreen.playback!=null){rootScreen.playback.finish();return true;}
        if(rootScreen.loading!=null)rootScreen.loading.dispose();
        rootScreen.branding.dispose();
        if(rootScreen.playlists!=null)rootScreen.playlists.dispose();
        rootScreen.channelUi.hideChannels();
        rootScreen.searchUi.closeSearch(false);
        rootScreen.feedWindow.resetCards();
        rootScreen.feed.removeAllViews();
        rootScreen.videos.clear();
        rootScreen.pages=new PhonePages();
        if(rootScreen.mini!=null)rootScreen.mini.stop();
        Playlist.instance().clear();
        rootScreen.setVisibility(GONE);
        rootScreen.lockPanel=rootScreen.row();
        rootScreen.lockPanel.setOrientation(VERTICAL);
        rootScreen.lockPanel.setGravity(Gravity.CENTER);
        rootScreen.lockPanel.setPadding(rootScreen.dp(24),rootScreen.dp(40),rootScreen.dp(24),rootScreen.dp(40));
        rootScreen.lockPanel.addView(rootScreen.label("Account locked",22,-1));
        rootScreen.button(rootScreen.lockPanel,"Unlock account",()->AccountSettingsPresenter.instance(rootScreen.host).showCheckPasswordDialog());
        rootScreen.button(rootScreen.lockPanel,"Switch account",()->com.liskovsoft.smartyoutubetv2.common.app.presenters.dialogs.AccountSelectionPresenter.instance(rootScreen.host).show(true));
        ((ViewGroup)rootScreen.getParent()).addView(rootScreen.lockPanel,-1,-1);
        return true;
    }
    boolean ownerChanged(){
        String active=rootScreen.sessionOwner();
        if(Objects.equals(rootScreen.owner,active))return false;
        rootScreen.profileUi.closeWatchTime();
        if(rootScreen.discussionUi.commenter!=null)rootScreen.discussionUi.commenter.dismiss();
        NearbyLink.stop();
        rootScreen.watchPage.commentPreview.clear();
        if(rootScreen.settingsPages!=null)rootScreen.settingsPages.dismiss();
        if(rootScreen.castingUi.remoteCard!=null)rootScreen.castingUi.remoteCard.dismiss();
        if(rootScreen.castPage!=null)rootScreen.castPage.dismiss();
        rootScreen.queueUi.queueRequests.clear();rootScreen.queueUi.queueRatings.clear();rootScreen.queueUi.detailsRequests.clear();rootScreen.queueUi.detailCache.evictAll();
        rootScreen.subscriptions.clear();
        PhoneDownloads.initialise(rootScreen.host);
        if(rootScreen.mini!=null)rootScreen.mini.stop();
        PlaybackView previous=rootScreen.presenter.getPlayer();
        if(previous!=null && previous.isEngineInitialized()){
            previous.setPlayWhenReady(false);
            previous.finishReally();
        }
        Playlist.instance().clear();
        rootScreen.controlsState.invalidate();
        rootScreen.owner=active;
        if(rootScreen.profileShortcut!=null){Glide.with(rootScreen.host.getApplicationContext()).clear(rootScreen.profileShortcut);rootScreen.profileBound=false;}
        rootScreen.navigation=new PhoneTabs(rootScreen.preferences.read("tabs",""));
        rootScreen.pages=new PhonePages();
        rootScreen.restore=null;
        return true;
    }
}
