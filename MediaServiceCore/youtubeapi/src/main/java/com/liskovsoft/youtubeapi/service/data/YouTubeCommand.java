package com.liskovsoft.youtubeapi.service.data;

import com.liskovsoft.mediaserviceinterfaces.data.Command;
import com.liskovsoft.sharedutils.helpers.Helpers;
import com.liskovsoft.youtubeapi.lounge.models.commands.CommandItem;
import com.liskovsoft.youtubeapi.lounge.models.commands.RemoteParams;
import com.liskovsoft.youtubeapi.lounge.models.commands.SeekToParams;
import com.liskovsoft.youtubeapi.lounge.models.commands.PlaylistParams;
import com.liskovsoft.youtubeapi.lounge.models.commands.VoiceParams;
import com.liskovsoft.youtubeapi.lounge.models.commands.VolumeParams;

import java.math.BigDecimal;

public class YouTubeCommand implements Command {
    private int mType = Command.TYPE_UNDEFINED;
    private String mVideoId;
    private String mPlaylistId;
    private long mCurrentTimeMs = -1;
    private String mDeviceName;
    private String mDeviceId;
    private int mPlaylistIndex = -1;
    private String[] mVideoIds;
    private int mVolume;
    private int mDelta = -1;
    private boolean mHasDelta;
    private int mKey = Command.KEY_UNDEFINED;
    private boolean mIsVoiceStarted;
    private String mSubLanguageCode;

    @Override
    public boolean hasDelta() {
        return mHasDelta;
    }

    // Preserve decimal milliseconds without rounding negative fractions to zero
    // or overflowing the player's microsecond time base.
    private static long positionMs(String seconds) {
        if (seconds == null || seconds.length() > 32 || !Helpers.isNumeric(seconds)) return -1;
        BigDecimal millis = new BigDecimal(seconds).movePointRight(3);
        return millis.signum() < 0 || millis.compareTo(BigDecimal.valueOf(Long.MAX_VALUE / 1000)) > 0
                ? -1 : millis.longValue();
    }

    @Override
    public String[] getVideoIds() {
        return mVideoIds == null ? null : mVideoIds.clone();
    }

    private void setQueue(PlaylistParams data) {
        mVideoId = data.getVideoId();
        mVideoIds = data.getVideoIds();
        mPlaylistId = data.getPlaylistId();
        mPlaylistIndex = data.parsedIndex();
    }

