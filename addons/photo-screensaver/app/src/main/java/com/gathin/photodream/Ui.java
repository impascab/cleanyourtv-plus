package com.gathin.photodream;

import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.util.TypedValue;
import android.widget.LinearLayout;
import android.widget.TextView;

/** The look shared by the settings and the picture browser: dark page, rounded rows, an unmistakable focus. */
final class Ui {

    static final int PAGE = 0xFF141519;
    static final int PANE = 0xFF1C1D22;
    static final int ROW = 0xFF23252B;
    static final int FOCUS = 0xFF3D7BFF;
    static final int TEXT = 0xFFF2F3F5;
    static final int MUTED = 0xFF9AA0AA;
    static final int ACCENT = 0xFF8FB4FF;

    private Ui() {}

    static int dp(Context c, float v) {
        return Math.round(v * c.getResources().getDisplayMetrics().density);
    }

    /** A row background: subtle when idle, bright accent when focused or pressed. */
    static Drawable rowBackground(Context c) {
        StateListDrawable s = new StateListDrawable();
        s.addState(new int[]{android.R.attr.state_focused}, rounded(c, FOCUS));
        s.addState(new int[]{android.R.attr.state_pressed}, rounded(c, FOCUS));
        s.addState(new int[]{android.R.attr.state_selected}, rounded(c, FOCUS));
        s.addState(new int[]{}, rounded(c, ROW));
        return s;
    }

    /** Same, but invisible when idle (for list items that sit on a pane). */
    static Drawable quietBackground(Context c) {
        StateListDrawable s = new StateListDrawable();
        s.addState(new int[]{android.R.attr.state_focused}, rounded(c, FOCUS));
        s.addState(new int[]{android.R.attr.state_pressed}, rounded(c, FOCUS));
        s.addState(new int[]{}, new ColorDrawable(Color.TRANSPARENT));
        return s;
    }

