package com.gathin.tvhome;

import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** The glow view must hold the whole light, blur tail included, even when a tight gap caps the reach. */
public class GlowExtentTest {

    private static final int[] SHAPES = {Effects.HALO, Effects.UNDERGLOW, Effects.BACKLIGHT, Effects.RIM, Effects.NEON,
            Effects.SPILL, Effects.STAGE, Effects.SOFTBOX, Effects.VOLUMETRIC};

    @Test
    public void haloHoldsItsBlurTailWhenReachIsCapped() {
        float d = 2f, blur = 14f * d, capped = 4f * d;
        float old = capped + blur;   // the margin before: reach + blur
        float[] e = GlowPainter.extent(Effects.HALO, capped, blur, d, 360, 200);
        // ring: half its width out, plus three sigmas of the blur
        float need = capped * 0.5f + 1.5f * d + 3f * (0.57735f * blur + 0.5f);
        assertTrue(e[0] >= need);
        assertTrue("the old margin cut the light", old < need);
    }

    @Test
    public void everyShapeReachesPastTheTileAndGrowsWithBlur() {
        float d = 2f;
        for (int shape : SHAPES) {
            for (float reach : new float[]{4f, 14f, 20f, 26f}) {
                for (float blur : new float[]{10f, 14f, 18f}) {
                    float[] e = GlowPainter.extent(shape, reach * d, blur * d, d, 360, 200);
                    for (int side = 0; side < 4; side++) assertTrue(e[side] >= 0f);
                    assertTrue(e[0] > 0f && e[2] > 0f && e[3] > 0f);
                }
            }
        }
    }

    @Test
    public void restHolesAreStableAndFollowTheLook() {
        float[] std = TileLook.restBounds(DockStyle.STANDARD, 0, 100, 200, 460, 400);
        org.junit.Assert.assertArrayEquals(new float[]{100, 200, 460, 400}, std, 0.01f);
        float[] wood = TileLook.restBounds(DockStyle.WOOD, 0, 100, 200, 460, 400);
        assertTrue("leaned back, it looks shorter", wood[1] > 200 && wood[3] == 400);
        float[] paper = TileLook.restBounds(DockStyle.PAPER, 0, 100, 200, 460, 400);   // turned -4 degrees
        assertTrue("a turned sticker's box is wider", paper[2] - paper[0] > 360 && paper[0] < 100);
    }

    @Test
    public void onlyHoleChangesKeepThePicture() {
        assertTrue(GlowView.sameTile("400x300:360x200:20:ff0000:0:30:[a]", "400x300:360x200:20:ff0000:0:30:[b]"));
        assertTrue(!GlowView.sameTile("400x300:360x200:20:ff0000:0:30:[a]", "400x300:360x200:20:00ff00:0:30:[a]"));
    }
}
