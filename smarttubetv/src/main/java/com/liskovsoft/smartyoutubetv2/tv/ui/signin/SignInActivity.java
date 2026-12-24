package com.liskovsoft.smartyoutubetv2.tv.ui.signin;

import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.WriterException;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.ConnectionFailure;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.SignInPresenter;
import com.liskovsoft.smartyoutubetv2.common.app.views.SignInView;
import com.liskovsoft.smartyoutubetv2.common.utils.Utils;
import com.liskovsoft.smartyoutubetv2.tv.R;
import com.liskovsoft.smartyoutubetv2.tv.ui.common.LeanbackActivity;

public class SignInActivity extends LeanbackActivity implements SignInView {
    private SignInPresenter presenter;
    private TextView heading, code, help, address, status, open, next;
    private ImageView qr;
    private boolean tv;
    private String value, url, activation;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        tv = !"app.yourtube.mobile".equals(getPackageName());
        layout(getResources().getConfiguration());
        presenter = SignInPresenter.instance(this);
        presenter.setView(this);
        presenter.onViewInitialized();
        render();
    }

    @Override public void onConfigurationChanged(Configuration config) {
        super.onConfigurationChanged(config);
        layout(config); // Keep the outstanding code and its polling session.
    }

    private int dp(int size) {
        return Math.round(size * getResources().getDisplayMetrics().density);
    }

    private LinearLayout column() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        return box;
    }

    private void layout(Configuration config) {
        int width = config.screenWidthDp, height = config.screenHeightDp;
        boolean wide = width >= 620 && width > height;
        boolean tablet = !tv && config.smallestScreenWidthDp >= 600;
        int profileSize = tv ? Math.min(260, height * 39 / 100) : tablet ? 184 : 120;
        int padding = wide ? 24 : 16;
        int qrSize = Math.min(wide ? width / 2 - 2 * padding : width - 2 * padding,
                tv ? Math.min(300, Math.max(132, height - 306)) : tablet ? 216 : 152);
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(0xff0b0c10);
        scroll.setFitsSystemWindows(true);
        LinearLayout body = column();
        body.setPadding(dp(padding), dp(16), dp(padding), dp(16));
        if (wide) body.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout identity = column(), steps = column();
        if (wide) {
            body.addView(identity, new LinearLayout.LayoutParams(0, -2, 1));
            body.addView(steps, new LinearLayout.LayoutParams(0, -2, 1));
        } else {
            body.addView(identity, -1, -2);
            body.addView(steps, -1, -2);
        }
        heading = text(identity, "", tv ? 30 : tablet ? 28 : 24, true);
        ImageView profile = new ImageView(this);
        profile.setImageResource(R.drawable.yt_sign_in_profile);
        profile.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        profileSize = dp(Math.min(profileSize, Math.max(80, width - 2 * padding)));
        LinearLayout.LayoutParams avatar = new LinearLayout.LayoutParams(profileSize, profileSize);
        avatar.setMargins(0, dp(12), 0, dp(12));
        identity.addView(profile, avatar);
        status = text(identity, "", 15, false);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        qr = new ImageView(this);
        qr.setContentDescription("Scan to sign in");
        steps.addView(qr, dp(qrSize), dp(qrSize));
        help = text(steps, "", 16, false);
        address = text(steps, "", 17, true);
        code = text(steps, "", 28, true);
        code.setSaveEnabled(false);
        open = button(steps, "Open activation page", true);
        open.setOnClickListener(v -> {
            if (activation != null) Utils.openLinkExt(this, activation);
        });
        next = button(steps, getString(R.string.yt_offline_retry), true);
        next.setOnClickListener(v -> {
            value = url = activation = null;
            render();
            presenter.onViewInitialized();
        });
        button(steps, getString(android.R.string.cancel), false).setOnClickListener(v -> finish());
        scroll.addView(body);
        setContentView(scroll);
        render();
    }

    private TextView text(LinearLayout parent, String label, int size, boolean strong) {
        TextView view = new TextView(this);
        view.setGravity(Gravity.CENTER);
        view.setText(label);
        view.setTextSize(size);
        view.setTextColor(strong ? Color.WHITE : 0xffc6c7cb);
        if (strong) view.setTypeface(Typeface.DEFAULT_BOLD);
        view.setPadding(dp(8), dp(4), dp(8), dp(4));
        parent.addView(view, -1, -2);
        return view;
    }

    private GradientDrawable pill(int color) {
        GradientDrawable shape = new GradientDrawable();
        shape.setCornerRadius(dp(32));
        shape.setColor(color);
        return shape;
    }

    private TextView button(LinearLayout parent, String label, boolean primary) {
        TextView view = text(parent, label, 16, true);
        view.setMinHeight(dp(48));
        view.setMaxWidth(dp(342));
        view.setMinWidth(dp(224));
        view.setPadding(dp(22), dp(8), dp(22), dp(8));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-2, -2);
        params.topMargin = dp(8);
        view.setLayoutParams(params);
        StateListDrawable background = new StateListDrawable();
        background.addState(new int[]{android.R.attr.state_pressed}, pill(0xffa50029));
        background.addState(new int[]{android.R.attr.state_focused}, pill(0xffd50034));
        background.addState(new int[]{}, pill(primary ? 0xff38393e : 0xff202125));
        view.setBackground(background);
        view.setFocusable(true);
        return view;
    }

    @Override public void showFailure(Throwable failure) {
        showCode(ConnectionFailure.isNetwork(failure)
                ? getString(R.string.yt_ui_offline, getString(R.string.yt_offline_title), getString(R.string.yt_offline_help))
                : ConnectionFailure.message(failure), "");
    }

    @Override public void showCode(String value, String url) { showCode(value, url, url); }

    @Override public void showCode(String value, String url, String full) {
        this.value = value;
        this.url = url;
        activation = TextUtils.isEmpty(url) ? null : TextUtils.isEmpty(full) ? url : full;
        if (activation != null && !activation.startsWith("https://")) activation = null;
        render();
    }

    private void render() {
        boolean loading = value == null;
        boolean ready = !loading && activation != null;
        boolean linked = ready && !activation.equals(url);
        heading.setText(R.string.yt_signin_heading);
        status.setText(loading ? "Getting your sign-in code…" : ready
                ? "Waiting for approval…\nThis screen closes automatically." : "Couldn’t sign in");
        Bitmap image = ready ? activationImage(activation) : null;
        if (image == null) qr.setImageDrawable(null);
        else qr.setImageBitmap(image);
        qr.setVisibility(image == null ? View.GONE : View.VISIBLE);
        help.setText(image == null ? "Open the page and enter this code" : linked
                ? "Scan with another device and approve sign-in.\nOr enter this code at"
                : "Scan with another device or open the link, then enter this code");
        help.setVisibility(ready ? View.VISIBLE : View.GONE);
        address.setText(ready ? url : "");
        address.setVisibility(ready ? View.VISIBLE : View.GONE);
        code.setTextIsSelectable(ready && !tv);
        code.setTextSize(ready ? 28 : 17);
        code.setVisibility(loading ? View.GONE : View.VISIBLE);
        code.setText(value);
        open.setVisibility(ready ? View.VISIBLE : View.GONE);
        next.setVisibility(!loading && !ready ? View.VISIBLE : View.GONE);
        if (tv && !loading) (ready ? open : next).requestFocus();
    }

    static Bitmap activationImage(String link) {
        try {
            BitMatrix matrix = new QRCodeWriter().encode(link, BarcodeFormat.QR_CODE, 512, 512);
            int size = matrix.getWidth();
            int[] pixels = new int[size * size];
            for (int y = 0; y < size; y++)
                for (int x = 0; x < size; x++)
                    pixels[y * size + x] = matrix.get(x, y) ? Color.BLACK : Color.WHITE;
            return Bitmap.createBitmap(pixels, size, size, Bitmap.Config.RGB_565);
        } catch (WriterException | IllegalArgumentException invalid) {
            return null;
        }
    }

    @Override public void close() {
        if (activation != null && presenter != null)
            com.liskovsoft.smartyoutubetv2.tv.ui.browse.SyncMenu.signedIn();
        finish();
    }
    @Override protected void onDestroy() {
        if (presenter != null && presenter.getView() == this) presenter.onViewDestroyed();
        super.onDestroy();
    }
    @Override public void finish() {
        super.finish();
        finishReally();
    }
}
