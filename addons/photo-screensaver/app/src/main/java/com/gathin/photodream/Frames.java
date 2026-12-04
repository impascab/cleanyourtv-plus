package com.gathin.photodream;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.view.View;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Gallery frames: real frame photographs (public domain / CC0, see assets/frames/CREDITS.txt) with the painting cut
 * out, drawn around the screen as a 9-slice. The corners keep their detail and the four mouldings are stretched
 * along their length, so one frame fits any screen shape without distorting its ornament.
 */
final class Frames {

    static final class Style {
        final String id, name, file;
        /** The moulding thickness on each side of the frame image, in its own pixels. */
        final int left, top, right, bottom;
        Style(String id, String name, String file, int left, int top, int right, int bottom) {
            this.id = id; this.name = name; this.file = file;
            this.left = left; this.top = top; this.right = right; this.bottom = bottom;
        }
    }

    private static List<Style> cached;

    private Frames() {}

    /** The frames in assets/frames/frames.json; none when the file is missing or unreadable. */
    static synchronized List<Style> styles(Context context) {
        if (cached != null) return cached;
        List<Style> result = new ArrayList<>();
        try (InputStream in = context.getAssets().open("frames/frames.json")) {
            JSONArray array = new JSONArray(new String(readAll(in), StandardCharsets.UTF_8));
            for (int i = 0; i < array.length(); i++) {
                JSONObject o = array.getJSONObject(i);
                JSONObject in2 = o.getJSONObject("insets");
                result.add(new Style(o.getString("id"), o.getString("name"), o.getString("file"),
                        in2.getInt("left"), in2.getInt("top"), in2.getInt("right"), in2.getInt("bottom")));
            }
        } catch (Exception ignored) {
            // No frames shipped: the setting only offers None.
        }
        cached = result;
        return result;
    }

    static Style find(Context context, String id) {
        for (Style s : styles(context)) if (s.id.equals(id)) return s;
        return null;
    }

    /** How thick the frame is on screen, as a share of the screen width, for Thin / Medium / Wide. */
    static float thickness(String width) {
        if ("thin".equals(width)) return 0.035f;
        if ("wide".equals(width)) return 0.07f;
        return 0.05f;
    }

    /**
     * The four on-screen border widths {left, top, right, bottom} for a style drawn at the given thickness (pixels):
     * the average moulding is scaled to it and each side keeps its proportion to the others.
     */
    static int[] borders(Style s, float thicknessPx) {
        float average = (s.left + s.top + s.right + s.bottom) / 4f;
        float k = average <= 0 ? 0 : thicknessPx / average;
        return new int[]{Math.round(s.left * k), Math.round(s.top * k), Math.round(s.right * k), Math.round(s.bottom * k)};
    }

    private static byte[] readAll(InputStream in) throws java.io.IOException {
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        for (int n; (n = in.read(buf)) > 0; ) out.write(buf, 0, n);
        return out.toByteArray();
    }

    /** Draws one frame style as a 9-slice over its whole size; transparent in the middle. */
    static final class FrameView extends View {
        private final Bitmap bitmap;
        private final Style style;
        private final float thicknessShare;
        private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);

        FrameView(Context context, Style style, String width) {
            super(context);
            this.style = style;
            this.thicknessShare = thickness(width);
            Bitmap b = null;
            try (InputStream in = context.getAssets().open("frames/" + style.file)) {
                b = BitmapFactory.decodeStream(in);
            } catch (Exception ignored) {
                // Unreadable asset: draws nothing.
            }
            bitmap = b;
        }

        /** The on-screen borders for this view's width. */
        int[] borders(int viewWidth) {
            return Frames.borders(style, viewWidth * thicknessShare);
        }

        @Override protected void onDraw(Canvas canvas) {
            if (bitmap == null) return;
            int w = getWidth(), h = getHeight();
            int[] b = borders(w);
            int bw = bitmap.getWidth(), bh = bitmap.getHeight();
            int sl = style.left, st = style.top, sr = style.right, sb = style.bottom;
            int[] sx = {0, sl, bw - sr, bw};
            int[] sy = {0, st, bh - sb, bh};
            int[] dx = {0, b[0], w - b[2], w};
            int[] dy = {0, b[1], h - b[3], h};
            for (int row = 0; row < 3; row++) {
                for (int col = 0; col < 3; col++) {
                    if (row == 1 && col == 1) continue;   // the opening: the picture shows through
                    Rect src = new Rect(sx[col], sy[row], sx[col + 1], sy[row + 1]);
                    RectF dst = new RectF(dx[col], dy[row], dx[col + 1], dy[row + 1]);
                    if (src.width() > 0 && src.height() > 0 && dst.width() > 0 && dst.height() > 0) {
                        canvas.drawBitmap(bitmap, src, dst, paint);
                    }
                }
            }
        }
    }
}
