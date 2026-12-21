package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import java.util.Locale;

/** Extract the relevant prose from the GitHub release without rendering remote markup. */
final class ReleaseNotes {
    private static final int LIMIT = 1200;
    private ReleaseNotes() {}

    static String summary(String body, boolean mobile) {
        StringBuilder text = new StringBuilder();
        boolean skip = false, fence = false, paragraph = false;
        if (body != null) {
            for (String raw : body.substring(0, Math.min(body.length(), 32768)).split("\n")) {
                String line = raw.trim();
                if (line.startsWith("```") || line.startsWith("~~~")) {
                    fence = !fence;
                    continue;
                }
                if (fence || line.startsWith("|") || line.startsWith("![")) continue;
                if (line.startsWith("#")) {
                    String title = line.replaceFirst("^#+\\s*", "").toLowerCase(Locale.ROOT);
                    boolean tv = title.matches(".*\\btv\\b.*");
                    boolean phone = title.matches(".*\\b(mobile|phones?|tablets?)\\b.*");
                    skip = title.matches("(installation|downloads?|checksums?|credits|assets|full changelog)\\b.*")
                            || (tv != phone && mobile != phone);
                    paragraph = true;
                    continue;
                }
                if (skip) continue;
                if (line.isEmpty()) {
                    paragraph = true;
                    continue;
                }
                if (line.matches("[-*+]\\s+.*")) paragraph = true;
                line = line.replaceFirst("^[-*+>]\\s+", "")
                        .replaceAll("\\[([^\\[\\]]++)\\]\\([^)]*\\)", "$1")
                        .replaceAll("(?i)(?:[a-z]{1,16}://|www\\.)\\S+", "")
                        .replaceAll("<[^<>]*>|[`*_<>#]", "")
                        .replaceAll("\\s+", " ").trim();
                if (line.isEmpty()) continue;
                if (text.length() > 0) text.append(paragraph ? "\n\n" : " ");
                paragraph = false;
                text.append(line);
                if (text.length() > LIMIT) {
                    int end = text.lastIndexOf(" ", LIMIT - 1);
                    if (end < LIMIT - 100) end = LIMIT - 1;
                    if (Character.isHighSurrogate(text.charAt(end - 1))) end--;
                    return text.substring(0, end).trim() + "…";
                }
            }
        }
        return text.length() == 0 ? "No release notes are available for this device." : text.toString();
    }
}