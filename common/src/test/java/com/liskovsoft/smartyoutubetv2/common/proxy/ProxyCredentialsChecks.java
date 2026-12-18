package com.liskovsoft.smartyoutubetv2.common.proxy;

import java.net.Authenticator;
import java.net.Authenticator.RequestorType;
import java.net.PasswordAuthentication;

/** Run with java -ea in an isolated JVM. No sockets or real credentials. */
public final class ProxyCredentialsChecks {
    private static PasswordAuthentication ask(String host, int port, String protocol, RequestorType type) {
        return Authenticator.requestPasswordAuthentication(host, null, port, protocol, "", "", null, type);
    }

    public static void main(String[] args) {
        String host = "proxy.test";
        ProxyCredentials.configure(host, 8080, false, "fixture", "dummy");
        assert ProxyCredentials.installed();
        assert "fixture".equals(ask("PROXY.TEST", 8080, "https", RequestorType.PROXY).getUserName());
        assert ask(host, 8080, "https", RequestorType.SERVER) == null;
        assert ask("other.test", 8080, "http", RequestorType.PROXY) == null;
        assert ask(host, 8081, "http", RequestorType.PROXY) == null;
        assert ask(null, 8080, "http", RequestorType.PROXY) == null;
        assert ask(host, 8080, "SOCKS5", RequestorType.SERVER) == null;
        ProxyCredentials.configure(host, 1080, true, "second", "dummy");
        assert ask(host, 8080, "https", RequestorType.PROXY) == null;
        assert ask(host, 1080, "https", RequestorType.SERVER) == null;
        assert ask(host, 1080, "https", RequestorType.PROXY) == null;
        assert "second".equals(ask(host, 1080, "SOCKS5", RequestorType.SERVER).getUserName());
        assert ask("other.test", 1080, "SOCKS5", RequestorType.SERVER) == null;
        ProxyCredentials.configure(null, 0, false, null, null);
        assert !ProxyCredentials.installed();
        assert ask(host, 1080, "SOCKS5", RequestorType.SERVER) == null;
        System.out.println("Proxy credential scope and revocation checks passed");
    }
}
