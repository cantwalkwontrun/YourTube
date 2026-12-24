package com.liskovsoft.youtubeapi.lounge;

import com.liskovsoft.mediaserviceinterfaces.RemoteControlService;
import com.liskovsoft.sharedutils.helpers.AppInfoHelpers;
import com.liskovsoft.sharedutils.mylogger.Log;
import com.liskovsoft.sharedutils.prefs.GlobalPreferences;
import com.liskovsoft.googlecommon.common.converters.jsonpath.typeadapter.JsonPathTypeAdapter;
import com.liskovsoft.googlecommon.common.helpers.RetrofitHelper;
import com.liskovsoft.googlecommon.common.helpers.ServiceHelper;
import com.liskovsoft.youtubeapi.lounge.models.bind.ScreenIdV2;
import com.liskovsoft.youtubeapi.lounge.models.commands.CommandItem;
import com.liskovsoft.youtubeapi.lounge.models.commands.CommandList;
import com.liskovsoft.youtubeapi.lounge.models.commands.PlaylistParams;
import com.liskovsoft.youtubeapi.lounge.models.bind.PairingCodeV2;
import com.liskovsoft.youtubeapi.lounge.models.info.TokenInfo;
import com.liskovsoft.youtubeapi.lounge.models.info.TokenInfoList;
import com.liskovsoft.youtubeapi.service.internal.MediaServiceData;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Request.Builder;
import okhttp3.Response;
import retrofit2.Call;

import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.Charset;
import java.util.Map;
import java.util.concurrent.TimeUnit;

public class LoungeService {
    private static final String TAG = LoungeService.class.getSimpleName();
    private static final long TOKEN_ACTIVE_TIME_MS = 30 * 60 * 1_000;
    private static LoungeService sInstance;
    private final BindManager mBindManager;
    private final InfoManager mInfoManager;
    private final CommandManager mCommandManager;
    private final JsonPathTypeAdapter<CommandList> mLineSkipAdapter;
    private volatile String mScreenName;
    private volatile String mLoungeToken;
    private String mDeviceId;
    private long mTokenInitTimeMs;
    private volatile ScreenIdV2 mScreen;
    private volatile String mSessionId;
    private volatile String mGSessionId;
    private Stream activeStream;
    private final QueueState mQueue = new QueueState();

    private LoungeService() {
        mBindManager = RetrofitHelper.create(BindManager.class);
        mInfoManager = RetrofitHelper.create(InfoManager.class);
        mCommandManager = RetrofitHelper.create(CommandManager.class);
        mLineSkipAdapter = RetrofitHelper.adaptJsonPathSkip(CommandList.class);
    }

    public static LoungeService instance() {
        if (sInstance == null) {
            sInstance = new LoungeService();
        }

        return sInstance;
    }

    public String getPairingCode() {
        initConstants();

        return getPairingCodeInt();
    }

    private String getPairingCodeInt() {
        final ScreenIdV2 screen;
        final String token;
        synchronized (this) {
            screen = mScreen;
            token = mLoungeToken;
        }
        if (token == null || screen == null) {
            return null;
        }

        Call<PairingCodeV2> pairingCodeWrapper = mBindManager.getPairingCodeV2(
                token,
                screen.getScreenId(),
                screen.getScreenIdSecret(),
                true,
                mScreenName,
                BindParams.ACCESS_TYPE,
                BindParams.APP,
                mDeviceId,
                BindParams.QR);
        PairingCodeV2 pairingCode = RetrofitHelper.getWithErrors(pairingCodeWrapper);

        synchronized (this) {
            if (screen == mScreen && token.equals(mLoungeToken)) mLoungeToken = null;
        }

        // Pairing code XXX-XXX-XXX-XXX
        return pairingCode != null ? pairingCode.getPairingCode() : null;
    }

    /**
     * Pairs a sender with this screen using a pairing code the sender generated, as sent in a DIAL launch request
     * ({@code pairingCode=...}). After this the sender joins the lounge of this screen.
     *
     * @return true if the code was accepted
     */
    public boolean registerPairingCode(String pairingCode) {
        if (pairingCode == null || pairingCode.isEmpty()) {
            return false;
        }

        initConstants();

        ScreenIdV2 screen = mScreen;
        if (screen == null) {
            Log.e(TAG, "Can't register pairing code: no screen id");
            return false;
        }

        Call<Void> wrapper = mInfoManager.registerPairingCode(
                BindParams.ACCESS_TYPE,
                BindParams.APP,
                pairingCode,
                screen.getScreenId(),
                screen.getScreenIdSecret(),
                true,
                mScreenName,
                mDeviceId);
        retrofit2.Response<Void> response = RetrofitHelper.getResponse(wrapper);

        boolean success = response != null && response.isSuccessful();
        Log.d(TAG, "Register pairing code: %s", success ? "success" : "failure");
        return success;
    }

