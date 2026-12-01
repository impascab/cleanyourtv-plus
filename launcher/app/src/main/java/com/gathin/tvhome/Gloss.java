package com.gathin.tvhome;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;

/**
 * The tvOS card's light: a soft radial highlight near the top of the focused tile that slides the opposite way to
 * the tile's tilt (as if a fixed light were catching a moving card), and for the "tvOS + rim" style a hair-thin
 * light rim inside the edge. Drawn in the card's overlay, so the card's outline clips it to the squircle.
 */
final class Gloss extends Drawable {

    private final Paint light = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint rim = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path shape = new Path();
    private final boolean withRim;
    private final float density;
    private float radius, rx, ry;
    private int shapeW = -1, shapeH = -1;

    Gloss(boolean withRim, float density) {
        this.withRim = withRim;
        this.density = density;
        rim.setStyle(Paint.Style.STROKE);
        rim.setStrokeWidth(1.5f * density);
        rim.setColor(0x8CFFFFFF);
    }

    void setRadius(float r) {
        if (r == radius) return;
        radius = r;
        shapeW = -1;
        invalidateSelf();
    }

    /** The card's current rotation in degrees; the highlight moves against it. */
    void lean(float rotationX, float rotationY) {
        if (rotationX == rx && rotationY == ry) return;
        rx = rotationX;
        ry = rotationY;
        invalidateSelf();
    }

    @Override
    public void draw(Canvas canvas) {
        Rect b = getBounds();
        int w = b.width(), h = b.height();
        if (w <= 0 || h <= 0) return;
        float cx = b.left + w * (0.5f - ry / 32f);
        float cy = b.top + h * (-0.12f + rx / 40f);
        float reach = Math.max(w, h) * 0.95f;
        light.setShader(new RadialGradient(cx, cy, reach,
                new int[]{0x55FFFFFF, 0x1AFFFFFF, 0x00FFFFFF}, new float[]{0f, 0.42f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawRect(b, light);
        if (withRim) {
            if (shapeW != w || shapeH != h) {
                float inset = rim.getStrokeWidth() / 2f;
                Squircle.build(shape, w - 2 * inset, h - 2 * inset, Math.max(0f, radius - inset));
                shape.offset(b.left + inset, b.top + inset);
                shapeW = w;
                shapeH = h;
            }
            canvas.drawPath(shape, rim);
        }
    }

    @Override public void setAlpha(int alpha) { light.setAlpha(alpha); rim.setAlpha(alpha); }
    @Override public void setColorFilter(ColorFilter cf) {}
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}
