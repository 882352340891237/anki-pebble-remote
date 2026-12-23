package com.reviewremote.helper;

import android.animation.TimeInterpolator;
import android.animation.ValueAnimator;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.view.animation.OvershootInterpolator;

/**
 * The background of a list row, card or button in the Material 3 Expressive style: a rounded shape
 * whose corners change while it's pressed or once it's selected.
 */
final class Segment extends Drawable {
    /** More than half of any height, so the ends are round. */
    static final float FULL = 10000;

    private static final TimeInterpolator SPRING = new OvershootInterpolator(1.4f);

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final RectF box = new RectF();
    /** Corner radii at rest, while pressed and now: top left, top right, bottom right, bottom left. */
    private float[] rest = new float[4], pressed = new float[4], now;
    private final float[] eight = new float[8];
    private boolean down;
    private ValueAnimator moving;

    Segment(int color) {
        paint.setColor(color);
    }

    void color(int color) {
        paint.setColor(color);
        invalidateSelf();
    }

    void corners(float topLeft, float topRight, float bottomRight, float bottomLeft, float whilePressed) {
        rest = new float[] {topLeft, topRight, bottomRight, bottomLeft};
        pressed = new float[] {whilePressed, whilePressed, whilePressed, whilePressed};
        move();
    }

    private void move() {
        final float[] from = now, to = down ? pressed : rest;
        if (moving != null) moving.cancel();
        if (from == null || !isVisible() || getCallback() == null) {
            now = to.clone();
            invalidateSelf();
            return;
        }
        // Round ends count as half the height, or most of the movement would happen out of sight.
        final float most = Math.min(getBounds().width(), getBounds().height()) / 2f;
        moving = ValueAnimator.ofFloat(0, 1);
        moving.setDuration(250);
        moving.setInterpolator(SPRING);
        moving.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(ValueAnimator a) {
                float f = (Float) a.getAnimatedValue();
                float[] r = new float[4];
                for (int i = 0; i < 4; i++) {
                    float start = Math.min(from[i], most), end = Math.min(to[i], most);
                    r[i] = f >= 1 && a.getAnimatedFraction() >= 1 ? to[i] : Math.max(0, start + (end - start) * f);
                }
                now = r;
                invalidateSelf();
            }
        });
        moving.start();
    }

    @Override
    public boolean isStateful() {
        return true;
    }

    @Override
    protected boolean onStateChange(int[] state) {
        boolean is = false;
        for (int s : state) if (s == android.R.attr.state_pressed) is = true;
        if (is == down) return false;
        down = is;
        move();
        return true;
    }

    @Override
    public void draw(Canvas canvas) {
        shape();
        canvas.drawPath(path, paint);
    }

    private void shape() {
        box.set(getBounds());
        float most = Math.min(box.width(), box.height()) / 2;
        for (int i = 0; i < 4; i++) eight[2 * i] = eight[2 * i + 1] = now == null ? 0 : Math.min(now[i], most);
        path.reset();
        path.addRoundRect(box, eight, Path.Direction.CW);
    }

    @Override
    public void getOutline(Outline outline) {
        shape();
        outline.setConvexPath(path);
    }

    @Override
    public void setAlpha(int alpha) {
        paint.setAlpha(alpha);
        invalidateSelf();
    }

    @Override
    public void setColorFilter(ColorFilter f) {
        paint.setColorFilter(f);
        invalidateSelf();
    }

    @Override
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }
}
