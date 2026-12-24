package com.liskovsoft.smartyoutubetv2.tv.ui.widgets.marqueetextviewcompat;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.res.TypedArray;
import android.graphics.Canvas;
import com.liskovsoft.smartyoutubetv2.common.utils.YourTubeMotion;
import android.text.Layout;
import android.text.TextUtils.TruncateAt;
import android.util.AttributeSet;
import android.view.Choreographer;
import android.view.Choreographer.FrameCallback;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.Nullable;
import androidx.annotation.RequiresApi;

import com.liskovsoft.smartyoutubetv2.tv.R;
import com.liskovsoft.smartyoutubetv2.tv.util.ViewUtil;

@SuppressLint("AppCompatCustomView")
public class MarqueeTextViewCompat extends TextView {
    /**
     * Unit: PX
     */
    private static final int DEFAULT_SPACE = 100;

    /**
     * Unit: DP
     */
    private static final float ORIGINAL_SPEED = 0.5f; // Don't change. The original marquee speed.
    private static final float DEFAULT_SPEED = ORIGINAL_SPEED * 2;
    private static final float BASE_FPS = 60f;

    private long mLastFrame;

    private boolean mIsTextFullyVisible = true;

    /*
     * Create an internal TextView to ensure the actual text occupies the same space
     * as displayed in TextView. Calculating text length using paint may not match
     * the actual width when rendered in TextView, which can cause the text to be
     * truncated by a few pixels and stop scrolling.
     */
    private TextView mTextView;

    private final FrameCallback mFrameCallback = new FrameCallback() {
        @Override
        public void doFrame(long frameTimeNanos) {
            if (isStaticMode()) {
                stopScroll();
                mLeftX = 0;
                invalidate();
                return;
            }
            // Preserve speed across variable refresh rates without leaping after a stall.
            long elapsed = mLastFrame == 0 ? 0 : Math.min(64_000_000L, frameTimeNanos - mLastFrame);
            mLastFrame = frameTimeNanos;
            float advance = elapsed * (BASE_FPS / 1_000_000_000f) * mSpeed;
            mLeftX += getLayoutDirection() == LAYOUT_DIRECTION_RTL ? advance : -advance;
            invalidate();
            Choreographer.getInstance().postFrameCallback(this);
        }
    };

    private float mLeftX = 0f;

    /**
     * Minimum spacing distance between head and tail when scrolling text
     */
    private int mSpace = DEFAULT_SPACE;

    /**
     * Text scrolling speed
     */
    private float mSpeed = ORIGINAL_SPEED * 2;

    // Focus handling vars
    private boolean mAttached;
    private boolean mLaidOut;
    private boolean mIsMarqueeEnabled;

    public MarqueeTextViewCompat(Context context) {
        super(context);
        init(null);
    }

    public MarqueeTextViewCompat(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init(attrs);
    }

    public MarqueeTextViewCompat(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init(attrs);
    }