    /** Each subscription owns only its own requests, including when reconnect overlaps disposal. */
    public static final class Stream {
        private volatile boolean cancelled;
        private final long pausedPositionMs, durationMs;

        public Stream() { this(-1, -1); }

        public Stream(long pausedPositionMs, long durationMs) {
            this.pausedPositionMs = pausedPositionMs;
            this.durationMs = durationMs;
        }

        boolean needsStartupPause() {
            return !cancelled && pausedPositionMs >= 0 && pausedPositionMs < durationMs;
        }
        final java.util.Set<String> senders = java.util.Collections.newSetFromMap(new java.util.concurrent.ConcurrentHashMap<String, Boolean>());

        boolean acceptPresence(CommandItem item) {
            String id = item.getRemoteParams() == null ? null : item.getRemoteParams().getDeviceId();
            if (CommandItem.TYPE_REMOTE_CONNECTED.equals(item.getType())) {
                if (id != null && !id.isEmpty()) senders.add(id);
            } else if (CommandItem.TYPE_REMOTE_DISCONNECTED.equals(item.getType())) {
                if (id == null || id.isEmpty()) senders.clear();
                else senders.remove(id);
                return senders.isEmpty();
            }
            return true;
        }
        private volatile okhttp3.Call reader;
        private volatile Call<CommandList> bind;
        private volatile Call<Void> startupPause;

        public void cancel() {
            cancelled = true;
            if (bind != null) bind.cancel();
            Call<Void> pause = startupPause;
            if (pause != null) pause.cancel();
            if (reader != null) reader.cancel();
        }
    }

    // A termination is delivered to RemoteController, which owns the bounded retry policy.
    public void startListening(Stream stream, OnCommand callback) throws IOException {
        if (stream.cancelled) return;
        synchronized (this) {
            if (stream.cancelled) return;
            if (activeStream != null && activeStream != stream) {
                activeStream.cancel();
                stream.senders.addAll(activeStream.senders);
            }
            activeStream = stream;
            mSessionId = mGSessionId = null;
            initConstants();
            if (mScreen != null && !mQueue.bindScreen(mScreen.getScreenId())) stream.senders.clear();
        }
        if (!stream.cancelled) startListeningInt(stream, callback);
    }

    private synchronized void initConstants() {
        // Re-read for TV codes, DIAL registrations and each listener bind.
        mScreenName = CastName.get(GlobalPreferences.context(), AppInfoHelpers.getAppLabel(GlobalPreferences.context()));

        if (mLoungeToken == null || isTokenOutdated()) {
            mLoungeToken = null;
            fetchTokenInfo();
        }

        if (mDeviceId == null) {
            mDeviceId = MediaServiceData.instance().getDeviceId();
        }
    }

