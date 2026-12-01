package com.gathin.tvhome;

import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Draws one GlowView picture from a frozen copy of its settings, so it can run on a background thread while the
 * view keeps showing the previous picture: a glow with several blurs takes milliseconds of CPU, and drawing it on
 * the main thread at each focus move cost about 1% jank on a Mali-G52 TV.
 */
final class GlowPainter {

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint clear = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF tile = new RectF(), r = new RectF(), other = new RectF();
    private final Path path = new Path();
    final float density, pad, reachMax, blur;
    final int shape;
    float tileW, tileH, radius, cap, hueShift, marginL, marginT, othersRadius;
    int color;
    final List<RectF> others = new ArrayList<>();

    GlowPainter(int shape, float density, float pad, float reachMax, float blur) {
        this.shape = shape;
        this.density = density;
        this.pad = pad;
        this.reachMax = reachMax;
        this.blur = blur;
        clear.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.CLEAR));
    }

    /** How far the light may reach past the tile: the strength's reach, capped by the room between tiles. */
    float reach() {
        return Math.max(4f * density, Math.min(reachMax, cap));
    }


    /** How far a BlurMaskFilter of this radius spreads past the shape: three sigmas (Skia: sigma = 0.57735 r + 0.5). */
    static float tail(float radius) {
        return 3f * (0.57735f * Math.max(1f, radius) + 0.5f);
    }

    /**
     * How far each shape's light really reaches past the tile's edge, blur included: left, top, right, bottom, in px.
     * The glow view must hold all of it, or its edge cuts the light while it is still bright (seen when the reach is
     * capped by a tight gap, as in a zoomed grid row). The shapes match the drawing below.
     */
    static float[] extent(int shape, float rch, float blur, float density, float tileW, float tileH) {
        float d = density, a;
        switch (shape) {
            case Effects.RIM: a = 8.5f * d + tail(Math.max(3f * d, rch * 0.45f)); break;
            case Effects.NEON: a = Math.min(rch * 0.4f, 7f * d) + 4.5f * d + tail(Math.max(2f, rch * 0.55f)); break;
            case Effects.SPILL: a = rch * 0.6f + 1.5f * d + tail(rch * 0.8f); break;
            case Effects.BACKLIGHT: a = rch * 0.75f + tail(rch * 0.45f); break;
            case Effects.UNDERGLOW: {
                float t = tail(blur * 0.3f), hh = rch * 1.6f + 10f * d;
                float side = tileW * 0.06f + t;
                return new float[]{side, Math.max(0f, hh - tileH * 0.92f + t), side, hh - tileH * 0.08f + t};
            }
            case Effects.STAGE:
            case Effects.VOLUMETRIC: {
                float side = Math.max(tileW * 0.08f + tail(9f * d), tileW * 0.05f + tail(6f * d));
                return new float[]{side, 0f, side, rch * 0.9f + 10f * d + tail(6f * d)};
            }
            case Effects.SOFTBOX: {
                float side = tileW * 0.08f + tail(16f * d);
                return new float[]{side, 0f, side, tileH * 0.16f + tail(5f * d)};
            }
            default: a = rch * 0.5f + 1.5f * d + tail(blur);   // the halo ring
        }
        return new float[]{a, a, a, a};
    }

    private int shifted(int alpha) {
        float[] hsv = new float[3];
        Color.colorToHSV(color, hsv);
        hsv[0] = (hsv[0] + hueShift + 360f) % 360f;
        return Color.HSVToColor(alpha, hsv);
    }


    void render(Canvas canvas) {
        float left = marginL + pad, top = marginT + pad;
        tile.set(left, top, left + tileW, top + tileH);
        float rch = reach();
        int c = shifted(255);
        paint.reset();
        paint.setAntiAlias(true);
        switch (shape) {
            case Effects.UNDERGLOW: underglow(canvas, rch, c); break;
            case Effects.BACKLIGHT: backlight(canvas, rch, c); break;
            case Effects.RIM: rim(canvas, rch, c); break;
            case Effects.NEON: neon(canvas, rch, c); break;
            case Effects.SPILL: ring(canvas, rch * 0.6f, rch * 0.8f, shifted(205)); break;
            case Effects.STAGE: stage(canvas, rch, c); break;
            case Effects.SOFTBOX: softbox(canvas, rch, c); break;
            case Effects.VOLUMETRIC: volumetric(canvas, rch, c); break;
            default: ring(canvas, rch * 0.5f, blur, c);
        }
        for (RectF o : others) {
            other.set(o);
            other.offset(tile.centerX(), tile.centerY());
            canvas.drawRoundRect(other, othersRadius, othersRadius, clear);   // never over the other tiles
        }
        if (shape == Effects.STAGE) {
            faceLight(canvas, c);
        } else {
            canvas.drawRoundRect(tile, radius, radius, clear);   // never over the tile's face
        }
    }

    /** A soft band all around the tile, starting at its edge. */
    private void ring(Canvas canvas, float width, float soften, int c) {
        float out = width / 2f + 1.5f * density;
        r.set(tile.left - out, tile.top - out, tile.right + out, tile.bottom + out);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(width);
        paint.setColor(c);
        paint.setMaskFilter(new BlurMaskFilter(Math.max(1f, soften), BlurMaskFilter.Blur.NORMAL));
        canvas.drawRoundRect(r, radius + out, radius + out, paint);
    }

    /** A pool of light under the tile, falling onto the dock. */
    private void underglow(Canvas canvas, float rch, int c) {
        float cx = tile.centerX(), cy = tile.bottom - tile.height() * 0.08f, hw = tile.width() * 0.56f,
                hh = rch * 1.6f + 10f * density;
        r.set(cx - hw, cy - hh, cx + hw, cy + hh);
        paint.setShader(new RadialGradient(cx, cy, hw, new int[]{c, c, withAlpha(c, 170), withAlpha(c, 0)},
                new float[]{0f, 0.35f, 0.7f, 1f}, Shader.TileMode.CLAMP));
        paint.setMaskFilter(new BlurMaskFilter(Math.max(1f, blur * 0.3f), BlurMaskFilter.Blur.NORMAL));
        canvas.save();
        canvas.scale(1f, hh / hw, cx, cy);
        canvas.drawCircle(cx, cy, hw, paint);
        canvas.restore();
    }

    /** A diffuse bloom behind the whole tile, like light behind a poster. */
    private void backlight(Canvas canvas, float rch, int c) {
        float out = rch * 0.75f;
        r.set(tile.left - out, tile.top - out, tile.right + out, tile.bottom + out);
        paint.setColor(c);
        paint.setMaskFilter(new BlurMaskFilter(Math.max(1f, rch * 0.45f), BlurMaskFilter.Blur.NORMAL));
        canvas.drawRoundRect(r, radius + out, radius + out, paint);   // twice: a bloom dense enough to read
        canvas.drawRoundRect(r, radius + out, radius + out, paint);
    }

    /** A thin bright edge just outside the tile, with a short glow. */
    private void rim(Canvas canvas, float rch, int c) {
        ring(canvas, 7f * density, Math.max(3f * density, rch * 0.45f), c);
        float out = 1.5f * density;
        r.set(tile.left - out, tile.top - out, tile.right + out, tile.bottom + out);
        paint.setMaskFilter(null);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1.6f * density);
        paint.setColor(c);
        canvas.drawRoundRect(r, radius + out, radius + out, paint);
    }

    /** A crisp line a little outside the tile, with a bloom around it. */
    private void neon(Canvas canvas, float rch, int c) {
        float out = Math.min(rch * 0.4f, 7f * density) + 2f * density;
        r.set(tile.left - out, tile.top - out, tile.right + out, tile.bottom + out);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(5f * density);
        paint.setColor(c);
        paint.setMaskFilter(new BlurMaskFilter(Math.max(2f, rch * 0.55f), BlurMaskFilter.Blur.NORMAL));
        canvas.drawRoundRect(r, radius + out, radius + out, paint);
        paint.setMaskFilter(null);
        paint.setStrokeWidth(2f * density);
        paint.setColor(blend(c, 0xFFFFFFFF, 0.35f));
        canvas.drawRoundRect(r, radius + out, radius + out, paint);
    }

    /** A feathered beam from above, wider where it meets the tile. */
    private void beam(Canvas canvas, int c, int bottomAlpha, float topWidth, float softness) {
        float cx = tile.centerX();
        float baseY = tile.top + tile.height() * 0.4f;
        path.reset();
        path.moveTo(cx - tile.width() * topWidth, 0);
        path.lineTo(cx + tile.width() * topWidth, 0);
        path.lineTo(tile.right + tile.width() * 0.08f, baseY);
        path.lineTo(tile.left - tile.width() * 0.08f, baseY);
        path.close();
        paint.setShader(new LinearGradient(0, 0, 0, baseY, withAlpha(c, 0), withAlpha(c, bottomAlpha), Shader.TileMode.CLAMP));
        paint.setMaskFilter(new BlurMaskFilter(Math.max(1f, softness), BlurMaskFilter.Blur.NORMAL));
        canvas.drawPath(path, paint);
        paint.setShader(null);
    }

    /** A pool of light on the surface below the tile. */
    private void pool(Canvas canvas, float rch, int c, int alpha) {
        float cx = tile.centerX(), cy = tile.bottom + 2f * density, hw = tile.width() * 0.55f, hh = rch * 0.9f + 8f * density;
        paint.setShader(new RadialGradient(cx, cy, hw, new int[]{withAlpha(c, alpha), withAlpha(c, alpha / 3), withAlpha(c, 0)},
                new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP));
        paint.setMaskFilter(new BlurMaskFilter(Math.max(1f, 6f * density), BlurMaskFilter.Blur.NORMAL));
        canvas.save();
        canvas.scale(1f, hh / hw, cx, cy);
        canvas.drawCircle(cx, cy, hw, paint);
        canvas.restore();
        paint.setShader(null);
    }

    /** Stage light: a beam from above, a lit pool below and the light falling on the tile's front. */
    private void stage(Canvas canvas, float rch, int c) {
        beam(canvas, c, 190, 0.08f, 9f * density);
        pool(canvas, rch, c, 210);
    }

    /** The stage light on the tile: brightest at the top edge, fading down the face, clipped to the tile's shape. */
    private void faceLight(Canvas canvas, int c) {
        canvas.save();
        path.reset();
        path.addRoundRect(tile, radius, radius, Path.Direction.CW);
        canvas.clipPath(path);
        paint.setMaskFilter(null);
        paint.setShader(new LinearGradient(0, tile.top, 0, tile.top + tile.height() * 0.7f,
                withAlpha(blend(c, 0xFFFFFFFF, 0.25f), 120), withAlpha(c, 0), Shader.TileMode.CLAMP));
        canvas.drawRect(tile, paint);
        float cx = tile.centerX(), hw = tile.width() * 0.32f;
        paint.setShader(new RadialGradient(cx, tile.top, hw, new int[]{0x66FFFFFF, withAlpha(c, 60), withAlpha(c, 0)},
                new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawRect(tile.left, tile.top, tile.right, tile.top + hw, paint);
        paint.setShader(null);
        canvas.restore();
    }

    /** Softbox: a large diffuse light panel above the tile, grazing its top edge. */
    private void softbox(Canvas canvas, float rch, int c) {
        float bottom = tile.top - tile.height() * 0.1f;
        r.set(tile.left - tile.width() * 0.08f, bottom - tile.height() * 0.75f, tile.right + tile.width() * 0.08f, bottom);
        paint.setShader(new LinearGradient(0, r.top, 0, r.bottom, withAlpha(c, 40), withAlpha(c, 200), Shader.TileMode.CLAMP));
        paint.setMaskFilter(new BlurMaskFilter(Math.max(1f, 16f * density), BlurMaskFilter.Blur.NORMAL));
        canvas.drawRoundRect(r, r.height() * 0.4f, r.height() * 0.4f, paint);
        float cx = tile.centerX(), hw = tile.width() * 0.48f, hh = tile.height() * 0.16f;
        paint.setShader(new RadialGradient(cx, tile.top, hw, new int[]{withAlpha(c, 230), withAlpha(c, 0)}, null,
                Shader.TileMode.CLAMP));
        paint.setMaskFilter(new BlurMaskFilter(Math.max(1f, 5f * density), BlurMaskFilter.Blur.NORMAL));
        canvas.save();
        canvas.scale(1f, hh / hw, cx, tile.top);
        canvas.drawCircle(cx, tile.top, hw, paint);
        canvas.restore();
        paint.setShader(null);
    }

    /** Volumetric: a faint beam with dust hanging in it, and a pool below. */
    private void volumetric(Canvas canvas, float rch, int c) {
        beam(canvas, c, 140, 0.11f, 7f * density);
        pool(canvas, rch, c, 180);
        Random dust = new Random(7);
        float baseY = tile.top + tile.height() * 0.35f;
        paint.setMaskFilter(null);
        paint.setStyle(Paint.Style.FILL);
        for (int i = 0; i < 34; i++) {
            float y = dust.nextFloat() * baseY;
            float halfWidth = tile.width() * (0.11f + (0.6f - 0.11f) * (y / baseY));
            float x = tile.centerX() + (dust.nextFloat() * 2f - 1f) * halfWidth * 0.85f;
            paint.setColor(withAlpha(blend(c, 0xFFFFFFFF, 0.6f), 90 + dust.nextInt(140)));
            canvas.drawCircle(x, y, (0.8f + dust.nextFloat()) * density, paint);
        }
    }

    private static int withAlpha(int c, int a) {
        return (Math.max(0, Math.min(255, a)) << 24) | (c & 0xFFFFFF);
    }

    private static int blend(int a, int b, float t) {
        int r = (int) (Color.red(a) + (Color.red(b) - Color.red(a)) * t);
        int g = (int) (Color.green(a) + (Color.green(b) - Color.green(a)) * t);
        int bl = (int) (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * t);
        return Color.argb(255, r, g, bl);
    }
}
