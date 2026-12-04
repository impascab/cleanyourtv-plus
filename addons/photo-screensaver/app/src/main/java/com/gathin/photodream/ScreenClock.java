package com.gathin.photodream;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.Icon;
import android.os.Build;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.AnalogClock;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextClock;
import android.widget.TextView;

/**
 * The clock on the screensaver, built once from ClockOptions: the digital or analog clock, the date under it and the
 * weather under that, in the chosen font, size, colours, background and glow. The look follows the cleanyourtv-plus
 * header clock (MainActivity.applyClockLook there). ClockMotion moves {@link #holder}; a fade for Hop runs on
 * {@link #content}, one for "briefly with each picture" on the holder, so the two never fight.
 */
final class ScreenClock {

    private static final int[] FONT_RES = {0, R.font.outfit, R.font.inter_regular, R.font.clk_fraunces,
            R.font.clk_sixtyfour, R.font.clk_caveat, R.font.clk_bebas, R.font.clk_monoton, R.font.clk_bungee,
            R.font.clk_orbitron, R.font.clk_pacifico, R.font.clk_shrikhand, R.font.clk_poiret};

    final FrameLayout holder;
    final LinearLayout content;
    /** Null when the clock is off (the weather alone then). */
    final View clock;
    final TextView weather;

    private final Context context;
    private final float density;

    /**
     * @param clockOn false: only the weather line (the clock is off, the weather on).
     * @param align Gravity.START, CENTER_HORIZONTAL or END: how the lines line up under each other.
     */
    ScreenClock(Context context, SharedPreferences p, boolean clockOn, int align) {
        this.context = context;
        density = context.getResources().getDisplayMetrics().density;
        holder = new FrameLayout(context);
        holder.setClipChildren(false);
        holder.setClipToPadding(false);
        content = new LinearLayout(context);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setGravity(align);
        content.setClipChildren(false);
        content.setClipToPadding(false);
        holder.addView(content, new FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT));

        // With the clock off the weather line has its own look, white and medium, as it always had: the clock's
        // size and colour are greyed then, and a greyed option changes nothing.
        int size = clockOn ? ClockOptions.SIZE.index(p) : 1;
        int color = clockOn ? ClockOptions.color(ClockOptions.hex(p, ClockOptions.COLOR)) : 0xFFFFFFFF;
        int accent = ClockOptions.color(ClockOptions.hex(p, ClockOptions.ACCENT));
        String bg = ClockOptions.BACKGROUND.get(p);
        boolean analog = clockOn && Build.VERSION.SDK_INT >= 31 && ClockOptions.ANALOG.equals(ClockOptions.TYPE.get(p));
        int style = ClockOptions.ANALOG_STYLE.index(p);
        String glowChoice = ClockOptions.GLOW.get(p);
        // Neon is a glowing face: it glows in the accent colour even with Glow off, as on Home.
        int glow = "soft".equals(glowChoice) ? color : "accent".equals(glowChoice) ? accent
                : analog && style == ClockOptions.NEON ? accent : 0;
        boolean shadow = "shadow".equals(bg) || ("disc".equals(bg) && !analog);
        float dateSp = ClockOptions.dateSp(size);

