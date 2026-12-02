package com.gathin.tvhome;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

/**
 * tile_style (DockStyle): how the dock's app tiles are drawn. Each tile keeps its own view; the look is its pose
 * (lean, tilt, lift and zoom, set by AppAdapter.Holder), a small overlay inside the card (gloss, frame, scan lines)
 * and what the {@link Decoration} paints around it in the card's own transformed coordinates: thickness, shadows,
 * the sticker's white border and the focus outline. Wood: framed panels leaning back on the shelf. Hover: dark
 * cartridges with a cyan underglow, the focused one risen on a beam. Paper: die-cut stickers. Pill: a crisp ring.
 */
final class TileLook {

    private TileLook() {}

    /** The lean back (rotationX) at rest and when focused. */
    static float restTiltX(int look) { return look == DockStyle.WOOD ? 18f : look == DockStyle.HOVER ? 6f : 0f; }

    static float focusTiltX(int look) { return look == DockStyle.WOOD ? 6f : 0f; }

    /** How far a focused tile rises, in mock-up pixels (StyleArt.u). */
    static float liftPx(int look) {
        return look == DockStyle.WOOD ? 8f : look == DockStyle.HOVER ? 30f : look == DockStyle.PAPER ? 18f : 0f;
    }

    /** The focused tile's zoom: none for the pill bar and the hover platform ("no magnify"). */
    static float focusScale(int look) {
        return look == DockStyle.WOOD ? 1.04f : look == DockStyle.PAPER ? 1.07f : 1f;
    }

    private static final float[] STICKER_TURN = {-4f, 0f, -1.5f, 4f};

    /** A sticker's slight turn, by its column; flat when focused. */
    static float restTurn(int look, int column) {
        return look == DockStyle.PAPER ? STICKER_TURN[Math.floorMod(column, STICKER_TURN.length)] : 0f;
    }

    /**
     * Where a tile in this look is drawn at rest, from its layout box: leaned back (rotationX about its bottom edge,
     * so it looks shorter) and, for paper stickers, turned (the bounding box of the turned card). Standard: the box.
     */
    static float[] restBounds(int look, int column, float l, float t, float r, float b) {
        float w = r - l, h = b - t;
        float tilt = restTiltX(look), turn = restTurn(look, column);
        float top = b - h * (float) Math.cos(Math.toRadians(tilt));
        if (turn == 0f) return new float[]{l, top, r, b};
        // turned about the bottom centre (the pose's pivot)
        double a = Math.toRadians(turn), cos = Math.cos(a), sin = Math.sin(a);
        float cx = l + w / 2f, hh = b - top;
        float[] xs = {-w / 2f, w / 2f, w / 2f, -w / 2f}, ys = {-hh, -hh, 0f, 0f};
        float minX = Float.MAX_VALUE, maxX = -Float.MAX_VALUE, minY = Float.MAX_VALUE, maxY = -Float.MAX_VALUE;
        for (int i = 0; i < 4; i++) {
            float x = (float) (xs[i] * cos - ys[i] * sin), y = (float) (xs[i] * sin + ys[i] * cos);
            minX = Math.min(minX, x); maxX = Math.max(maxX, x); minY = Math.min(minY, y); maxY = Math.max(maxY, y);
        }
        return new float[]{cx + minX, b + minY, cx + maxX, b + maxY};
    }

    /** The perspective of the lean, as a View camera distance: 900 mock-up px (closer = the lean reads on a TV). */
    static float cameraDistance(float u, int densityDpi) {
        return 900f * u * densityDpi / 72f;
    }

    /** Whether the sticker in this column has its corner peeling up. */
    static boolean peels(int column) { return Math.floorMod(column, 4) == 3; }

    /** Draws a tile's look inside its card, clipped to the card's rounded outline. */
    static final class Overlay extends Drawable {
        private final int look;
        private final float u;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF r = new RectF();
        private boolean focused;
        private float radius;

        Overlay(int look, float u) {
            this.look = look;
            this.u = u;
        }

        void set(boolean focused, float radius) {
            if (focused == this.focused && radius == this.radius) return;
            this.focused = focused;
            this.radius = radius;
            invalidateSelf();
        }

