package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Center a one-line title and byline as a unit. Pin the portrait to the
 * first line once the title wraps, including after resizing or rebinding. */
@android.annotation.SuppressLint("ViewConstructor")
final class CardDetails extends LinearLayout {
    private final TextView title;

    CardDetails(TextView title) {
        super(title.getContext());
        this.title = title;
        setBaselineAligned(false);
    }

    @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
        // TextView has resolved the actual line breaks by now. Child gravity
        // affects placement only, so no extra measurement or layout pass is needed.
        int gravity = title.getLineCount() > 1 ? Gravity.TOP : Gravity.CENTER_VERTICAL;
        for (int i = 0; i < getChildCount(); i++) {
            ((LayoutParams) getChildAt(i).getLayoutParams()).gravity = gravity;
        }
        super.onLayout(changed, l, t, r, b);
    }
}
