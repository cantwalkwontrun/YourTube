package com.liskovsoft.youtubeapi.formatbuilders.storyboard;

import androidx.annotation.Nullable;
import com.liskovsoft.mediaserviceinterfaces.data.MediaItemStoryboard;

/** Parse the available thumbnail sheets once, preserving YouTube's original level numbers. */
public final class YouTubeStoryParser {
    private YouTubeStoryParser() {}

    @Nullable
    public static MediaItemStoryboard parse(String spec, int segmentDurationUs, int startSegmentNum) {
        if (spec == null || spec.isEmpty()) return null;
        String[] sections = spec.split("\\|", -1);
        if (sections.length == 1) {
            // Live streams encode the grid after the URL and take their timing from the stream.
            String[] fields = spec.split("#", -1);
            if (fields.length != 5) return null;
            TileSize size = size(fields[1], fields[2], fields[3], fields[4], segmentDurationUs / 1000, startSegmentNum);
            return fields[0].isEmpty() || size == null ? null : new Sheet(fields[0], size);
        }

        if (sections[0].isEmpty()) return null;
        int level = -1;
        TileSize best = null;
        String template = null;
        String signature = null;
        for (int i = 1; i < sections.length; i++) {
            // width, height, frame count, columns, rows, duration, image name, optional signature
            String[] fields = sections[i].split("#", -1);
            if (fields.length != 8 || fields[6].isEmpty()) continue;
            int duration;
            try {
                duration = Integer.parseInt(fields[5]);
            } catch (NumberFormatException ignored) {
                continue;
            }
            TileSize candidate = size(fields[0], fields[1], fields[3], fields[4], duration, 0);
            if (candidate == null || !candidate.preferredTo(best)) continue;
            best = candidate;
            level = i - 1;
            template = fields[6];
            signature = fields[7];
        }
        if (best == null) return null;
        String url = sections[0].replace("$L", Integer.toString(level)).replace("$N", template);
        if (!signature.isEmpty()) url += (url.contains("?") ? "&" : "?") + "sigh=" + signature;
        return new Sheet(url, best);
    }

    @Nullable
    private static TileSize size(String width, String height, String columns, String rows, int duration, int start) {
        try {
            int w = Integer.parseInt(width);
            int h = Integer.parseInt(height);
            int cols = Integer.parseInt(columns);
            int lines = Integer.parseInt(rows);
            // A zero-duration level is a poster, not a seekable thumbnail sheet.
            if (w <= 0 || h <= 0 || cols <= 0 || lines <= 0 || duration <= 0 ||
                    (long) cols * lines > Integer.MAX_VALUE / duration) return null;
            return new TileSize(w, h, cols, lines, duration, start);
        } catch (NumberFormatException ignored) {
            return null; // Other levels may still be usable.
        }
    }

    private static final class Sheet implements MediaItemStoryboard {
        private final String template;
        private final TileSize size;

        Sheet(String template, TileSize size) {
            this.template = template.replace("\\", "");
            this.size = size;
        }

        @Override public Size getGroupSize() { return size; }
        @Override public int getGroupDurationMS() { return size.columns * size.rows * size.duration; }
        @Override public String getGroupUrl(int index) {
            return template.replace("$M", Long.toString((long) index + size.start));
        }
    }

    private static final class TileSize implements MediaItemStoryboard.Size {
        private final int width, height, columns, rows, duration, start;

        TileSize(int width, int height, int columns, int rows, int duration, int start) {
            this.width = width;
            this.height = height;
            this.columns = columns;
            this.rows = rows;
            this.duration = duration;
            this.start = start;
        }

        boolean preferredTo(TileSize other) {
            // Prefer sheets with at least four columns. Keep the first valid fallback.
            if (other == null) return true;
            if (columns < 4) return false;
            return other.columns < 4 || width > other.width || (width == other.width && columns > other.columns);
        }

        @Override public int getWidth() { return width; }
        @Override public int getHeight() { return height; }
        @Override public int getColCount() { return columns; }
        @Override public int getRowCount() { return rows; }
        @Override public int getDurationEachMS() { return duration; }
        @Override public int getStartNum() { return start; }
    }
}
