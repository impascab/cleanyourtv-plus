package com.gathin.tvhome;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;

/** The Settings sidebar's icons, drawn as simple line art so they share one size and stroke. */
final class SectionIcon extends Drawable {

    static final int GRID = 0, SHELF = 1, CLOCK = 2, DOCK = 3, THEME = 4, WALLPAPER = 5, FOCUS = 6, MOTION = 7, SYSTEM = 8,
            HEADER = 9, DATE = 10, GLOW = 11, SCREENSAVER = 12;

    private final int kind;
    private final int size;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();
    private final Path path = new Path();

    SectionIcon(int kind, int sizePx) {
        this.kind = kind;
        this.size = sizePx;
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
        p.setColor(0xFFFFFFFF);
        setBounds(0, 0, sizePx, sizePx);
    }

    @Override public int getIntrinsicWidth() { return size; }
    @Override public int getIntrinsicHeight() { return size; }

    @Override
    public void draw(Canvas c) {
        float s = getBounds().width(), u = s / 24f;
        p.setStrokeWidth(1.8f * u);
        p.setStyle(Paint.Style.STROKE);
        c.save();
        c.translate(getBounds().left, getBounds().top);
        switch (kind) {
            case GRID:
                for (int i = 0; i < 4; i++) {
                    float x = (i % 2 == 0 ? 3 : 13) * u, y = (i < 2 ? 3 : 13) * u;
                    r.set(x, y, x + 8 * u, y + 8 * u);
                    c.drawRoundRect(r, 2 * u, 2 * u, p);
                }
                break;
            case SHELF:
                r.set(3 * u, 4 * u, 21 * u, 12 * u);
                c.drawRoundRect(r, 2 * u, 2 * u, p);
                c.drawLine(3 * u, 16 * u, 21 * u, 16 * u, p);
                c.drawLine(3 * u, 20 * u, 14 * u, 20 * u, p);
                break;
            case CLOCK:
                c.drawCircle(12 * u, 12 * u, 9 * u, p);
                c.drawLine(12 * u, 12 * u, 12 * u, 7 * u, p);
                c.drawLine(12 * u, 12 * u, 16 * u, 14 * u, p);
                break;
            case DOCK:
                r.set(2 * u, 13 * u, 22 * u, 20 * u);
                c.drawRoundRect(r, 3.5f * u, 3.5f * u, p);
                for (int i = 0; i < 3; i++) c.drawPoint((7 + 5 * i) * u, 16.5f * u, p);
                break;
            case THEME:
                c.drawCircle(12 * u, 12 * u, 9 * u, p);
                p.setStyle(Paint.Style.FILL);
                r.set(3 * u, 3 * u, 21 * u, 21 * u);
                c.drawArc(r, 90, 180, true, p);
                break;
            case WALLPAPER:
                path.reset();
                path.moveTo(2 * u, 20 * u);
                path.lineTo(9 * u, 9 * u);
                path.lineTo(13 * u, 15 * u);
                path.lineTo(16 * u, 11 * u);
                path.lineTo(22 * u, 20 * u);
                path.close();
                c.drawPath(path, p);
                c.drawCircle(17 * u, 5 * u, 1.8f * u, p);
                break;
            case FOCUS:
                c.drawCircle(12 * u, 12 * u, 9 * u, p);
                c.drawCircle(12 * u, 12 * u, 4.5f * u, p);
                break;
            case HEADER:   // the top bar: a clock on the left, two round buttons on the right, the grid's edge below
                c.drawCircle(7 * u, 9 * u, 4 * u, p);
                c.drawLine(7 * u, 9 * u, 7 * u, 7 * u, p);
                c.drawCircle(15 * u, 9 * u, 2 * u, p);
                c.drawCircle(20 * u, 9 * u, 2 * u, p);
                c.drawLine(2 * u, 17 * u, 22 * u, 17 * u, p);
                c.drawLine(2 * u, 21 * u, 14 * u, 21 * u, p);
                break;
            case DATE:   // a calendar page
                r.set(3 * u, 5 * u, 21 * u, 21 * u);
                c.drawRoundRect(r, 2.5f * u, 2.5f * u, p);
                c.drawLine(3 * u, 10 * u, 21 * u, 10 * u, p);
                c.drawLine(8 * u, 3 * u, 8 * u, 7 * u, p);
                c.drawLine(16 * u, 3 * u, 16 * u, 7 * u, p);
                c.drawPoint(8 * u, 15 * u, p);
                c.drawPoint(12 * u, 15 * u, p);
                c.drawPoint(16 * u, 15 * u, p);
                break;
            case GLOW:   // a light with rays around it
                c.drawCircle(12 * u, 12 * u, 4 * u, p);
                for (int i = 0; i < 8; i++) {
                    double a = Math.PI / 4 * i;
                    float cos = (float) Math.cos(a), sin = (float) Math.sin(a);
                    c.drawLine(12 * u + cos * 7 * u, 12 * u + sin * 7 * u, 12 * u + cos * 10 * u, 12 * u + sin * 10 * u, p);
                }
                break;
            case SCREENSAVER:   // a screen on its stand, with a crescent moon on it
                r.set(2.5f * u, 4 * u, 21.5f * u, 17 * u);
                c.drawRoundRect(r, 2 * u, 2 * u, p);
                c.drawLine(9 * u, 20.5f * u, 15 * u, 20.5f * u, p);
                // the moon: a circle with an offset circle taken out of it
                path.reset();
                path.addCircle(11.5f * u, 10.5f * u, 4 * u, Path.Direction.CW);
                Path bite = new Path();
                bite.addCircle(14 * u, 9 * u, 3.4f * u, Path.Direction.CW);
                path.op(bite, Path.Op.DIFFERENCE);
                c.drawPath(path, p);
                break;
            case MOTION:   // a ball with speed lines trailing behind it
                c.drawCircle(15.5f * u, 12 * u, 5 * u, p);
                c.drawLine(3.5f * u, 8.5f * u, 8.5f * u, 8.5f * u, p);
                c.drawLine(1.5f * u, 12 * u, 8 * u, 12 * u, p);
                c.drawLine(3.5f * u, 15.5f * u, 8.5f * u, 15.5f * u, p);
                break;
            default: {   // SYSTEM: the usual settings gear, eight teeth around a centre hole
                path.reset();
                for (int i = 0; i < 8; i++) {
                    double a = Math.PI / 4 * i;
                    double[] angles = {a - 0.30, a - 0.17, a + 0.17, a + 0.30};
                    float[] radii = {7.2f, 9.8f, 9.8f, 7.2f};
                    for (int k = 0; k < 4; k++) {
                        float x = 12 * u + (float) Math.cos(angles[k]) * radii[k] * u;
                        float y = 12 * u + (float) Math.sin(angles[k]) * radii[k] * u;
                        if (i == 0 && k == 0) path.moveTo(x, y);
                        else path.lineTo(x, y);
                    }
                }
                path.close();
                c.drawPath(path, p);
                c.drawCircle(12 * u, 12 * u, 3 * u, p);
            }
        }
        c.restore();
    }

    @Override public void setAlpha(int alpha) { p.setAlpha(alpha); }
    @Override public void setColorFilter(ColorFilter cf) { p.setColorFilter(cf); }
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}