    static GradientDrawable rounded(Context c, int color) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(c, 10));
        return g;
    }

    static TextView text(Context c, float sp, int color) {
        TextView t = new TextView(c);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        return t;
    }

    static final int ON_GREEN = 0xFF34C759;
    static final int TRACK_OFF = 0xFF3A3C43;
    static final int SELECTED_TINT = 0xFF1D2740;

    /** An iOS-style switch: a pill track (green when on) with a white knob that slides across. */
    static final class ToggleView extends android.view.View {
        private final android.graphics.Paint track = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        private final android.graphics.Paint knob = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        private float position;   // 0 = off, 1 = on
        private boolean on;
        private android.animation.ValueAnimator slide;

        ToggleView(Context c) {
            super(c);
            knob.setColor(Color.WHITE);
            knob.setShadowLayer(dp(c, 3), 0, dp(c, 1), 0x66000000);
            setLayerType(LAYER_TYPE_SOFTWARE, null);   // for the knob's shadow
        }

        void setOn(boolean value, boolean animate) {
            if (on == value && slide == null && position == (value ? 1f : 0f)) return;
            on = value;
            if (slide != null) slide.cancel();
            if (!animate) {
                position = on ? 1f : 0f;
                invalidate();
                return;
            }
            slide = android.animation.ValueAnimator.ofFloat(position, on ? 1f : 0f).setDuration(180);
            slide.addUpdateListener(a -> { position = (float) a.getAnimatedValue(); invalidate(); });
            slide.start();
        }

        @Override protected void onMeasure(int w, int h) {
            setMeasuredDimension(dp(getContext(), 58), dp(getContext(), 34));
        }

        @Override protected void onDraw(android.graphics.Canvas canvas) {
            float w = getWidth(), h = getHeight(), r = h / 2f;
            track.setColor(blend(TRACK_OFF, ON_GREEN, position));
            canvas.drawRoundRect(0, 0, w, h, r, r, track);
            float inset = dp(getContext(), 3);
            float kr = r - inset;
            float cx = inset + kr + position * (w - 2 * inset - 2 * kr);
            canvas.drawCircle(cx, r, kr, knob);
        }
    }

    /** A round tick: an empty ring, a filled blue circle with a check, a dash for "partly", grey when included. */
    static final class CheckView extends android.view.View {
        static final int OFF = 0, ON = 1, PART = 2, COVERED = 3;
        private final android.graphics.Paint fill = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        private final android.graphics.Paint mark = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        private int state;

        CheckView(Context c) {
            super(c);
            mark.setColor(Color.WHITE);
            mark.setStyle(android.graphics.Paint.Style.STROKE);
            mark.setStrokeCap(android.graphics.Paint.Cap.ROUND);
            mark.setStrokeJoin(android.graphics.Paint.Join.ROUND);
        }

        void setState(int s) {
            if (state != s) { state = s; invalidate(); }
        }

        @Override protected void onDraw(android.graphics.Canvas canvas) {
            float d = dp(getContext(), 28);
            float r = d / 2f, cx = getWidth() / 2f, cy = getHeight() / 2f;
            if (state == OFF) {
                fill.setStyle(android.graphics.Paint.Style.STROKE);
                fill.setStrokeWidth(dp(getContext(), 2));
                fill.setColor(isFocused() ? Color.WHITE : MUTED);
                canvas.drawCircle(cx, cy, r - dp(getContext(), 1), fill);
                return;
            }
            fill.setStyle(android.graphics.Paint.Style.FILL);
            fill.setColor(state == COVERED ? 0xFF5A5F6A : ACCENT_STRONG);
            canvas.drawCircle(cx, cy, r, fill);
            mark.setStrokeWidth(dp(getContext(), 2.6f));
            if (state == PART) {
                canvas.drawLine(cx - r * 0.42f, cy, cx + r * 0.42f, cy, mark);
            } else {
                android.graphics.Path p = new android.graphics.Path();
                p.moveTo(cx - r * 0.42f, cy + r * 0.02f);
                p.lineTo(cx - r * 0.1f, cy + r * 0.34f);
                p.lineTo(cx + r * 0.45f, cy - r * 0.3f);
                canvas.drawPath(p, mark);
            }
        }

        @Override protected void onFocusChanged(boolean gain, int direction, android.graphics.Rect previous) {
            super.onFocusChanged(gain, direction, previous);
            invalidate();
        }
    }

    static final int ACCENT_STRONG = 0xFF3D7BFF;

    /**
     * A value picker for Left/Right: the value in a soft pill, small chevrons either side that brighten on focus,
     * and position dots underneath for short lists so you can see where you are among the options.
     */
    static final class ChoiceView extends LinearLayout {
        private final TextView left, value, right;
        private final LinearLayout dots;

        ChoiceView(Context c) {
            super(c);
            setOrientation(VERTICAL);
            setGravity(android.view.Gravity.CENTER_HORIZONTAL);
            LinearLayout line = new LinearLayout(c);
            line.setOrientation(HORIZONTAL);
            line.setGravity(android.view.Gravity.CENTER_VERTICAL);
            left = text(c, 18, MUTED);
            left.setText("‹");
            right = text(c, 18, MUTED);
            right.setText("›");
            value = text(c, 18, TEXT);
            value.setBackground(rounded(c, 0x332F6BFF));
            value.setPadding(dp(c, 14), dp(c, 5), dp(c, 14), dp(c, 5));
            value.setMinWidth(dp(c, 120));
            value.setGravity(android.view.Gravity.CENTER);
            LayoutParams side = new LayoutParams(dp(c, 22), LayoutParams.WRAP_CONTENT);
            left.setGravity(android.view.Gravity.CENTER);
            right.setGravity(android.view.Gravity.CENTER);
            line.addView(left, side);
            line.addView(value);
            line.addView(right, new LayoutParams(dp(c, 22), LayoutParams.WRAP_CONTENT));
            addView(line);
            dots = new LinearLayout(c);
            dots.setOrientation(HORIZONTAL);
            dots.setGravity(android.view.Gravity.CENTER);
            dots.setPadding(0, dp(c, 5), 0, 0);
            addView(dots);
        }

        void set(String shown, int index, int count) {
            value.setText(shown);
            dots.removeAllViews();
            if (count < 2 || count > 9) {
                dots.setVisibility(GONE);
                return;
            }
            dots.setVisibility(VISIBLE);
            Context c = getContext();
            for (int i = 0; i < count; i++) {
                android.view.View dot = new android.view.View(c);
                GradientDrawable g = new GradientDrawable();
                g.setShape(GradientDrawable.OVAL);
                g.setColor(i == index ? TEXT : 0x55FFFFFF);
                dot.setBackground(g);
                int s = dp(c, i == index ? 6 : 5);
                LayoutParams lp = new LayoutParams(s, s);
                lp.leftMargin = lp.rightMargin = dp(c, 2);
                dots.addView(dot, lp);
            }
        }

        void setFocusedLook(boolean focused) {
            left.setTextColor(focused ? TEXT : 0x00FFFFFF);
            right.setTextColor(focused ? TEXT : 0x00FFFFFF);
            value.setBackground(rounded(getContext(), focused ? 0x40FFFFFF : 0x332F6BFF));
        }
    }

    private static int blend(int a, int b, float t) {
        int ar = (a >> 16) & 0xFF, ag = (a >> 8) & 0xFF, ab = a & 0xFF;
        int br = (b >> 16) & 0xFF, bg = (b >> 8) & 0xFF, bb = b & 0xFF;
        return 0xFF000000 | (Math.round(ar + (br - ar) * t) << 16) | (Math.round(ag + (bg - ag) * t) << 8)
                | Math.round(ab + (bb - ab) * t);
    }

    /** A section heading in small caps style. */
    static TextView heading(Context c, String label) {
        TextView t = text(c, 14, ACCENT);
        t.setText(label.toUpperCase(java.util.Locale.getDefault()));
        t.setLetterSpacing(0.12f);
        t.setPadding(dp(c, 6), dp(c, 22), 0, dp(c, 8));
        return t;
    }
}
