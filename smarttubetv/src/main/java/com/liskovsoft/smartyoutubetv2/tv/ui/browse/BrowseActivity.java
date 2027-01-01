package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.os.Bundle;

import com.liskovsoft.smartyoutubetv2.common.app.presenters.SearchPresenter;
import com.liskovsoft.smartyoutubetv2.tv.ui.search.VoiceSearch;

import com.liskovsoft.sharedutils.helpers.MessageHelpers;
import com.liskovsoft.smartyoutubetv2.common.prefs.MainUIData;
import com.liskovsoft.smartyoutubetv2.tv.R;
import com.liskovsoft.smartyoutubetv2.tv.ui.common.LeanbackActivity;
import com.liskovsoft.smartyoutubetv2.tv.ui.widgets.LoadingLogo;

/** Hosts browse content and routes launch, cast and voice requests. */
public class BrowseActivity extends LeanbackActivity {
    YourTubeSurface surface;
    private LoadingLogo launchLogo;
    private boolean phone, externalLeave;
    static final String CAST_DETAILS="app.yourtube.mobile.CAST_DETAILS.";
    private String castRequest;

    String takeCastRequest(){
        String value=castRequest;
        castRequest=null;
        return value;
    }

    private void rememberCastRequest(android.content.Intent intent){
        String action=intent==null?null:intent.getAction();
        castRequest=action!=null && action.startsWith(CAST_DETAILS)?action:null;
    }

    @Override protected void onNewIntent(android.content.Intent intent){
        super.onNewIntent(intent);
        if(phone)rememberCastRequest(intent);
    }
    private final android.os.Handler syncHandler=new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable syncTick=new Runnable(){
        @Override public void run(){
            SyncMenu.tick(BrowseActivity.this);
            syncHandler.postDelayed(this,300000);
        }
    };
    @Override protected void onPause(){
        dismissLaunch();
        syncHandler.removeCallbacks(syncTick);
        SyncMenu.pause(this);
        super.onPause();
    }

    @Override public void onBackPressed() {
        if (!phone || !PhoneScreen.back(this)) super.onBackPressed();
    }

    @Override protected void onResume() {
        super.onResume();
        externalLeave=false;
        if(phone)PhoneScreen.resumed(this);
        NearbyLink.start(this);
        RepoUpdates.check(this,false);
        SyncMenu.resume(this);
        syncHandler.postDelayed(syncTick,2200);
    }

    @Override public void onUserLeaveHint(){
        super.onUserLeaveHint();
        if(phone && !isFinishing() && (!getViewManager().isNewViewPending() ||
                getViewManager().isViewPending(com.liskovsoft.smartyoutubetv2.common.app.views.BrowseView.class))){
            externalLeave=!PhoneScreen.leave(this);
        }
    }
    @Override public void onPictureInPictureModeChanged(boolean active){
        super.onPictureInPictureModeChanged(active);
        if(phone)PhoneScreen.pip(this,active);
    }
    @Override protected void onStop(){
        if(phone)PhoneScreen.stopped(this,externalLeave);
        externalLeave=false;
        super.onStop();
    }

    @Override protected void onActivityResult(int request,int result,android.content.Intent data){
        super.onActivityResult(request,result,data);
        SyncMenu.result(this,request,result,data);
    }

    private boolean checkedWelcome;
    @Override public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        if(focused && SyncMenu.pending()){
            syncHandler.removeCallbacks(syncTick);
            syncHandler.postDelayed(syncTick,1200);
        }
        if (focused && !checkedWelcome && !isFinishing()) {
            checkedWelcome=true;
            UpdateWelcome.show(this);
        }
        if (focused && !phone) syncHandler.post(()->RepoUpdates.retryOffer(this));
    }

    boolean canSpeak() {
        return VoiceSearch.available(this);
    }

    void voiceSearch() {
        SearchPresenter search = SearchPresenter.instance(this);
        if (VoiceSearch.enabled(this)) {
            search.startVoice();
        } else {
            search.startSearch(null);
        }
    }

    @Override
    protected boolean dispatchTranslatedKeyEvent(android.view.KeyEvent event) {
        if (surface != null && surface.consume(event)) return true;
        return super.dispatchTranslatedKeyEvent(event);
    }

    private static final String TAG = BrowseActivity.class.getSimpleName();

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if(savedInstanceState==null)rememberCastRequest(getIntent());
        phone = PhoneScreen.open(this);
        try {
            if (!phone) setContentView(R.layout.fragment_main);
            if (savedInstanceState == null) launchLogo = LoadingLogo.continueLaunch(findViewById(android.R.id.content));
        } catch (NoClassDefFoundError e) {
            // Failed resolution of: Landroidx/lifecycle/ViewTreeLifecycleOwner;
            MessageHelpers.showMessage(this, e.getMessage());
        }
    }

    @Override public void onUserInteraction() {
        super.onUserInteraction();
        dismissLaunch();
    }

    private void dismissLaunch() {
        if (launchLogo != null) {
            launchLogo.dismissLaunch();
            launchLogo = null;
        }
    }

    @Override
    protected void initTheme() {
        int browseThemeResId = MainUIData.instance(this).getColorScheme().browseThemeResId;
        if (browseThemeResId > 0) {
            setTheme(browseThemeResId);
        }
    }
}