        @Override
        public void draw(@NonNull Canvas c) {
            Rect b = getBounds();
            float w = b.width(), h = b.height();
            if (w <= 0 || h <= 0) return;
            c.save();
            c.translate(b.left, b.top);
            switch (look) {
                case DockStyle.WOOD: {
                    // a gloss from the top left (160deg, 22% to nothing at 35%) and the frame's 3px inner edge
                    float len = 0.342f * w + 0.94f * h;
                    p.setColor(0xFF000000);
                    p.setShader(new LinearGradient(0, 0, 0.342f * len, 0.94f * len, new int[]{0x38FFFFFF, 0x00FFFFFF},
                            new float[]{0f, 0.35f}, Shader.TileMode.CLAMP));
                    c.drawRect(0, 0, w, h, p);
                    p.setShader(null);
                    p.setStyle(Paint.Style.STROKE);
                    p.setStrokeWidth(3 * u);
                    p.setColor(focused ? 0x40FFFFFF : 0x29FFFFFF);
                    r.set(1.5f * u, 1.5f * u, w - 1.5f * u, h - 1.5f * u);
                    c.drawRoundRect(r, radius, radius, p);
                    p.setStyle(Paint.Style.FILL);
                    break;
                }
                case DockStyle.HOVER:
                    if (focused) {
                        p.setColor(0x1A5FE3FF);
                        for (float y = 0; y < h; y += 6 * u) c.drawRect(0, y, w, y + 2 * u, p);
                    }
                    break;
                case DockStyle.PAPER: {
                    // the sticker's shine (130deg, 35% to nothing at 40%)
                    float len = 0.766f * w + 0.643f * h;
                    p.setColor(0xFF000000);
                    p.setShader(new LinearGradient(0, 0, 0.766f * len, 0.643f * len, new int[]{0x59FFFFFF, 0x00FFFFFF},
                            new float[]{0f, 0.4f}, Shader.TileMode.CLAMP));
                    c.drawRect(0, 0, w, h, p);
                    p.setShader(null);
                    break;
                }
                default:
            }
            c.restore();
        }

        @Override public void setAlpha(int alpha) { }

        @Override public void setColorFilter(ColorFilter cf) { }

        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    /**
     * Paints round each styled tile in its own transformed space (its lean, turn, lift and zoom), so the thickness,
     * shadows, border and outline move with it. onDraw goes under the tiles, onDrawOver (the peeling corner) on top.
     */
    static final class Decoration extends RecyclerView.ItemDecoration {
        private final StyleArt art;
        private final float u, density;
        /** The dock's own style: the peeling corner shows the kraft paper only over the paper strip. */
        private final int dock;
        /** focus_color (0 = the look's own outline colour): the focused tile's ring in every look. */
        private final int focusRing;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF r = new RectF();
        private final Path path = new Path();

        Decoration(StyleArt art, int dock, int focusRing) {
            this.art = art;
            this.u = art.u;
            this.density = art.density;
            this.dock = dock;
            this.focusRing = focusRing;
        }

        /** The focused outline: focus_color when one is chosen, else the look's own colour. */
        static int ringColor(int focusRing, int lookColor) {
            return focusRing != 0 ? (0xFF000000 | focusRing) : lookColor;
        }

        @Override
        public void onDraw(@NonNull Canvas c, @NonNull RecyclerView parent, @NonNull RecyclerView.State state) {
            draw(c, parent, false);
        }

        @Override
        public void onDrawOver(@NonNull Canvas c, @NonNull RecyclerView parent, @NonNull RecyclerView.State state) {
            draw(c, parent, true);
        }

        private void draw(Canvas c, RecyclerView parent, boolean over) {
            for (int i = 0; i < parent.getChildCount(); i++) {
                View child = parent.getChildAt(i);
                RecyclerView.ViewHolder vh = parent.getChildViewHolder(child);
                if (!(vh instanceof AppAdapter.Holder)) continue;
                AppAdapter.Holder h = (AppAdapter.Holder) vh;
                int look = h.look;
                View card = h.card;
                if (look == DockStyle.STANDARD || card.getVisibility() != View.VISIBLE || card.getWidth() == 0) continue;
                if (over && look != DockStyle.PAPER) continue;
                boolean focused = card.isFocused();
                float w = card.getWidth(), ht = card.getHeight();
                float radius = AppAdapter.cornerRadius(card.getWidth(), density);
                float alpha = child.getAlpha();
                if (alpha <= 0.01f) continue;
                // a dimmed tile (reordering) dims its look with it; otherwise no layer is needed
                int save = alpha >= 0.99f ? c.save() : c.saveLayerAlpha(child.getLeft() - 80 * u, child.getTop() - 80 * u,
                        child.getRight() + 80 * u, child.getBottom() + 80 * u, Math.round(alpha * 255));
                c.translate(child.getLeft(), child.getTop());
                c.concat(child.getMatrix());
                // the hover beam stays on the platform while the tile rises: drawn before the tile's own transform
                if (!over && look == DockStyle.HOVER && focused) {
                    float rise = Math.min(1f, -card.getTranslationY() / (TileLook.liftPx(look) * u));
                    if (rise > 0.02f) {
                        float l = card.getLeft(), t = card.getTop() - 6 * u, b = card.getTop() + ht + 11 * u;
                        path.rewind();
                        path.moveTo(l + 0.1f * w, t);
                        path.lineTo(l + 0.9f * w, t);
                        path.lineTo(l + w, b);
                        path.lineTo(l, b);
                        path.close();
                        p.setColor(0xFF000000);
                        p.setShader(new LinearGradient(0, t, 0, b, 0x005FE3FF, 0x595FE3FF, Shader.TileMode.CLAMP));
                        p.setAlpha(Math.round(255 * rise));
                        c.drawPath(path, p);
                        p.setShader(null);
                        p.setAlpha(255);
                    }
                }
                c.translate(card.getLeft(), card.getTop());
                c.concat(card.getMatrix());
                r.set(0, 0, w, ht);
                if (over) peel(c, h, w);
                else under(c, look, focused, w, ht, radius);
                c.restoreToCount(save);
            }
        }

