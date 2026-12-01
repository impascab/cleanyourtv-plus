package com.gathin.tvhome;

import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

/** Draws the tvOS style lighter band behind the first (dock) row and adds a gap below it. */
public class DockDecoration extends RecyclerView.ItemDecoration {

    private final int dockSize;
    private final float density;
    private final Paint band = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint edge = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    /**
     * frosted_dock: the blurred wallpaper drawn inside the band, as part of the band itself (no view of its own, so
     * it costs nothing beyond the grid's own frames). The wallpaper view gives its zoom and pan; gridX/gridY is where
     * the grid sits on it.
     */
    private android.graphics.Paint frost;
    private int frostTint;
    private View wallpaper;
    private final android.graphics.Matrix frostMatrix = new android.graphics.Matrix();
    float gridX, gridY;

    void setFrost(android.graphics.Bitmap blur, View wallpaperView, int tintArgb) {
        wallpaper = wallpaperView;
        frostTint = tintArgb;
        if (blur == null) {
            frost = null;
            return;
        }
        frost = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG | android.graphics.Paint.FILTER_BITMAP_FLAG);
        frost.setShader(new android.graphics.BitmapShader(blur, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP));
        frostW = blur.getWidth();
        frostH = blur.getHeight();
    }
    private int frostW = 1, frostH = 1;
    private final android.graphics.Paint tintPaint = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);

    /** Extra band below the tiles for their names (always_show_names), in px. */
    private final float namesRoom;
    /** Light glass like the top bar's pills (config.xml dock_glass): a white tint that fades downwards. */
    private final boolean lightGlass;
    /** Padding all round the tiles equal to the gap between them (config.xml dock_even_padding). */
    private final boolean evenPadding;
    /** The band's top and bottom the glass gradient was made for; it is remade when they move. */
    private float shaderTop = Float.NaN, shaderBottom = Float.NaN;
    /** Draw the band and its edge (config.xml dock_band); false leaves the tiles floating on the wallpaper. */
    private final boolean bandVisible;
    /** single_row: the tiles after the dock share its row, so they take the same offsets to stay level with it. */
    private final boolean singleRow;
    /** dock_band_all: in a single row, the band runs behind every app instead of the dock apps only. */
    private final boolean bandAll;

    /**
     * @param translucent the cinematic shelf's band: the artwork and the glow show through it.
     * @param names       the dock tiles show their names, so the band reaches down over them.
     * @param opacity     the plain band's opacity in percent (dock_opacity), so a wallpaper can show through it.
     * @param lightGlass  a light frosted band like the pills, for a sky or wallpaper behind it.
     * @param evenPadding the band's padding is the gap between the tiles on all four sides (dock_even_padding).
     * @param bandVisible false skips the band and its edge, so the tiles float on the wallpaper (dock_band).
     * @param singleRow   every app sits in the dock's row (single_row); the band covers the dock apps only, unless bandAll.
     * @param bandAll     with singleRow, the band runs behind every app in the row (dock_band_all).
     */
    DockDecoration(int dockSize, float density, boolean translucent, boolean names, int opacity, boolean lightGlass,
                   boolean evenPadding, boolean bandVisible, boolean singleRow, boolean bandAll) {
        this.dockSize = dockSize;
        this.singleRow = singleRow;
        this.bandAll = singleRow && bandAll;
        this.density = density;
        this.namesRoom = names ? 22 * density : 0;
        this.lightGlass = lightGlass;
        this.evenPadding = evenPadding;
        this.bandVisible = bandVisible;
        band.setColor(translucent ? 0x8C121014 : (Math.round(opacity * 2.55f) << 24) | 0x141416);
        edge.setStyle(Paint.Style.STROKE);
        edge.setStrokeWidth(density);
        edge.setColor(lightGlass ? 0x38FFFFFF : translucent ? 0x26FFFFFF : 0x1FFFFFFF);
    }

    /** dock_style (DockStyle): STANDARD keeps the band above; the others draw their own dock with StyleArt. */
    private int style = DockStyle.STANDARD;
    private StyleArt art;
    /** The hover platform's motion runs while this is on (Animations on, Reduced motion off). */
    private boolean motion;
    /** The dock row was on screen at the last draw: the hover platform's tick only redraws while it is. */
    boolean dockOnScreen;
    private final RectF styleRect = new RectF();
    private float[] edges = new float[16];
    private int edgeCount;
    private CharSequence focusedName;
    private float focusedX = Float.NaN;
    private android.graphics.Typeface nameFace;

    void setStyle(int style, StyleArt art, boolean motion, android.graphics.Typeface nameFace) {
        this.style = style;
        this.art = art;
        this.motion = motion;
        this.nameFace = nameFace;
    }

    /** Concentric corners: the band's radius is the tiles' radius plus the band's padding around them. */
    static float radiusPx(float tileRadiusPx, float paddingPx) {
        return tileRadiusPx + paddingPx;
    }

    /**
     * The band's padding on every side for dock_even_padding: the gap between two dock tiles (a cell minus its tile, as
     * AppAdapter.tileWidthPx lays them out), capped by the room the grid leaves at its edges.
     */
    static float evenPaddingPx(int innerWidthPx, int columns, int tileWidthPx, float roomPx) {
        float gap = columns > 0 ? innerWidthPx / (float) columns - tileWidthPx : 0f;
        return Math.max(0f, Math.min(gap, roomPx));
    }

    @Override
    public void getItemOffsets(@NonNull Rect outRect, @NonNull View view, @NonNull RecyclerView parent,
                               @NonNull RecyclerView.State state) {
        int pos = parent.getChildAdapterPosition(view);
        if (pos >= 0 && (singleRow || pos < dockSize)) {
            outRect.top = (int) (6 * density);
            outRect.bottom = (int) (12 * density);
        }
    }

    @Override
    public void onDraw(@NonNull Canvas c, @NonNull RecyclerView parent, @NonNull RecyclerView.State state) {
        if (!bandVisible) return;
        if (style != DockStyle.STANDARD && art != null) {
            drawStyle(c, parent, false);
            return;
        }
        boolean any = false;
        int cardWidth = 0;
        for (int i = 0; i < parent.getChildCount(); i++) {
            View child = parent.getChildAt(i);
            int pos = parent.getChildAdapterPosition(child);
            if (pos < 0 || (!bandAll && pos >= dockSize)) continue;
            RecyclerView.ViewHolder vh = parent.getChildViewHolder(child);
            View card = vh instanceof AppAdapter.Holder ? ((AppAdapter.Holder) vh).card : child.findViewById(R.id.card);
            if (card == null) continue;
            float l = child.getLeft() + card.getLeft();
            float t = child.getTop() + card.getTop() + child.getTranslationY();
            float r = l + card.getWidth();
            float b = t + card.getHeight();
            cardWidth = card.getWidth();
            if (!any) {
                rect.set(l, t, r, b);
                any = true;
            } else {
                rect.union(l, t, r, b);
            }
        }
        if (!any) return;
        float pad = 14 * density;
        // The band can only draw inside the grid, and the first and last dock tiles sit 12dp in from its
        // edges: a full 14dp at the sides sliced the rounded ends flat (#454). Keep the sides, with the
        // 1dp edge line, inside the grid; the top and bottom have room.
        // 22dp at the sides (the grid's 10dp padding makes room): a focused first or last tile grows about 7dp
        // outwards and still keeps about the band's top margin from its rounded end.
        float sidePad = 22 * density;
        float side = Math.max(0f, Math.min(sidePad, Math.min(rect.left, parent.getWidth() - rect.right) - density));
        float radius = AppAdapter.cornerRadius(cardWidth, density);
        if (evenPadding) {
            // The same padding on all four sides, so the band's corners are concentric with the tiles' everywhere.
            int inner = parent.getWidth() - parent.getPaddingLeft() - parent.getPaddingRight();
            // A single row's tiles can run off the screen, so only its top limits the padding; its ends are clamped below.
            // The room above is measured as if the grid were not scrolled: scrolling the dock row up shrank rect.top to 0
            // and collapsed the padding, so the band hugged its tiles and they touched its bottom edge.
            float top = rect.top + parent.computeVerticalScrollOffset();
            float room = (singleRow ? top : Math.min(top, Math.min(rect.left, parent.getWidth() - rect.right))) - density;
            float even = evenPaddingPx(inner, dockSize, cardWidth, room);
            rect.inset(-even, -even);
            radius = radiusPx(radius, even);
        } else {
            // dock_even_padding off: the band as before, with its fixed 26 dp corners.
            rect.inset(singleRow ? -sidePad : -side, -pad);
            radius = 26 * density;
        }
        if (singleRow) {
            // Tiles past the screen's edge: the band stops at the grid's edge with its rounded end instead of being
            // sliced square there.
            rect.left = Math.max(rect.left, density);
            rect.right = Math.min(rect.right, parent.getWidth() - density);
        }
        rect.bottom += namesRoom;
        if (lightGlass && (rect.top != shaderTop || rect.bottom != shaderBottom)) {
            // The pills' glass (pill_bg: white, 18% fading to 8%), a little fainter over this much larger area.
            band.setShader(new LinearGradient(0, rect.top, 0, rect.bottom, 0x24FFFFFF, 0x0DFFFFFF,
                    Shader.TileMode.CLAMP));
            shaderTop = rect.top;
            shaderBottom = rect.bottom;
        }
        if (frost != null && wallpaper != null && wallpaper.getWidth() > 0) {
            float w = wallpaper.getWidth(), h = wallpaper.getHeight();
            frostMatrix.setScale(w / frostW, h / frostH);
            frostMatrix.postScale(wallpaper.getScaleX(), wallpaper.getScaleY(), w / 2f, h / 2f);
            frostMatrix.postTranslate(wallpaper.getTranslationX() - gridX, wallpaper.getTranslationY() - gridY);
            frost.getShader().setLocalMatrix(frostMatrix);
            c.drawRoundRect(rect, radius, radius, frost);
            tintPaint.setColor(frostTint);
            c.drawRoundRect(rect, radius, radius, tintPaint);
        }
        c.drawRoundRect(rect, radius, radius, band);
        c.drawRoundRect(rect, radius, radius, edge);
    }

    @Override
    public void onDrawOver(@NonNull Canvas c, @NonNull RecyclerView parent, @NonNull RecyclerView.State state) {
        if (!bandVisible || art == null || (style != DockStyle.PAPER && style != DockStyle.PILL)) return;
        drawStyle(c, parent, true);
    }

    /**
     * A dock style (DockStyle): finds the dock tiles as onDraw does (their layout rects, not their focus zoom), then
     * lets StyleArt draw the shelf, platform, strip or bar behind them, or the paper's tape and clip and the pill
     * bar's name capsule over them.
     */
    private void drawStyle(Canvas c, RecyclerView parent, boolean over) {
        boolean any = false;
        int cardWidth = 0;
        edgeCount = 0;
        focusedName = null;
        for (int i = 0; i < parent.getChildCount(); i++) {
            View child = parent.getChildAt(i);
            int pos = parent.getChildAdapterPosition(child);
            if (pos < 0 || (!bandAll && pos >= dockSize)) continue;
            RecyclerView.ViewHolder vh = parent.getChildViewHolder(child);
            View card = vh instanceof AppAdapter.Holder ? ((AppAdapter.Holder) vh).card : child.findViewById(R.id.card);
            if (card == null) continue;
            float l = child.getLeft() + card.getLeft();
            float t = child.getTop() + card.getTop() + child.getTranslationY();
            float r = l + card.getWidth();
            float b = t + card.getHeight();
            cardWidth = card.getWidth();
            if (!any) {
                styleRect.set(l, t, r, b);
                any = true;
            } else {
                styleRect.union(l, t, r, b);
            }
            if (card.getVisibility() == View.VISIBLE) {
                if (edges.length < (edgeCount + 1) * 2) edges = java.util.Arrays.copyOf(edges, edges.length * 2);
                // children are not always in screen order: keep the edges sorted by their left
                int k = edgeCount;
                while (k > 0 && edges[(k - 1) * 2] > l) {
                    edges[k * 2] = edges[(k - 1) * 2];
                    edges[k * 2 + 1] = edges[(k - 1) * 2 + 1];
                    k--;
                }
                edges[k * 2] = l;
                edges[k * 2 + 1] = r;
                edgeCount++;
                if (card.isFocused() && vh instanceof AppAdapter.Holder) {
                    focusedName = ((AppAdapter.Holder) vh).name.getText();
                    focusedX = (l + r) / 2f;
                }
            }
        }
        if (!over) dockOnScreen = any && styleRect.bottom > 0 && styleRect.top < parent.getHeight();
        if (!any) return;
        float gridW = parent.getWidth();
        float room = styleRect.top + parent.computeVerticalScrollOffset() - density;
        if (singleRow) {
            styleRect.left = Math.max(styleRect.left, 24 * density);
            styleRect.right = Math.min(styleRect.right, gridW - 24 * density);
        }
        if (!over) {
            long t = motion ? android.os.SystemClock.uptimeMillis() : 0;
            art.dock(c, style, styleRect, gridW, AppAdapter.cornerRadius(cardWidth, density), room, t, edges, edgeCount);
        } else if (style == DockStyle.PAPER) {
            art.paperOver(c, styleRect, gridW);
        } else if (focusedName != null) {
            float pad = art.pillPad(styleRect, gridW, room);
            art.nameCapsule(c, focusedName, focusedX, styleRect.bottom + pad + 25 * art.u, gridW, nameFace);
        }
    }
}
