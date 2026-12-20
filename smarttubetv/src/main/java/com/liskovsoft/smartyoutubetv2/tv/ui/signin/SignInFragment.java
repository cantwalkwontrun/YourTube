package com.liskovsoft.smartyoutubetv2.tv.ui.signin;

import android.os.Bundle;
import android.graphics.Bitmap;
import android.graphics.Color;
import com.google.zxing.BarcodeFormat;
import com.google.zxing.WriterException;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import android.text.TextUtils;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.leanback.app.GuidedStepSupportFragment;
import androidx.leanback.widget.GuidanceStylist;
import androidx.leanback.widget.GuidedAction;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.SignInPresenter;
import com.liskovsoft.smartyoutubetv2.common.app.views.SignInView;
import com.liskovsoft.smartyoutubetv2.common.utils.Utils;
import com.liskovsoft.smartyoutubetv2.tv.R;

import java.util.List;

public class SignInFragment extends GuidedStepSupportFragment implements SignInView {
    private static final int RETRY = 4;
    private static final int CONTINUE = 2;
    private static final int OPEN_BROWSER = 3;
    private SignInPresenter mSignInPresenter;
    private String mFullSignInUrl;

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        mSignInPresenter = SignInPresenter.instance(getContext());
        mSignInPresenter.setView(this);
    }

    @Override
    public void onActivityCreated(@Nullable Bundle savedInstanceState) {
        super.onActivityCreated(savedInstanceState);

        mSignInPresenter.onViewInitialized();
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        mSignInPresenter.onViewDestroyed();
    }

    @Override public void showFailure(Throwable failure) {
        boolean offline=com.liskovsoft.smartyoutubetv2.common.app.presenters.ConnectionFailure.isNetwork(failure);
        if (!offline) {
            SignInView.super.showFailure(failure);
            return;
        }
        if (getContext()==null) return;
        setTitle(getString(R.string.yt_offline_tummy),"",null);
        getGuidanceStylist().getIconView().setImageResource(R.drawable.yt_offline_hippo);
        getGuidanceStylist().getDescriptionView().setText(R.string.yt_offline_help);
    }

    @Override
    public void showCode(String userCode, String signInUrl) {
        setTitle(userCode, signInUrl, null);
    }

    @Override
    public void showCode(String userCode, String signInUrl, String fullSignInUrl) {
        setTitle(userCode, signInUrl, fullSignInUrl);
    }

    private void setTitle(String userCode, String signInUrl, String fullSignInUrl) {
        if (getContext() == null || TextUtils.isEmpty(userCode)) {
            return;
        }

        getGuidanceStylist().getTitleView().setText(userCode);

        mFullSignInUrl = fullSignInUrl != null ? fullSignInUrl : signInUrl;

        if (TextUtils.isEmpty(mFullSignInUrl)) {
            mFullSignInUrl=null;
            getGuidanceStylist().getIconView().setImageDrawable(null);
            getGuidanceStylist().getDescriptionView().setText("");
            setActions(java.util.Collections.singletonList(
                    new GuidedAction.Builder().id(RETRY).title("Try again").build()));
            return;
        }
        java.util.List<GuidedAction> actions=new java.util.ArrayList<>();
        onCreateActions(actions,null);
        setActions(actions);

        // Never send the activation code to an image service or disk cache.
        try {
            int size = 480;
            BitMatrix matrix = new QRCodeWriter().encode(mFullSignInUrl, BarcodeFormat.QR_CODE, size, size);
            int[] pixels = new int[size * size];
            for (int y = 0; y < size; y++) {
                for (int x = 0; x < size; x++) {
                    pixels[y * size + x] = matrix.get(x, y) ? Color.BLACK : Color.WHITE;
                }
            }
            getGuidanceStylist().getIconView().setImageBitmap(
                    Bitmap.createBitmap(pixels, size, size, Bitmap.Config.RGB_565));
        } catch (WriterException | IllegalArgumentException e) {
            getGuidanceStylist().getIconView().setImageResource(R.drawable.activate_account_qrcode);
        }

        String description = getString(R.string.signin_view_description, signInUrl);
        int start = description.indexOf(signInUrl);
        int end = start + signInUrl.length();
        CharSequence coloredDescription = Utils.color(description, ContextCompat.getColor(getContext(), R.color.red), start, end);

        getGuidanceStylist().getDescriptionView().setText(coloredDescription);
    }

    @Override
    public void close() {
        if (getActivity() != null) {
            getActivity().finish();
        }
    }

    @Override
    @NonNull
    public GuidanceStylist.Guidance onCreateGuidance(@NonNull Bundle savedInstanceState) {
        String title = getString(R.string.signin_view_title);
        String description = getString(R.string.signin_view_description, "");
        return new GuidanceStylist.Guidance(title, description, "", ContextCompat.getDrawable(getContext(), R.drawable.activate_account_qrcode));
    }

    @Override
    public void onCreateActions(@NonNull List<GuidedAction> actions, Bundle savedInstanceState) {
        GuidedAction login = new GuidedAction.Builder()
                .id(CONTINUE)
                .title(getString(R.string.signin_view_action_text))
                .build();
        GuidedAction openBrowser = new GuidedAction.Builder()
                .id(OPEN_BROWSER)
                .title(getString(R.string.login_from_browser))
                .build();
        actions.add(login);
        actions.add(openBrowser);
    }

    @Override
    public void onGuidedActionClicked(GuidedAction action) {
        if (action.getId() == RETRY) {
            setActions(java.util.Collections.emptyList());
            getGuidanceStylist().getIconView().setImageDrawable(null);
            getGuidanceStylist().getDescriptionView().setText("");
            getGuidanceStylist().getTitleView().setText(getString(R.string.signin_view_title));
            mSignInPresenter.onViewInitialized();
        } else if (action.getId() == CONTINUE) {
            mSignInPresenter.onActionClicked();
        } else if (action.getId() == OPEN_BROWSER) {
            if (mFullSignInUrl != null) {
                Utils.openLinkExt(getContext(), mFullSignInUrl);
            }
        }
    }

}
