package com.liskovsoft.smartyoutubetv2.common.proxy;

import android.content.Context;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.EditText;
import android.widget.RadioGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.RequiresApi;
import com.liskovsoft.smartyoutubetv2.common.utils.YourTubeDialog;
import com.liskovsoft.sharedutils.helpers.Helpers;
import com.liskovsoft.sharedutils.helpers.KeyHelpers;
import java.net.InetSocketAddress;
import okhttp3.Credentials;
import com.liskovsoft.smartyoutubetv2.common.R;
import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

import java.io.IOException;
import java.util.ArrayList;

public class WebProxyDialog {
    private final Context mContext;
    private YourTubeDialog mProxyConfigDialog;
    private final ProxyManager mProxyManager;
    private final Handler mProxyTestHandler;
    private final ArrayList<Call> mUrlTests;
    private int mNumTests;

    public WebProxyDialog(Context context) {
        mContext = context;
        mProxyManager = new ProxyManager(mContext);
        mProxyTestHandler = new Handler(Looper.getMainLooper());
        mUrlTests = new ArrayList<>();
    }

    public boolean isSupported() {
        return mProxyManager.isProxySupported();
    }

    public boolean isEnabled() {
        return mProxyManager.isProxyEnabled();
    }

    public void enable(boolean checked) {
        enable(checked, () -> {});
    }

    public void enable(boolean checked, Runnable onApplied) {
        if (!isSupported()) return;
        if (checked) {
            showProxyConfigDialog(onApplied);
        } else {
            mProxyManager.saveProxyInfoToPrefs(null, false);
            mProxyManager.configureSystemProxy();
            onApplied.run();
        }
    }

    protected void appendStatusMessage(String msgFormat, Object ...args) {
        TextView statusView = mProxyConfigDialog.findViewById(R.id.proxy_config_message);
        String message = String.format(msgFormat, args);
        if (statusView.getText().toString().isEmpty())
            statusView.append(message);
        else
            statusView.append("\n"+message);
    }

    protected void appendStatusMessage(int resId, Object ...args) {
        appendStatusMessage(mContext.getString(resId), args);
    }

    protected Proxy validateProxyConfigFields() {
        boolean isConfigValid = true;
        int proxyTypeId = ((RadioGroup) mProxyConfigDialog.findViewById(R.id.proxy_type)).getCheckedRadioButtonId();
        if (proxyTypeId == -1) {
            isConfigValid = false;
            appendStatusMessage(R.string.proxy_type_invalid);
            mProxyConfigDialog.findViewById(R.id.proxy_type_http).requestFocus();
        }
        String proxyHost = ((EditText) mProxyConfigDialog.findViewById(R.id.proxy_host)).getText().toString().trim();
        try {
            if (proxyHost.isEmpty()) throw new IllegalArgumentException();
            PasswdURI.format("http", proxyHost, 1, null, null);
        } catch (IllegalArgumentException invalidHost) {
            isConfigValid = false;
            appendStatusMessage(R.string.proxy_host_invalid);
        }
        String proxyPortString = ((EditText) mProxyConfigDialog.findViewById(R.id.proxy_port)).getText().toString();
        int proxyPort = proxyPortString.isEmpty() ? 0 : Helpers.parseInt(proxyPortString);
        if (proxyPort <= 0 || proxyPort > 65535) {
            isConfigValid = false;
            appendStatusMessage(R.string.proxy_port_invalid);
        }
        String proxyUser = ((EditText) mProxyConfigDialog.findViewById(R.id.proxy_username)).getText().toString();
        String proxyPassword = ((EditText) mProxyConfigDialog.findViewById(R.id.proxy_password)).getText().toString();
        if (proxyUser.isEmpty() != proxyPassword.isEmpty()) {
            isConfigValid = false;
            appendStatusMessage(R.string.proxy_credentials_invalid);
        }
        if (!isConfigValid) {
            return null;
        }
        Proxy.Type proxyType = proxyTypeId == R.id.proxy_type_http ? Proxy.Type.HTTP : Proxy.Type.SOCKS;
        return new Proxy(proxyType, PasswdInetSocketAddress.createUnresolved(proxyHost, proxyPort, proxyUser, proxyPassword));
    }

