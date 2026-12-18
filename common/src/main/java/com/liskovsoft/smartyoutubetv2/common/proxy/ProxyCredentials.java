package com.liskovsoft.smartyoutubetv2.common.proxy;

import java.net.Authenticator;
import java.net.PasswordAuthentication;

/** Only the active proxy may request its password, never an origin server. */
final class ProxyCredentials extends Authenticator {
    private static volatile ProxyCredentials active;
    private final String host;
    private final int port;
    private final boolean socks;
    private volatile PasswordAuthentication credentials;

    private ProxyCredentials(String host, int port, boolean socks, String user, String password) {
        this.host = host;
        this.port = port;
        this.socks = socks;
        credentials = new PasswordAuthentication(user, password.toCharArray());
    }

    static boolean installed() {
        return active != null;
    }

    static synchronized void configure(String host, int port, boolean socks, String user, String password) {
        // Revoke the previous instance even if another library has replaced the default.
        if (active != null) {
            active.credentials = null;
            active = null;
        }
        if (host != null && user != null && password != null) {
            ProxyCredentials next = new ProxyCredentials(host, port, socks, user, password);
            Authenticator.setDefault(next);
            active = next;
        }
    }

    @Override
    protected PasswordAuthentication getPasswordAuthentication() {
        if (getRequestingPort() != port || !host.equalsIgnoreCase(getRequestingHost())) return null;
        String protocol = getRequestingProtocol();
        // Java SOCKS sockets can report SERVER for their SOCKS5 handshake.
        boolean socksRequest = "SOCKS5".equalsIgnoreCase(protocol) || "SOCKS4".equalsIgnoreCase(protocol)
                || "SOCKS".equalsIgnoreCase(protocol);
        if (socks != socksRequest || (!socks && getRequestorType() != RequestorType.PROXY)) return null;
        return credentials;
    }
}
