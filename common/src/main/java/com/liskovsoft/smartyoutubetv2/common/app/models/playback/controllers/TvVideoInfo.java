package com.liskovsoft.smartyoutubetv2.common.app.models.playback.controllers;

final class TvVideoInfo {
    private TvVideoInfo() {}

    static String stats(String views, String likes, String published, String relative) {
        return join(count(views, "views"), count(likes, "likes"), clean(published).isEmpty() ? relative : published);
    }

    static String creator(String author, String subscribers) {
        return join(author, count(subscribers, "subscribers"));
    }

    private static String count(String value, String label) {
        String text = clean(value);
        // The service can return either numbers or already localised labels.
        return text.matches("[0-9][0-9.,\\s]*(?:[kKmMbB])?") ?
                text + " " + ("1".equals(text) ? label.substring(0, label.length() - 1) : label) : text;
    }

    private static String clean(String value) {
        return value == null ? "" : value.trim();
    }

    private static String join(String... parts) {
        StringBuilder result = new StringBuilder();
        for (String part : parts) {
            String text = clean(part);
            if (text.isEmpty()) continue;
            if (result.length() > 0) result.append(" • ");
            result.append(text);
        }
        return result.toString();
    }
}
