package com.gathin.tvhome;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.view.View;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * The focus glow, in one of Effects.GLOW_SHAPES (drawn by GlowPainter). The picture is drawn at half size on a
 * background thread whenever the tile size, colour, neighbours or hue shift change, and shown scaled up; until a
 * new picture is ready the previous one stays. The animations only change the view's alpha, which the renderer
 * applies when it composites, so the glow costs nothing per frame while it pulses.
 *
 * The tile's own rectangle and the tiles around it are cleared out of the picture, so a glow only shows around and
 * behind tiles, never over a face; the one exception is the stage light, which is meant to light the front of the
 * focused tile. Every shape's reach is capped by the room between tiles, so it fades out inside the dock band.
 */
final class GlowView extends View {

    private static final float SCALE = 0.5f;
    /** One worker for every glow: pictures are drawn in order, the latest one wins. */
    private static final ExecutorService PAINTER = Executors.newSingleThreadExecutor();

    private final float density, pad, reachMax, blur;
    private final int shape;
    private float tileW, tileH, radius, cap = Float.MAX_VALUE, hueShift, othersRadius;
    private int color = 0xFFFFFFFF;
    private final List<RectF> others = new ArrayList<>();
    /** Space around the glass view (the glass is the tile plus pad on each side), in px. */
    float marginL, marginT, marginR, marginB;

    private Bitmap shown;
    /** What the shown picture was drawn for, and what the view needs now: a picture is only drawn while they match. */
    private String shownKey = "", wantedKey = "";
    /** The last few pictures by key, so moving back and forth between tiles needs no new drawing. */
    private final java.util.LinkedHashMap<String, Bitmap> recent = new java.util.LinkedHashMap<String, Bitmap>(8, 0.75f, true) {
        @Override protected boolean removeEldestEntry(java.util.Map.Entry<String, Bitmap> e) { return size() > 4; }
    };
    /** A new picture fades in, so it never pops. */
    private float drawAlpha = 1f;
    private android.animation.ValueAnimator fadeIn;
    /** Ticket of the newest picture asked for; an older one that finishes late is dropped. */
    private int ticket;
    private final Paint blit = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Rect dst = new Rect();

    GlowView(Context ctx, int shape, float reachDp, float blurDp) {
        super(ctx);
        density = ctx.getResources().getDisplayMetrics().density;
        this.shape = shape;
        pad = 6f * density;
        reachMax = reachDp * density;
        blur = blurDp * density;
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        setFocusable(false);
        setAlpha(0f);
    }

    /** Alpha changes are applied to the one bitmap: no offscreen layer is needed while the glow pulses. */
    @Override public boolean hasOverlappingRendering() { return false; }

    private float reach() {
        return Math.max(4f * density, Math.min(reachMax, cap));
    }

    /**
     * The focused tile's size on screen (already zoomed), its corner radius, the colour and the room to the next
     * tile. Returns true when the margins changed, so the caller resizes the view.
     */
    boolean configure(float w, float h, float cornerRadius, int argb, float room) {
        boolean sized = w != tileW || h != tileH || room != cap;
        if (!sized && cornerRadius == radius && (argb | 0xFF000000) == color) return false;
        tileW = w;
        tileH = h;
        radius = cornerRadius;
        color = argb | 0xFF000000;
        cap = room;
        float m = reach() + blur;
        switch (shape) {
            case Effects.UNDERGLOW: setMargins(m, m * 0.5f, m, m * 1.3f); break;
            case Effects.STAGE:
            case Effects.VOLUMETRIC: setMargins(w * 0.18f + blur, h * 1.9f, w * 0.18f + blur, m * 1.3f); break;
            case Effects.SOFTBOX: setMargins(w * 0.14f + blur, h * 1.0f, w * 0.14f + blur, m * 0.6f); break;
            default: setMargins(m, m, m, m);
        }
        // never smaller than the light really reaches (blur tail included), less the pad the glass already adds
        float[] e = GlowPainter.extent(shape, reach(), blur, density, w, h);
        setMargins(Math.max(marginL, e[0] - pad), Math.max(marginT, e[1] - pad), Math.max(marginR, e[2] - pad),
                Math.max(marginB, e[3] - pad));
        repaint();
        return sized;
    }

