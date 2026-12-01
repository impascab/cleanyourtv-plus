package com.gathin.tvhome;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.ComposeShader;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;

/**
 * The painting the look styles share (DockStyle): the wood-grain and paper textures, soft shadows without blur, and
 * the dock's own drawings (wooden shelf, hover platform, paper strip, pill bar). Everything is plain Canvas work:
 * shapes, gradients and two small tiling bitmaps, no blur. Sizes are written in the mock-up's pixels at 1920 x 1080
 * and scaled by {@link #u}, so they follow the screen's density.
 */
final class StyleArt {

    /** One mock-up pixel (the mock-up is drawn at density 2). */
    final float u;
    final float density;
    private final Context ctx;
    private Bitmap wood, paper;
    private Typeface hand;

    final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint shade = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path(), path2 = new Path();
    private final RectF r = new RectF(), r2 = new RectF();
    private final Matrix m = new Matrix();
    private final float[] radii = new float[8];

    StyleArt(Context ctx) {
        this.ctx = ctx.getApplicationContext();
        density = ctx.getResources().getDisplayMetrics().density;
        u = density / 2f;
    }

    // ---- textures -------------------------------------------------------------------------------------------

    /** ambientCG Wood 099 (CC0, TEXTURE-NOTICE.txt), 256 x 128 with the grain running across. */
    Bitmap wood() {
        if (wood == null) {
            try {
                wood = BitmapFactory.decodeResource(ctx.getResources(), R.drawable.wood_grain);
            } catch (OutOfMemoryError ignored) {
                // the tint alone still reads as wood
            }
        }
        return wood;
    }

    /** Kraft paper: a tiny tile of fibres (dark and light specks) made once, so it repeats without a seam. */
    Bitmap paper() {
        if (paper == null) {
            int s = 64;
            paper = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(paper);
            c.drawColor(0xFFC9A274);
            Paint d = new Paint(Paint.ANTI_ALIAS_FLAG);
            java.util.Random rnd = new java.util.Random(7);
            for (int i = 0; i < 150; i++) {
                boolean dark = i % 2 == 0;
                d.setColor(dark ? 0x2E5A3C1E : 0x2EFFF0D2);
                float x = rnd.nextFloat() * s, y = rnd.nextFloat() * s, len = 1f + rnd.nextFloat() * 4f;
                d.setStrokeWidth(0.8f + rnd.nextFloat());
                float a = rnd.nextFloat() * 6.283f;
                float dx = (float) Math.cos(a) * len, dy = (float) Math.sin(a) * len;
                // drawn three times over, so a fibre crossing the edge carries on in the next tile
                for (int ox = -s; ox <= s; ox += s) {
                    for (int oy = -s; oy <= s; oy += s) c.drawLine(x + ox, y + oy, x + ox + dx, y + oy + dy, d);
                }
            }
        }
        return paper;
    }

    /** The handwriting font for the paper style's doodles (Caveat, bundled for the clock). */
    Typeface hand() {
        if (hand == null) {
            try {
                hand = ctx.getResources().getFont(R.font.clk_caveat);
            } catch (RuntimeException e) {
                hand = Typeface.DEFAULT;
            }
        }
        return hand;
    }

    /**
     * The wood grain tinted with a top-to-bottom gradient (multiplied, as the mock-up's background-blend-mode), in
     * local coordinates: y from top to bottom. ox/oy move the grain so neighbouring boards do not repeat it.
     */
    Shader woodShader(float top, float bottom, int c1, int c2, float ox, float oy) {
        LinearGradient tint = new LinearGradient(0, top, 0, bottom, c1, c2, Shader.TileMode.CLAMP);
        Bitmap w = wood();
        if (w == null) return tint;
        BitmapShader grain = new BitmapShader(w, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT);
        Matrix gm = new Matrix();
        float k = 560f * u / w.getWidth();
        gm.setScale(k, k);
        gm.postTranslate(ox, oy);
        grain.setLocalMatrix(gm);
        return new ComposeShader(grain, tint, PorterDuff.Mode.MULTIPLY);
    }

    // ---- shadows ---------------------------------------------------------------------------------------------

