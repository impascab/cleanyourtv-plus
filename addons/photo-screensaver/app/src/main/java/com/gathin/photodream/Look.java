package com.gathin.photodream;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.os.Handler;
import android.os.Looper;
import android.view.View;

import java.util.Calendar;

/** The finishing touches over the pictures: a vignette, and dimming at night. */
final class Look {

    private Look() {}

    /** How dark the vignette's outer edge gets, 0..1, for Off / Light / Medium / Strong. */
    static float vignetteStrength(String level) {
        switch (level) {
            case "light": return 0.35f;
            case "medium": return 0.55f;
            case "strong": return 0.78f;
            default: return 0f;
        }
    }

    /**
     * A dark gradient creeping in from the edges toward the middle: a soft oval falloff plus a little extra along
     * each edge, so it reads on wide screens too. Drawn once per size; it never changes while showing.
     */
    static final class VignetteView extends View {
        private final float strength;
        private final Paint radial = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint edges = new Paint(Paint.ANTI_ALIAS_FLAG);

        VignetteView(Context context, float strength) {
            super(context);
            this.strength = strength;
            setWillNotDraw(strength <= 0f);
        }

        @Override protected void onSizeChanged(int w, int h, int oldw, int oldh) {
            if (w <= 0 || h <= 0) return;
            int outer = Color.argb(Math.round(255 * strength), 0, 0, 0);
            float radius = (float) Math.hypot(w / 2f, h / 2f);
            radial.setShader(new RadialGradient(w / 2f, h / 2f, radius,
                    new int[]{Color.TRANSPARENT, Color.TRANSPARENT, outer},
                    new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
            int edge = Color.argb(Math.round(255 * strength * 0.5f), 0, 0, 0);
            edges.setShader(new LinearGradient(0, 0, 0, h,
                    new int[]{edge, Color.TRANSPARENT, Color.TRANSPARENT, edge},
                    new float[]{0f, 0.12f, 0.88f, 1f}, Shader.TileMode.CLAMP));
        }

        @Override protected void onDraw(Canvas canvas) {
            if (strength <= 0f) return;
            canvas.drawRect(0, 0, getWidth(), getHeight(), radial);
            canvas.drawRect(0, 0, getWidth(), getHeight(), edges);
        }
    }

    /**
     * A black layer over everything whose opacity follows the night schedule: the strength inside the window,
     * clear outside it, easing over a minute at the edges. Checked every minute while showing.
     */
    static final class NightDimmer {
        private static final long CHECK_MS = 60_000L, EASE_MS = 60_000L;
        private final View layer;
        private final Handler handler = new Handler(Looper.getMainLooper());
        private final boolean enabled;
        private final int from, to;
        private final float strength;
        private boolean first = true;
        private final Runnable check = new Runnable() {
            @Override public void run() {
                apply();
                handler.postDelayed(this, CHECK_MS);
            }
        };

        NightDimmer(Context context, View layer) {
            this.layer = layer;
            SharedPreferences p = Options.preferences(context);
            enabled = "on".equals(Choices.NIGHT.get(p));
            from = Choices.minutes(Choices.NIGHT_FROM.get(p));
            to = Choices.minutes(Choices.NIGHT_TO.get(p));
            strength = Integer.parseInt(Choices.NIGHT_STRENGTH.get(p)) / 100f;
            layer.setBackgroundColor(Color.BLACK);
            layer.setAlpha(0f);
        }

        void start() {
            first = true;
            if (enabled) handler.post(check);
        }

        void stop() {
            handler.removeCallbacks(check);
        }

        private void apply() {
            Calendar now = Calendar.getInstance();
            int minute = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE);
            float target = Choices.inWindow(minute, from, to) ? strength : 0f;
            if (first) {
                layer.setAlpha(target);   // straight to the right level when the slideshow opens
                first = false;
            } else if (layer.getAlpha() != target) {
                layer.animate().alpha(target).setDuration(EASE_MS).start();
            }
        }
    }
}