    private void setMargins(float l, float t, float r, float b) {
        marginL = l;
        marginT = t;
        marginR = r;
        marginB = b;
    }

    /**
     * The neighbouring tiles, each as a rect relative to the focused tile's centre, and their corner radius. The glow
     * is cleared out of them as well, so no shape (not even a beam from above) ever paints over another tile.
     */
    void setOthers(List<RectF> rects, float r) {
        if (rects.equals(others) && r == othersRadius) return;
        others.clear();
        for (RectF o : rects) others.add(new RectF(o));
        othersRadius = r;
        repaint();
    }

    /** Colour drift: the glow's hue, turned by this many degrees from the chosen colour. */
    void setHueShift(float degrees) {
        if (Math.abs(degrees - hueShift) < 0.5f) return;
        hueShift = degrees;
        repaint();
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        repaint();
    }

    /** Freezes the settings and draws the picture on the worker; the result replaces the shown one on this thread. */
    private void repaint() {
        int w = Math.round(tileW + 2 * pad + marginL + marginR);
        int h = Math.round(tileH + 2 * pad + marginT + marginB);
        if (tileW <= 0 || tileH <= 0 || w <= 0 || h <= 0) return;
        final String key = w + "x" + h + ":" + Math.round(tileW) + "x" + Math.round(tileH) + ":" + Math.round(radius)
                + ":" + Integer.toHexString(color) + ":" + Math.round(hueShift) + ":" + Math.round(cap) + ":" + others;
        if (key.equals(wantedKey)) return;
        wantedKey = key;
        Bitmap cached = recent.get(key);
        if (cached != null) {
            ticket++;   // a picture still being drawn for an older place is no longer wanted
            show(cached, key, false);
            return;
        }
        invalidate();   // until the new picture is ready, one drawn for another tile or size is not shown
        GlowPainter p = new GlowPainter(shape, density, pad, reachMax, blur);
        p.tileW = tileW;
        p.tileH = tileH;
        p.radius = radius;
        p.cap = cap;
        p.hueShift = hueShift;
        p.marginL = marginL;
        p.marginT = marginT;
        p.color = color;
        p.othersRadius = othersRadius;
        for (RectF o : others) p.others.add(new RectF(o));
        // The tall shapes are drawn smaller: they are soft light, and they arrive sooner.
        final float scale = shape == Effects.STAGE || shape == Effects.SOFTBOX || shape == Effects.VOLUMETRIC ? 0.35f : SCALE;
        final int bw = Math.max(1, Math.round(w * scale)), bh = Math.max(1, Math.round(h * scale));
        final int mine = ++ticket;
        PAINTER.execute(() -> {
            Bitmap b = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(b);
            c.scale(scale, scale);
            p.render(c);
            post(() -> {
                recent.put(key, b);   // kept even when a newer one is wanted: moving back may need it
                if (mine == ticket) show(b, key, true);
            });
        });
    }

    /** Two keys for the same tile, size, colour and reach: they differ at most in the neighbours' holes (the end). */
    static boolean sameTile(String a, String b) {
        int i = a.lastIndexOf(":["), j = b.lastIndexOf(":[");
        return i > 0 && i == j && a.regionMatches(0, b, 0, i);
    }

    /** Shows a finished picture; fresh ones fade in over 120 ms. Old pictures are left to be collected, not recycled. */
    private void show(Bitmap b, String key, boolean fade) {
        shown = b;
        shownKey = key;
        if (fadeIn != null) fadeIn.cancel();
        if (fade) {
            fadeIn = android.animation.ValueAnimator.ofFloat(0f, 1f);
            fadeIn.setDuration(120);
            fadeIn.addUpdateListener(a -> {
                drawAlpha = (float) a.getAnimatedValue();
                invalidate();
            });
            fadeIn.start();
        } else {
            drawAlpha = 1f;
            invalidate();
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        // Never a picture drawn for another tile or size: that was the bright ghost seen under a tile after a move.
        // (the same tile with only its neighbours' holes changed keeps its picture until the new one fades in)
        if (shown == null || !shownKey.equals(wantedKey) && !sameTile(shownKey, wantedKey)) return;
        dst.set(0, 0, getWidth(), getHeight());
        blit.setAlpha(Math.round(255 * drawAlpha));
        canvas.drawBitmap(shown, null, dst, blit);
    }
}
