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

    @Override protected void onResume() {
        super.onResume();
        RepoUpdates.check(this,false);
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
