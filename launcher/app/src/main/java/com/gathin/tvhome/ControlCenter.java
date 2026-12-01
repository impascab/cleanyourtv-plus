package com.gathin.tvhome;

import android.app.Dialog;
import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * control_center: the Settings button opens a frosted panel that slides in from the right, like tvOS's Control
 * Center, with the things people reach for: Wi-Fi, Inputs, Settings, Launcher settings, Appearance & effects.
 */
final class ControlCenter {

    static final class Item {
        final String title, sub;
        final Runnable action;
        Item(String title, String sub, Runnable action) { this.title = title; this.sub = sub; this.action = action; }
    }

    private ControlCenter() {}

    static void show(Context ctx, Item... items) {
        float dp = ctx.getResources().getDisplayMetrics().density;
        Dialog d = new Dialog(ctx);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout panel = new LinearLayout(ctx);
        panel.setOrientation(LinearLayout.VERTICAL);
        int p = Math.round(26 * dp);
        panel.setPadding(p, p, p, p);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xE61C2029);
        bg.setCornerRadius(30 * dp);
        bg.setStroke(Math.round(dp), 0x2EFFFFFF);
        panel.setBackground(bg);

        TextView title = new TextView(ctx);
        title.setText("Control Center");
        title.setTextColor(0xFFFFFFFF);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setPadding(Math.round(6 * dp), 0, 0, Math.round(14 * dp));
        panel.addView(title);

        for (Item it : items) {
            LinearLayout row = new LinearLayout(ctx);
            row.setOrientation(LinearLayout.VERTICAL);
            row.setPadding(Math.round(18 * dp), Math.round(12 * dp), Math.round(18 * dp), Math.round(12 * dp));
            row.setFocusable(true);
            row.setClickable(true);
            row.setBackground(tile(dp));
            TextView t = new TextView(ctx);
            t.setText(it.title);
            t.setTextColor(0xFFFFFFFF);
            t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
            row.addView(t);
            if (it.sub != null) {
                TextView s = new TextView(ctx);
                s.setText(it.sub);
                s.setTextColor(0xFFA4ACBA);
                s.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
                row.addView(s);
            }
            row.setOnClickListener(v -> {
                d.dismiss();
                it.action.run();
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = Math.round(10 * dp);
            panel.addView(row, lp);
            Fonts.applyTree(row);
        }
        Fonts.apply(title);

        d.setContentView(panel);
        Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(0x00000000));
            w.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
            WindowManager.LayoutParams lp = w.getAttributes();
            lp.width = Math.round(420 * dp);
            lp.x = Math.round(36 * dp);
            lp.windowAnimations = android.R.style.Animation_Translucent;
            w.setAttributes(lp);
            w.setDimAmount(0.45f);
        }
        d.show();
        if (panel.getChildCount() > 1) panel.getChildAt(1).requestFocus();
    }

    private static Drawable tile(float dp) {
        StateListDrawable s = new StateListDrawable();
        GradientDrawable on = new GradientDrawable();
        on.setColor(0x33FFFFFF);
        on.setCornerRadius(18 * dp);
        on.setStroke(Math.round(2 * dp), 0xFFFFFFFF);
        GradientDrawable off = new GradientDrawable();
        off.setColor(0x14FFFFFF);
        off.setCornerRadius(18 * dp);
        s.addState(new int[]{android.R.attr.state_focused}, on);
        s.addState(new int[]{}, off);
        return s;
    }
}