    /**
     * A box-shadow without blur: the shape grown by spread, then a few rounded rects stepping out over the blur
     * width, each faint, so their overlap fades from the full alpha inside to nothing outside.
     */
    void softShadow(Canvas c, RectF rect, float radius, float dx, float dy, float blur, float spread, float alpha) {
        int n = 6;
        float each = (float) (1 - Math.pow(1 - Math.min(0.99f, alpha), 1.0 / n));
        shade.setShader(null);
        shade.setStyle(Paint.Style.FILL);
        shade.setColor(Math.round(each * 255) << 24);
        for (int i = 0; i < n; i++) {
            float g = spread - blur / 2f + blur * (i + 0.5f) / n;
            r2.set(rect.left - g + dx, rect.top - g + dy, rect.right + g + dx, rect.bottom + g + dy);
            float rr = Math.max(0f, radius + g);
            c.drawRoundRect(r2, rr, rr, shade);
        }
    }

    /** A soft glow ring around a rounded rect: like softShadow, in a colour. */
    void glow(Canvas c, RectF rect, float radius, float reach, int rgb, float alpha) {
        int n = 5;
        float each = (float) (1 - Math.pow(1 - Math.min(0.99f, alpha), 1.0 / n));
        shade.setShader(null);
        shade.setStyle(Paint.Style.FILL);
        shade.setColor((Math.round(each * 255) << 24) | (rgb & 0xFFFFFF));
        for (int i = 0; i < n; i++) {
            float g = reach * (i + 1) / n;
            r2.set(rect.left - g, rect.top - g, rect.right + g, rect.bottom + g);
            c.drawRoundRect(r2, radius + g, radius + g, shade);
        }
    }

    /** An elliptic radial fade (a contact shadow or an underglow) filling the given box. */
    void oval(Canvas c, float l, float t, float rgt, float b, int color, float stop) {
        float cx = (l + rgt) / 2f, cy = (t + b) / 2f, rx = Math.max(1f, (rgt - l) / 2f), ry = Math.max(1f, (b - t) / 2f);
        RadialGradient g = new RadialGradient(0, 0, 1f, new int[]{color, color & 0xFFFFFF}, new float[]{0f, stop},
                Shader.TileMode.CLAMP);
        m.setScale(rx, ry);
        m.postTranslate(cx, cy);
        g.setLocalMatrix(m);
        p.setColor(0xFF000000);
        p.setShader(g);
        p.setStyle(Paint.Style.FILL);
        r.set(l, t, rgt, b);
        c.drawOval(r, p);
        p.setShader(null);
    }

    private static int alpha(int color, float a) {
        int base = color >>> 24;
        return (Math.round(base * Math.max(0f, Math.min(1f, a))) << 24) | (color & 0xFFFFFF);
    }

    // ---- the docks --------------------------------------------------------------------------------------------

    /**
     * Draws the dock style behind the tiles. tiles: the dock tiles' union (layout positions); gridW: the grid's width
     * (nothing can draw past it); room: the space above the tiles; t: ms for the hover platform's motion (0 still).
     */
    void dock(Canvas c, int style, RectF tiles, float gridW, float tileRadius, float room, long t,
              float[] cardEdges, int cards) {
        switch (style) {
            case DockStyle.WOOD: wood(c, tiles, gridW); break;
            case DockStyle.HOVER: hover(c, tiles, gridW, t); break;
            case DockStyle.PAPER: paperStrip(c, tiles, gridW); break;
            case DockStyle.PILL: pillBar(c, tiles, gridW, tileRadius, room, cardEdges, cards); break;
            default:
        }
    }

