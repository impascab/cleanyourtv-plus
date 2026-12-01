package com.gathin.tvhome;

import android.content.Context;
import android.util.AttributeSet;
import android.widget.LinearLayout;

/**
 * A LinearLayout that fades without an offscreen layer. With overlapping rendering on (the default), Android draws
 * a half-transparent group into a layer clipped to its own bounds, which cut the clock's halo, the top bar
 * backdrops' shadows and the buttons' glows (all drawn past these bounds) while header_autohide faded them.
 * Without it the alpha is applied to each child as it draws, so they fade whole.
 */
public class NoLayerLinearLayout extends LinearLayout {

    public NoLayerLinearLayout(Context context) { super(context); }

    public NoLayerLinearLayout(Context context, AttributeSet attrs) { super(context, attrs); }

    public NoLayerLinearLayout(Context context, AttributeSet attrs, int defStyleAttr) { super(context, attrs, defStyleAttr); }

    @Override
    public boolean hasOverlappingRendering() {
        return false;
    }
}