    private void init(@Nullable AttributeSet attrs) {
        if (attrs != null) {
            TypedArray typedArray = getContext().obtainStyledAttributes(attrs, R.styleable.MarqueeTextViewCompat);
            mSpace = typedArray.getDimensionPixelSize(
                    R.styleable.MarqueeTextViewCompat_space,
                    DEFAULT_SPACE
            );
            float speedDp = typedArray.getFloat(
                    R.styleable.MarqueeTextViewCompat_speed, DEFAULT_SPEED
            );
            mSpeed = dpToPx(speedDp, getContext());
            typedArray.recycle();
        } else {
            mSpeed = dpToPx(DEFAULT_SPEED, getContext());
        }

        mTextView = new TextView(getContext(), attrs);
        mTextView.setLayerType(View.LAYER_TYPE_HARDWARE, null);
        mTextView.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        ));
        mTextView.setMaxLines(1);
        mTextView.setMaxWidth(Integer.MAX_VALUE);
        mTextView.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
        mTextView.setEllipsize(TruncateAt.END);

        super.setEllipsize(TruncateAt.END); // Important: disable marquee on the container view

        ViewUtil.fixApi28BrokenGridNavigation(this);
    }

    @Override
    public void setText(CharSequence text, BufferType type) {
        super.setText(text, type);
        // When executing the parent constructor, if AttributeSet contains text,
        // setText will be called first, and mTextView is not initialized yet
        if (mTextView != null) {
            mTextView.setText(text);
            if (!isLayoutRequested()) {
                requestLayout();
            }
        }
    }

    @Override
    public void setTextSize(int unit, float size) {
        super.setTextSize(unit, size);
        // When executing the parent constructor, if AttributeSet contains textSize,
        // setTextSize will be called first, and mTextView is not initialized yet
        if (mTextView != null) {
            mTextView.setTextSize(size);
            if (!isLayoutRequested()) {
                requestLayout();
            }
        }
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        super.onMeasure(widthMeasureSpec, heightMeasureSpec);
        if (mTextView != null) {
            mTextView.measure(MeasureSpec.UNSPECIFIED, heightMeasureSpec);
        }
    }

    @Override
    protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        super.onLayout(changed, left, top, right, bottom);
        if (mTextView != null) {
            mTextView.layout(left, top, left + mTextView.getMeasuredWidth(), bottom);

            mLaidOut = true;

            updateTextFullyVisible();
            updateMarquee();
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (isStaticMode()) {
            // When text width is smaller than view width, do not scroll
            super.onDraw(canvas);
        } else if (getLayoutDirection() == LAYOUT_DIRECTION_RTL) {
            onDrawRTL(canvas);
        } else {
            onDrawLTR(canvas);
        }
    }

    private void onDrawLTR(Canvas canvas) {
        // When left shift exceeds actual text length + space, reset mLeftX to create loop scrolling
        if (mLeftX < -mTextView.getMeasuredWidth() - mSpace) {
            mLeftX += (mTextView.getMeasuredWidth() + mSpace);
        }

        int save = canvas.save();
        canvas.translate(mLeftX, 0f);
        mTextView.draw(canvas);
        canvas.restoreToCount(save);

        // When text is fully displayed, draw second copy on the right side of visible area
        // to create continuous scrolling effect
        if (mLeftX + (mTextView.getMeasuredWidth() - getWidth()) < 0) {
            int save2 = canvas.save();
            canvas.translate(mTextView.getMeasuredWidth() + mLeftX + mSpace, 0f);
            mTextView.draw(canvas);
            canvas.restoreToCount(save2);
        }
    }

    private void onDrawRTL(Canvas canvas) {
        // When right shift exceeds actual text length + space, reset mLeftX to create loop scrolling
        if (mLeftX > mTextView.getMeasuredWidth() + mSpace) {
            mLeftX -= (mTextView.getMeasuredWidth() + mSpace);
        }

        int save = canvas.save();
        canvas.translate(-(mTextView.getMeasuredWidth() - getWidth()) + mLeftX, 0f);
        mTextView.draw(canvas);
        canvas.restoreToCount(save);

        // When text is fully displayed, draw second copy on the left side of visible area
        // to create continuous scrolling effect
        if (mLeftX - (mTextView.getMeasuredWidth() - getWidth()) > 0) {
            int save2 = canvas.save();
            canvas.translate(
                    -mTextView.getMeasuredWidth() - mSpace + mLeftX - (mTextView.getMeasuredWidth() - getWidth()),
                    0f
            );
            mTextView.draw(canvas);
            canvas.restoreToCount(save2);
        }
    }

    private void updateTextFullyVisible() {
        mIsTextFullyVisible = true;

        // Android 4: Broken grid layout fix

        Layout layout = getLayout();
        if (layout == null) return;

        int lines = layout.getLineCount();
        for (int i = 0; i < lines; i++) {
            if (layout.getEllipsisCount(i) > 0) {
                mIsTextFullyVisible = false;
                break;
            }
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();

        mAttached = false;
        stopScroll();
    }
    
    @Override
    public void setBackgroundColor(int color) {
        super.setBackgroundColor(color);
        if (mTextView != null) {
            mTextView.setBackgroundColor(color);
        }
    }

    @Override
    public void setTextColor(int color) {
        super.setTextColor(color);
        if (mTextView != null) {
            mTextView.setTextColor(color);
        }
    }

    @Override
    public void setLayoutDirection(int layoutDirection) {
        super.setLayoutDirection(layoutDirection);
        if (mTextView != null) {
            mTextView.setLayoutDirection(layoutDirection);
        }
    }

    @Override
    public void setTextDirection(int textDirection) {
        super.setTextDirection(textDirection);
        if (mTextView != null) {
            mTextView.setTextDirection(textDirection);
        }
    }

    @Override
    public void setTextAlignment(int textAlignment) {
        super.setTextAlignment(textAlignment);
        if (mTextView != null) {
            mTextView.setTextAlignment(textAlignment);
        }
    }

    @Override
    public void setGravity(int gravity) {
        super.setGravity(gravity);
        if (mTextView != null) {
            mTextView.setGravity(gravity);
        }
    }

    @RequiresApi(28)
    @Override
    public void setFallbackLineSpacing(boolean enabled) {
        super.setFallbackLineSpacing(enabled);
        if (mTextView != null) {
            mTextView.setFallbackLineSpacing(enabled);
        }
    }

    @Override
    public void setIncludeFontPadding(boolean includepad) {
        super.setIncludeFontPadding(includepad);
        if (mTextView != null) {
            mTextView.setIncludeFontPadding(includepad);
        }
    }

    @Override
    public void setPadding(int left, int top, int right, int bottom) {
        super.setPadding(left, top, right, bottom);
        if (mTextView != null) {
            mTextView.setPadding(left, top, right, bottom);
        }
    }

    @Override
    public void setEllipsize(TruncateAt where) {
        mIsMarqueeEnabled = where == TruncateAt.MARQUEE;

        updateMarquee();
    }

    @Override
    public void setMarqueeRepeatLimit(int marqueeLimit) {
        // NOP
    }
    
    @Override
    public void setHorizontallyScrolling(boolean whether) {
        // NOP
    }

    public void setMarqueeSpeedFactor(float factor) {
        mSpeed = dpToPx(ORIGINAL_SPEED * factor, getContext());
        updateMarquee();
    }

    private void stopScroll() {
        mLastFrame = 0;
        if (mFrameCallback != null) {
            Choreographer.getInstance().removeFrameCallback(mFrameCallback);
        }
    }

    private void startScroll() {
        if (mFrameCallback != null) {
            Choreographer.getInstance().postFrameCallback(mFrameCallback);
        }
    }

    private void restartScroll() {
        stopScroll();
        startScroll();
    }

    // Convert px value to sp value
    private float dpToPx(float dp, Context context) {
        float density = context.getResources().getDisplayMetrics().density;
        return dp * density;
    }

    private boolean isStaticMode() {
        return !mIsMarqueeEnabled
                || isTextFullyVisible()
                || !(isFocused() || isSelected())
                || !mAttached || !mLaidOut || !isShown() || getWindowVisibility() != VISIBLE
                || mSpeed <= 0 || !YourTubeMotion.enabled(this);
    }

    private boolean isTextFullyVisible() {
        return mIsTextFullyVisible;
    }

    protected void updateMarquee() {
        if (isStaticMode()) {
            mLeftX = 0f;
            stopScroll();
        } else {
            restartScroll();
        }
    }
    
    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        mAttached = true;
        updateMarquee();
    }

    @Override
    protected void onVisibilityChanged(View changedView, int visibility) {
        super.onVisibilityChanged(changedView, visibility);
        if (mAttached) updateMarquee();
    }

    @Override
    protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        if (mAttached) updateMarquee();
    }

    @Override
    protected void onFocusChanged(boolean focused, int direction, android.graphics.Rect previous) {
        super.onFocusChanged(focused, direction, previous);
        if (mAttached) updateMarquee();
    }

    @Override
    public void setSelected(boolean selected) {
        boolean old = isSelected();
        super.setSelected(selected);
        if (old != selected) {
            updateMarquee();
        }
    }
}