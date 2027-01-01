package com.liskovsoft.youtubeapi.playlist;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** Resolve an editable occurrence inside this playlist. Suggested videos are not entries. */
final class PlaylistEntry {
    interface Pages { JsonObject read(String continuation); }

    static String find(String playlistId, String videoId, Pages pages) {
        return locate(playlistId, videoId, pages, true);
    }

    static void requireMembership(String playlistId, String videoId, Pages pages) {
        locate(playlistId, videoId, pages, false);
    }

    private static String locate(String playlistId, String videoId, Pages pages, boolean forMove) {
        Set<String> seen = new HashSet<>();
        String token = null;
        do {
            JsonObject page = pages.read(token);
            if (page == null || page.has("error")) break;
            JsonElement list = child(page, token == null ? "playlistVideoListRenderer" : "appendContinuationItemsAction");
            if (list == null && token != null) list = child(page, "reloadContinuationItemsCommand");
            if (list == null || !list.isJsonObject()) break;
            String pageId = text(list, "playlistId");
            if (pageId != null && !playlistId.equals(pageId)) break;
            JsonElement rows = list.getAsJsonObject().get(token == null ? "contents" : "continuationItems");
            if (rows == null || !rows.isJsonArray()) break;
            token = null;
            for (JsonElement row : rows.getAsJsonArray()) {
                if (!row.isJsonObject()) continue;
                JsonObject wrapper = row.getAsJsonObject();
                if (wrapper.has("continuationItemRenderer")) {
                    JsonElement command = child(wrapper, "continuationCommand");
                    token = text(command, "token");
                    continue;
                }
                JsonElement entry = wrapper.get("playlistVideoRenderer");
                if (entry == null) entry = wrapper.get("lockupViewModel");
                if (!videoId.equals(text(entry, "videoId")) && !videoId.equals(text(entry, "contentId"))) continue;
                // A non-editable row still proves membership. Only moves require an occurrence ID.
                if (!forMove) return videoId;
                String id = text(entry, "setVideoId");
                if (id == null) id = editId(entry, playlistId, videoId);
                if (id != null) return id;
            }
        } while (token != null && seen.add(token) && seen.size() < 100);
        throw new IllegalStateException("Could not locate the saved playlist entry");
    }

    // Some layouts expose the occurrence only inside the row's playlist menu.
    private static String editId(JsonElement entry, String playlistId, String videoId) {
        return findObject(entry, object -> {
            JsonElement watch = object.get("watchEndpoint");
            if (playlistId.equals(text(watch, "playlistId")) && videoId.equals(text(watch, "videoId"))) {
                String id = text(watch, "playlistSetVideoId");
                if (id != null) return id;
            }
            JsonElement endpoint = object.get("playlistEditEndpoint");
            if (playlistId.equals(text(endpoint, "playlistId"))) {
                JsonElement actions = endpoint.getAsJsonObject().get("actions");
                if (actions != null && actions.isJsonArray()) for (JsonElement action : actions.getAsJsonArray()) {
                    String removed = text(action, "removedVideoId");
                    if ((removed == null || videoId.equals(removed)) && "ACTION_REMOVE_VIDEO".equals(text(action, "action"))) {
                        return text(action, "setVideoId");
                    }
                }
            }
            return null;
        }, 0);
    }

    private static String text(JsonElement object, String key) {
        if (object == null || !object.isJsonObject()) return null;
        JsonElement value = object.getAsJsonObject().get(key);
        if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString()) return null;
        String text = value.getAsString();
        return text.isEmpty() ? null : text;
    }

    private static JsonElement child(JsonElement element, String key) {
        return findObject(element, object -> object.get(key), 0);
    }

    private interface Lookup<T> { T get(JsonObject object); }

    private static <T> T findObject(JsonElement element, Lookup<T> lookup, int depth) {
        if (element == null || depth > 50) return null;
        if (element.isJsonObject()) {
            JsonObject object = element.getAsJsonObject();
            T found = lookup.get(object);
            if (found != null) return found;
            for (Map.Entry<String, JsonElement> pair : object.entrySet()) {
                T result = findObject(pair.getValue(), lookup, depth + 1);
                if (result != null) return result;
            }
        } else if (element.isJsonArray()) {
            for (JsonElement item : element.getAsJsonArray()) {
                T result = findObject(item, lookup, depth + 1);
                if (result != null) return result;
            }
        }
        return null;
    }
}
