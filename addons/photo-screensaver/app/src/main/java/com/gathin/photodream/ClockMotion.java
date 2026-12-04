package com.gathin.photodream;

import android.animation.TimeAnimator;
import android.os.Handler;
import android.os.Looper;
import android.view.View;

import java.util.Random;

/**
 * Where the clock is and how it moves, by translating its holder inside the area (the screen, or a frame's opening):
 * - still: at its Placement;
 * - shift: at its Placement, a few dp off it, a new offset each minute (against burn-in, as the old time line did);
 * - drift: the old DVD logo: straight diagonal lines at a steady speed, bouncing off every edge;
 * - hop: fades out and comes back somewhere else, well away from the last spot, every 1, 5 or 15 minutes;
 * - float: a slow curving path over the whole screen.
 * Only the holder's translation changes, so a frame costs no layout and no redraw of the clock itself.
 */
final class ClockMotion {

    private static final long MINUTE_MS = 60_000L, FADE_MS = 800L;
    private static final float SHIFT_DP = 16f, MARGIN_STILL_X_DP = 72f, MARGIN_STILL_Y_DP = 40f, MARGIN_MOVING_DP = 24f;
    /** Float's normal pace: one sweep across in about 90 s, one up and down in about 67 s. */
    private static final double FLOAT_X_PERIOD_S = 90, FLOAT_Y_PERIOD_S = 67, FLOAT_X2_PERIOD_S = 240;
    /** Hop: the next spot is at least this share of the area's diagonal away from the last. */
    static final float HOP_MIN_JUMP = 0.4f;

    private final View holder, content, area;
    private final int[] insets;
    private final String move, place;
    private final float density, driftPx, floatPace;
    private final long hopMs;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Random random = new Random();
    private TimeAnimator frames;
    private float x = -1, y = -1, vx, vy, hopFx = 0.5f, hopFy = 0.5f;
    /** Small shift's offset this minute, kept when the clock's size changes. */
    private float shiftX, shiftY;
    private boolean running;

    private final Runnable shift = new Runnable() {
        @Override public void run() {
            float[] p = stillPosition();
            if (p != null) {
                float d = SHIFT_DP * density;
                shiftX = (random.nextFloat() * 2 - 1) * d;
                shiftY = (random.nextFloat() * 2 - 1) * d;
                holder.animate().translationX(p[0] + shiftX).translationY(p[1] + shiftY).setDuration(1500).start();
            }
            handler.postDelayed(this, MINUTE_MS);
        }
    };

    private final Runnable hop = new Runnable() {
        @Override public void run() {
            content.animate().alpha(0f).setDuration(FADE_MS).withEndAction(() -> {
                float[] next = hopTarget(random, hopFx, hopFy);
                hopFx = next[0];
                hopFy = next[1];
                placeAt(hopFx, hopFy);
                content.animate().alpha(1f).setDuration(FADE_MS).start();
            }).start();
            handler.postDelayed(this, hopMs);
        }
    };

    /**
     * @param insets the area's border not to cover {left, top, right, bottom}: a frame and mat, or nothing.
     */
    ClockMotion(View holder, View content, View area, int[] insets, String move, String place, int speed, int hopMinutes) {
        this.holder = holder;
        this.content = content;
        this.area = area;
        this.insets = insets;
        this.move = move;
        this.place = place;
        density = area.getResources().getDisplayMetrics().density;
        driftPx = ClockOptions.driftDpPerSecond(speed) * density;
        floatPace = ClockOptions.floatPace(speed);
        hopMs = Math.max(1, hopMinutes) * MINUTE_MS;
    }

    void start() {
        if (running) return;
        running = true;
        // Sizes are known after the first layout; a later change (the seconds widen the clock, the screen turns)
        // puts it back where it belongs.
        holder.addOnLayoutChangeListener(relayout);
        area.addOnLayoutChangeListener(relayout);
        if (holder.getWidth() > 0 && area.getWidth() > 0) begin();
    }

    void stop() {
        running = false;
        handler.removeCallbacksAndMessages(null);
        holder.removeOnLayoutChangeListener(relayout);
        area.removeOnLayoutChangeListener(relayout);
        if (frames != null) frames.cancel();
        frames = null;
        holder.animate().cancel();
        content.animate().cancel();
    }

    private boolean begun;
    private final View.OnLayoutChangeListener relayout = (v, l, t, r, b, ol, ot, or, ob) -> relaid();

    private void relaid() {
        if (!running || holder.getWidth() == 0 || area.getWidth() == 0) return;
        if (!begun) {
            begin();
        } else if (ClockOptions.stays(move)) {
            // The block grew or shrank (the weather line came, a longer date): back to its spot, with Small
            // shift's offset, so it never reaches the screen's edge.
            float[] p = stillPosition();
            if (p != null) {
                holder.animate().cancel();
                holder.setTranslationX(p[0] + shiftX);
                holder.setTranslationY(p[1] + shiftY);
            }
        } else if (ClockOptions.HOP.equals(move)) {
            placeAt(hopFx, hopFy);
        }
    }

