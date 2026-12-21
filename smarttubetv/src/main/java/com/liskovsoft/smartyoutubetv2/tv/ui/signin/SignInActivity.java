package com.liskovsoft.smartyoutubetv2.tv.ui.signin;

import android.os.Bundle;
import com.liskovsoft.smartyoutubetv2.tv.R;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.ConnectionFailure;
import androidx.leanback.app.GuidedStepSupportFragment;
import com.liskovsoft.smartyoutubetv2.tv.ui.common.LeanbackActivity;

public class SignInActivity extends LeanbackActivity implements com.liskovsoft.smartyoutubetv2.common.app.views.SignInView {
    private com.liskovsoft.smartyoutubetv2.common.app.presenters.SignInPresenter presenter;
    private android.widget.TextView code;
    private android.widget.ImageView hippo;

    @Override public void showFailure(Throwable failure) {
        showCode(ConnectionFailure.message(failure),"");
        if (ConnectionFailure.isNetwork(failure)) {
            hippo.setVisibility(android.view.View.VISIBLE);
            code.setText(this.getString(R.string.yt_ui_offline,getString(R.string.yt_offline_tummy),getString(R.string.yt_offline_help)));
        }
    }
    private android.widget.TextView open, next;
    private String activation;
    private android.view.View connecting;
    @Override public void showCode(String value,String url) { showCode(value,url,url); }
    @Override public void showCode(String value,String url,String full) {
        boolean failed=android.text.TextUtils.isEmpty(url);
        hippo.setVisibility(android.view.View.GONE);
        activation=failed ? null : full;
        open.setVisibility(failed ? android.view.View.GONE : android.view.View.VISIBLE);
        next.setVisibility(android.view.View.VISIBLE);
        next.setText(failed ? "Try again" : "Continue");
        code.setTextIsSelectable(!failed);
        code.setTextSize(failed ? 18 : 26);
        connecting.setVisibility(android.view.View.GONE);
        code.setVisibility(android.view.View.VISIBLE);
        code.setText(value);
    }
    @Override public void close() { finish(); }
    @Override protected void onDestroy() {
        if (presenter!=null) presenter.onViewDestroyed();
        super.onDestroy();
    }
    private void mobile() {
        android.widget.LinearLayout layout=new android.widget.LinearLayout(this);
        layout.setOrientation(android.widget.LinearLayout.VERTICAL);
        layout.setGravity(android.view.Gravity.CENTER);
        layout.setBackgroundColor(0xff0b0c10);
        int unit=Math.round(16*getResources().getDisplayMetrics().density);
        layout.setPadding(unit,unit,unit,unit);
        android.widget.ImageView logo=new android.widget.ImageView(this);
        logo.setImageResource(com.liskovsoft.smartyoutubetv2.tv.R.mipmap.yourtube_wordmark);
        layout.addView(logo,unit*12,unit*4);
        text(layout,"Sign in to YouTube",20);
        connecting=new com.liskovsoft.smartyoutubetv2.tv.ui.widgets.LoadingLogo(this);
        layout.addView(connecting,unit*4,unit*4);
        hippo=new android.widget.ImageView(this);
        hippo.setImageResource(R.drawable.yt_offline_hippo);
        hippo.setVisibility(android.view.View.GONE);
        layout.addView(hippo,unit*6,unit*6);
        code=text(layout,"",26);
        code.setVisibility(android.view.View.GONE);
        code.setTextIsSelectable(true);
        open=text(layout,"Open YouTube activation",17);
        open.setVisibility(android.view.View.GONE);
        open.setOnClickListener(v->{
            if(activation!=null && activation.startsWith("https://"))
                com.liskovsoft.smartyoutubetv2.common.utils.Utils.openLinkExt(this,activation);
        });
        next=text(layout,"Continue",17);
        next.setVisibility(android.view.View.GONE);
        next.setOnClickListener(v->{
            if (activation!=null) {
                presenter.onActionClicked();
                return;
            }
            code.setVisibility(android.view.View.GONE);
            hippo.setVisibility(android.view.View.GONE);
            next.setVisibility(android.view.View.GONE);
            connecting.setVisibility(android.view.View.VISIBLE);
            presenter.onViewInitialized();
        });
        text(layout,"Cancel",16).setOnClickListener(v->finish());
        android.widget.ScrollView scroll=new android.widget.ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(0xff0b0c10);
        scroll.addView(layout);
        setContentView(scroll);
        presenter=com.liskovsoft.smartyoutubetv2.common.app.presenters.SignInPresenter.instance(this);
        presenter.setView(this);
        presenter.onViewInitialized();
    }
    private android.widget.TextView text(android.widget.LinearLayout parent,String title,int size) {
        android.widget.TextView t=new android.widget.TextView(this);
        t.setText(title);t.setTextSize(size);t.setTextColor(size<20?0xffff5449:0xffffffff);
        t.setGravity(android.view.Gravity.CENTER);
        t.setMinHeight(Math.round(56*getResources().getDisplayMetrics().density));
        parent.addView(t,-1,-2);
        return t;
    }
    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        if ("app.yourtube.mobile".equals(getPackageName())) {mobile();return;}
        if (null == savedInstanceState) {
            GuidedStepSupportFragment.addAsRoot(this, new SignInFragment(), android.R.id.content);
        }
    }

    @Override
    public void finish() {
        super.finish();

        finishReally();
    }
}
