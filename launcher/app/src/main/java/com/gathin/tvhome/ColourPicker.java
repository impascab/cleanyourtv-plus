package com.gathin.tvhome;

import android.app.Dialog;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.SweepGradient;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.GridLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.Locale;

/**
 * The glow colour picker, made for the remote: a grid of swatches (plus App colour and White), then hue, saturation and
 * brightness bars that Left/Right move, a preview tile and the colour as #RRGGBB. Saturation at 0 gives greys, and
 * white at full brightness. OK on a swatch picks it; OK on a bar keeps the colour the bars make.
 */
final class ColourPicker {

    interface OnPick { void picked(String value); }

    static final String[][] SWATCHES = {
            {"Amber", "#FFB23C"}, {"Warm white", "#FFE9C7"}, {"Ice", "#BFE6FF"}, {"Apple blue", "#0A84FF"},
            {"Teal", "#30D5C8"}, {"Mint", "#5EE6A8"}, {"Lime", "#C6F432"}, {"Gold", "#FFD43B"}, {"Coral", "#FF6F61"},
            {"Rose", "#FF4F8B"}, {"Violet", "#9B6BFF"}, {"Magenta", "#FF3DF2"}, {"App colour", "app"}, {"White", "white"}};

    private ColourPicker() {}

    /** A readable name for a stored value: the swatch's name, or the colour itself. */
    static String label(String value) {
        if (value == null || value.isEmpty()) return "Theme";
        if ("#FFFFFF".equalsIgnoreCase(value)) return "White";
        for (String[] s : SWATCHES) if (s[1].equalsIgnoreCase(value)) return s[0];
        return value.toUpperCase(Locale.ROOT);
    }

    static void show(Context ctx, String current, OnPick onPick) {
        show(ctx, "Glow colour", current, onPick);
    }

    static void show(Context ctx, String heading, String current, OnPick onPick) {
        float dp = ctx.getResources().getDisplayMetrics().density;
        Dialog dialog = new Dialog(ctx);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout sheet = new LinearLayout(ctx);
        sheet.setOrientation(LinearLayout.VERTICAL);
        int p = Math.round(26 * dp);
        sheet.setPadding(p, p, p, p);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xF01E222C);
        bg.setCornerRadius(26 * dp);
        bg.setStroke(Math.round(dp), 0x29FFFFFF);
        sheet.setBackground(bg);

        TextView title = new TextView(ctx);
        title.setText(heading);
        title.setTextColor(0xFFFFFFFF);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        sheet.addView(title);

        float[] hsv = new float[]{36f, 0.85f, 1f};
        int start = "white".equalsIgnoreCase(current) ? 0xFFFFFFFF : Festival.parseColor(current);
        if (start != 0) Color.colorToHSV(start, hsv);
        // Saturation snaps to the bar's 10% steps, so a stored colour opens with the thumb on a step.
        final float[] hue = {hsv[0]}, sat = {Math.round(hsv[1] * 10f) / 10f}, bri = {Math.max(0.3f, hsv[2])};

        // preview row, built first so the bars can update it
        LinearLayout preview = new LinearLayout(ctx);
        preview.setGravity(Gravity.CENTER_VERTICAL);
        View tile = new View(ctx);
        GradientDrawable tileBg = new GradientDrawable();
        tileBg.setCornerRadius(14 * dp);
        tileBg.setColor(0xFF1C2333);
        tile.setBackground(tileBg);
        TextView hex = new TextView(ctx);
        hex.setTextColor(0xFFFFFFFF);
        hex.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
        hex.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        Runnable[] refresh = new Runnable[1];

