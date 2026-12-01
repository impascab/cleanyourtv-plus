package com.gathin.tvhome;

import android.animation.ObjectAnimator;
import android.animation.PropertyValuesHolder;
import android.animation.StateListAnimator;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.view.View;

import androidx.annotation.NonNull;

/**
 * top_bar_style (DockStyle): the backdrop behind the clock and date, and the top bar buttons' own backdrops and
 * focus. The clock itself (digital or analog, its font and face) stays as the clock settings make it; the buttons
 * keep the launcher's icons. Wood: a wooden plaque and knobs. Hover: an angled metal plate with a glowing edge and
 * hexagonal buttons. Paper: a lined sticky note with a red pin and round stickers. Pill: a glass capsule with the
 * time, a divider and the date, and one segmented capsule for the buttons.
 */
final class TopBarStyle {

    private TopBarStyle() {}

    /** Padding round the clock inside its backdrop, in mock-up pixels: left, top, right, bottom. */
    static float[] padding(int style) {
        switch (style) {
            case DockStyle.WOOD: return new float[]{40, 24, 40, 24};
            case DockStyle.HOVER: return new float[]{54, 24, 54, 26};
            case DockStyle.PAPER: return new float[]{56, 26, 44, 20};
            case DockStyle.PILL: return new float[]{40, 12, 44, 12};
            default: return new float[]{0, 0, 0, 0};
        }
    }

    /**
     * The padding in pixels round content this tall: the style's own padding, grown for tall content (an analog
     * clock at a large size) so the backdrop keeps an even margin: at least 9% of the height above and below and
     * 12% at the sides.
     */
    static int[] fitPadding(int style, float u, int contentH) {
        float[] pad = padding(style);
        float v = Math.max(0, contentH) * 0.09f, h = Math.max(0, contentH) * 0.12f;
        return new int[]{Math.round(Math.max(pad[0] * u, h)), Math.round(Math.max(pad[1] * u, v)),
                Math.round(Math.max(pad[2] * u, h)), Math.round(Math.max(pad[3] * u, v))};
    }

    /** The pill's corner: a capsule round a short clock, a rounded card round a tall one (a dial would poke out). */
    static float pillRadius(float u, float h) {
        return h <= 170 * u ? h / 2f : Math.max(56 * u, h * 0.18f);
    }

    /** The icon and label colours on a style's buttons: {normal, focused}. */
    static int[] ink(int style) {
        switch (style) {
            case DockStyle.WOOD: return new int[]{0xFFFFF3DF, 0xFFFFFFFF};
            case DockStyle.HOVER: return new int[]{0xFFBFF3FF, 0xFFFFFFFF};
            case DockStyle.PAPER: return new int[]{0xFF333333, 0xFF111111};
            default: return new int[]{0xFFFFFFFF, 0xFF111111};
        }
    }

    static ColorStateList inkList(int style) {
        int[] c = ink(style);
        return new ColorStateList(new int[][]{{android.R.attr.state_focused}, {}}, new int[]{c[1], c[0]});
    }

    /** The paper style's stickers sit a little askew, each its own way; focused, one lies flat and lifts. */
    private static final float[] STICKER_TURN = {-8f, 5f, -3f};

    static StateListAnimator stickerLift(int index, float u, boolean animate) {
        float turn = STICKER_TURN[Math.floorMod(index, STICKER_TURN.length)];
        StateListAnimator s = new StateListAnimator();
        s.addState(new int[]{android.R.attr.state_focused}, pose(0f, -8 * u, animate));
        s.addState(new int[0], pose(turn, 0f, animate));
        return s;
    }

    private static ObjectAnimator pose(float rotation, float y, boolean animate) {
        ObjectAnimator a = new ObjectAnimator();
        a.setValues(PropertyValuesHolder.ofFloat(View.ROTATION, rotation), PropertyValuesHolder.ofFloat(View.TRANSLATION_Y, y));
        a.setDuration(animate ? 180 : 0);
        return a;
    }

    /** The backdrop behind the clock and date. */
    static final class Backdrop extends Drawable {
        private final int style;
        private final StyleArt art;
        private final float u;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();
        private final RectF r = new RectF();

