package com.liskovsoft.smartyoutubetv2.common.app.models.search.vineyard;

/** Associates a display label and icon with an underlying value. */
public class Option {
    public String title;
    public String value;
    public int iconResource;

    public Option(String title, String value, int iconResource) {
        this.title = title;
        this.value = value;
        this.iconResource = iconResource;
    }
}