    private void startListeningInt(Stream stream, OnCommand callback) throws IOException {
        final ScreenIdV2 screen;
        final String token;
        synchronized (this) {
            if (stream.cancelled || mScreen == null || mLoungeToken == null) return;
            screen = mScreen;
            token = mLoungeToken;
        }

        Log.d(TAG, "Opening session...");

        stream.bind = mCommandManager.getSessionData(mScreenName, mDeviceId, token, screen.getScreenIdSecret(), 0);
        if (stream.cancelled) return;
        CommandList sessionInfos = RetrofitHelper.get(stream.bind);
        if (stream.cancelled) return;

        if (sessionInfos == null || sessionInfos.getParam(CommandItem.TYPE_SESSION_ID) == null ||
                sessionInfos.getParam(CommandItem.TYPE_G_SESSION_ID) == null) {
            Log.e(TAG, "Missing Lounge session identifiers");
            synchronized (this) {
                if (activeStream == stream) mLoungeToken = null;
            }
            return;
        }

        synchronized (this) {
            if (stream.cancelled) return;
            // A replacement transport often arrives without any playlist snapshot.
            // Session identity changes on every bind, while screen identity survives.
            mSessionId = sessionInfos.getParam(CommandItem.TYPE_SESSION_ID);
            mGSessionId = sessionInfos.getParam(CommandItem.TYPE_G_SESSION_ID);
        }

        // The sender extrapolates time until it receives a state event. Do
        // this on the binding thread before the long read or main-thread work.
        postStartupPause(stream);
        if (stream.cancelled) return;
        String url = BindParams.createBindRpcUrl(
                mScreenName,
                mDeviceId,
                token,
                screen.getScreenIdSecret(),
                mSessionId,
                mGSessionId);
        Request request = new Builder().url(url).build();
        OkHttpClient.Builder builder = new OkHttpClient.Builder();

        // No command during one minute could be a sign of hanged connection.
        builder.readTimeout(60_000, TimeUnit.MILLISECONDS);

        OkHttpClient client = builder.build();

        Log.d(TAG, "Starting read session...");

        stream.reader = client.newCall(request);
        if (stream.cancelled) return;
        try (Response response = stream.reader.execute()) {
            if (!response.isSuccessful() || response.body() == null) {
                if (response.code() == 401 || response.code() == 403) {
                    synchronized (this) {
                        if (stream == activeStream) mLoungeToken = null;
                    }
                }
                Log.e(TAG, "Lounge stream HTTP %s", response.code());
                return;
            }
            if (stream.cancelled) return;
            notifySessionReady(stream, sessionInfos, callback);
            LoungeFrameReader frames = new LoungeFrameReader(new BufferedReader(
                    new InputStreamReader(response.body().byteStream(), "UTF-8")));
            while (!stream.cancelled && mLoungeToken != null) {
                String frame = frames.next();
                if (frame == null || stream.cancelled) break;
                // The same adapter also decodes bind responses and skips one length line.
                CommandList commands = toCommandInfos(frame.length() + "\n" + frame);
                if (commands == null) throw new IOException("Invalid Lounge command batch");
                processCommands(stream, commands, callback);
            }
        } finally {
            Log.d(TAG, "Closing session...");
        }
    }

    void postStartupPause(Stream stream) {
        final Call<Void> pause;
        synchronized (this) {
            if (activeStream != stream || !stream.needsStartupPause() ||
                    !ServiceHelper.checkNonNull(mSessionId, mGSessionId, mLoungeToken, screenSecret())) return;
            Map<String,String> state = createStateChange(stream.pausedPositionMs, stream.durationMs, CommandParams.STATE_PAUSED);
            pause = mCommandManager.postCommand(mScreenName, mDeviceId, mLoungeToken, screenSecret(),
                    mSessionId, mGSessionId, CommandParams.packageCommands(state));
        }
        stream.startupPause = pause;
        io.reactivex.disposables.Disposable timeout = io.reactivex.schedulers.Schedulers.computation()
                .scheduleDirect(pause::cancel, 1500, TimeUnit.MILLISECONDS);
        try {
            if (!stream.cancelled) {
                retrofit2.Response<Void> result = pause.execute();
                if (result.errorBody() != null) result.errorBody().close();
            }
        } catch (IOException | RuntimeException ignored) {
            // Best effort only. Session-ready still sends the full snapshot.
        } finally {
            timeout.dispose();
            stream.startupPause = null;
        }
    }

    private void notifySessionReady(Stream stream, CommandList initial, OnCommand callback) {
        deliverSnapshot(stream, initial.getCommands(), item -> {
            if (CommandItem.TYPE_G_SESSION_ID.equals(item.getType()) || updateData(stream, item))
                callback.onCommand(item);
        });
    }

    static void deliverSnapshot(Stream stream, Iterable<CommandItem> items, OnCommand callback) {
        CommandItem ready = null;
        CommandItem presence = null;
        java.util.List<CommandItem> updates = new java.util.ArrayList<>();
        for (CommandItem item : items) {
            if (item == null) continue;
            String type = item.getType();
            if (CommandItem.TYPE_G_SESSION_ID.equals(type)) ready = item;
            if (CommandItem.TYPE_REMOTE_CONNECTED.equals(type) || CommandItem.TYPE_REMOTE_DISCONNECTED.equals(type)) {
                if (!stream.acceptPresence(item)) continue;
                presence = item;
                updates.clear();
            }
            if (CommandItem.TYPE_UPDATE_PLAYLIST.equals(type)) updates.add(item);
            if (CommandItem.TYPE_SET_PLAYLIST.equals(type) || CommandItem.TYPE_STOP_VIDEO.equals(type)) updates.clear();
        }
        // Never replay buffered play, pause, seek, setPlaylist or stop commands.
        // A disconnect in a bind snapshot must not trigger app exit.
        if (presence != null) callback.onCommand(presence);
        if (presence == null || CommandItem.TYPE_REMOTE_CONNECTED.equals(presence.getType())) {
            for (CommandItem update : updates) {
                callback.onCommand(update);
            }
        }
        if (ready != null) callback.onCommand(ready);
    }

