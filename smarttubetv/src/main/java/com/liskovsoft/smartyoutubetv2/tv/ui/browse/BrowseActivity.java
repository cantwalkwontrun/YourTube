package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.os.Bundle;

import com.liskovsoft.smartyoutubetv2.common.app.presenters.SearchPresenter;
import com.liskovsoft.smartyoutubetv2.tv.ui.search.VoiceSearch;

import com.liskovsoft.sharedutils.helpers.MessageHelpers;
import com.liskovsoft.smartyoutubetv2.common.prefs.MainUIData;
import com.liskovsoft.smartyoutubetv2.tv.R;
import com.liskovsoft.smartyoutubetv2.tv.ui.common.LeanbackActivity;

public class BrowseActivity extends LeanbackActivity {
    YourTubeSurface surface;
    private boolean phone;

    @Override public void onBackPressed() {
        if (!phone || !PhoneScreen.back(this)) super.onBackPressed();
    }

    @Override protected void onResume() {
        super.onResume();
        NearbyLink.start(this);
        RepoUpdates.check(this,false);
    }

    @Override public void onUserLeaveHint(){
        super.onUserLeaveHint();
        if(phone && !isFinishing() && !getViewManager().isNewViewPending())PhoneScreen.leave(this);
    }
    @Override public void onPictureInPictureModeChanged(boolean active){
        super.onPictureInPictureModeChanged(active);
        if(phone)PhoneScreen.pip(this,active);
    }
    @Override protected void onStop(){
        if(phone)PhoneScreen.stopped(this);
        super.onStop();
    }

    private boolean checkedWelcome;
    @Override public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        if (focused && !checkedWelcome && !isFinishing()) {
            checkedWelcome=true;
            UpdateWelcome.show(this);
        }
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
        phone = PhoneScreen.open(this);
        if (phone) return;
        try {
            setContentView(R.layout.fragment_main);
            com.liskovsoft.smartyoutubetv2.tv.ui.widgets.LoadingLogo.continueLaunch(findViewById(android.R.id.content));
        } catch (NoClassDefFoundError e) {
            // Failed resolution of: Landroidx/lifecycle/ViewTreeLifecycleOwner;
            MessageHelpers.showMessage(this, e.getMessage());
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