    public static Command from(CommandItem info) {
        if (info == null || info.getType() == null) {
            return null;
        }

        YouTubeCommand command = new YouTubeCommand();

        switch (info.getType()) {
            case CommandItem.TYPE_SET_PLAYLIST:
                command.mType = Command.TYPE_OPEN_VIDEO;
                PlaylistParams playlistParams = info.getPlaylistParams();
                if (playlistParams == null || !playlistParams.hasValidVideoId()) return null;
                command.setQueue(playlistParams);
                command.mCurrentTimeMs = positionMs(playlistParams.getCurrentTimeSec());
                break;
            case CommandItem.TYPE_UPDATE_PLAYLIST:
                command.mType = Command.TYPE_UPDATE_PLAYLIST;
                PlaylistParams playlistParams2 = info.getPlaylistParams();
                if (playlistParams2 == null) return null;
                command.setQueue(playlistParams2);
                break;
            case CommandItem.TYPE_SEEK_TO:
                command.mType = Command.TYPE_SEEK;
                SeekToParams seekToParams = info.getSeekToParams();
                if (seekToParams == null) return null;
                command.mCurrentTimeMs = positionMs(seekToParams.getNewTimeSec());
                if (command.mCurrentTimeMs < 0) return null;
                break;
            case CommandItem.TYPE_SET_VOLUME:
                command.mType = Command.TYPE_VOLUME;
                VolumeParams volumeParams = info.getVolumeParams();
                if (volumeParams == null) return null;
                command.mVolume = Helpers.parseInt(volumeParams.getVolume());
                if (volumeParams.getDelta() != null) {
                    command.mDelta = Helpers.parseInt(volumeParams.getDelta(), Integer.MIN_VALUE);
                    if (command.mDelta < -100 || command.mDelta > 100) return null;
                    command.mHasDelta = true;
                } else if (command.mVolume < 0 || command.mVolume > 100) return null;
                break;
            case CommandItem.TYPE_PLAY:
                command.mType = Command.TYPE_PLAY;
                break;
            case CommandItem.TYPE_PAUSE:
                command.mType = Command.TYPE_PAUSE;
                break;
            case CommandItem.TYPE_NEXT:
                command.mType = Command.TYPE_NEXT;
                break;
            case CommandItem.TYPE_PREVIOUS:
                command.mType = Command.TYPE_PREVIOUS;
                break;
            case CommandItem.TYPE_G_SESSION_ID:
                command.mType = Command.TYPE_SESSION_READY;
                break;
            case CommandItem.TYPE_GET_NOW_PLAYING:
                command.mType = Command.TYPE_GET_STATE;
                break;
            case CommandItem.TYPE_STOP_VIDEO:
                command.mType = Command.TYPE_STOP;
                break;
            case CommandItem.TYPE_REMOTE_CONNECTED:
                command.mType = Command.TYPE_CONNECTED;
                RemoteParams remoteParams = info.getRemoteParams();
                if (remoteParams == null) break;
                command.mDeviceName = remoteParams.getDeviceName();
                command.mDeviceId = remoteParams.getDeviceId();
                break;
            case CommandItem.TYPE_REMOTE_DISCONNECTED:
                command.mType = Command.TYPE_DISCONNECTED;
                RemoteParams remoteParams2 = info.getRemoteParams();
                if (remoteParams2 == null) break;
                command.mDeviceName = remoteParams2.getDeviceName();
                command.mDeviceId = remoteParams2.getDeviceId();
                break;
            case CommandItem.TYPE_NOOP:
                command.mType = Command.TYPE_IDLE;
                break;
            case CommandItem.TYPE_DPAD:
                command.mType = Command.TYPE_DPAD;
                if (info.getKey() == null) return null;
                switch (info.getKey()) {
                    case CommandItem.KEY_UP:
                        command.mKey = Command.KEY_UP;
                        break;
                    case CommandItem.KEY_DOWN:
                        command.mKey = Command.KEY_DOWN;
                        break;
                    case CommandItem.KEY_LEFT:
                        command.mKey = Command.KEY_LEFT;
                        break;
                    case CommandItem.KEY_RIGHT:
                        command.mKey = Command.KEY_RIGHT;
                        break;
                    case CommandItem.KEY_ENTER:
                        command.mKey = Command.KEY_ENTER;
                        break;
                    case CommandItem.KEY_BACK:
                        command.mKey = Command.KEY_BACK;
                        break;
                    default:
                        return null;
                }
                break;
            case CommandItem.TYPE_VOICE:
                command.mType = Command.TYPE_VOICE;
                VoiceParams voiceParams = info.getVoiceParams();
                if (voiceParams == null || !(VoiceParams.STATUS_START.equals(voiceParams.getStatus()) ||
                        VoiceParams.STATUS_STOP.equals(voiceParams.getStatus()))) return null;
                command.mIsVoiceStarted = VoiceParams.STATUS_START.equals(voiceParams.getStatus());
                break;
            case CommandItem.TYPE_SUBTITLES:
                command.mType = Command.TYPE_SUBTITLES;
                PlaylistParams playlistParams3 = info.getPlaylistParams();
                if (playlistParams3 == null) return null;
                command.mVideoId = playlistParams3.getVideoId();
                command.mSubLanguageCode = playlistParams3.getLanguageCode();
                break;
        }

        return command;
    }

    public String getSubLanguageCode() {
        return mSubLanguageCode;
    }

    @Override
    public int getType() {
        return mType;
    }

    @Override
    public String getVideoId() {
        return mVideoId;
    }

    @Override
    public String getPlaylistId() {
        return mPlaylistId;
    }

    @Override
    public int getPlaylistIndex() {
        return mPlaylistIndex;
    }

    @Override
    public long getCurrentTimeMs() {
        return mCurrentTimeMs;
    }

    @Override
    public String getDeviceName() {
        return mDeviceName;
    }

    @Override
    public String getDeviceId() {
        return mDeviceId;
    }

    @Override
    public int getVolume() {
        return mVolume;
    }

    @Override
    public int getDelta() {
        return mDelta;
    }

    @Override
    public int getKey() {
        return mKey;
    }

    @Override
    public boolean isVoiceStarted() {
        return mIsVoiceStarted;
    }
}
