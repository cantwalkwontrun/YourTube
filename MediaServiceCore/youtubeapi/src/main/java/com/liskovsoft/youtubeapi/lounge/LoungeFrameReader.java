package com.liskovsoft.youtubeapi.lounge;

import java.io.IOException;
import java.io.Reader;

/** Reads one BrowserChannel array at a time, including keepalives.
 * The JSON boundary is structural because sender lengths may count UTF-16 units
 * rather than bytes. Reject an excessive declared or actual frame before parsing.
 */
final class LoungeFrameReader {
    private static final int MAX_CHARS = 1024 * 1024;
    private final Reader input;

    LoungeFrameReader(Reader input) {
        this.input = input;
    }

    String next() throws IOException {
        int ch;
        do {
            ch = input.read();
            if (ch == -1) return null;
        } while (Character.isWhitespace(ch));

        int length = 0;
        while (ch >= '0' && ch <= '9') {
            length = 10 * length + ch - '0';
            if (length > MAX_CHARS) throw new IOException("Oversized Lounge frame");
            ch = input.read();
        }
        while (Character.isWhitespace(ch)) ch = input.read();
        if (ch != '[') throw new IOException("Missing Lounge array");

        StringBuilder frame = new StringBuilder("[");
        boolean quoted = false;
        boolean escaped = false;
        int depth = 1;
        while (depth > 0) {
            ch = input.read();
            if (ch == -1) throw new IOException("Incomplete Lounge frame");
            if (frame.length() >= MAX_CHARS) throw new IOException("Oversized Lounge frame");
            frame.append((char) ch);
            if (escaped) escaped = false;
            else if (quoted && ch == '\\') escaped = true;
            else if (ch == '"') quoted = !quoted;
            else if (!quoted && ch == '[') depth++;
            else if (!quoted && ch == ']') depth--;
        }
        return frame.toString();
    }
}