        Backdrop(int style, StyleArt art) {
            this.style = style;
            this.art = art;
            this.u = art.u;
        }

        @Override
        public void draw(@NonNull Canvas c) {
            Rect b = getBounds();
            float w = b.width(), h = b.height();
            if (w <= 0 || h <= 0) return;
            c.save();
            c.translate(b.left, b.top);
            r.set(0, 0, w, h);
            switch (style) {
                case DockStyle.WOOD: plaque(c, w, h); break;
                case DockStyle.HOVER: plate(c, w, h); break;
                case DockStyle.PAPER: note(c, w, h); break;
                case DockStyle.PILL: art.glassCapsule(c, r, pillRadius(u, h), true); break;
                default:
            }
            c.restore();
        }

        private void plaque(Canvas c, float w, float h) {
            float rad = 16 * u;
            art.softShadow(c, r, rad, 0, 16 * u, 26 * u, 0, 0.55f);
            path.rewind();
            path.addRoundRect(r, rad, rad, Path.Direction.CW);
            p.setShader(null);
            p.setColor(0xFF9A6233);
            c.drawPath(path, p);
            p.setColor(0xFF000000);
            p.setShader(art.woodShader(0, h, 0xFFE2A466, 0xFFA8642C, -40 * u, -20 * u));
            c.drawPath(path, p);
            p.setColor(0xFF000000);
            p.setShader(new LinearGradient(0, h - 22 * u, 0, h, 0, 0x59000000, Shader.TileMode.CLAMP));
            c.drawPath(path, p);
            p.setShader(null);
            c.save();
            c.clipPath(path);
            p.setColor(0x59FFE6BE);
            c.drawRect(0, 0, w, 3 * u, p);
            c.restore();
        }

        private void plate(Canvas c, float w, float h) {
            path.rewind();
            path.moveTo(0, 0);
            path.lineTo(w - 0.08f * w, 0);
            path.lineTo(w, 0.18f * h);
            path.lineTo(w, h);
            path.lineTo(0.08f * w, h);
            path.lineTo(0, 0.82f * h);
            path.close();
            p.setColor(0xFF000000);
            p.setShader(new LinearGradient(0, 0, 0, h, 0xFF232936, 0xFF0F131B, Shader.TileMode.CLAMP));
            c.drawPath(path, p);
            p.setShader(null);
            c.save();
            c.clipPath(path);
            p.setColor(0x0D5AE6FF);
            for (float y = 0; y < h; y += 4 * u) c.drawRect(0, y, w, y + u, p);
            p.setColor(0xFF000000);
            p.setShader(new LinearGradient(0, h - 16 * u, 0, h, 0x005FE3FF, 0x665FE3FF, Shader.TileMode.CLAMP));
            c.drawRect(0, h - 16 * u, w, h, p);
            p.setShader(null);
            p.setColor(0xFF5FE3FF);
            c.drawRect(0, h - 3 * u, w, h, p);
            c.restore();
            // the edge's glow spilling below the plate
            p.setColor(0xFF000000);
            p.setShader(new LinearGradient(0, h, 0, h + 12 * u, 0x805FE3FF, 0x005FE3FF, Shader.TileMode.CLAMP));
            c.drawRect(0.08f * w, h, w, h + 12 * u, p);
            p.setShader(null);
        }

        private void note(Canvas c, float w, float h) {
            art.softShadow(c, r, 0, 0, 16 * u, 18 * u, 0, 0.4f);
            p.setShader(null);
            p.setColor(0xFFFFF7B8);
            c.drawRect(r, p);
            p.setColor(0x405078C8);
            for (float y = 37 * u; y < h - u; y += 39 * u) c.drawRect(0, y, w, y + 2 * u, p);
            p.setColor(0x73DC3C3C);
            c.drawRect(34 * u, 0, 36 * u, h, p);
            // the pin, with its shadow
            float cx = w / 2f, cy = 12 * u, pr = 15 * u;
            p.setColor(0x73000000);
            c.drawCircle(cx + u, cy + 6 * u, pr, p);
            p.setColor(0xFF000000);
            p.setShader(new RadialGradient(cx - 0.3f * pr, cy - 0.3f * pr, pr * 1.6f, 0xFFFF7A7A, 0xFFB51D1D, Shader.TileMode.CLAMP));
            c.drawCircle(cx, cy, pr, p);
            p.setShader(null);
        }