    private void processCommands(Stream stream, CommandList commandList, OnCommand callback) {
        if (commandList == null || commandList.getCommands() == null) return;
        deliverBatch(stream, commandList.getCommands(), item -> {
            if (updateData(stream, item)) callback.onCommand(item);
        });
    }

    // A final bundle may include trailing controls for the departing sender.
    // A fresh batch can control playback even if the client omits remoteConnected.
    static void deliverBatch(Stream stream, Iterable<CommandItem> items, OnCommand callback) {
        boolean ended = false;
        for (CommandItem item : items) {
            if (stream.cancelled) return;
            if (item == null || item.getType() == null) continue;
            if (!stream.acceptPresence(item)) continue;
            switch (item.getType()) {
                case CommandItem.TYPE_REMOTE_DISCONNECTED:
                case CommandItem.TYPE_STOP_VIDEO:
                    ended = true;
                    break;
                case CommandItem.TYPE_REMOTE_CONNECTED:
                    ended = false;
                    break;
                case CommandItem.TYPE_SET_PLAYLIST:
                    if (item.getPlaylistParams() == null || !item.getPlaylistParams().hasValidVideoId()) continue;
                    ended = false;
                    break;
                case CommandItem.TYPE_PLAY:
                case CommandItem.TYPE_PAUSE:
                case CommandItem.TYPE_SEEK_TO:
                case CommandItem.TYPE_NEXT:
                case CommandItem.TYPE_PREVIOUS:
                case CommandItem.TYPE_UPDATE_PLAYLIST:
                // A trailing remote-button or volume command can otherwise mark
                // the controller connected again and act on the next screen.
                case CommandItem.TYPE_SET_VOLUME:
                case CommandItem.TYPE_VOICE:
                case CommandItem.TYPE_DPAD:
                case CommandItem.TYPE_SUBTITLES:
                    if (ended) continue;
                    break;
            }
            callback.onCommand(item);
        }
    }

    public void postStartPlaying(String videoId, long positionMs, long durationMs, int state) {
        postStartPlaying(videoId, positionMs, durationMs, state, -1);
    }

    public void postStartPlaying(String videoId, long positionMs, long durationMs, int state, int occurrence) {
        Log.d(TAG, "Reporting playback: video=%s, state=%s", videoId != null, state);
        Map<String, String> snapshot;
        synchronized (this) {
            if (videoId == null) {
                // Do not attach a previous playlist, index or tracking token to an empty player.
                snapshot = CommandParams.getNowPlaying(null, 0, 0, CommandParams.STATE_PAUSED, null, null, null);
            } else {
                String index = mQueue.indexFor(videoId, occurrence);
                long position = durationMs > 0 ? Math.min(positionMs, durationMs) : positionMs;
                snapshot = CommandParams.getNowPlaying(videoId, position, durationMs, toLoungeState(state),
                        mQueue.ctt, mQueue.list, index);
            }
        }
        postCommand(snapshot);
    }

    static String currentIndex(String id, String[] ids, String fallback, int occurrence) {
        if (ids == null || ids.length == 0) return fallback;
        if (occurrence >= 0 && occurrence < ids.length && id.equals(ids[occurrence])) return String.valueOf(occurrence);
        int found = -1;
        for (int i = 0; i < ids.length; i++) {
            if (!id.equals(ids[i])) continue;
            if (found >= 0) {
                // A duplicate is ambiguous unless the sender already selected one occurrence.
                for (int j = 0; j < ids.length; j++) {
                    if (String.valueOf(j).equals(fallback) && id.equals(ids[j])) return fallback;
                }
                return null;
            }
            found = i;
        }
        return found < 0 ? null : String.valueOf(found);
    }

    public void postStateChange(long positionMs, long durationMs, int state) {
        Map<String, String> stateChange = createStateChange(positionMs, durationMs, toLoungeState(state));
        postCommand(stateChange);
    }

