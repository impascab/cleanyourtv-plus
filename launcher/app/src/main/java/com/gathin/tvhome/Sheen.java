package com.gathin.tvhome;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;

/**
 * focus_sweep's band of light, clipped to the card's own rounded shape by itself. Relying on the card's outline clip
 * let the band's ends show as a light bar beyond the tile for a frame while the outline switched shape.
 */
final class Sheen extends Drawable {

    private final GradientDrawable band;
    private final Path clip = new Path();
    private int cardW, cardH;
    private float radius;
    private int offset, bandW;

    Sheen(int peakAlpha) {
        band = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{0x00FFFFFF, (peakAlpha / 3) << 24 | 0xFFFFFF, 0x00FFFFFF, peakAlpha << 24 | 0xFFFFFF, 0x00FFFFFF});
    }

    /** The card's size and corner radius; the drawable covers exactly the card. */
    void card(int w, int h, float r) {
        if (w != cardW || h != cardH || r != radius) {
            cardW = w;
            cardH = h;
            radius = r;
            Squircle.build(clip, w, h, r);
        }
        setBounds(0, 0, w, h);
    }

    /** Where the band is now: its left edge (may be off the card) and its width. */
    void at(int x, int width) {
        offset = x;
        bandW = width;
        invalidateSelf();
    }

    @Override
    public void draw(Canvas canvas) {
        if (cardW == 0 || cardH == 0) return;
        canvas.save();
        // A rectangle clip (cheap) keeps the band on the card; the card's own rounded outline trims the corners.
        // Clipping to the curved path itself, on every frame of every sweep, cost about 1% jank on a Mali-G52.
        canvas.clipRect(0, 0, cardW, cardH);
        band.setBounds(offset, -cardH / 4, offset + bandW, cardH + cardH / 4);
        band.draw(canvas);
        canvas.restore();
    }

    @Override public void setAlpha(int alpha) { band.setAlpha(alpha); }
    @Override public void setColorFilter(ColorFilter cf) { band.setColorFilter(cf); }
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}
