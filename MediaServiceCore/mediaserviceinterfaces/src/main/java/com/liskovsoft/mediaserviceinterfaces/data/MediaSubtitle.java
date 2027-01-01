package com.liskovsoft.mediaserviceinterfaces.data;

/** Subtitle track with language, format and translation availability. */
public interface MediaSubtitle {
    String getBaseUrl();
    boolean isTranslatable();
    String getLanguageCode();
    String getVssId();
    String getName();
    String getMimeType();
    String getCodecs();
    String getType();
}