    // Both requests must target the same binding, even if a renewal races the UI.
    public synchronized Runnable[] prepareDisconnect(long positionMs, long durationMs) {
        String sid = mSessionId;
        String gsid = mGSessionId;
        String token = mLoungeToken;
        String secret = screenSecret();
        String name = mScreenName;
        String device = mDeviceId;
        return new Runnable[] {
            () -> {
                checkBinding(sid, gsid, token, secret);
                Map<String, String> pause = CommandParams.getOnStateChange(positionMs, durationMs, CommandParams.STATE_PAUSED);
                requireSuccess(mCommandManager.postCommand(name, device, token, secret, sid, gsid,
                        CommandParams.packageCommands(pause)));
            },
            () -> {
                checkBinding(sid, gsid, token, secret);
                requireSuccess(mCommandManager.terminate(name, device, token, secret, sid, gsid));
                synchronized (LoungeService.this) {
                    if (sid.equals(mSessionId)) {
                        mQueue.clear();
                        if (activeStream != null) activeStream.senders.clear();
                    }
                }
            }
        };
    }

    private synchronized void checkBinding(String sid, String gsid, String token, String secret) {
        if (sid == null || gsid == null || token == null || secret == null || !sid.equals(mSessionId) ||
                !gsid.equals(mGSessionId) || !token.equals(mLoungeToken) || !secret.equals(screenSecret()))
            throw new IllegalStateException("Cast session changed");
    }

    private static void requireSuccess(Call<Void> call) {
        retrofit2.Response<Void> response = RetrofitHelper.getResponse(call);
        if (response == null || !response.isSuccessful()) throw new IllegalStateException("Cast request failed");
    }

    static Map<String, String> createStateChange(long positionMs, long durationMs, int state) {
        // Live and loading players can expose an unset duration. Report the
        // transport state, omitting any unknown timestamps from the payload.
        if (durationMs > 0 && positionMs > durationMs) positionMs = durationMs;
        return CommandParams.getOnStateChange(positionMs, durationMs, state);
    }

    public void postVolumeChange(int volume) {
        if (volume == -1) {
            return;
        }
        Log.d(TAG, "Post onVolumeChanged: %s...", volume);
        postCommand(CommandParams.getOnVolumeChanged(volume));
    }

    public void postSubtitleChange(String vssId, String languageCode) {
        vssId = vssId != null ? vssId.trim() : "";

        if (vssId.isEmpty()) {
            Log.d(TAG, "Post onSubtitleChange: cc off");
            postCommand(CommandParams.getOnSubtitlesTrackChanged(null, null));
        } else {
            Log.d(TAG, "Post onSubtitleChange: %s", languageCode);
            postCommand(CommandParams.getOnSubtitlesTrackChanged(vssId, languageCode));
        }
    }

    public synchronized void resetData() {
        if (activeStream != null) activeStream.cancel();
        activeStream = null;
        mScreen = null;
        mSessionId = mGSessionId = mDeviceId = null;
        mQueue.clear();
        MediaServiceData.instance().setScreenId(null);
        MediaServiceData.instance().setDeviceId(null);
        mLoungeToken = null;
    }

    private void postOnPrevNextChange() {
        if (!ServiceHelper.checkNonNull(mSessionId, mGSessionId, mLoungeToken, screenSecret())) {
            return;
        }

        Log.d(TAG, "Post onPrevNextChange...");

        postCommand(CommandParams.getOnPrevNextChange());
    }

    private synchronized boolean updateData(Stream stream, CommandItem info) {
        // A cancelled reader can finish decoding after the next bind has started.
        if (stream.cancelled || stream != activeStream) return false;
        mQueue.update(info);
        return true;
    }

    static final class QueueState {
        String list, index, ctt, selectedId;
        String[] ids;
        private String screen;

        boolean bindScreen(String id) {
            boolean same = id != null && id.equals(screen);
            if (!same) clear();
            screen = id;
            return same;
        }

        void clear() {
            list = index = ctt = selectedId = null;
            ids = null;
        }

