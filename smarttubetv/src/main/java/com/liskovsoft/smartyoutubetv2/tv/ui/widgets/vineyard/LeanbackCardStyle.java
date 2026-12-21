package com.liskovsoft.smartyoutubetv2.tv.ui.widgets.vineyard;

import android.content.Context;
import android.content.res.TypedArray;
import android.util.AttributeSet;
import com.liskovsoft.smartyoutubetv2.tv.R;

/** These card variants all use Leanback's existing ImageCardView attributes. */
public final class LeanbackCardStyle {
    private LeanbackCardStyle() {}

    public static int resolve(Context context, AttributeSet attrs) {
        int style = attrs == null ? 0 : attrs.getStyleAttribute();
        if (style != 0) return style;
        TypedArray theme = context.obtainStyledAttributes(R.styleable.LeanbackTheme);
        try {
            return theme.getResourceId(R.styleable.LeanbackTheme_imageCardViewStyle, 0);
        } finally {
            theme.recycle();
        }
    }

    /** Caller owns the returned array and must recycle it. */
    public static TypedArray obtain(Context context, int style) {
        return context.obtainStyledAttributes(style, R.styleable.lbImageCardView);
    }
}
