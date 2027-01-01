package com.liskovsoft.youtubeapi.formatbuilders.mpdbuilder;

import com.liskovsoft.mediaserviceinterfaces.data.MediaFormat;

import java.util.List;

/** Reads stream information from a DASH manifest. */
public interface MPDParser {
    List<MediaFormat> parse();
}
