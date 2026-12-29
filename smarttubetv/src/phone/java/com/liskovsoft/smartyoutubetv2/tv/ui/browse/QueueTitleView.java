package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.content.Context;
import android.graphics.Canvas;
import android.os.SystemClock;
import android.text.Layout;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import androidx.appcompat.widget.AppCompatTextView;
import com.liskovsoft.smartyoutubetv2.common.utils.YourTubeMotion;

/** Only the compact transport moves. Keep the text, accessibility node and touch target stationary. */
@android.annotation.SuppressLint("ViewConstructor")
final class QueueTitleView extends AppCompatTextView {
    static final int PAUSE_MS = 1600;
    private static final float DP_PER_SECOND = 24;
    private long started = -1;
    private Layout measured;
    private float lineWidth, lineLeft;
    private final Runnable wake = this::invalidate;

    QueueTitleView(Context context, CharSequence text, int sp) {
        super(new androidx.appcompat.view.ContextThemeWrapper(context, androidx.appcompat.R.style.Theme_AppCompat));
        setText(text);
        setTextSize(sp);
        setTextColor(android.graphics.Color.WHITE);
        setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        setSingleLine();
        int x = Math.round(10 * getResources().getDisplayMetrics().density);
        int y = Math.round(3 * getResources().getDisplayMetrics().density);
        setPadding(x, y, x, y);
        motion();
    }

    private void motion() {
        reset();
        setEllipsize(YourTubeMotion.enabled(this) ? null : TextUtils.TruncateAt.END);
        invalidate();
    }

    private void reset() {
        started = -1;
        measured = null;
        if (wake != null) removeCallbacks(wake);
    }

    @Override protected void onTextChanged(CharSequence text, int start, int before, int count) {
        super.onTextChanged(text, start, before, count);
        reset();
    }

    @Override protected void onSizeChanged(int w, int h, int oldW, int oldH) {
        super.onSizeChanged(w, h, oldW, oldH);
        if (w != oldW) reset();
    }

    @Override public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        if (focused) motion();
        else reset();
    }

    @Override protected void onVisibilityChanged(View changed, int visibility) {
        super.onVisibilityChanged(changed, visibility);
        if (visibility != VISIBLE) reset();
        else invalidate();
    }

    @Override protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        if (visibility != VISIBLE) reset();
        else invalidate();
    }

    @Override protected void onDetachedFromWindow() {
        reset();
        super.onDetachedFromWindow();
    }

    // Return the distance from the reading edge. Wake only once during each pause.
    float distance(float overflow, long now) {
        if (started < 0) started = now;
        float speed = DP_PER_SECOND * getResources().getDisplayMetrics().density;
        long travel = Math.max(1, Math.round(overflow * 1000 / speed));
        long leg = PAUSE_MS + travel;
        long phase = (now - started) % (2 * leg);
        boolean returning = phase >= leg;
        long elapsed = phase % leg - PAUSE_MS;
        if (elapsed < 0) {
            removeCallbacks(wake);
            postDelayed(wake, -elapsed);
        } else postInvalidateOnAnimation();
        float fraction = Math.max(0, elapsed) / (float) travel;
        return overflow * (returning ? 1 - fraction : fraction);
    }

    static float offsetFromLeft(float overflow, int direction, float travelled) {
        return direction < 0 ? overflow - travelled : travelled;
    }

    @Override protected void onDraw(Canvas canvas) {
        Layout line = getLayout();
        int width = getWidth() - getCompoundPaddingLeft() - getCompoundPaddingRight();
        // Reuse the shaped line, including bold spans and bidirectional text, between frames.
        if (line != measured && line != null && line.getLineCount() > 0) {
            measured = line;
            lineWidth = line.getLineWidth(0);
            lineLeft = line.getLineLeft(0);
        }
        float overflow = lineWidth - width;
        if (line == null || line != measured || getEllipsize() != null || width <= 0 || overflow <= 0) {
            super.onDraw(canvas);
            return;
        }
        float offset = hasWindowFocus() && getWindowVisibility() == VISIBLE && isShown() ? distance(overflow, SystemClock.uptimeMillis()) : 0;
        offset = offsetFromLeft(overflow, line.getParagraphDirection(0), offset);
        int left = getScrollX() + getCompoundPaddingLeft();
        int save = canvas.save();
        canvas.clipRect(left, getScrollY(), left + width, getScrollY() + getHeight());
        canvas.translate(left - lineLeft - offset, getScrollY() + getTotalPaddingTop());
        getPaint().setColor(getCurrentTextColor());
        line.draw(canvas);
        canvas.restoreToCount(save);
    }
}
