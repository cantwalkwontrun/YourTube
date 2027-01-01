package com.liskovsoft.smartyoutubetv2.common.app.models.errors;

/** Keeps the recovery action with the error text shown by a browse section. */
public interface ErrorFragmentData {
    void onAction();
    String getMessage();
    String getActionText();
}