        @Override public void setAlpha(int alpha) { }

        @Override public void setColorFilter(ColorFilter cf) { }

        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    /**
     * One top bar button's backdrop, which follows its focus (and reorder's activated state) like pill_bg did. A
     * square button is round (hexagonal for Hover), a wider one with a label a capsule.
     */
    static final class Button extends Drawable {
        private final int style;
        private final StyleArt art;
        private final float u;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path(), inner = new Path();
        private final RectF r = new RectF();
        private boolean focused, activated;

        Button(int style, StyleArt art) {
            this.style = style;
            this.art = art;
            this.u = art.u;
        }

        @Override public boolean isStateful() { return true; }

        @Override
        protected boolean onStateChange(int[] state) {
            boolean f = false, a = false;
            for (int s : state) {
                if (s == android.R.attr.state_focused) f = true;
                if (s == android.R.attr.state_activated) a = true;
            }
            if (f == focused && a == activated) return false;
            focused = f;
            activated = a;
            invalidateSelf();
            return true;
        }

        @Override
        public void draw(@NonNull Canvas c) {
            Rect b = getBounds();
            float w = b.width(), h = b.height();
            if (w <= 0 || h <= 0) return;
            c.save();
            c.translate(b.left, b.top);
            r.set(0, 0, w, h);
            float rad = h / 2f;
            switch (style) {
                case DockStyle.WOOD: {
                    if (focused) {
                        r.set(-5 * u, -5 * u, w + 5 * u, h + 5 * u);
                        p.setShader(null);
                        p.setColor(0xFFFFE4B8);
                        c.drawRoundRect(r, rad + 5 * u, rad + 5 * u, p);
                        r.set(0, 0, w, h);
                    } else {
                        art.softShadow(c, r, rad, 0, 10 * u, 14 * u, 0, 0.5f);
                    }
                    float fx = 0.35f * w, fy = 0.3f * h;
                    float far = (float) Math.hypot(Math.max(fx, w - fx), Math.max(fy, h - fy));
                    p.setColor(0xFF000000);
                    p.setShader(new RadialGradient(fx, fy, far, new int[]{focused ? 0xFFFFD29A : 0xFFD9A46A,
                            focused ? 0xFFC07B3C : 0xFF8A5428}, new float[]{0f, 0.72f}, Shader.TileMode.CLAMP));
                    c.drawRoundRect(r, rad, rad, p);
                    p.setColor(0xFF000000);
                    p.setShader(new LinearGradient(0, 0, 0, h, new int[]{0x59FFFFFF, 0x00FFFFFF, 0x00000000, 0x4D000000},
                            new float[]{0f, 0.12f, 0.75f, 1f}, Shader.TileMode.CLAMP));
                    c.drawRoundRect(r, rad, rad, p);
                    p.setShader(null);
                    break;
                }
                case DockStyle.HOVER: {
                    hex(path, 0, 0, w, h);
                    if (focused) {
                        p.setShader(null);
                        p.setStyle(Paint.Style.STROKE);
                        for (int i = 3; i >= 1; i--) {
                            p.setStrokeWidth(i * 5 * u);
                            p.setColor(0x2649D7FF);
                            c.drawPath(path, p);
                        }
                        p.setStyle(Paint.Style.FILL);
                        p.setColor(0xFF000000);
                        p.setShader(new LinearGradient(0, 0, 0, h, 0xFF5FE3FF, 0xFF2A7FFF, Shader.TileMode.CLAMP));
                        c.drawPath(path, p);
                    } else {
                        p.setColor(0xFF000000);
                        p.setShader(new LinearGradient(0, 0, 0, h, 0xFF232936, 0xFF0F131B, Shader.TileMode.CLAMP));
                        c.drawPath(path, p);
                        hex(inner, 3 * u, 3 * u, w - 3 * u, h - 3 * u);
                        p.setColor(0xFF000000);
                        p.setShader(new LinearGradient(0, 0, 0, h, 0x595FE3FF, 0x592A7FFF, Shader.TileMode.CLAMP));
                        c.drawPath(inner, p);
                    }
                    p.setShader(null);
                    break;
                }
                case DockStyle.PAPER: {
                    art.softShadow(c, r, rad, 0, focused ? 16 * u : 8 * u, focused ? 18 * u : 12 * u, 0, focused ? 0.35f : 0.3f);
                    if (focused) {
                        // a pen-ink outline, so the lifted sticker is clearly the focused one
                        p.setShader(null);
                        p.setColor(0xFF2C4F9A);
                        r.set(-5 * u, -5 * u, w + 5 * u, h + 5 * u);
                        c.drawRoundRect(r, rad + 5 * u, rad + 5 * u, p);
                        r.set(0, 0, w, h);
                    }
                    p.setShader(null);
                    p.setColor(0xFFFFFFFF);
                    c.drawRoundRect(r, rad, rad, p);
                    p.setColor(0xFF000000);
                    p.setShader(new LinearGradient(0, 0, w, h * 0.84f, new int[]{0xFFFFFFFF, 0xFFF1F1F1}, null, Shader.TileMode.CLAMP));
                    c.drawRoundRect(r, rad, rad, p);
                    p.setShader(null);
                    p.setStyle(Paint.Style.STROKE);
                    p.setStrokeWidth(u);
                    p.setColor(focused ? 0x4D000000 : 0x1F000000);
                    r.set(u / 2, u / 2, w - u / 2, h - u / 2);
                    c.drawRoundRect(r, rad, rad, p);
                    p.setStyle(Paint.Style.FILL);
                    break;
                }
                case DockStyle.PILL:
                    if (focused) {
                        p.setShader(null);
                        p.setColor(0xF2FFFFFF);
                        c.drawRoundRect(r, rad, rad, p);
                    }
                    break;
                default:
            }
            if (activated && !focused) {
                // reorder mode's button, as pill_bg marks it
                p.setShader(null);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(3 * u);
                p.setColor(0xFF6EC1FF);
                r.set(1.5f * u, 1.5f * u, w - 1.5f * u, h - 1.5f * u);
                c.drawRoundRect(r, rad, rad, p);
                p.setStyle(Paint.Style.FILL);
            }
            c.restore();
        }