        if (!clockOn) {
            clock = null;
        } else if (analog) {
            clock = analogClock(p, size, style, color, accent, glow, "disc".equals(bg));
            content.addView(clock);
        } else {
            clock = digitalClock(p, size, color, glow, shadow, dateSp);
            // Its own width: with the default (match parent) a narrower date line set the block's width, and the
            // AM/PM label was squeezed into what was left and cut off.
            content.addView(clock, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT));
        }

        if (clockOn && ClockOptions.on(p, ClockOptions.DATE)) {
            TextClock date = new TextClock(context);
            String pattern = context.getString(R.string.date_format);
            date.setFormat12Hour(pattern);
            date.setFormat24Hour(pattern);
            date.setTextSize(TypedValue.COMPLEX_UNIT_SP, dateSp);
            date.setTextColor((color & 0xFFFFFF) | 0xCC000000);
            date.setLetterSpacing(0.14f);
            date.setSingleLine(true);
            date.setAllCaps(true);
            if (shadow) date.setShadowLayer(8 * density, 0, 0, 0xCC000000);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.topMargin = Math.round((analog ? 14 : 6) * density);
            content.addView(date, lp);
        }

        weather = new TextView(context);
        weather.setTextSize(TypedValue.COMPLEX_UNIT_SP, dateSp * 1.3f);
        weather.setTextColor((color & 0xFFFFFF) | 0xF2000000);
        weather.setTypeface(Typeface.create("sans-serif-light", Typeface.NORMAL));
        if (shadow || !clockOn) weather.setShadowLayer(8 * density, 0, 0, 0xCC000000);
        weather.setSingleLine(true);
        weather.setVisibility(View.GONE);
        LinearLayout.LayoutParams wlp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        wlp.topMargin = Math.round(6 * density);
        content.addView(weather, wlp);

        if (!clockOn) return;
        if ("pill".equals(bg)) {
            GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0x2EFFFFFF, 0x14FFFFFF});
            g.setCornerRadius(999 * density);
            g.setStroke(Math.round(density), 0x40FFFFFF);
            content.setBackground(g);
            int h = Math.round(36 * density), v = Math.round(14 * density);
            content.setPadding(h, v, h, v);
        }
        // Soft shadow is a wide dark shadow on the text itself: a round gradient behind a wide clock left a visible box.
    }

    private View digitalClock(SharedPreferences p, int size, int color, int glow, boolean shadow, float dateSp) {
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setBaselineAligned(true);
        row.setClipChildren(false);
        TextClock time = new TextClock(context);
        TextClock ampm = new TextClock(context);
        boolean seconds = ClockOptions.on(p, ClockOptions.SECONDS);
        String h12 = seconds ? "h:mm:ss" : "h:mm", h24 = seconds ? "HH:mm:ss" : "HH:mm";
        String format = ClockOptions.FORMAT.get(p);
        // TextClock picks format12Hour or format24Hour from the TV's setting; 12-hour or 24-hour forces one.
        time.setFormat12Hour("24".equals(format) ? h24 : h12);
        time.setFormat24Hour("12".equals(format) ? h12 : h24);
        ampm.setFormat12Hour("24".equals(format) ? "" : "a");
        ampm.setFormat24Hour("12".equals(format) ? "a" : "");
        time.setTextSize(TypedValue.COMPLEX_UNIT_SP, ClockOptions.digitalSp(size));
        time.setIncludeFontPadding(false);
        time.setTextColor(color);
        Typeface face = typeface(ClockOptions.FONT.index(p), ClockOptions.weight(ClockOptions.WEIGHT.index(p)));
        time.setTypeface(face);
        if (glow != 0) time.setShadowLayer(18 * density * scale(size), 0, 0, (glow & 0xFFFFFF) | 0xCC000000);
        else if (shadow) time.setShadowLayer(14 * density * scale(size), 0, 0, 0xCC000000);
        // One line each: a short text measured before its first tick (or "PM" after "AM") must not wrap.
        time.setSingleLine(true);
        ampm.setSingleLine(true);
        ampm.setTextSize(TypedValue.COMPLEX_UNIT_SP, dateSp);
        ampm.setAllCaps(true);
        ampm.setTextColor((color & 0xFFFFFF) | 0xB3000000);
        if (shadow) ampm.setShadowLayer(8 * density, 0, 0, 0xCC000000);
        // Room for the widest of this language's AM and PM, in capitals, from the start: measured before its first
        // tick, or with "AM" while the capitals are drawn, the label was cut off at the clock's right edge.
        float widest = 0f;
        for (String s : new java.text.DateFormatSymbols().getAmPmStrings()) {
            widest = Math.max(widest, ampm.getPaint().measureText(s.toUpperCase(java.util.Locale.getDefault())));
        }
        ampm.setMinWidth((int) Math.ceil(widest + 2 * density));
        row.addView(time);
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        alp.leftMargin = Math.round(8 * density);
        row.addView(ampm, alp);
        return row;
    }

    /** The glow scales with the clock: medium is the launcher's header size. */
    private static float scale(int size) {
        return ClockOptions.digitalSp(size) / ClockOptions.digitalSp(1);
    }

    /** A clock font in the given weight (100-900); the system's light sans-serif for "default" or a font that fails. */
    private Typeface typeface(int index, int weight) {
        Typeface base = null;
        if (index > 0 && index < FONT_RES.length) {
            try {
                base = context.getResources().getFont(FONT_RES[index]);
            } catch (RuntimeException ignored) {
                // Fall back to the default below.
            }
        }
        if (base == null) base = Typeface.create("sans-serif", Typeface.NORMAL);
        return Build.VERSION.SDK_INT >= 28 ? Typeface.create(base, weight, false) : base;
    }

    /** The analog clock in the chosen face (Android 12+), on a dark disc and/or with a soft halo when asked. */
    private View analogClock(SharedPreferences p, int size, int style, int hand, int accent, int glow, boolean disc) {
        int px = Math.round(ClockOptions.analogDp(size) * density);
        FrameLayout box = new FrameLayout(context);
        box.setClipChildren(false);
        box.setClipToPadding(false);
        if (glow != 0 || disc) {
            ImageView halo = new ImageView(context);
            halo.setImageBitmap(halo(px, glow, disc));
            int pad = Math.round(px * 0.25f);
            FrameLayout.LayoutParams hlp = new FrameLayout.LayoutParams(px + 2 * pad, px + 2 * pad);
            hlp.leftMargin = -pad;
            hlp.topMargin = -pad;
            box.addView(halo, hlp);
        }
        String faceChoice = ClockOptions.hex(p, ClockOptions.FACE);
        int face = "style".equals(faceChoice) ? (style == ClockOptions.MATERIAL ? 0xFFC6CAD6 : 0xFFFFFFFF)
                : ClockOptions.color(faceChoice);
        boolean defaultColour = "#FFFFFF".equals(ClockOptions.hex(p, ClockOptions.COLOR));
        if (style == ClockOptions.NEON) {
            hand = accent;
            face = accent;
        }
        int dial = style == ClockOptions.MATERIAL ? R.drawable.clk_fw_dial : style == ClockOptions.CLASSIC ? R.drawable.clk_classic_dial
                : style == ClockOptions.GLASS ? R.drawable.clk_glass_dial : style == ClockOptions.DOTS ? R.drawable.clk_dots_dial
                : R.drawable.clk_desk_dial;
        boolean fwHands = style == ClockOptions.MATERIAL || style == ClockOptions.DOTS;
        AnalogClock c = new AnalogClock(context);
        if (Build.VERSION.SDK_INT >= 31) {
            c.setDial(icon(dial, style == ClockOptions.GLASS ? 0 : face));
            c.setHourHand(icon(fwHands ? R.drawable.clk_fw_hour : R.drawable.clk_desk_hour,
                    style == ClockOptions.MATERIAL && defaultColour ? 0xFF3B3F9A : hand));
            c.setMinuteHand(icon(fwHands ? R.drawable.clk_fw_minute : R.drawable.clk_desk_minute,
                    style == ClockOptions.MATERIAL && defaultColour ? 0xFF7B6FD6 : hand));
            c.setSecondHand(ClockOptions.on(p, ClockOptions.SECONDS) ? icon(R.drawable.clk_desk_second, accent) : null);
        }
        box.addView(c, new FrameLayout.LayoutParams(px, px));
        box.setLayoutParams(new LinearLayout.LayoutParams(px, px));
        return box;
    }

    private Icon icon(int res, int tint) {
        Icon i = Icon.createWithResource(context, res);
        return tint == 0 ? i : i.setTint(tint);
    }

    /** A soft ring of light (glow) and/or a dark disc behind the dial, drawn once into a small bitmap. */
    private static Bitmap halo(int size, int glow, boolean disc) {
        int pad = Math.round(size * 0.25f), w = size + 2 * pad;
        Bitmap b = Bitmap.createBitmap(w, w, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        float cx = w / 2f, r = size / 2f;
        if (disc) {
            p.setColor(0xB30C0E14);
            c.drawCircle(cx, cx, r * 1.02f, p);
        }
        if (glow != 0) {
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(r * 0.12f);
            p.setColor((glow & 0xFFFFFF) | 0xCC000000);
            p.setMaskFilter(new BlurMaskFilter(r * 0.18f, BlurMaskFilter.Blur.NORMAL));
            c.drawCircle(cx, cx, r * 0.98f, p);
        }
        return b;
    }

    /** How the lines line up for a Placement: left, centred or right; centred for a clock that moves. */
    static int align(String move, String place) {
        if (!ClockOptions.stays(move)) return Gravity.CENTER_HORIZONTAL;
        if (place.endsWith("left")) return Gravity.START;
        if (place.endsWith("right")) return Gravity.END;
        return Gravity.CENTER_HORIZONTAL;
    }
}