    /** Wooden shelf: a top surface whose front edge is exactly the front board's width, and the board. */
    private void wood(Canvas c, RectF tiles, float gridW) {
        float over = Math.max(0f, Math.min(40 * u, Math.min(tiles.left, gridW - tiles.right) - 1));
        float L = tiles.left - over, W = tiles.width() + 2 * over;
        c.save();
        c.translate(L, tiles.bottom);
        float top = -10 * u, topH = 42 * u, inset = 0.022f * W;
        float fy = top + topH, fh = 50 * u;
        // the deep shadow under the board (0 28px 36px .6)
        r.set(0, fy, W, fy + fh);
        softShadow(c, r, 6 * u, 0, 28 * u, 36 * u, 0, 0.6f);
        // top surface: a trapezoid in perspective
        path.rewind();
        path.moveTo(inset, top);
        path.lineTo(W - inset, top);
        path.lineTo(W, fy);
        path.lineTo(0, fy);
        path.close();
        p.setShader(null);
        p.setColor(0xFFB37A45);
        c.drawPath(path, p);
        p.setColor(0xFF000000);
        p.setShader(woodShader(top, fy, 0xFFF0B878, 0xFFC98446, 0, 0));
        c.drawPath(path, p);
        p.setShader(null);
        p.setColor(0x80FFE1B4);
        c.drawRect(0, fy - 2 * u, W, fy, p);
        // front board, rounded underneath
        radii[0] = radii[1] = radii[2] = radii[3] = 0;
        radii[4] = radii[5] = radii[6] = radii[7] = 6 * u;
        r.set(0, fy, W, fy + fh);
        path.rewind();
        path.addRoundRect(r, radii, Path.Direction.CW);
        p.setColor(0xFF7D4A23);
        c.drawPath(path, p);
        p.setColor(0xFF000000);
        p.setShader(woodShader(fy, fy + fh, 0xFFB8743A, 0xFF6E3A14, -130 * u, 40 * u));
        c.drawPath(path, p);
        p.setColor(0xFF000000);
        p.setShader(new LinearGradient(0, fy + fh - 16 * u, 0, fy + fh, 0, 0x59000000, Shader.TileMode.CLAMP));
        c.drawPath(path, p);
        p.setShader(null);
        // its lit front edge
        p.setColor(0x8CFFE2B4);
        c.drawRect(0, fy, W, fy + 3 * u, p);
        c.restore();
    }

    /** Hover platform: a scrim, three thrusters, the deck with its grid and cyan edge, the face with light strips. */
    private void hover(Canvas c, RectF tiles, float gridW, long t) {
        // the soft dark scrim behind the platform area: an ellipse, so it fades out before the grid's edges
        float cx = gridW / 2f;
        RadialGradient scrim = new RadialGradient(0, 0, 1f, new int[]{0x99000614, 0x66000614, 0x00000614},
                new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP);
        m.setScale(gridW * 0.62f, 330 * u);
        m.postTranslate(cx, tiles.bottom + 20 * u);
        scrim.setLocalMatrix(m);
        p.setColor(0xFF000000);
        p.setShader(scrim);
        c.drawRect(0, tiles.top - 320 * u, gridW, tiles.bottom + 360 * u, p);
        p.setShader(null);

        float over = Math.max(0f, Math.min(40 * u, Math.min(tiles.left, gridW - tiles.right) - 1));
        float L = tiles.left - over, W = tiles.width() + 2 * over;
        float bob = t == 0 ? 0 : -8 * u * (0.5f - 0.5f * (float) Math.cos(2 * Math.PI * (t % 4500) / 4500.0));
        c.save();
        c.translate(L, tiles.bottom + bob);
        float dTop = 7 * u, dBot = dTop + 46 * u, fBot = dBot + 40 * u;
        // thrusters under the face, flickering a little
        float[] at = {0.2f, 0.5f, 0.8f};
        for (int i = 0; i < 3; i++) {
            float x = at[i] * W;
            float fl = t == 0 ? 0 : tri((t + 1800 - i * 600) % 3600 / 3600f);   // 0..1..0 over 3.6 s
            RadialGradient g = new RadialGradient(0, 0, 1f,
                    new int[]{0xF2A0F0FF, 0x802896FF, 0x002896FF}, new float[]{0f, 0.3f, 0.68f}, Shader.TileMode.CLAMP);
            m.setScale(127 * u, 155 * u);
            m.postTranslate(x, fBot);
            g.setLocalMatrix(m);
            p.setColor(0xFF000000);
            p.setShader(g);
            p.setAlpha(Math.round(255 * (1f - 0.4f * fl)));
            c.drawRect(x - 90 * u, fBot, x + 90 * u, fBot + 110 * u, p);
            p.setAlpha(255);
        }
        p.setShader(null);
        // the deck: trapezoid, grid lines, a faint cyan wash and the glowing front edge
        float inset = 0.022f * W;
        path.rewind();
        path.moveTo(inset, dTop);
        path.lineTo(W - inset, dTop);
        path.lineTo(W, dBot);
        path.lineTo(0, dBot);
        path.close();
        p.setColor(0xFF000000);
        p.setShader(new LinearGradient(0, dTop, 0, dBot, 0xFF2C3442, 0xFF151A23, Shader.TileMode.CLAMP));
        c.drawPath(path, p);
        p.setShader(null);
        c.save();
        c.clipPath(path);
        p.setColor(0x385FE3FF);
        for (float x = 0; x < W; x += 84 * u) c.drawRect(x, dTop, x + 2 * u, dBot, p);
        p.setColor(0xFF000000);
        p.setShader(new LinearGradient(0, dTop, 0, dTop + 0.6f * 46 * u, 0x2E5FE3FF, 0x005FE3FF, Shader.TileMode.CLAMP));
        c.drawRect(0, dTop, W, dBot, p);
        p.setShader(null);
        c.restore();
        p.setColor(0xFF000000);
        p.setShader(new LinearGradient(0, dBot - 9 * u, 0, dBot + 12 * u, new int[]{0x005FE3FF, 0x995FE3FF, 0x005FE3FF},
                new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP));
        c.drawRect(0, dBot - 9 * u, W, dBot + 12 * u, p);
        p.setShader(null);
        p.setColor(0xFF7FE9FF);
        c.drawRect(0, dBot - 3 * u, W, dBot, p);
        // the face, with three pulsing strips
        radii[0] = radii[1] = radii[2] = radii[3] = 0;
        radii[4] = radii[5] = radii[6] = radii[7] = 14 * u;
        r.set(0, dBot, W, fBot);
        path.rewind();
        path.addRoundRect(r, radii, Path.Direction.CW);
        p.setColor(0xFF000000);
        p.setShader(new LinearGradient(0, dBot, 0, fBot, 0xFF1A1F2A, 0xFF07090D, Shader.TileMode.CLAMP));
        c.drawPath(path, p);
        p.setShader(null);
        float[] strips = {0.12f, 0.44f, 0.76f};
        for (int i = 0; i < 3; i++) {
            float a = t == 0 ? 1f : 0.25f + 0.75f * tri(((t + 2400 - i * 800) % 2400) / 2400f);
            float x = strips[i] * W, y = dBot + 16 * u;
            r.set(x, y, x + 90 * u, y + 8 * u);
            glow(c, r, 4 * u, 8 * u, 0x5FE3FF, 0.45f * a);
            p.setColor(alpha(0xFF5FE3FF, a));
            c.drawRoundRect(r, 4 * u, 4 * u, p);
        }
        c.restore();
    }

