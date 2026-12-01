package com.gathin.tvhome;

import android.graphics.Bitmap;

/** frosted_dock: makes the small blurred copy of a wallpaper that the dock band draws inside itself. */
final class FrostBlur {

    private FrostBlur() {}

    /** A blurred copy for the frost: scaled down by div, then three box-blur passes each way. */
    static Bitmap blurred(Bitmap src, int div, int radius) {
        int bw = Math.max(1, src.getWidth() / div), bh = Math.max(1, src.getHeight() / div);
        Bitmap small = Bitmap.createScaledBitmap(src, bw, bh, true);
        int[] px = new int[bw * bh];
        small.getPixels(px, 0, bw, 0, 0, bw, bh);
        for (int pass = 0; pass < 3; pass++) {
            px = box(px, bw, bh, radius, true);
            px = box(px, bw, bh, radius, false);
        }
        Bitmap out = Bitmap.createBitmap(px, bw, bh, Bitmap.Config.ARGB_8888);
        if (small != src) small.recycle();
        return out;
    }

    private static int[] box(int[] in, int w, int h, int r, boolean horizontal) {
        int[] out = new int[in.length];
        int lines = horizontal ? h : w, len = horizontal ? w : h, span = 2 * r + 1;
        for (int l = 0; l < lines; l++) {
            int sr = 0, sg = 0, sb = 0;
            for (int k = -r; k <= r; k++) {
                int c = in[idx(l, Math.max(0, Math.min(len - 1, k)), w, horizontal)];
                sr += (c >> 16) & 0xFF;
                sg += (c >> 8) & 0xFF;
                sb += c & 0xFF;
            }
            for (int i = 0; i < len; i++) {
                out[idx(l, i, w, horizontal)] = 0xFF000000 | ((sr / span) << 16) | ((sg / span) << 8) | (sb / span);
                int outC = in[idx(l, Math.max(0, i - r), w, horizontal)];
                int inC = in[idx(l, Math.min(len - 1, i + r + 1), w, horizontal)];
                sr += ((inC >> 16) & 0xFF) - ((outC >> 16) & 0xFF);
                sg += ((inC >> 8) & 0xFF) - ((outC >> 8) & 0xFF);
                sb += (inC & 0xFF) - (outC & 0xFF);
            }
        }
        return out;
    }

    private static int idx(int line, int i, int w, boolean horizontal) {
        return horizontal ? line * w + i : i * w + line;
    }
}