        private void under(Canvas c, int look, boolean focused, float w, float h, float radius) {
            switch (look) {
                case DockStyle.WOOD:
                    // contact shadow, two slabs of thickness, and the warm outline when focused
                    art.oval(c, 0.03f * w, h, 0.97f * w, h + 26 * u, 0x99000000, 0.7f);
                    slab(c, w, h, radius, focused ? 18 * u : 10 * u, 0xFF140B05);
                    slab(c, w, h, radius, focused ? 14 * u : 6 * u, 0xFF2A1A0C);
                    if (focused) ring(c, w, h, radius, 6 * u, ringColor(focusRing, 0xFFFFE4B8));
                    break;
                case DockStyle.HOVER:
                    if (!focused) {
                        r.set(0, 0, w, h);
                        art.softShadow(c, r, radius, 0, 14 * u, 22 * u, -4 * u, 0.7f);
                        art.oval(c, 0.08f * w, h + 4 * u, 0.92f * w, h + 18 * u, 0x995FE3FF, 0.7f);
                        r.set(-4 * u, 7 * u - 4 * u, w + 4 * u, h + 7 * u + 4 * u);
                        p.setColor(0xFF0A0D13);
                        c.drawRoundRect(r, radius + 4 * u, radius + 4 * u, p);
                        ring(c, w, h, radius, 4 * u, 0xFF161B24);
                    } else {
                        r.set(-4 * u, -4 * u, w + 4 * u, h + 4 * u);
                        art.glow(c, r, radius + 4 * u, 30 * u, 0x49D7FF, 0.55f);
                        ring(c, w, h, radius, 4 * u, ringColor(focusRing, 0xFF7FE9FF));
                    }
                    break;
                case DockStyle.PAPER: {
                    float g = 12 * u;
                    r.set(0, 0, w, h);
                    art.softShadow(c, r, radius + g, 0, focused ? 26 * u : 12 * u, focused ? 26 * u : 16 * u, g,
                            focused ? 0.35f : 0.28f);
                    // focused: a pen-ink outline round the white border
                    if (focused) ring(c, w, h, radius, g + 5 * u, ringColor(focusRing, 0xFF2C4F9A));
                    ring(c, w, h, radius, g, 0xFFFFFFFF);
                    break;
                }
                case DockStyle.PILL:
                    r.set(0, 0, w, h);
                    art.softShadow(c, r, radius, 0, focused ? 10 * u : 6 * u, focused ? 24 * u : 14 * u, 0,
                            focused ? 0.3f : 0.22f);
                    if (focused) ring(c, w, h, radius, 5 * u, ringColor(focusRing, 0xF2FFFFFF));
                    break;
                default:
            }
        }

        /** The card's shape grown by g all round, filled: drawn under the card it shows as a ring. */
        private void ring(Canvas c, float w, float h, float radius, float g, int color) {
            p.setShader(null);
            p.setColor(color);
            r.set(-g, -g, w + g, h + g);
            c.drawRoundRect(r, radius + g, radius + g, p);
        }

        /** A dark copy of the card shifted down: the tile's thickness showing under it. */
        private void slab(Canvas c, float w, float h, float radius, float dy, int color) {
            p.setShader(null);
            p.setColor(color);
            r.set(0, dy, w, h + dy);
            c.drawRoundRect(r, radius, radius, p);
        }

        /** One sticker's corner peeling up (top right, past its white border), not while focused. */
        private void peel(Canvas c, AppAdapter.Holder h, float w) {
            if (h.card.isFocused() || !TileLook.peels(h.lookColumn)) return;
            float s = 62 * u, x = w + 12 * u - s, y = -12 * u;
            if (dock == DockStyle.PAPER) {
                // the strip showing where the corner has lifted
                path.rewind();
                path.moveTo(x, y);
                path.lineTo(x + s, y);
                path.lineTo(x + s, y + s);
                path.close();
                p.setShader(null);
                p.setColor(0xFFC9A274);
                c.drawPath(path, p);
            }
            // the sticker's back, folded down over it
            path.rewind();
            path.moveTo(x, y);
            path.lineTo(x + s, y + s);
            path.lineTo(x + 14 * u, y + s);
            path.quadTo(x, y + s, x, y + s - 14 * u);
            path.close();
            c.save();
            c.translate(-4 * u, 4 * u);
            p.setColor(0x40000000);
            c.drawPath(path, p);
            c.restore();
            p.setColor(0xFF000000);
            p.setShader(new LinearGradient(x + s, y, x, y + s, new int[]{0xFFEEEEEE, 0xFFCCCCCC}, null, Shader.TileMode.CLAMP));
            c.drawPath(path, p);
            p.setShader(null);
        }
    }
}
