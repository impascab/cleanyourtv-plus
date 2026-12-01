package com.gathin.tvhome;

import android.graphics.Path;

/**
 * A rounded rectangle with continuous ("squircle") corners, the shape iOS and tvOS use: the curve starts further
 * from the corner and eases into the straight edge, so there is no visible point where the arc meets the side.
 * The corner uses the widely used iOS approximation with cubic curves (a radius r reaches 1.528 r along each edge).
 */
final class Squircle {

    private Squircle() {}

    /** How far along each edge a corner of radius r reaches. */
    static final float REACH = 1.52866483f;

    /** Replaces path with a w x h squircle whose corners have radius r (shrunk when the sides are too short). */
    static void build(Path path, float w, float h, float r) {
        path.reset();
        float limit = Math.min(w, h) / 2f / REACH;
        r = Math.max(0f, Math.min(r, limit));
        path.moveTo(REACH * r, 0);
        // top edge -> top-right corner
        path.lineTo(w - REACH * r, 0);
        path.cubicTo(w - 1.08849323f * r, 0, w - 0.86840689f * r, 0, w - 0.66993427f * r, 0.06549600f * r);
        path.lineTo(w - 0.63149399f * r, 0.07491100f * r);
        path.cubicTo(w - 0.37282392f * r, 0.16905899f * r, w - 0.16906013f * r, 0.37282401f * r,
                w - 0.07491176f * r, 0.63149399f * r);
        path.cubicTo(w, 0.86840701f * r, w, 1.08849299f * r, w, REACH * r);
        // right edge -> bottom-right corner
        path.lineTo(w, h - REACH * r);
        path.cubicTo(w, h - 1.08849323f * r, w, h - 0.86840689f * r, w - 0.06549600f * r, h - 0.66993427f * r);
        path.lineTo(w - 0.07491100f * r, h - 0.63149399f * r);
        path.cubicTo(w - 0.16905899f * r, h - 0.37282392f * r, w - 0.37282401f * r, h - 0.16906013f * r,
                w - 0.63149399f * r, h - 0.07491176f * r);
        path.cubicTo(w - 0.86840701f * r, h, w - 1.08849299f * r, h, w - REACH * r, h);
        // bottom edge -> bottom-left corner
        path.lineTo(REACH * r, h);
        path.cubicTo(1.08849323f * r, h, 0.86840689f * r, h, 0.66993427f * r, h - 0.06549600f * r);
        path.lineTo(0.63149399f * r, h - 0.07491100f * r);
        path.cubicTo(0.37282392f * r, h - 0.16905899f * r, 0.16906013f * r, h - 0.37282401f * r,
                0.07491176f * r, h - 0.63149399f * r);
        path.cubicTo(0, h - 0.86840701f * r, 0, h - 1.08849299f * r, 0, h - REACH * r);
        // left edge -> top-left corner
        path.lineTo(0, REACH * r);
        path.cubicTo(0, 1.08849323f * r, 0, 0.86840689f * r, 0.06549600f * r, 0.66993427f * r);
        path.lineTo(0.07491100f * r, 0.63149399f * r);
        path.cubicTo(0.16905899f * r, 0.37282392f * r, 0.37282401f * r, 0.16906013f * r,
                0.63149399f * r, 0.07491176f * r);
        path.cubicTo(0.86840701f * r, 0, 1.08849299f * r, 0, REACH * r, 0);
        path.close();
    }
}
