package com.liskovsoft.smartyoutubetv2.tv.ui.browse.settings;

import android.os.Bundle;
import android.app.Activity;
import com.liskovsoft.smartyoutubetv2.common.misc.MediaServiceManager;
import android.widget.Toast;
import androidx.annotation.Nullable;
import androidx.leanback.widget.ArrayObjectAdapter;
import androidx.leanback.widget.OnItemViewClickedListener;
import androidx.leanback.widget.Presenter;
import androidx.leanback.widget.Row;
import androidx.leanback.widget.RowPresenter;
import androidx.leanback.widget.VerticalGridPresenter;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.SettingsGroup;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.SettingsItem;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.BrowsePresenter;
import com.liskovsoft.smartyoutubetv2.common.prefs.AccountsData;
import com.liskovsoft.smartyoutubetv2.common.prefs.GeneralData;
import com.liskovsoft.smartyoutubetv2.common.prefs.MainUIData;
import com.liskovsoft.smartyoutubetv2.common.utils.SimpleEditDialog;
import com.liskovsoft.smartyoutubetv2.common.utils.Utils;
import com.liskovsoft.smartyoutubetv2.tv.R;
import com.liskovsoft.smartyoutubetv2.tv.presenter.SettingsCardPresenter;
import com.liskovsoft.smartyoutubetv2.tv.ui.browse.interfaces.SettingsSection;
import com.liskovsoft.smartyoutubetv2.tv.ui.browse.video.GridFragmentHelper;
import com.liskovsoft.smartyoutubetv2.tv.ui.common.LeanbackActivity;
import com.liskovsoft.smartyoutubetv2.tv.ui.common.UriBackgroundManager;
import com.liskovsoft.smartyoutubetv2.tv.ui.mod.fragments.GridFragment;
import com.liskovsoft.smartyoutubetv2.tv.util.ViewUtil;

import java.util.ArrayList;
import java.util.List;

public class SettingsGridFragment extends GridFragment implements SettingsSection {
    private static final String TAG = SettingsGridFragment.class.getSimpleName();
    private ArrayObjectAdapter mSettingsAdapter;
    private BrowsePresenter mMainPresenter;
    private UriBackgroundManager mBackgroundManager;
    private final List<SettingsGroup> mPendingUpdates = new ArrayList<>();

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        mMainPresenter = BrowsePresenter.instance(getContext());
        mBackgroundManager = ((LeanbackActivity) getActivity()).getBackgroundManager();

        setupAdapter();
        setupEventListeners();
        applyPendingUpdates();