        GridLayout grid = new GridLayout(ctx);
        grid.setColumnCount(7);
        int size = Math.round(46 * dp), gap = Math.round(10 * dp);
        for (String[] s : SWATCHES) {
            View dot = new View(ctx) {
                @Override protected void onDraw(Canvas c) {
                    Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
                    float r = getWidth() / 2f;
                    if ("app".equals(s[1])) {
                        paint.setShader(new SweepGradient(r, r, new int[]{0xFFFF5D5D, 0xFFFFB23C, 0xFFFFE45C, 0xFF53E08A,
                                0xFF4FB8FF, 0xFFA07BFF, 0xFFFF5D5D}, null));
                    } else {
                        paint.setColor("white".equals(s[1]) ? 0xFFFFFFFF : Festival.parseColor(s[1]));
                    }
                    c.drawCircle(r, r, r - 4 * dp, paint);
                    paint.setShader(null);
                    if (s[1].equalsIgnoreCase(current)) {
                        paint.setColor("white".equals(s[1]) ? 0xFF14171D : 0xFFFFFFFF);   // seen on the white swatch too
                        c.drawCircle(r, r, r * 0.22f, paint);
                    }
                    if (isFocused()) {
                        paint.setStyle(Paint.Style.STROKE);
                        paint.setStrokeWidth(3 * dp);
                        paint.setColor(0xFFFFFFFF);
                        c.drawCircle(r, r, r - 1.5f * dp, paint);
                    }
                }
            };
            dot.setFocusable(true);
            dot.setContentDescription(s[0]);
            dot.setOnFocusChangeListener((v, f) -> {
                v.animate().scaleX(f ? 1.18f : 1f).scaleY(f ? 1.18f : 1f).setDuration(160).start();
                v.invalidate();
            });
            dot.setOnClickListener(v -> {
                onPick.picked(s[1]);
                dialog.dismiss();
            });
            GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
            lp.width = size;
            lp.height = size;
            lp.setMargins(gap / 2, gap / 2, gap / 2, gap / 2);
            grid.addView(dot, lp);
            if (s[1].equalsIgnoreCase(current)) dot.post(dot::requestFocus);   // open on the current colour
        }
        LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        glp.topMargin = Math.round(14 * dp);
        sheet.addView(grid, glp);

