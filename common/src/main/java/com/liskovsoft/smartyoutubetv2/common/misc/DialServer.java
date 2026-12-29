package com.liskovsoft.smartyoutubetv2.common.misc;

import android.content.Context;
import android.net.wifi.WifiManager;
import android.os.Build;

import com.liskovsoft.mediaserviceinterfaces.RemoteControlService;
import com.liskovsoft.sharedutils.mylogger.Log;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.UnsupportedEncodingException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.MulticastSocket;
import java.net.NetworkInterface;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketException;
import java.net.URLDecoder;
import java.util.Collections;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Semaphore;

/**
 * Minimal DIAL server (http://www.dial-multiscreen.org) that makes the app show up in the cast dialog of
 * YouTube senders on the same network, the way smart TVs do.
 *
 * <p>The sender finds us with an SSDP M-SEARCH for {@link #DIAL_ST}, reads the device description
 * (which carries the {@code Application-URL} header) and the state of the "YouTube" app, and launches it with
 * {@code POST /apps/YouTube} and a body of {@code pairingCode=...&theme=cl&dialLaunch=watch|browse}.
 * We register that pairing code for our lounge screen, after which the sender controls us through the lounge
 * session the app already listens to for "Link with TV code".
 */
public class DialServer {
    private static final String TAG = DialServer.class.getSimpleName();
    private static final String SSDP_ADDRESS = "239.255.255.250";
    private static final int SSDP_PORT = 1900;
    private static final String DIAL_ST = "urn:dial-multiscreen-org:service:dial:1";
    private static final String APP_NAME = "YouTube";
    private static final int HTTP_PORT = 8090;
    private static final int MAX_BODY_SIZE = 16 * 1024;
    private static final int MAX_HEADER_SIZE = 8 * 1024;
    private static final int MAX_LINE_SIZE = 2 * 1024;
    private static final int MAX_CLIENTS = 8;
    private static final int MAX_PAIRINGS = 2;
    private static DialServer sInstance;

    private final Context mContext;
    private final String mUdn;
    private final String mFriendlyName;
    private final RemoteControlService mRemoteControlService;
    private final Runnable mOnLaunch;
    private WifiManager.MulticastLock mMulticastLock;
    private volatile MulticastSocket mSsdpSocket;
    private volatile ServerSocket mHttpSocket;
    private volatile boolean mRunning;
    private volatile boolean mAppRunning;
    private final Semaphore mClients = new Semaphore(MAX_CLIENTS);
    private final Semaphore mPairings = new Semaphore(MAX_PAIRINGS);
    private final Set<Socket> mActiveClients = Collections.newSetFromMap(new ConcurrentHashMap<Socket, Boolean>());

    public interface Factory {
        DialServer create();
    }

    public DialServer(Context context, String udn, String friendlyName, RemoteControlService remoteControlService, Runnable onLaunch) {
        mContext = context.getApplicationContext();
        mUdn = udn;
        mFriendlyName = friendlyName;
        mRemoteControlService = remoteControlService;
        mOnLaunch = onLaunch;
    }

    private static Factory requested;
    private static int attempts;
    private static final android.os.Handler handler = new android.os.Handler(android.os.Looper.getMainLooper());
    private static final Runnable retry = DialServer::startIfRequested;

    public static synchronized void startStop(boolean enable, Factory factory) {
        boolean alreadyEnabled = requested != null;
        requested = enable ? factory : null;
        // Service starts and wake broadcasts refresh the factory without bypassing backoff
        // or replenishing exhausted retries. A network change or re-enable starts a new run.
        if (enable && alreadyEnabled) return;
        handler.removeCallbacks(retry);
        attempts = 0;
        if (!enable && android.os.Build.VERSION.SDK_INT >= 24) Networks.close();
        if (!enable && sInstance != null) {
            sInstance.stop();
            sInstance = null;
        }
        startIfRequested();
    }

    private static synchronized void startIfRequested() {
        if (requested == null || sInstance != null) return;
        sInstance = requested.create();
        try {
            if (android.os.Build.VERSION.SDK_INT >= 24) Networks.watch(sInstance.mContext);
            sInstance.start();
        } catch (RuntimeException failure) {
            sInstance.workerFailed();
        }
    }

    @android.annotation.TargetApi(24)
    private static final class Networks extends android.net.ConnectivityManager.NetworkCallback {
        private static Networks watcher;
        private final android.net.ConnectivityManager manager;

        private Networks(Context context) {
            manager = (android.net.ConnectivityManager) context.getSystemService(Context.CONNECTIVITY_SERVICE);
        }

