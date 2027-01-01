package com.liskovsoft.mediaserviceinterfaces.oauth;

/** Device sign-in code and the URL where the user enters it. */
public interface SignInCode {
    String getSignInCode();
    String getSignInUrl();
}
