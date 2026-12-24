package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.style.ForegroundColorSpan;
import android.text.style.ReplacementSpan;
import android.widget.TextView;

/** Visual decoration only. Keep channel identity, filters and saved names unchanged. */
public final class VerifiedUploader {
    private VerifiedUploader() {}

    public static void bindChannelTitle(TextView label, boolean verified) {
        if (!verified || TextUtils.isEmpty(label.getText())) return;
        SpannableStringBuilder result = new SpannableStringBuilder(label.getText()).append(" ✓");
        result.setSpan(new Badge(), result.length() - 1, result.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        label.setText(result);
    }

    public static void bind(TextView label, boolean verified) {
        if (verified && !TextUtils.isEmpty(label.getText())) {
            label.setText(mark(label.getText(), label.length(), true));
        }
    }

    public static CharSequence mark(CharSequence text, int nameEnd, boolean verified) {
        return mark(text, 0, nameEnd, verified);
    }

    public static CharSequence mark(CharSequence text, int start, int end, boolean verified) {
        if (!verified || text == null || start < 0 || end <= start || end > text.length()) return text;
        SpannableStringBuilder result = new SpannableStringBuilder(text);
        if (result.getSpans(start, end, Badge.class).length > 0) return text;
        ForegroundColorSpan[] colors = result.getSpans(start, start + 1, ForegroundColorSpan.class);
        result.insert(start, "\u2713\u00a0");
        result.setSpan(new Badge(), start, start + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        for (ForegroundColorSpan color : colors) {
            result.setSpan(color, start, result.getSpanEnd(color), result.getSpanFlags(color));
        }
        return result;
    }

    // Size follows the byline font, including TV card text scaling.
    private static final class Badge extends ReplacementSpan {
        private final Path tick = new Path();
        @Override public int getSize(Paint paint, CharSequence text, int start, int end, Paint.FontMetricsInt fm) {
            return (int) Math.ceil(paint.getTextSize() * 1.08f);
        }

        @Override public void draw(Canvas canvas, CharSequence text, int start, int end, float x,
                                   int top, int y, int bottom, Paint paint) {
            float size = paint.getTextSize();
            float cx = x + size * .54f, cy = y + (paint.ascent() + paint.descent()) / 2f;
            int color = paint.getColor();
            float width = paint.getStrokeWidth();
            Paint.Style style = paint.getStyle();
            paint.setStyle(Paint.Style.FILL);
            canvas.drawCircle(cx, cy, size * .51f, paint);
            paint.setColor(androidx.core.graphics.ColorUtils.calculateLuminance(color) < .4
                    ? android.graphics.Color.WHITE : 0xff181818);
            paint.setStrokeWidth(size * .075f);
            paint.setStyle(Paint.Style.STROKE);
            tick.rewind();
            tick.moveTo(cx - .25f * size, cy - .10f * size);
            tick.lineTo(cx - .075f * size, cy + .075f * size);
            tick.lineTo(cx + .245f * size, cy - .245f * size);
            tick.moveTo(cx - .23f * size, cy + .23f * size);
            tick.lineTo(cx + .23f * size, cy + .23f * size);
            canvas.drawPath(tick, paint);
            paint.setStyle(style);
            paint.setStrokeWidth(width);
            paint.setColor(color);
        }
    }
}