    private void begin() {
        begun = true;
        switch (move) {
            case ClockOptions.STILL:
            case ClockOptions.SHIFT: {
                float[] p = stillPosition();
                holder.setTranslationX(p[0]);
                holder.setTranslationY(p[1]);
                if (ClockOptions.SHIFT.equals(move)) handler.postDelayed(shift, MINUTE_MS);
                break;
            }
            case ClockOptions.HOP:
                hopFx = random.nextFloat();
                hopFy = random.nextFloat();
                placeAt(hopFx, hopFy);
                handler.postDelayed(hop, hopMs);
                break;
            default: {   // drift and float: a frame at a time
                float[] b = bounds();
                x = b[0] + random.nextFloat() * (b[2] - b[0]);
                y = b[1] + random.nextFloat() * (b[3] - b[1]);
                vx = (random.nextBoolean() ? 1 : -1) * driftPx;
                vy = (random.nextBoolean() ? 1 : -1) * driftPx;
                long phase = random.nextInt(600_000);
                frames = new TimeAnimator();
                frames.setTimeListener((animation, total, delta) -> step(total + phase, delta));
                frames.start();
            }
        }
    }

    private void step(long totalMs, long deltaMs) {
        float[] b = bounds();
        if (ClockOptions.DRIFT.equals(move)) {
            float dt = Math.min(deltaMs, 100) / 1000f;   // a long frame (the TV busy) is a short hop, not a jump
            float[] nx = bounce(x, vx, dt, b[0], b[2]);
            float[] ny = bounce(y, vy, dt, b[1], b[3]);
            x = nx[0];
            vx = nx[1];
            y = ny[0];
            vy = ny[1];
        } else {
            float[] f = floatAt(totalMs / 1000.0, floatPace);
            x = b[0] + f[0] * (b[2] - b[0]);
            y = b[1] + f[1] * (b[3] - b[1]);
        }
        holder.setTranslationX(x);
        holder.setTranslationY(y);
    }

    /** The holder's allowed top-left corner: {minX, minY, maxX, maxY}; max never below min. */
    private float[] bounds() {
        float m = MARGIN_MOVING_DP * density;
        float minX = insets[0] + m, minY = insets[1] + m;
        float maxX = area.getWidth() - insets[2] - m - holder.getWidth();
        float maxY = area.getHeight() - insets[3] - m - holder.getHeight();
        return new float[]{minX, minY, Math.max(minX, maxX), Math.max(minY, maxY)};
    }

    private void placeAt(float fx, float fy) {
        float[] b = bounds();
        holder.setTranslationX(b[0] + fx * (b[2] - b[0]));
        holder.setTranslationY(b[1] + fy * (b[3] - b[1]));
    }

    private float[] stillPosition() {
        if (holder.getWidth() == 0) return null;
        return placement(place, area.getWidth(), area.getHeight(), holder.getWidth(), holder.getHeight(), insets,
                MARGIN_STILL_X_DP * density, MARGIN_STILL_Y_DP * density);
    }

    // ---- the plain arithmetic, unit-tested ----------------------------------------------------------------------

    /** The top-left corner for a Placement inside the area less its insets and margins. */
    static float[] placement(String place, float w, float h, float cw, float ch, int[] insets, float mx, float my) {
        float left = insets[0] + mx, top = insets[1] + my;
        float right = w - insets[2] - mx - cw, bottom = h - insets[3] - my - ch;
        float cx = insets[0] + (w - insets[0] - insets[2] - cw) / 2f, cy = insets[1] + (h - insets[1] - insets[3] - ch) / 2f;
        switch (place) {
            case "bottom_center": return new float[]{cx, bottom};
            case "center": return new float[]{cx, cy};
            case "top_left": return new float[]{left, top};
            case "top_right": return new float[]{right, top};
            case "bottom_right": return new float[]{right, bottom};   // the weather alone, as it always sat
            default: return new float[]{left, bottom};
        }
    }

    /**
     * One axis of the DVD bounce: moves pos by velocity * dt and, past an edge, reflects it back inside with the
     * velocity turned round. Returns {pos, velocity}.
     */
    static float[] bounce(float pos, float velocity, float dt, float min, float max) {
        if (max <= min) return new float[]{min, velocity};
        float p = pos + velocity * dt;
        float v = velocity;
        if (p < min) {
            p = Math.min(max, min + (min - p));
            v = Math.abs(v);
        } else if (p > max) {
            p = Math.max(min, max - (p - max));
            v = -Math.abs(v);
        }
        return new float[]{p, v};
    }

    /** Float: where the clock is at t seconds, as fractions 0..1 of the free room across and down. */
    static float[] floatAt(double t, float pace) {
        double a = t * pace * 2 * Math.PI;
        double fx = 0.5 + 0.5 * Math.sin(a / FLOAT_X_PERIOD_S) * Math.cos(a / FLOAT_X2_PERIOD_S);
        double fy = 0.5 + 0.5 * Math.sin(a / FLOAT_Y_PERIOD_S + 1.3);
        return new float[]{(float) fx, (float) fy};
    }

    /** Hop: a new spot (fractions 0..1) at least HOP_MIN_JUMP of the diagonal away from the last. */
    static float[] hopTarget(Random random, float fromX, float fromY) {
        float fx = random.nextFloat(), fy = random.nextFloat();
        for (int i = 0; i < 50 && Math.hypot(fx - fromX, fy - fromY) < HOP_MIN_JUMP * Math.sqrt(2); i++) {
            fx = random.nextFloat();
            fy = random.nextFloat();
        }
        if (Math.hypot(fx - fromX, fy - fromY) < HOP_MIN_JUMP * Math.sqrt(2)) {   // unlucky: the opposite corner
            fx = fromX < 0.5f ? 1f : 0f;
            fy = fromY < 0.5f ? 1f : 0f;
        }
        return new float[]{fx, fy};
    }
}