        static void watch(Context context) {
            if (watcher != null) return;
            Networks next = new Networks(context);
            try {
                next.manager.registerDefaultNetworkCallback(next);
                watcher = next;
            } catch (RuntimeException ignored) {
                // Discovery can still run on boxes without network callbacks.
            }
        }

        static void close() {
            if (watcher == null) return;
            try { watcher.manager.unregisterNetworkCallback(watcher); }
            catch (RuntimeException ignored) { }
            watcher = null;
        }

        @Override public void onAvailable(android.net.Network network) { changed(); }
        @Override public void onLost(android.net.Network network) { changed(); }

        private void changed() {
            synchronized (DialServer.class) {
                if (watcher != this || requested == null) return;
                handler.removeCallbacks(retry);
                attempts = 0;
                if (sInstance != null) sInstance.stop();
                sInstance = null;
                handler.postDelayed(retry, 500);
            }
        }
    }

    private void workerFailed() {
        synchronized (DialServer.class) {
            if (!mRunning || sInstance != this) return;
            stop();
            sInstance = null;
            if (requested != null && attempts < 5) handler.postDelayed(retry, 1000L << attempts++);
        }
    }

    private void start() {
        mRunning = true;

        WifiManager wifiManager = (WifiManager) mContext.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
        if (wifiManager != null) {
            mMulticastLock = wifiManager.createMulticastLock(TAG);
            mMulticastLock.setReferenceCounted(false);
            mMulticastLock.acquire();
        }

        Thread httpThread = new Thread(this::runHttp, "DialHttp");
        httpThread.setDaemon(true);
        httpThread.start();

        Thread ssdpThread = new Thread(this::runSsdp, "DialSsdp");
        ssdpThread.setDaemon(true);
        ssdpThread.start();
    }

    private void stop() {
        mRunning = false;
        closeQuietly(mSsdpSocket);
        for (Socket client : mActiveClients) closeQuietly(client);
        if (mHttpSocket != null) {
            try {
                mHttpSocket.close();
            } catch (IOException ignored) {
            }
        }
        if (mMulticastLock != null && mMulticastLock.isHeld()) {
            mMulticastLock.release();
        }
    }

    // SSDP

    private void runSsdp() {
        try {
            mSsdpSocket = new MulticastSocket(null);
            mSsdpSocket.setReuseAddress(true);
            mSsdpSocket.bind(new InetSocketAddress(SSDP_PORT));
            mSsdpSocket.joinGroup(InetAddress.getByName(SSDP_ADDRESS));
            Log.d(TAG, "SSDP listening");

            byte[] buffer = new byte[2048];
            while (mRunning) {
                DatagramPacket packet = new DatagramPacket(buffer, buffer.length);
                mSsdpSocket.receive(packet);
                String request = new String(packet.getData(), 0, packet.getLength(), "UTF-8");
                if (!request.startsWith("M-SEARCH")) {
                    continue;
                }
                String st = getHeader(request, "ST");
                if (!DIAL_ST.equals(st) && !"ssdp:all".equals(st)) {
                    continue;
                }
                answerSearch(packet.getAddress(), packet.getPort());
            }
        } catch (IOException e) {
            if (mRunning) {
                Log.e(TAG, "SSDP error: %s", e.getMessage());
            }
        } finally {
            closeQuietly(mSsdpSocket);
            workerFailed();
        }
    }

    private void answerSearch(InetAddress address, int port) throws UnsupportedEncodingException {
        String ip;
        try (DatagramSocket route = new DatagramSocket()) {
            route.connect(address, port);
            ip = route.getLocalAddress().getHostAddress();
        } catch (SocketException | IllegalArgumentException e) {
            return;
        }
        if (ip == null) {
            return;
        }
        String response = "HTTP/1.1 200 OK\r\n" +
                "CACHE-CONTROL: max-age=1800\r\n" +
                "EXT:\r\n" +
                "LOCATION: http://" + ip + ":" + HTTP_PORT + "/dd.xml\r\n" +
                "SERVER: Linux/" + Build.VERSION.RELEASE + " UPnP/1.0 YourTube/1.0\r\n" +
                "ST: " + DIAL_ST + "\r\n" +
                "USN: uuid:" + mUdn + "::" + DIAL_ST + "\r\n" +
                "BOOTID.UPNP.ORG: 1\r\n" +
                "\r\n";
        byte[] data = response.getBytes("UTF-8");
        try (DatagramSocket socket = new DatagramSocket()) {
            socket.send(new DatagramPacket(data, data.length, address, port));
        } catch (IOException e) {
            Log.e(TAG, "SSDP reply failed: %s", e.getMessage());
        }
    }

    // HTTP

