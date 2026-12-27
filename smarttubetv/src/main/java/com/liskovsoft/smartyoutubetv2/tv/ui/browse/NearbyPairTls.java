package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.content.Context;
import android.os.Build;
import android.security.KeyPairGeneratorSpec;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import java.math.BigInteger;
import java.net.Socket;
import java.security.KeyPairGenerator;
import java.security.KeyStore;
import java.security.Principal;
import java.security.PrivateKey;
import java.security.cert.CertificateException;
import java.security.cert.X509Certificate;
import java.util.Calendar;
import java.util.Locale;
import javax.net.ssl.KeyManager;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.TrustManager;
import javax.net.ssl.X509ExtendedKeyManager;
import javax.net.ssl.X509TrustManager;
import javax.security.auth.x500.X500Principal;
import okio.ByteString;

/** Each install owns its TLS key. The peer certificate pin is conveyed by the invitation. */
final class NearbyPairTls {
    private static final String ALIAS = "yourtube.pair.ec.v1";
    final String pin;
    final SSLContext server;

    NearbyPairTls(PrivateKey key, X509Certificate cert) throws Exception {
        pin = fingerprint(cert);
        server = SSLContext.getInstance("TLS");
        server.init(new KeyManager[]{new Identity(key,cert)}, null, null);
    }

    @SuppressWarnings("deprecation")
    static synchronized NearbyPairTls load(Context context) throws Exception {
        KeyStore store = KeyStore.getInstance("AndroidKeyStore");
        store.load(null);
        if (!store.containsAlias(ALIAS)) {
            Calendar from = Calendar.getInstance(Locale.US);
            from.add(Calendar.YEAR,-1);
            Calendar to = Calendar.getInstance(Locale.US);
            to.add(Calendar.YEAR,25);
            X500Principal name = new X500Principal("CN=YourTube");
            // Android 5 registers the generator under RSA and uses the spec to select EC.
            KeyPairGenerator generator = KeyPairGenerator.getInstance(
                    Build.VERSION.SDK_INT >= 23 ? "EC" : "RSA","AndroidKeyStore");
            if (Build.VERSION.SDK_INT >= 23) {
                generator.initialize(new KeyGenParameterSpec.Builder(ALIAS,KeyProperties.PURPOSE_SIGN | KeyProperties.PURPOSE_VERIFY)
                        .setKeySize(256).setCertificateSubject(name)
                        .setCertificateNotBefore(from.getTime()).setCertificateNotAfter(to.getTime())
                        .setDigests(KeyProperties.DIGEST_SHA256, KeyProperties.DIGEST_SHA384, KeyProperties.DIGEST_SHA512,
                                KeyProperties.DIGEST_NONE)
                        .build());
            } else {
                // The API 21 builder accepts "EC". This constant is inlined by javac,
                // so Android 5 never loads the API 23 KeyProperties class.
                @android.annotation.SuppressLint("InlinedApi")
                final String ec=KeyProperties.KEY_ALGORITHM_EC;
                generator.initialize(new KeyPairGeneratorSpec.Builder(context)
                        .setAlias(ALIAS).setKeyType(ec).setKeySize(256).setSubject(name).setSerialNumber(BigInteger.ONE)
                        .setStartDate(from.getTime()).setEndDate(to.getTime()).build());
            }
            generator.generateKeyPair();
        }
        PrivateKey key=(PrivateKey)store.getKey(ALIAS,null);
        X509Certificate cert=(X509Certificate)store.getCertificate(ALIAS);
        if(key==null || cert==null)throw new java.security.KeyStoreException("TV pairing identity unavailable");
        return new NearbyPairTls(key,cert);
    }

    static void handshake(SSLSocket socket) throws java.io.IOException {
        socket.setSoTimeout(7000);
        socket.setEnabledProtocols(new String[]{"TLSv1.2"});
        socket.setEnabledCipherSuites(new String[]{"TLS_ECDHE_ECDSA_WITH_AES_128_GCM_SHA256"});
        socket.startHandshake();
    }

    private static String fingerprint(X509Certificate cert) throws CertificateException {
        return ByteString.of(cert.getEncoded()).sha256().hex();
    }

    // These self-signed peer certificates must match the exact SHA-256 pin from the invitation.
    // System CAs cannot authenticate this local peer.
    @android.annotation.SuppressLint("CustomX509TrustManager")
    static SSLContext client(String expected) throws Exception {
        SSLContext context = SSLContext.getInstance("TLS");
        context.init(null,new TrustManager[]{new X509TrustManager() {
            @Override public void checkServerTrusted(X509Certificate[] chain,String authType) throws CertificateException {
                if (chain == null || chain.length == 0 || !expected.equals(fingerprint(chain[0]))) {
                    throw new CertificateException("Unexpected YourTube peer");
                }
                chain[0].checkValidity();
            }
            @Override public void checkClientTrusted(X509Certificate[] chain,String type) throws CertificateException {
                throw new CertificateException("Not a server");
            }
            @Override public X509Certificate[] getAcceptedIssuers(){return new X509Certificate[0];}
        }},null);
        return context;
    }

    private static final class Identity extends X509ExtendedKeyManager {
        private final PrivateKey key;
        private final X509Certificate cert;

        Identity(PrivateKey key, X509Certificate cert) { this.key=key;this.cert=cert; }
        @Override public String[] getClientAliases(String type,Principal[] issuers){return null;}
        @Override public String chooseClientAlias(String[] types,Principal[] issuers,Socket socket){return null;}
        @Override public String[] getServerAliases(String type,Principal[] issuers){
            return "EC".equals(type) ? new String[]{ALIAS} : null;
        }
        @Override public String chooseServerAlias(String type,Principal[] issuers,Socket socket){
            return "EC".equals(type) ? ALIAS : null;
        }
        @Override public X509Certificate[] getCertificateChain(String alias){
            return ALIAS.equals(alias) ? new X509Certificate[]{cert} : null;
        }
        @Override public PrivateKey getPrivateKey(String alias){return ALIAS.equals(alias) ? key : null;}
    }
}
