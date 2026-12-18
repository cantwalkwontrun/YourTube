package com.liskovsoft.smartyoutubetv2.common.proxy;

import java.io.UnsupportedEncodingException;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.net.URI;
import java.net.URISyntaxException;

/**
 * http_proxy=http://USERNAME:PASSWORD@PROXYIP:PROXYPORT
 */
public class PasswdURI {
    private final URI mURI;

    public PasswdURI(String uriString) throws URISyntaxException {
        mURI = new URI(uriString);
        if (mURI.getScheme() == null || mURI.getHost() == null || mURI.getPort() < 1 || mURI.getPort() > 65535) {
            throw new IllegalArgumentException("Invalid proxy endpoint");
        }
    }

    static String format(String scheme, String host, int port, String username, String password) {
        try {
            String userInfo = username == null || password == null ? "" : encode(username) + ":" + encode(password) + "@";
            URI endpoint = new URI(scheme, null, host, port, null, null, null);
            if (endpoint.getPort() != port || (!host.equals(endpoint.getHost()) && !("[" + host + "]").equals(endpoint.getHost()))) {
                throw new IllegalArgumentException("Invalid proxy host");
            }
            return scheme + "://" + userInfo + endpoint.getRawAuthority();
        } catch (URISyntaxException invalid) {
            throw new IllegalArgumentException("Invalid proxy endpoint");
        }
    }

    private static String encode(String value) {
        try {
            return URLEncoder.encode(value, "UTF-8").replace("+", "%20");
        } catch (UnsupportedEncodingException impossible) {
            throw new AssertionError(impossible);
        }
    }

    public String getScheme() {
        return mURI.getScheme();
    }

    public String getHost() {
        return mURI.getHost();
    }

    public int getPort() {
        return mURI.getPort();
    }

    public String getUsername() {
        return credential(true);
    }

    public String getPassword() {
        return credential(false);
    }

    private String credential(boolean username) {
        String info = mURI.getRawUserInfo();
        if (info == null) return null;
        int separator = info.indexOf(':');
        if (separator < 0) return null;
        String field = username ? info.substring(0, separator) : info.substring(separator + 1);
        try {
            // Legacy entries contain literal plus signs, not form-encoded spaces.
            return URLDecoder.decode(field.replace("+", "%2B"), "UTF-8");
        } catch (UnsupportedEncodingException impossible) {
            throw new AssertionError(impossible);
        }
    }
}