    private void runHttp() {
        try {
            mHttpSocket = new ServerSocket();
            mHttpSocket.setReuseAddress(true);
            mHttpSocket.bind(new InetSocketAddress(HTTP_PORT));
            Log.d(TAG, "HTTP listening on %s", HTTP_PORT);
            while (mRunning) {
                Socket client = mHttpSocket.accept();
                if (!mRunning || !mClients.tryAcquire()) {
                    closeQuietly(client);
                    continue;
                }
                mActiveClients.add(client);
                Thread thread = new Thread(() -> {
                    try { handle(client); }
                    finally {
                        mActiveClients.remove(client);
                        mClients.release();
                    }
                }, "DialClient");
                thread.setDaemon(true);
                try { thread.start(); }
                catch (RuntimeException failed) {
                    mActiveClients.remove(client);
                    mClients.release();
                    closeQuietly(client);
                }
            }
        } catch (IOException e) {
            if (mRunning) {
                Log.e(TAG, "HTTP error: %s", e.getMessage());
            }
        } finally {
            if (mHttpSocket != null) try { mHttpSocket.close(); } catch (IOException ignored) {}
            workerFailed();
        }
    }

    private void handle(Socket client) {
        try (Socket socket = client) {
            if (!mRunning) return;
            // Bound the whole request as well as the wait between reads.
            long started = android.os.SystemClock.elapsedRealtime();
            InputStream in = new java.io.BufferedInputStream(new java.io.FilterInputStream(socket.getInputStream()) {
                @Override public int read(byte[] data, int offset, int length) throws IOException {
                    long remaining = 10_000L - (android.os.SystemClock.elapsedRealtime() - started);
                    if (remaining <= 0) throw new java.net.SocketTimeoutException();
                    socket.setSoTimeout((int) Math.min(remaining, 5_000L));
                    return super.read(data, offset, length);
                }
            });
            String requestLine = readLine(in, MAX_LINE_SIZE);
            if (requestLine == null) {
                return;
            }
            String[] parts = requestLine.split(" ");
            if (parts.length < 2) {
                return;
            }
            String method = parts[0];
            String path = parts[1];
            int contentLength = 0;
            String line;
            int headerBytes = requestLine.getBytes("UTF-8").length + 2;
            boolean hasLength = false;
            while ((line = readLine(in, MAX_LINE_SIZE)) != null && !line.isEmpty()) {
                headerBytes += line.getBytes("UTF-8").length + 2;
                if (headerBytes > MAX_HEADER_SIZE) return;
                int colon = line.indexOf(':');
                if (colon > 0 && line.substring(0, colon).trim().equalsIgnoreCase("Transfer-Encoding")) return;
                if (colon > 0 && line.substring(0, colon).trim().equalsIgnoreCase("Content-Length")) {
                    if (hasLength) return;
                    hasLength = true;
                    try {
                        contentLength = Integer.parseInt(line.substring(colon + 1).trim());
                    } catch (NumberFormatException ignored) {
                        return;
                    }
                }
            }
            if (line == null || contentLength < 0 || contentLength > MAX_BODY_SIZE) return;
            String body = "";
            if (contentLength > 0) {
                byte[] bytes = new byte[contentLength];
                int read = 0;
                while (read < contentLength) {
                    int count = in.read(bytes, read, contentLength - read);
                    if (count < 0) {
                        return;
                    }
                    read += count;
                }
                body = new String(bytes, "UTF-8");
            }

            OutputStream out = socket.getOutputStream();
            if (!mRunning) return;
            String ip = socket.getLocalAddress().getHostAddress();
            String base = "http://" + ip + ":" + HTTP_PORT;
            String appPath = "/apps/" + APP_NAME;

            if ("GET".equals(method) && path.startsWith("/dd.xml")) {
                respond(out, "200 OK", "text/xml; charset=utf-8", deviceDescription(),
                        Collections.singletonMap("Application-URL", base + "/apps/"));
            } else if ("GET".equals(method) && stripSlash(path).equals(appPath)) {
                respond(out, "200 OK", "text/xml; charset=utf-8", appStatus(), null);
            } else if ("POST".equals(method) && stripSlash(path).equals(appPath)) {
                String pairingCode = parseForm(body).get("pairingCode");
                mAppRunning = true;
                respond(out, "201 Created", null, null, Collections.singletonMap("Location", base + appPath + "/run"));
                onLaunch(pairingCode);
            } else if ("DELETE".equals(method) && path.startsWith(appPath)) {
                mAppRunning = false;
                respond(out, "200 OK", null, null, null);
            } else {
                respond(out, "404 Not Found", null, null, null);
            }
        } catch (IOException e) {
            Log.d(TAG, "HTTP client error: %s", e.getMessage());
        }
    }