        if (getMainFragmentAdapter().getFragmentHost() != null) {
            getMainFragmentAdapter().getFragmentHost().notifyDataReady(getMainFragmentAdapter());
        }
    }

    @Override
    protected void showOrHideTitle() {
        // NOP. Always show Browse fragment title
    }

    private void applyPendingUpdates() {
        for (SettingsGroup group : mPendingUpdates) {
            update(group);
        }

        mPendingUpdates.clear();
    }

    private void setupEventListeners() {
        setOnItemViewClickedListener(new ItemViewClickedListener());
    }

    private void setupAdapter() {
        VerticalGridPresenter presenter = new VerticalGridPresenter(ViewUtil.focusZoomFactor(getContext()), ViewUtil.FOCUS_DIMMER_ENABLED);
        presenter.enableChildRoundedCorners(getMainUIData().isUiTweakEnabled(MainUIData.UI_TWEAK_ROUNDED_CORNERS));
        presenter.setNumberOfColumns(GridFragmentHelper.getMaxColsNum(getContext(), R.dimen.settings_card_width));
        setGridPresenter(presenter);

        if (mSettingsAdapter == null) {
            SettingsCardPresenter gridPresenter = new SettingsCardPresenter();
            mSettingsAdapter = new ArrayObjectAdapter(gridPresenter);
            setAdapter(mSettingsAdapter);
        }
    }

    @Override
    public void clear() {
        if (mSettingsAdapter != null) {
            mSettingsAdapter.clear();
        }
    }

    @Override
    public boolean isEmpty() {
        if (mSettingsAdapter == null) {
            return mPendingUpdates.isEmpty();
        }

        return mSettingsAdapter.size() == 0;
    }

    @Override
    public void update(SettingsGroup group) {
        if (mSettingsAdapter == null) {
            mPendingUpdates.add(group);
            return;
        }

        // Always clear (continuation not supported)
        clear();

        if (group != null) {
            for (SettingsItem item : group.getItems()) {
                mSettingsAdapter.add(item);
            }
        }
    }

    private MainUIData getMainUIData() {
        return MainUIData.instance(getContext());
    }

    private int mSession;

    @Override public void onPause() {
        mSession++;
        super.onPause();
    }

    /** Shared challenge. Results are valid only for the account and settings record at entry. */
    public static void requestUnlock(Activity host, Runnable onSuccess) {
        if (host.isFinishing() || host.isDestroyed() ||
                !AccountsData.instance(host).isPasswordAccepted()) return;
        String record = GeneralData.instance(host).getSettingsPassword();
        if (record == null) {
            onSuccess.run();
            return;
        }
        Object account = MediaServiceManager.instance().getSelectedAccount();
        SimpleEditDialog.showPassword(host, host.getString(R.string.enter_settings_password), null, value -> {
            // Derivation can be expensive on TV chipsets. Never stall video or remote input.
            io.reactivex.disposables.SerialDisposable check = new io.reactivex.disposables.SerialDisposable();
            androidx.lifecycle.Lifecycle lifecycle = host instanceof androidx.lifecycle.LifecycleOwner
                    ? ((androidx.lifecycle.LifecycleOwner) host).getLifecycle() : null;
            androidx.lifecycle.LifecycleEventObserver observer = (owner, event) -> {
                if (event == androidx.lifecycle.Lifecycle.Event.ON_DESTROY) check.dispose();
            };
            if (lifecycle != null) {
                if (lifecycle.getCurrentState() == androidx.lifecycle.Lifecycle.State.DESTROYED) return true;
                lifecycle.addObserver(observer);
            }
            check.set(io.reactivex.Single.fromCallable(() -> Utils.passwordMatch(record, value))
                .subscribeOn(io.reactivex.schedulers.Schedulers.computation())
                .observeOn(io.reactivex.android.schedulers.AndroidSchedulers.mainThread())
                .doFinally(() -> {
                    if (lifecycle != null) lifecycle.removeObserver(observer);
                })
                .subscribe(valid -> {
                    if (host.isFinishing() || host.isDestroyed() ||
                            !AccountsData.instance(host).isPasswordAccepted() ||
                            account != MediaServiceManager.instance().getSelectedAccount() ||
                            !record.equals(GeneralData.instance(host).getSettingsPassword())) return;
                    if (valid) onSuccess.run();
                    else Toast.makeText(host, "Incorrect settings password", Toast.LENGTH_SHORT).show();
                }, error -> {
                    if (!host.isFinishing() && !host.isDestroyed())
                        Toast.makeText(host, "Password check unavailable", Toast.LENGTH_SHORT).show();
                }));
            return true;
        });
    }

    private final class ItemViewClickedListener implements OnItemViewClickedListener {
        @Override
        public void onItemClicked(Presenter.ViewHolder itemViewHolder, Object item,
                                  RowPresenter.ViewHolder rowViewHolder, Row row) {

            if (item instanceof SettingsItem) {
                int session = mSession;
                requestUnlock(requireActivity(), () -> {
                    if (session == mSession && isResumed() && mMainPresenter.isSettingsSection())
                        ((SettingsItem) item).onClick.run();
                });
            } else {
                Toast.makeText(getContext(), item.toString(), Toast.LENGTH_SHORT).show();
            }
        }
    }
}