    /** 0 at the ends, 1 in the middle: a pulse that rises and falls once per cycle. */
    static float tri(float f) {
        return 0.5f - 0.5f * (float) Math.cos(2 * Math.PI * f);
    }

    /** The torn kraft strip, its shadow, a coffee ring and the pen doodles; the tape and clip go on top (paperOver). */
    private static final float[] TORN = {0, 3, 3, 0, 7, 2.5f, 12, .4f, 18, 3, 24, .8f, 31, 2.6f, 37, .2f, 44, 2.8f, 51, .6f,
            58, 3, 64, .4f, 71, 2.4f, 78, .5f, 85, 3, 91, .6f, 96, 2.4f, 100, .8f, 100, 97, 96, 99.6f, 90, 97.4f, 84, 100,
            77, 97.2f, 70, 99.4f, 63, 97, 56, 99.8f, 49, 97.2f, 42, 99.5f, 35, 97, 28, 99.8f, 21, 97.3f, 14, 99.5f, 7, 97.2f,
            0, 99.4f};

    /** The strip's box for these tiles: left, top, right, bottom. */
    void stripBox(RectF tiles, float gridW, RectF out) {
        out.set(Math.max(1f, tiles.left - 80 * u), tiles.top - 62 * u, Math.min(gridW - 1f, tiles.right + 80 * u),
                tiles.bottom + 107 * u);
    }