        Bar hueBar = new Bar(ctx, Bar.HUE, hue, sat, bri, () -> refresh[0].run());
        Bar satBar = new Bar(ctx, Bar.SAT, hue, sat, bri, () -> refresh[0].run());
        Bar briBar = new Bar(ctx, Bar.BRI, hue, sat, bri, () -> refresh[0].run());
        for (Bar bar : new Bar[]{hueBar, satBar, briBar}) {
            TextView label = new TextView(ctx);
            label.setText(bar.kind == Bar.HUE ? "Hue" : bar.kind == Bar.SAT ? "Saturation (left for grey and white)" : "Brightness");
            label.setTextColor(0xFFC9CFDA);
            label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            llp.topMargin = Math.round(14 * dp);
            sheet.addView(label, llp);
            bar.setOnClickListener(v -> {
                // Pure white goes out as "white", which every caller already understands.
                int c = Color.HSVToColor(new float[]{hue[0], sat[0], bri[0]}) & 0xFFFFFF;
                onPick.picked(c == 0xFFFFFF ? "white" : String.format(Locale.ROOT, "#%06X", c));
                dialog.dismiss();
            });
            sheet.addView(bar, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.round(34 * dp)));
        }

        preview.addView(tile, new LinearLayout.LayoutParams(Math.round(120 * dp), Math.round(68 * dp)));
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        hlp.setMarginStart(Math.round(18 * dp));
        preview.addView(hex, hlp);
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        plp.topMargin = Math.round(18 * dp);
        sheet.addView(preview, plp);

        refresh[0] = () -> {
            int c = Color.HSVToColor(new float[]{hue[0], sat[0], bri[0]});
            tileBg.setStroke(Math.round(3 * dp), c);
            hex.setText(String.format(Locale.ROOT, "#%06X", c & 0xFFFFFF));
            hueBar.invalidate();
            satBar.invalidate();
            briBar.invalidate();
        };
        refresh[0].run();

        dialog.setContentView(sheet);
        Window w = dialog.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(0x00000000));
            w.setDimAmount(0.55f);
        }
        dialog.show();
    }

    /** A hue, saturation or brightness bar; Left/Right move it by 10 degrees or 10%. */
    private static final class Bar extends View {
        static final int HUE = 0, SAT = 1, BRI = 2;
        final int kind;
        final float[] hue, sat, bri;
        final Runnable changed;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF track = new RectF();

        Bar(Context c, int kind, float[] hue, float[] sat, float[] bri, Runnable changed) {
            super(c);
            this.kind = kind;
            this.hue = hue;
            this.sat = sat;
            this.bri = bri;
            this.changed = changed;
            setFocusable(true);
            setClickable(true);
        }

        @Override public boolean onKeyDown(int keyCode, KeyEvent event) {
            if (keyCode == KeyEvent.KEYCODE_DPAD_LEFT || keyCode == KeyEvent.KEYCODE_DPAD_RIGHT) {
                int dir = keyCode == KeyEvent.KEYCODE_DPAD_RIGHT ? 1 : -1;
                if (kind == HUE) hue[0] = (hue[0] + 10f * dir + 360f) % 360f;
                // rounded to whole steps, so repeated presses land exactly on 0 (grey) and 1
                else if (kind == SAT) sat[0] = Math.max(0f, Math.min(1f, Math.round((sat[0] + 0.1f * dir) * 10f) / 10f));
                else bri[0] = Math.max(0.3f, Math.min(1f, Math.round((bri[0] + 0.1f * dir) * 10f) / 10f));
                changed.run();
                return true;
            }
            return super.onKeyDown(keyCode, event);
        }

        @Override protected void onFocusChanged(boolean gain, int direction, android.graphics.Rect previous) {
            super.onFocusChanged(gain, direction, previous);
            invalidate();
        }

        @Override protected void onDraw(Canvas c) {
            float d = getResources().getDisplayMetrics().density, h = 16 * d, cy = getHeight() / 2f;
            track.set(14 * d, cy - h / 2, getWidth() - 14 * d, cy + h / 2);
            if (kind == HUE) {
                paint.setShader(new LinearGradient(track.left, 0, track.right, 0, new int[]{0xFFFF0000, 0xFFFFFF00,
                        0xFF00FF00, 0xFF00FFFF, 0xFF0000FF, 0xFFFF00FF, 0xFFFF0000}, null, Shader.TileMode.CLAMP));
            } else if (kind == SAT) {
                paint.setShader(new LinearGradient(track.left, 0, track.right, 0,
                        Color.HSVToColor(new float[]{hue[0], 0f, bri[0]}),
                        Color.HSVToColor(new float[]{hue[0], 1f, bri[0]}), Shader.TileMode.CLAMP));
            } else {
                paint.setShader(new LinearGradient(track.left, 0, track.right, 0, 0xFF000000,
                        Color.HSVToColor(new float[]{hue[0], sat[0], 1f}), Shader.TileMode.CLAMP));
            }
            c.drawRoundRect(track, h / 2, h / 2, paint);
            paint.setShader(null);
            if (isFocused()) {
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(3 * d);
                paint.setColor(0xFFFFFFFF);
                c.drawRoundRect(track.left - 4 * d, track.top - 4 * d, track.right + 4 * d, track.bottom + 4 * d,
                        h, h, paint);
                paint.setStyle(Paint.Style.FILL);
            }
            float f = kind == HUE ? hue[0] / 360f : kind == SAT ? sat[0] : (bri[0] - 0.3f) / 0.7f;
            float x = track.left + track.width() * f;
            // dark ring under the white one, so the thumb still shows on a white or light grey track
            paint.setColor(0xFF14171D);
            c.drawCircle(x, cy, 13.5f * d, paint);
            paint.setColor(0xFFFFFFFF);
            c.drawCircle(x, cy, 12 * d, paint);
            paint.setColor(kind == HUE ? Color.HSVToColor(new float[]{hue[0], Math.max(sat[0], 0.85f), 1f})
                    : Color.HSVToColor(new float[]{hue[0], sat[0], bri[0]}));
            c.drawCircle(x, cy, 8 * d, paint);
        }
    }
}
