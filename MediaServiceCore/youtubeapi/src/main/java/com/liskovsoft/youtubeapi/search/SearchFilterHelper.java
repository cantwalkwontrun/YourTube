package com.liskovsoft.youtubeapi.search;

import android.net.Uri;
import android.util.Base64;
import java.io.ByteArrayOutputStream;

import static com.liskovsoft.mediaserviceinterfaces.data.SearchOptions.*;

final class SearchFilterHelper {
    private SearchFilterHelper() {
    }

    public static String toParams(int options) {
        if (options == -1 || options == 0) return null;

        // The API uses one-based enum values. Duration and sort have a different
        // order on the wire than in the search dialog.
        int date = selected(options, UPLOAD_DATE_LAST_HOUR, UPLOAD_DATE_TODAY,
                UPLOAD_DATE_THIS_WEEK, UPLOAD_DATE_THIS_MONTH, UPLOAD_DATE_THIS_YEAR);
        int duration = selected(options, DURATION_UNDER_4, DURATION_OVER_20, DURATION_BETWEEN_4_20);
        int type = selected(options, TYPE_VIDEO, TYPE_CHANNEL, TYPE_PLAYLIST, TYPE_MOVIE);
        int sort = selected(options, SORT_BY_RATING, SORT_BY_UPLOAD_DATE, SORT_BY_VIEW_COUNT);

        // Preserve the implicit video type in the original date, duration, rating
        // and view-count parameters unless the user picked a specific content type.
        if (type == 0 && (date != 0 || duration != 0 || (options & (SORT_BY_RATING | SORT_BY_VIEW_COUNT)) != 0)) {
            type = 1;
        }

        // The search parameter is a protobuf message with a sort field and a
        // nested filter message. Each checked feature has its own boolean field.
        ByteArrayOutputStream filters = new ByteArrayOutputStream();
        field(filters, 1, date);
        field(filters, 2, type);
        field(filters, 3, duration);
        if ((options & FEATURE_LIVE) != 0) field(filters, 8, 1);
        if ((options & FEATURE_4K) != 0) field(filters, 14, 1);
        if ((options & FEATURE_HDR) != 0) field(filters, 25, 1);

        ByteArrayOutputStream params = new ByteArrayOutputStream();
        field(params, 1, sort);
        if (filters.size() > 0) {
            params.write(0x12); // Field 2, length-delimited.
            byte[] bytes = filters.toByteArray();
            params.write(bytes.length); // At most 13 bytes with all current filters.
            params.write(bytes, 0, bytes.length);
        }
        return params.size() == 0 ? null : Uri.encode(Base64.encodeToString(params.toByteArray(), Base64.NO_WRAP));
    }

    private static int selected(int options, int... flags) {
        for (int i = 0; i < flags.length; i++) {
            if ((options & flags[i]) != 0) return i + 1;
        }
        return 0;
    }

    private static void field(ByteArrayOutputStream out, int number, int value) {
        if (value == 0) return;
        int tag = number << 3; // Wire type 0. Only HDR currently needs a second tag byte.
        while (tag >= 128) {
            out.write((tag & 0x7f) | 0x80);
            tag >>>= 7;
        }
        out.write(tag);
        out.write(value); // All search enum and boolean values fit in one byte.
    }
}