    private void paperStrip(Canvas c, RectF tiles, float gridW) {
        RectF box = new RectF();
        stripBox(tiles, gridW, box);
        path.rewind();
        for (int i = 0; i < TORN.length; i += 2) {
            float x = box.left + TORN[i] / 100f * box.width(), y = box.top + TORN[i + 1] / 100f * box.height();
            if (i == 0) path.moveTo(x, y);
            else path.lineTo(x, y);
        }
        path.close();
        // its shadow: the same shape, a little lower, three times faintly
        p.setShader(null);
        p.setColor(0x1F000000);
        for (float dy : new float[]{12 * u, 18 * u, 24 * u}) {
            c.save();
            c.translate(0, dy);
            c.drawPath(path, p);
            c.restore();
        }
        BitmapShader fibre = new BitmapShader(paper(), Shader.TileMode.REPEAT, Shader.TileMode.REPEAT);
        m.setScale(u * 1.5f, u * 1.5f);
        fibre.setLocalMatrix(m);
        p.setColor(0xFF000000);
        p.setShader(fibre);
        c.drawPath(path, p);
        p.setColor(0xFF000000);
        p.setShader(new LinearGradient(box.left, box.top, box.left + box.width() * 0.17f, box.bottom,
                0x14FFFFFF, 0x1F000000, Shader.TileMode.CLAMP));
        c.drawPath(path, p);
        p.setShader(null);
        // a coffee-cup ring
        p.setStyle(Paint.Style.STROKE);
        // (small, under the last tile, and clipped to the strip so it never reaches the next row)
        float rx = tiles.right - 135 * u, ry = tiles.bottom + 58 * u;
        if (rx + 50 * u < box.right) {
            c.save();
            c.clipPath(path);
            c.scale(1.05f, 1f, rx, ry);
            p.setStrokeWidth(7 * u);
            p.setColor(0x476E461E);
            c.drawCircle(rx, ry, 44 * u, p);
            p.setStrokeWidth(3 * u);
            p.setColor(0x1F6E461E);
            c.drawCircle(rx, ry, 39 * u, p);
            c.restore();
        }
        // pen doodles
        p.setStyle(Paint.Style.FILL);
        p.setTypeface(hand());
        p.setTextSize(44 * u);
        p.setColor(0xFF7A1F1F);
        float base = tiles.bottom + 96 * u;
        c.drawText("♥ watch me!", tiles.left - 30 * u, base, p);
        c.drawText("★ ★", tiles.right - 480 * u, base - 4 * u, p);
        p.setTypeface(null);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(4 * u);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setColor(0xFF2C4F9A);
        float sx = tiles.left + 390 * u, sy = tiles.bottom + 59 * u;
        c.save();
        c.rotate(-3, sx + 90 * u, sy + 20 * u);
        r.set(sx, sy - 40 * u, sx + 180 * u, sy + 40 * u);
        c.drawArc(r, 25, 130, false, p);
        c.restore();
        p.setStyle(Paint.Style.FILL);
        p.setStrokeCap(Paint.Cap.BUTT);
    }

    /** Washi tape on the strip's top corners and a paper clip over the last tile: drawn over the tiles. */
    void paperOver(Canvas c, RectF tiles, float gridW) {
        RectF box = new RectF();
        stripBox(tiles, gridW, box);
        tape(c, box.left - 24 * u, box.top - 20 * u, -14);
        tape(c, box.right + 24 * u - 170 * u, box.top - 20 * u, 12);
        // the clip: a bent wire, two loops
        float x = tiles.right - 110 * u, y = tiles.top - 88 * u;
        if (x + 46 * u > gridW) x = gridW - 50 * u;
        c.save();
        c.rotate(8, x + 23 * u, y + 70 * u);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(7 * u);
        r.set(x + 3.5f * u, y + 3.5f * u, x + 46 * u - 3.5f * u, y + 140 * u - 3.5f * u);
        p.setColor(0x4D000000);
        c.save();
        c.translate(2 * u, 4 * u);
        c.drawRoundRect(r, 20 * u, 20 * u, p);
        c.restore();
        p.setColor(0xFFB8BCC4);
        c.drawRoundRect(r, 20 * u, 20 * u, p);
        p.setStrokeWidth(5 * u);
        p.setColor(0xFFCDD1D8);
        r.set(x + 13 * u, y + 22 * u, x + 33 * u, y + 110 * u);
        c.drawRoundRect(r, 10 * u, 10 * u, p);
        c.restore();
        p.setStyle(Paint.Style.FILL);
    }

    private static final float[] TAPE = {0, 8, 4, 0, 8, 10, 12, 0, 100, 0, 96, 10, 100, 22, 96, 34, 100, 48, 96, 60, 100, 74,
            96, 88, 100, 100, 0, 100, 4, 88, 0, 74, 4, 60, 0, 48, 4, 34, 0, 22};

