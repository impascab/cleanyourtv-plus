package com.gathin.tvhome;

import android.content.Context;
import android.graphics.Typeface;
import android.os.Build;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

/** typography inter: swaps the launcher's text to Inter (OFL, see INTER-LICENSE-OFL.txt), keeping each text's weight. */
final class Fonts {

    private static Typeface light, regular, semibold;

    private Fonts() {}

    static void load(Context ctx) {
        if (regular != null) return;
        try {
            light = ctx.getResources().getFont(R.font.inter_light);
            regular = ctx.getResources().getFont(R.font.inter_regular);
            semibold = ctx.getResources().getFont(R.font.inter_semibold);
        } catch (RuntimeException e) {
            light = regular = semibold = null;
        }
    }

    /** Inter in the weight closest to the text's current one. */
    static void apply(TextView t) {
        if (regular == null) return;
        Typeface now = t.getTypeface();
        int weight = 400;
        if (now != null) {
            if (Build.VERSION.SDK_INT >= 28) weight = now.getWeight();
            else if (now.isBold()) weight = 700;
        }
        t.setTypeface(weight < 350 ? light : weight >= 550 ? semibold : regular);
        if (weight < 350) t.setLetterSpacing(Math.min(t.getLetterSpacing(), -0.01f));
    }

    /** Every TextView under v. */
    static void applyTree(View v) {
        if (regular == null) return;
        if (v instanceof TextView) {
            apply((TextView) v);
        } else if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) applyTree(g.getChildAt(i));
        }
    }
}