    private void onLaunch(String pairingCode) {
        Log.d(TAG, "Launch requested, pairing code present: %s", pairingCode != null);
        if (pairingCode == null) {
            return;
        }
        if (!mPairings.tryAcquire()) return;
        Thread thread = new Thread(() -> {
            try {
                if (mRunning && mRemoteControlService.registerPairingCode(pairingCode) && mRunning && mOnLaunch != null) {
                    mOnLaunch.run();
                }
            } finally {
                mPairings.release();
            }
        }, "DialPairing");
        thread.setDaemon(true);
        try { thread.start(); }
        catch (RuntimeException failed) { mPairings.release(); }
    }

    private String deviceDescription() {
        return "<?xml version=\"1.0\"?>\n" +
                "<root xmlns=\"urn:schemas-upnp-org:device-1-0\">\n" +
                "  <specVersion><major>1</major><minor>0</minor></specVersion>\n" +
                "  <device>\n" +
                "    <deviceType>urn:dial-multiscreen-org:device:dial:1</deviceType>\n" +
                "    <friendlyName>" + escapeXml(com.liskovsoft.youtubeapi.lounge.CastName.get(mContext,mFriendlyName)) + "</friendlyName>\n" +
                "    <manufacturer>SmartTube</manufacturer>\n" +
                "    <modelName>" + escapeXml(Build.MODEL) + "</modelName>\n" +
                "    <UDN>uuid:" + mUdn + "</UDN>\n" +
                "  </device>\n" +
                "</root>";
    }

    private String appStatus() {
        return "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n" +
                "<service xmlns=\"urn:dial-multiscreen-org:schemas:dial\" dialVer=\"1.7\">\n" +
                "  <name>" + APP_NAME + "</name>\n" +
                "  <options allowStop=\"false\"/>\n" +
                "  <state>" + (mAppRunning ? "running" : "stopped") + "</state>\n" +
                "</service>";
    }

    private static void respond(OutputStream out, String status, String contentType, String body, Map<String, String> headers) throws IOException {
        byte[] data = body != null ? body.getBytes("UTF-8") : new byte[0];
        StringBuilder head = new StringBuilder("HTTP/1.1 ").append(status).append("\r\n");
        if (headers != null) {
            for (Map.Entry<String, String> header : headers.entrySet()) {
                head.append(header.getKey()).append(": ").append(header.getValue()).append("\r\n");
            }
        }
        if (contentType != null) {
            head.append("Content-Type: ").append(contentType).append("\r\n");
        }
        head.append("Content-Length: ").append(data.length).append("\r\n");
        head.append("Connection: close\r\n\r\n");
        out.write(head.toString().getBytes("UTF-8"));
        out.write(data);
        out.flush();
    }

    // Helpers

    static String readLine(InputStream in, int limit) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        int value;
        while ((value = in.read()) != -1) {
            if (value == '\n') {
                byte[] line = bytes.toByteArray();
                int length = line.length;
                if (length > 0 && line[length - 1] == '\r') length--;
                return new String(line, 0, length, "UTF-8");
            }
            if (bytes.size() >= limit) throw new IOException("DIAL header line too long");
            bytes.write(value);
        }
        return null;
    }

    private static String getHeader(String message, String name) {
        for (String line : message.split("\r\n")) {
            int colon = line.indexOf(':');
            if (colon > 0 && line.substring(0, colon).trim().equalsIgnoreCase(name)) {
                return line.substring(colon + 1).trim();
            }
        }
        return null;
    }

    private static Map<String, String> parseForm(String body) {
        Map<String, String> result = new HashMap<>();
        for (String pair : body.split("&")) {
            int eq = pair.indexOf('=');
            if (eq <= 0) {
                continue;
            }
            try {
                result.put(URLDecoder.decode(pair.substring(0, eq), "UTF-8"), URLDecoder.decode(pair.substring(eq + 1), "UTF-8"));
            } catch (Exception ignored) {
            }
        }
        return result;
    }

    private static String stripSlash(String path) {
        int query = path.indexOf('?');
        if (query >= 0) {
            path = path.substring(0, query);
        }
        return path.endsWith("/") ? path.substring(0, path.length() - 1) : path;
    }

    private static String escapeXml(String value) {
        if (value == null) {
            return "";
        }
        return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }

    private static void closeQuietly(DatagramSocket socket) {
        if (socket != null && !socket.isClosed()) {
            socket.close();
        }
    }

    private static void closeQuietly(Socket socket) {
        if (socket != null) try { socket.close(); } catch (IOException ignored) { }
    }
}
