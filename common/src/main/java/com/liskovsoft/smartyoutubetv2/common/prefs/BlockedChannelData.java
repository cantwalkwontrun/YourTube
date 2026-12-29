package com.liskovsoft.smartyoutubetv2.common.prefs;

import android.annotation.SuppressLint;
import android.content.Context;
import android.util.Pair;

import androidx.annotation.NonNull;

import com.liskovsoft.sharedutils.helpers.Helpers;
import com.liskovsoft.smartyoutubetv2.common.prefs.AppPrefs.ProfileChangeListener;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import java.util.Collections;
import java.util.HashMap;
import java.util.Locale;

public class BlockedChannelData implements ProfileChangeListener {
    private static final String BLOCKED_CHANNEL_DATA = "blocked_channel_data";
    @SuppressLint("StaticFieldLeak")
    private static BlockedChannelData sInstance;
    private final AppPrefs mPrefs;
    // IDs are case sensitive. Older entries may contain only a display name.
    private final Map<String, Channel> mChannels = new HashMap<>();
    private final PendingProfileSave mSave = new PendingProfileSave(this::persistStateInt);
    private final List<BlockedChannelListener> mListeners = new ArrayList<>();

    private static class Channel {
        public String channelId;
        public String channelName;

        public Channel(String channelId, String channelName) {
            this.channelId = channelId == null || channelId.isEmpty() ? null : channelId;
            this.channelName = channelName == null || channelName.isEmpty() ? null : channelName;
        }

        public static Channel fromString(String specs) {
            String[] split = Helpers.splitObj(specs);

            if (split == null || split.length != 2) {
                return null;
            }

            return new Channel(Helpers.parseStr(split[0]), Helpers.parseStr(split[1]));
        }

        String key() {
            return channelId != null ? channelId : "name:" + channelName.toLowerCase(Locale.ROOT);
        }

        @NonNull
        @Override
        public String toString() {
            return Helpers.mergeObj(channelId, channelName);
        }
    }

    public interface BlockedChannelListener {
        void onChanged();
    }

    private BlockedChannelData(Context context) {
        mPrefs = AppPrefs.instance(context);
        mPrefs.addListener(this);
        restoreState();
    }

    public static BlockedChannelData instance(Context context) {
        if (sInstance == null) {
            sInstance = new BlockedChannelData(context.getApplicationContext());
        }

        return sInstance;
    }

    private void put(Channel channel) {
        if (channel != null && (channel.channelId != null || channel.channelName != null)) {
            mChannels.put(channel.key(), channel);
        }
    }

    private Channel find(String id, String name) {
        if (mChannels.isEmpty()) return null;
        boolean hasId = id != null && !id.isEmpty();
        if (hasId && mChannels.containsKey(id)) return mChannels.get(id);
        if (name == null || name.isEmpty()) return null;
        Channel legacy = mChannels.get("name:" + name.toLowerCase(Locale.ROOT));
        if (legacy != null || hasId) return legacy;
        // Some cards have no channel ID. Never choose between two accounts with the same name.
        Channel match = null;
        for (Channel channel : mChannels.values()) {
            if (name.equalsIgnoreCase(channel.channelName)) {
                if (match != null) return null;
                match = channel;
            }
        }
        return match;
    }

    public void addChannel(String channelId, String channelName) {
        Channel channel = new Channel(channelId, channelName);
        if (channel.channelId == null && channel.channelName == null) return;
        put(channel);
        persistState();
        notifyListeners();
    }

    public void removeChannel(String channelId, String channelName) {
        Channel channel = find(channelId, channelName);
        if (channel == null) return;
        mChannels.remove(channel.key());
        persistState();
        notifyListeners();
    }

    public boolean containsChannel(String channelId, String channelName) {
        return find(channelId, channelName) != null;
    }

    private List<Channel> sortedChannels() {
        List<Channel> entries = new ArrayList<>(mChannels.values());
        Collections.sort(entries, (a, b) -> {
            int byName = Helpers.compareToIgnoreCase(a.channelName, b.channelName);
            return byName != 0 ? byName : a.key().compareTo(b.key());
        });
        return entries;
    }

    /**
     * Get all blocked channels with their names
     *
     * @return List of channelId -> channel name
     */
    public List<Pair<String, String>> getChannelIdsWithNames() {
        List<Pair<String, String>> result = new ArrayList<>();

        for (Channel item : sortedChannels()) {
            result.add(new Pair<>(item.channelId, item.channelName));
        }

        return result;
    }

    /**
     * Get the count of blacklisted channels
     *
     * @return Number of blacklisted channels
     */
    public int getChannelCount() {
        return mChannels.size();
    }

    public boolean isEmpty() {
        return mChannels.isEmpty();
    }

    /**
     * Clear all blacklisted channels
     */
    public void clear() {
        mChannels.clear();
        persistState();
    }

    /** Publish one change after a validated sync snapshot, including an empty list. */
    public void replaceChannels(List<Pair<String, String>> channels) {
        mChannels.clear();
        for (Pair<String, String> item : channels) {
            put(new Channel(item.first, item.second));
        }
        persistNow();
        notifyListeners();
    }

    private synchronized void restoreState() {
        String data = mPrefs.getProfileData(BLOCKED_CHANNEL_DATA);

        String[] split = Helpers.splitData(data);

        mChannels.clear();
        restoreOldData(split);
        for (Channel channel : Helpers.parseList(split, 0, Channel::fromString)) put(channel);
    }

    private void restoreOldData(String[] split) {
        Map<String, String> channelIdsWithNames = Helpers.parseMap(split, 1, Helpers::parseStr, Helpers::parseStr);

        if (!channelIdsWithNames.isEmpty()) {
            for (Entry<String, String> entry : channelIdsWithNames.entrySet()) {
                put(new Channel(entry.getKey(), entry.getValue()));
            }
        }
    }

    public void persistNow() {
        mSave.schedule(0);
    }

    private void persistState() {
        mSave.schedule(10_000);
    }

    private void persistStateInt() {
        mPrefs.setProfileData(BLOCKED_CHANNEL_DATA, Helpers.mergeData(sortedChannels(), null));
    }

    public void addListener(BlockedChannelListener listener) {
        if (!mListeners.contains(listener)) {
            mListeners.add(listener);
        }
    }

    public void removeListener(BlockedChannelListener listener) {
        mListeners.remove(listener);
    }

    private void notifyListeners() {
        for (BlockedChannelListener listener : mListeners) {
            listener.onChanged();
        }
    }

    @Override public void beforeProfileChange() {
        mSave.flush();
    }

    @Override
    public void onProfileChanged() {
        restoreState();
    }
}
