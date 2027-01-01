package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import com.bumptech.glide.Glide;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Playlist;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.settings.AccountSettingsPresenter;
import com.liskovsoft.smartyoutubetv2.common.app.views.PlaybackView;
import com.liskovsoft.smartyoutubetv2.common.prefs.AccountsData;
import com.liskovsoft.smartyoutubetv2.common.misc.MediaServiceManager;
import io.reactivex.disposables.CompositeDisposable;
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

    // Requests can outlive a page, but never a lock, a profile switch or the view.
    final CompositeDisposable requests=new CompositeDisposable();
    private volatile long generation;

    PlaylistSave.Scope queueScope(){
        long expected=generation;
        MediaServiceManager.Selection selection=MediaServiceManager.instance().selection();
        String owner=rootScreen.boundOwner();
        return ()->expected==generation && selection.current() && rootScreen.isAttachedToWindow()
                && owner.equals(rootScreen.sessionOwner())
                && AccountsData.instance(rootScreen.host).isPasswordAccepted()
                && !com.liskovsoft.smartyoutubetv2.common.prefs.GeneralData.instance(rootScreen.host).isChildModeEnabled();
    }

    private final Runnable refresh=this::accountUpdated;
    private final MediaServiceManager.AccountChangeListener listener=this::onAccountChanged;

    void attach(){
        MediaServiceManager.instance().addAccountListener(listener);
    }

    void detach(){
        MediaServiceManager.instance().removeAccountListener(listener);
        rootScreen.removeCallbacks(refresh);
        releaseTransientState();
    }

    private void onAccountChanged(com.liskovsoft.mediaserviceinterfaces.oauth.Account ignored){
        rootScreen.removeCallbacks(refresh);
        rootScreen.post(refresh);
    }

    private void accountUpdated(){
        if(!rootScreen.isAttachedToWindow())return;
        boolean changed=ownerChanged();
        if(!checkLock() && changed && rootScreen.playback==null)
            rootScreen.navigationUi.display(rootScreen.pages.visit(rootScreen.navigation.page(0),""));
    }

    private void releaseTransientState(){
        generation++;
        rootScreen.menus.dismissSheets();
        requests.clear();
        rootScreen.queueUi.detailsRequests.clear();
        rootScreen.profileUi.closeWatchTime();
        rootScreen.watchPage.commentPreview.clear();
        rootScreen.playerWindow.closeDescription();
        if(rootScreen.discussionUi.commenter!=null)rootScreen.discussionUi.commenter.dismiss();
        if(rootScreen.settingsPages!=null)rootScreen.settingsPages.dismiss();
        if(rootScreen.castingUi.remoteCard!=null)rootScreen.castingUi.remoteCard.dismiss();
        if(rootScreen.castPage!=null)rootScreen.castPage.dismiss();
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
        if(rootScreen.lockPanel!=null)return true;
        releaseTransientState();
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
        releaseTransientState();
        NearbyLink.stop();
        rootScreen.queueUi.queueRatings.clear();
        rootScreen.queueUi.detailCache.evictAll();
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
