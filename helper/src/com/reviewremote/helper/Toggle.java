package com.reviewremote.helper;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.drawable.Drawable;
import android.view.View;

/** The Material 3 switch, only drawn: the row it's in takes the taps and tells TalkBack its state. */
final class Toggle extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float dp = getResources().getDisplayMetrics().density;
    private final Drawable tick;
    private boolean on;
    /** 0 is off, 1 is on. */
    private float at;
    private ValueAnimator moving;

    Toggle(Context c, boolean on) {
        super(c);
        this.on = on;
        at = on ? 1 : 0;
        tick = c.getDrawable(R.drawable.ic_check).mutate();
        tick.setTint(c.getColor(R.color.primary));
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    void set(boolean want) {
        if (want == on) return;
        on = want;
        if (moving != null) moving.cancel();
        if (!isAttachedToWindow()) {
            at = on ? 1 : 0;
            return;
        }
        moving = ValueAnimator.ofFloat(at, on ? 1 : 0);
        moving.setDuration(200);
        moving.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(ValueAnimator a) {
                at = (Float) a.getAnimatedValue();
                invalidate();
            }
        });
        moving.start();
    }

    @Override
    protected void onMeasure(int w, int h) {
        setMeasuredDimension(Math.round(52 * dp), Math.round(32 * dp));
    }

    @Override
    protected void onDraw(Canvas c) {
        float h = 32 * dp, w = 52 * dp;
        Context x = getContext();
        if (at < 1) {  // off: an outline and a small handle
            float line = 2 * dp;
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(line);
            paint.setColor(x.getColor(R.color.outline));
            c.drawRoundRect(line / 2, line / 2, w - line / 2, h - line / 2, h / 2, h / 2, paint);
            paint.setStyle(Paint.Style.FILL);
        }
        if (at > 0) {
            paint.setColor(x.getColor(R.color.primary));
            paint.setAlpha(Math.round(255 * at));
            c.drawRoundRect(0, 0, w, h, h / 2, h / 2, paint);
        }
        paint.setColor(x.getColor(at > 0.5f ? R.color.on_primary : R.color.outline));
        float cx = 16 * dp + 20 * dp * at;
        c.drawCircle(cx, h / 2, (8 + 4 * at) * dp, paint);
        if (at > 0.5f) {
            int half = Math.round(8 * dp), mx = Math.round(cx), my = Math.round(h / 2);
            tick.setBounds(mx - half, my - half, mx + half, my + half);
            tick.setAlpha(Math.round(255 * (2 * at - 1)));
            tick.draw(c);
        }
    }
}