        /** A hexagon with its points left and right, the slant a quarter of its height (wider ones stretch). */
        private static void hex(Path path, float l, float t, float rgt, float b) {
            float h = b - t, s = Math.min((rgt - l) / 2f, h * 0.29f);
            path.rewind();
            path.moveTo(l + s, t);
            path.lineTo(rgt - s, t);
            path.lineTo(rgt, t + h / 2f);
            path.lineTo(rgt - s, b);
            path.lineTo(l + s, b);
            path.lineTo(l, t + h / 2f);
            path.close();
        }

        @Override public void setAlpha(int alpha) { }

        @Override public void setColorFilter(ColorFilter cf) { }

        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    /** The pill style's one segmented capsule behind all the buttons. */
    static final class Segments extends Drawable {
        private final StyleArt art;
        private final RectF r = new RectF();

        private final android.view.ViewGroup bar;
        private final float pad;

        Segments(StyleArt art, android.view.ViewGroup bar, float pad) {
            this.art = art;
            this.bar = bar;
            this.pad = pad;
        }

        @Override
        public void draw(@NonNull Canvas c) {
            Rect b = getBounds();
            if (b.isEmpty()) return;
            // hugs the buttons: the bar itself may be as tall as the clock block it is centred on
            float top = Float.NaN, bottom = Float.NaN;
            for (int i = 0; i < bar.getChildCount(); i++) {
                View v = bar.getChildAt(i);
                if (v.getVisibility() != View.VISIBLE) continue;
                top = Float.isNaN(top) ? v.getTop() : Math.min(top, v.getTop());
                bottom = Float.isNaN(bottom) ? v.getBottom() : Math.max(bottom, v.getBottom());
            }
            if (Float.isNaN(top)) return;
            r.set(b.left, top - pad, b.right, bottom + pad);
            art.glassCapsule(c, r, r.height() / 2f, true);
        }

        @Override public void setAlpha(int alpha) { }

        @Override public void setColorFilter(ColorFilter cf) { }

        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }
}
