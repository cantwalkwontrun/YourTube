package com.liskovsoft.smartyoutubetv2.common.app.views;

public interface SignInView {
    void showCode(String userCode, String signInUrl);
    void showCode(String userCode, String signInUrl, String fullSignInUrl);
    default void showFailure(Throwable failure) {
        showCode(com.liskovsoft.smartyoutubetv2.common.app.presenters.ConnectionFailure.message(failure), "");
    }
    void close();
}