        void update(CommandItem info) {
            String type = info.getType();
            if (CommandItem.TYPE_STOP_VIDEO.equals(type) || CommandItem.TYPE_REMOTE_DISCONNECTED.equals(type)) {
                clear();
                return;
            }
            boolean replace = CommandItem.TYPE_SET_PLAYLIST.equals(type);
            if (!replace && !CommandItem.TYPE_UPDATE_PLAYLIST.equals(type)) return;
            PlaylistParams data = info.getPlaylistParams();
            if (data == null || (replace && !data.hasValidVideoId())) return;
            String[] order = data.getVideoIds();
            if (!replace && order != null && (order.length == 0 ||
                    (order.length == 1 && "".equals(order[0])))) {
                clear();
                return;
            }
            String incoming = data.getPlaylistId();
            boolean named = incoming != null && !incoming.isEmpty();
            if (replace || (named && !incoming.equals(list))) clear();
            if (named) list = incoming;
            if (data.getCtt() != null) ctt = data.getCtt();
            String[] snapshot = data.getVideoIds();
            int selected = data.parsedIndex();
            if (!replace && list == null && snapshot == null && ids != null) {
                // No named playlist can be fetched to replace this order.
                if (selected >= 0 && selected < ids.length &&
                        (data.getVideoId() == null || data.getVideoId().equals(ids[selected]))) {
                    index = String.valueOf(selected);
                    selectedId = ids[selected];
                }
                return;
            }
            ids = snapshot;
            // A position from the previous ordering cannot identify a repeated video.
            if (ids != null || data.getPlaylistIndex() != null || data.getVideoId() != null) {
                index = selected >= 0 ? String.valueOf(selected) : null;
                selectedId = data.getVideoId();
            }
        }

        String indexFor(String id, int occurrence) {
            String fallback = selectedId == null || selectedId.equals(id) ? index : null;
            return currentIndex(id, ids, fallback, occurrence);
        }
    }

    private String screenSecret() {
        ScreenIdV2 screen = mScreen;
        return screen == null ? null : screen.getScreenIdSecret();
    }

    private void fetchTokenInfo() {
        MediaServiceData data = MediaServiceData.instance();
        ScreenIdV2 screen = data.getScreenId();
        if (screen == null || !screen.isComplete()) {
            screen = RetrofitHelper.get(mBindManager.createScreenIdV2());
            if (screen == null || !screen.isComplete()) return;
            data.setScreenId(screen);
        }
        mScreen = screen;
        TokenInfoList response = RetrofitHelper.get(mInfoManager.getTokenInfo(screen.getScreenId()));
        if (response == null || response.getTokenInfos() == null) return;
        for (TokenInfo token : response.getTokenInfos()) {
            if (token != null && screen.getScreenId().equals(token.getScreenId())
                    && token.getLoungeToken() != null && !token.getLoungeToken().trim().isEmpty()) {
                mTokenInitTimeMs = System.currentTimeMillis();
                mLoungeToken = token.getLoungeToken();
                return;
            }
        }
    }

    private CommandList toCommandInfos(String result) {
        return mLineSkipAdapter.read(new ByteArrayInputStream(result.getBytes(Charset.forName("UTF-8"))));
    }

    @SafeVarargs
    private final void postCommand(Map<String, String>... commands) {
        if (!ServiceHelper.checkNonNull(mSessionId, mGSessionId, mLoungeToken, screenSecret())) {
            Log.e(TAG, "Cannot send a command without an active Lounge session");
            return;
        }

        Map<String, String> packaged = CommandParams.packageCommands(commands);

        if (packaged == null) {
            return;
        }

        final Call<Void> wrapper;
        final Stream owner;
        final String sid;
        synchronized (this) {
            owner = activeStream;
            sid = mSessionId;
            if (owner == null || owner.cancelled || sid == null || mGSessionId == null ||
                    mScreen == null || mLoungeToken == null) return;
            wrapper = mCommandManager.postCommand(
                    mScreenName, mDeviceId, mLoungeToken, screenSecret(), sid, mGSessionId, packaged);
        }
        retrofit2.Response<Void> response = RetrofitHelper.getResponse(wrapper);
        if (response != null && response.isSuccessful()) return;
        if (response != null && (response.code() == 401 || response.code() == 403)) {
            synchronized (this) {
                if (owner == activeStream && sid.equals(mSessionId)) {
                    mLoungeToken = null;
                    owner.cancel();
                }
            }
        }
        throw new IllegalStateException("Cast status update failed");
    }

    private boolean isTokenOutdated() {
        return System.currentTimeMillis() - mTokenInitTimeMs > TOKEN_ACTIVE_TIME_MS;
    }

    public interface OnCommand {
        void onCommand(CommandItem info);
    }

    private int toLoungeState(int state) {
        switch (state) {
            case RemoteControlService.STATE_PLAYING:
                return CommandParams.STATE_PLAYING;
            case RemoteControlService.STATE_PAUSED:
                return CommandParams.STATE_PAUSED;
            default:
                return CommandParams.STATE_IDLE;
        }
    }
}
