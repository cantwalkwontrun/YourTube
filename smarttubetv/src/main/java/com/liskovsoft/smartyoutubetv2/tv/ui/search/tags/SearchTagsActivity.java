package com.liskovsoft.smartyoutubetv2.tv.ui.search.tags;

import android.os.Bundle;
import com.liskovsoft.smartyoutubetv2.common.utils.YourTubeMotion;
import com.liskovsoft.smartyoutubetv2.tv.R;
import com.liskovsoft.smartyoutubetv2.tv.ui.common.LeanbackActivity;

/** Hosts the search suggestions screen. */
public class SearchTagsActivity extends LeanbackActivity {
    private SearchTagsFragment mFragment;

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.fragment_search_tags);
        if (savedInstanceState==null) YourTubeMotion.page(findViewById(android.R.id.content),
                Math.round(22*getResources().getDisplayMetrics().density));
        mFragment = (SearchTagsFragment) getSupportFragmentManager()
                .findFragmentById(R.id.search_tags_fragment);
    }

    @Override
    public void finishReally() {
        super.finishReally();

        mFragment.onFinish();
    }
}