    @RequiresApi(19)
    protected void testProxyConnections() {
        Proxy proxy = validateProxyConfigFields();
        if (proxy == null) {
            appendStatusMessage(R.string.proxy_test_aborted);
            return;
        }

        // Keep the draft out of app preferences, system properties and the shared client.
        PasswdInetSocketAddress address = (PasswdInetSocketAddress) proxy.address();
        boolean http = proxy.type() == Proxy.Type.HTTP;
        if (!http && (ProxyManager.hasInstalledCredentials() || address.getUsername() != null || System.getProperty("socksProxyUser") != null ||
                System.getProperty("http.proxyUser") != null)) {
            appendStatusMessage("Cannot test SOCKS with credentials in isolation.");
            return;
        }
        java.net.Proxy route = new java.net.Proxy(http ? java.net.Proxy.Type.HTTP : java.net.Proxy.Type.SOCKS,
                InetSocketAddress.createUnresolved(address.getHostString(), address.getPort()));
        OkHttpClient.Builder client = new OkHttpClient.Builder().proxy(route);
        if (http && address.getUsername() != null) {
            client.proxyAuthenticator((connection, response) -> {
                if (response.request().header("Proxy-Authorization") != null) return null;
                return response.request().newBuilder().header("Proxy-Authorization",
                        Credentials.basic(address.getUsername(), address.getPassword())).build();
            });
        }
        OkHttpClient okHttpClient = client.build();
        String[] testUrls = mContext.getString(R.string.proxy_test_urls).split("\n");
        for (String urlString: testUrls) {
            int serialNo = ++ mNumTests;
            Request request = new Request.Builder().url(urlString).head().build();
            appendStatusMessage(R.string.proxy_test_start, serialNo, urlString);
            Call call = okHttpClient.newCall(request);
            call.enqueue(new Callback() {
                @Override
                public void onFailure(@NonNull Call call, @NonNull IOException e) {
                    postResult(call, R.string.proxy_test_error, serialNo, e);
                }

                @Override
                public void onResponse(@NonNull Call call, @NonNull Response response) {
                    try (Response ignored = response) {
                        String protocol = response.protocol().toString().toUpperCase(java.util.Locale.ROOT);
                        int code = response.code();
                        String status = response.message();
                        postResult(call, R.string.proxy_test_status,
                                serialNo, protocol, code, status.isEmpty() ? "OK" : status);
                    }
                }
            });
            mUrlTests.add(call);
        }
    }

    private void postResult(Call call, int message, Object... args) {
        mProxyTestHandler.post(() -> {
            if (mUrlTests.remove(call) && mProxyConfigDialog.isShowing()) {
                appendStatusMessage(message, args);
            }
        });
    }

    private void cancelTests() {
        for (Call call : mUrlTests) call.cancel();
        mUrlTests.clear();
    }

    @RequiresApi(api = Build.VERSION_CODES.KITKAT)
    protected void showProxyConfigDialog(Runnable onApplied) {
        YourTubeDialog.Builder builder = new YourTubeDialog.Builder(mContext);
        LayoutInflater inflater = LayoutInflater.from(mContext);
        View contentView = inflater.inflate(R.layout.web_proxy_dialog, new android.widget.LinearLayout(mContext), false);

        KeyHelpers.fixShowKeyboard(
                contentView.findViewById(R.id.proxy_host),
                contentView.findViewById(R.id.proxy_port),
                contentView.findViewById(R.id.proxy_username),
                contentView.findViewById(R.id.proxy_password)
        );

        if (mProxyManager.getProxyType() == Proxy.Type.DIRECT) {
            ((EditText) contentView.findViewById(R.id.proxy_host)).setText("");
            ((EditText) contentView.findViewById(R.id.proxy_port)).setText("");
            ((RadioGroup) contentView.findViewById(R.id.proxy_type)).clearCheck();
        } else {
            ((EditText) contentView.findViewById(R.id.proxy_host)).setText(mProxyManager.getProxyHost());
            ((EditText) contentView.findViewById(R.id.proxy_port)).setText(String.valueOf(mProxyManager.getProxyPort()));
            ((EditText) contentView.findViewById(R.id.proxy_username)).setText(mProxyManager.getProxyUsername());
            ((EditText) contentView.findViewById(R.id.proxy_password)).setText(mProxyManager.getProxyPassword());
            int proxyTypeId = mProxyManager.getProxyType() == Proxy.Type.HTTP ? R.id.proxy_type_http : R.id.proxy_type_socks;
            ((RadioGroup) contentView.findViewById(R.id.proxy_type)).check(proxyTypeId);
        }

        // keep empty, will override below.
        // https://stackoverflow.com/a/15619098/5379584
        mProxyConfigDialog = builder
                .setTitle(R.string.proxy_settings_title)
                .setView(contentView)
                .setNeutralButton(R.string.proxy_test_btn, (dialog, which) -> { })
                .setPositiveButton(android.R.string.ok, (dialog, which) -> { })
                .setNegativeButton(android.R.string.cancel, (dialog, which) -> { })
                .create();

        mNumTests = 0;
        mProxyConfigDialog.show();

        mProxyConfigDialog.getButton(YourTubeDialog.BUTTON_POSITIVE).setOnClickListener((view) -> {
            cancelTests();
            ((TextView) mProxyConfigDialog.findViewById(R.id.proxy_config_message)).setText("");
            Proxy proxy = validateProxyConfigFields();
            if (proxy == null) {
                appendStatusMessage(R.string.proxy_application_aborted);
            } else {
                mProxyManager.saveProxyInfoToPrefs(proxy, true);
                mProxyManager.configureSystemProxy();
                onApplied.run();
                mProxyConfigDialog.dismiss();
            }
        });

        mProxyConfigDialog.getButton(YourTubeDialog.BUTTON_NEUTRAL).setOnClickListener((view) -> {
            cancelTests();
            ((TextView) mProxyConfigDialog.findViewById(R.id.proxy_config_message)).setText("");
            testProxyConnections();
        });

        mProxyConfigDialog.setOnDismissListener(dialog -> cancelTests());
    }
}
