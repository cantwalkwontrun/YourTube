package com.liskovsoft.smartyoutubetv2.common.app.presenters;

/** Distinguishes network failures from other errors when choosing a recovery message. */
public final class ConnectionFailure {
    public static boolean isNetwork(Throwable failure) {
        for (int i=0; failure!=null && i<12; i++,failure=failure.getCause()) {
            if (failure instanceof java.net.UnknownHostException ||
                    failure instanceof java.net.ConnectException ||
                    failure instanceof java.net.NoRouteToHostException ||
                    failure instanceof java.net.SocketTimeoutException) {
                return true;
            }
        }
        return false;
    }

    public static String message(Throwable failure) {
        return isNetwork(failure) ? "Cannot reach YouTube. Check your internet connection and try again."
                : "Could not get a code. Please try again.";
    }
}