    private void tape(Canvas c, float x, float y, float deg) {
        float w = 170 * u, h = 48 * u;
        c.save();
        c.rotate(deg, x + w / 2, y + h / 2);
        c.translate(x, y);
        path2.rewind();
        for (int i = 0; i < TAPE.length; i += 2) {
            float px = TAPE[i] / 100f * w, py = TAPE[i + 1] / 100f * h;
            if (i == 0) path2.moveTo(px, py);
            else path2.lineTo(px, py);
        }
        path2.close();
        float d = 17 * u;
        p.setColor(0xFF000000);
        p.setShader(new LinearGradient(0, 0, d, d, new int[]{0xC7FFAABE, 0xC7FFAABE, 0xC7FFD7E1, 0xC7FFD7E1},
                new float[]{0f, 0.5f, 0.5f, 1f}, Shader.TileMode.REPEAT));
        c.drawPath(path2, p);
        p.setShader(null);
        c.restore();
    }

    /** The pill bar's padding round the tiles: the mock-up's 32px, less when the grid has no room for it. */
    float pillPad(RectF tiles, float gridW, float room) {
        return Math.max(4 * u, Math.min(32 * u, Math.min(room, Math.min(tiles.left, gridW - tiles.right) - 2)));
    }

    /** The translucent capsule round the tiles, its top highlight and hairline, and the divider before the last app. */
    private void pillBar(Canvas c, RectF tiles, float gridW, float tileRadius, float room, float[] edges, int cards) {
        float pad = pillPad(tiles, gridW, room);
        RectF bar = new RectF(tiles.left - pad, tiles.top - pad, tiles.right + pad, tiles.bottom + pad);
        float radius = tileRadius + pad;
        glassCapsule(c, bar, radius, true);
        if (cards >= 2) {
            float x = (edges[(cards - 2) * 2 + 1] + edges[(cards - 1) * 2]) / 2f;
            p.setColor(0x73FFFFFF);
            r.set(x - u, tiles.top + 28 * u, x + u, tiles.bottom - 28 * u);
            c.drawRoundRect(r, u, u, p);
        }
    }

    /** The pill style's glass: white 30% fading to 16%, a 1px top highlight, an inner hairline and a soft shadow. */
    void glassCapsule(Canvas c, RectF rect, float radius, boolean shadow) {
        if (shadow) softShadow(c, rect, radius, 0, 18 * u, 40 * u, 0, 0.3f);
        p.setStyle(Paint.Style.FILL);
        p.setColor(0xFF000000);
        p.setShader(new LinearGradient(0, rect.top, 0, rect.bottom, 0x4DFFFFFF, 0x29FFFFFF, Shader.TileMode.CLAMP));
        c.drawRoundRect(rect, radius, radius, p);
        p.setShader(null);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(Math.max(1f, u));
        p.setColor(0x59FFFFFF);
        r.set(rect.left + u / 2, rect.top + u / 2, rect.right - u / 2, rect.bottom - u / 2);
        c.drawRoundRect(r, radius, radius, p);
        p.setStyle(Paint.Style.FILL);
        float w = rect.width(), x0 = rect.left + Math.min(radius * 0.6f, w * 0.05f + radius * 0.4f), x1 = rect.right - (x0 - rect.left);
        if (x1 > x0) {
            p.setColor(0xFF000000);
            p.setShader(new LinearGradient(x0, 0, x1, 0, new int[]{0x00FFFFFF, 0xE6FFFFFF, 0x00FFFFFF}, null, Shader.TileMode.CLAMP));
            c.drawRect(x0, rect.top + 0.5f * u, x1, rect.top + 2f * u, p);
            p.setShader(null);
        }
    }

    /** The focused app's name in a small glass capsule, centred on x, its top at y. */
    void nameCapsule(Canvas c, CharSequence name, float x, float y, float gridW, Typeface face) {
        if (name == null || name.length() == 0) return;
        p.setTypeface(face);
        p.setTextSize(28 * u);
        String s = name.toString();
        float tw = p.measureText(s), h = 28 * u * 1.25f + 20 * u, w = tw + 56 * u;
        float l = Math.max(2f, Math.min(gridW - w - 2f, x - w / 2f));
        RectF cap = new RectF(l, y, l + w, y + h);
        glassCapsule(c, cap, h / 2f, false);
        p.setColor(0xFFFFFFFF);
        Paint.FontMetrics fm = p.getFontMetrics();
        c.drawText(s, l + 28 * u, cap.centerY() - (fm.ascent + fm.descent) / 2f, p);
        p.setTypeface(null);
    }
}
