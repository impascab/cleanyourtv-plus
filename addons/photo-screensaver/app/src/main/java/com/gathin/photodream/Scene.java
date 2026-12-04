package com.gathin.photodream;

import android.animation.AnimatorSet;
import android.animation.ObjectAnimator;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.os.Handler;
import android.os.Looper;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.TextView;

import java.io.File;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * What the screensaver and the card's slideshow show: the pictures (full screen, or as prints), and on top what
 * the options switch on: the clock with the date (ScreenClock, moved by ClockMotion), the weather, the sky behind it
 * all. With Show: Clock only there are no pictures, only the clock on black. Both hosts call start and stop.
 */
final class Scene {

    private static final long MINUTE_MS = 60_000L;
    /** Show "briefly with each": the clock shows this long as each picture comes in, then fades away. */
    private static final long LINE_SHOWN_MS = 10_000L, LINE_IN_MS = 800L, LINE_OUT_MS = 1_500L;

    final FrameLayout root;
    private final Context context;
    private final Options options;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final SkyView sky;
    /** The clock (and the weather under it); null when both are off. */
    private final ScreenClock clock;
    private final ClockMotion motion;
    private final View bottomFade;
    /** Whether the bottom fade may show: full screen, with the clock or weather staying at the bottom. */
    private final boolean fadeAllowed;
    private final Slides slides;
    private final Prints prints;
    private ExecutorService network;
    private boolean running;
    /** The clock's running fade; the next one cancels it so two never fight over its alpha. */
    private AnimatorSet lineFade;

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (sky != null) sky.update();
            handler.postDelayed(this, MINUTE_MS);
        }
    };
    private final Runnable refreshWeather = this::refreshWeather;
    private final Runnable hideClock = () -> fadeClock(0f, LINE_OUT_MS);

    Scene(Context context) {
        this.context = context;
        options = Options.load(context);
        SharedPreferences p = Options.preferences(context);
        String show = ClockOptions.SHOW.get(p);
        boolean clockOn = !ClockOptions.OFF.equals(show);
        boolean only = ClockOptions.ONLY.equals(show);
        boolean printMode = options.prints && !only;
        // The clock alone (weather on, clock off) keeps the weather where it always was: bottom right, still.
        String move = clockOn ? ClockOptions.MOVE.get(p) : ClockOptions.STILL;
        String place = clockOn ? ClockOptions.PLACE.get(p) : "bottom_right";
        boolean atBottom = ClockOptions.stays(move) && place.startsWith("bottom");
        root = new FrameLayout(context);
        root.setBackgroundColor(Color.BLACK);
        root.setClipChildren(false);
        if (options.sky && printMode) {
            sky = new SkyView(context);
            root.addView(sky, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        } else {
            sky = null;
        }
        FrameLayout stage = new FrameLayout(context);
        root.addView(stage, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        FrameLayout overlay = (FrameLayout) LayoutInflater.from(context).inflate(R.layout.overlay, root, false);
        root.addView(overlay);
        TextView caption = overlay.findViewById(R.id.caption);
        View empty = overlay.findViewById(R.id.empty);
        File dir = context.getExternalFilesDir(null);
        String emptyPath = options.selection.isEmpty() ? Media.SHARED_PICTURES : options.selection.get(0).path;
        ((TextView) overlay.findViewById(R.id.emptyPath)).setText(emptyPath);

        boolean block = clockOn || options.weather;
        // In full-screen mode the pictures cover everything: a dark fade keeps a clock at the bottom readable.
        bottomFade = overlay.findViewById(R.id.bottomFade);
        // The weather alone counts only once its reading is there (showWeather): a saved Weather with no reading
        // (location off, offline) must not leave an empty dark band.
        fadeAllowed = !printMode && !only && atBottom;
        bottomFade.setVisibility(clockOn && fadeAllowed ? View.VISIBLE : View.GONE);
        if (clockOn && ClockOptions.stays(move) && "top_left".equals(place)) {
            // The clock takes the caption's corner: the picture's date goes to the top right.
            FrameLayout.LayoutParams cl = (FrameLayout.LayoutParams) caption.getLayoutParams();
            cl.gravity = android.view.Gravity.TOP | android.view.Gravity.END;
            cl.setMarginEnd(cl.getMarginStart());
            cl.setMarginStart(0);
            cl.leftMargin = 0;
            caption.setLayoutParams(cl);
        }
        clock = block ? new ScreenClock(context, clockOn ? HomeClock.forClock(context, p) : p, clockOn, ScreenClock.align(move, place)) : null;

        if (only) {
            // No pictures at all: nothing is scanned or decoded, the clock is all there is.
            caption.setVisibility(View.GONE);
            slides = null;
            prints = null;
        } else if (printMode) {
            caption.setVisibility(View.GONE);
            // Prints stay above a clock that sits at the bottom; a moving clock passes over them.
            prints = new Prints(context, stage, clock != null && atBottom ? clock.holder : null, empty,
                    options.dates);
            slides = null;
        } else {
            slides = new Slides(context, framedStage(context, stage), options.dates ? caption : null, empty);
            prints = null;
            insideOpening(bottomFade, caption);
            if (!options.dates) caption.setVisibility(View.GONE);
        }
        if (clock != null) {
            overlay.addView(clock.holder, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT, android.view.Gravity.TOP | android.view.Gravity.START));
            motion = new ClockMotion(clock.holder, clock.content, overlay, printMode || only ? new int[4] : opening,
                    move, place, ClockOptions.SPEED.index(p),
                    Integer.parseInt(ClockOptions.HOP_EVERY.get(p)));
            if (ClockOptions.BRIEFLY.equals(show) && slides != null) {
                // The clock comes with each picture and leaves again, so nothing stays on screen.
                clock.holder.setAlpha(0f);
                bottomFade.setAlpha(0f);
                slides.onShown(this::showClock);
            }
        } else {
            motion = null;
        }

        // A short label in the top-right corner for the remote's keys in the slideshow (Paused, Fill, Zoom 125%...).
        hint = new TextView(context);
        float d = context.getResources().getDisplayMetrics().density;
        hint.setTextColor(Color.WHITE);
        hint.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 20);
        hint.setPadding(Math.round(18 * d), Math.round(10 * d), Math.round(18 * d), Math.round(10 * d));
        android.graphics.drawable.GradientDrawable pill = new android.graphics.drawable.GradientDrawable();
        pill.setColor(0x99000000);
        pill.setCornerRadius(24 * d);
        hint.setBackground(pill);
        hint.setAlpha(0f);
        FrameLayout.LayoutParams hintLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                android.view.Gravity.TOP | android.view.Gravity.END);
        hintLp.setMargins(0, Math.round(32 * d), Math.round(48 * d), 0);

        // Night dimming: a black layer over everything, including the clock, on the night schedule.
        View nightLayer = new View(context);
        root.addView(nightLayer, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        night = new Look.NightDimmer(context, nightLayer);
        root.addView(hint, hintLp);
    }

    private TextView hint;
    /** The frame + mat border on each side {left, top, right, bottom}, 0 without a frame or mat. */
    private int[] opening = new int[4];

    /**
     * With a frame or mat, the clock's dark fade and the date caption sit inside the picture's opening, above the
     * moulding, instead of at the screen's edge on top of the frame (ClockMotion keeps the clock inside it too).
     */
    private void insideOpening(View fade, View caption) {
        int l = opening[0], t = opening[1], r = opening[2], b = opening[3];
        if (l == 0 && t == 0 && r == 0 && b == 0) return;
        FrameLayout.LayoutParams fl = (FrameLayout.LayoutParams) fade.getLayoutParams();
        fl.setMargins(l, fl.topMargin, r, b);
        fade.setLayoutParams(fl);
        FrameLayout.LayoutParams cl = (FrameLayout.LayoutParams) caption.getLayoutParams();
        cl.setMargins(cl.leftMargin + l, cl.topMargin + t, cl.rightMargin, cl.bottomMargin);
        if (cl.getMarginStart() > 0) cl.setMarginStart(cl.getMarginStart() + l);
        if (cl.getMarginEnd() > 0) cl.setMarginEnd(cl.getMarginEnd() + r);
        caption.setLayoutParams(cl);
    }
    private Look.NightDimmer night;
    /** Rescans the chosen pictures when a USB drive comes or goes, while the scene runs. */
    private final android.content.BroadcastReceiver drives = new android.content.BroadcastReceiver() {
        @Override public void onReceive(Context c, android.content.Intent intent) {
            if (slides != null) slides.rescan();
        }
    };

    /**
     * Where the full-screen pictures go: the whole stage, or with a gallery frame and/or mat, an opening inside them.
     * Layers, back to front: mat colour, the pictures (clipped to the opening), the vignette, the frame.
     */
    private FrameLayout framedStage(Context context, FrameLayout stage) {
        android.content.SharedPreferences p = Options.preferences(context);
        int screenW = context.getResources().getDisplayMetrics().widthPixels;
        Frames.Style style = Frames.find(context, Choices.frame(context).get(p));
        String mat = Choices.MAT.get(p);
        int[] border = style == null ? new int[4]
                : Frames.borders(style, screenW * Frames.thickness(Choices.FRAME_WIDTH.get(p)));
        int matWidth = "none".equals(mat) ? 0 : Math.round(screenW * 0.03f);
        opening = new int[]{border[0] + matWidth, border[1] + matWidth, border[2] + matWidth, border[3] + matWidth};

        FrameLayout matPane = new FrameLayout(context);
        matPane.setBackgroundColor("ivory".equals(mat) ? 0xFFEDE6D8 : "charcoal".equals(mat) ? 0xFF2A2A2C : Color.BLACK);
        FrameLayout.LayoutParams matLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        matLp.setMargins(border[0], border[1], border[2], border[3]);
        stage.addView(matPane, matLp);

        FrameLayout pictures = new FrameLayout(context);
        pictures.setClipChildren(true);
        pictures.setClipToPadding(true);
        FrameLayout.LayoutParams picLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        picLp.setMargins(matWidth, matWidth, matWidth, matWidth);
        matPane.addView(pictures, picLp);
        matPane.setClipChildren(true);

        float vignette = Look.vignetteStrength(Choices.VIGNETTE.get(p));
        if (vignette > 0f) {
            matPane.addView(new Look.VignetteView(context, vignette), picLp);
        }
        if (style != null) {
            stage.addView(new Frames.FrameView(context, style, Choices.FRAME_WIDTH.get(p)),
                    new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        }
        return pictures;
    }
    private static final long HINT_MS = 1_500L;
    private final Runnable hideHint = () -> hint.animate().alpha(0f).setDuration(400).start();

    private void showHint(String text) {
        handler.removeCallbacks(hideHint);
        hint.setText(text);
        hint.animate().cancel();
        hint.animate().alpha(1f).setDuration(150).start();
        hint.bringToFront();
        handler.postDelayed(hideHint, HINT_MS);
    }

    /** OK in the slideshow: hold this picture, or go on. Nothing in the three-prints mode. */
    void togglePause() {
        if (slides == null) return;
        if (slides.paused()) {
            slides.resume();
            showHint(context.getString(R.string.playing));
        } else {
            slides.pause();
            showHint(context.getString(R.string.paused));
        }
    }

    /** Left (-1) or Right (+1) in the slideshow. */
    void step(int direction) {
        if (slides != null) slides.step(direction);
    }

    /** Up (+1) or Down (-1) in the slideshow: the next or previous picture size, saved for next time. */
    void cycleScale(int direction) {
        if (slides == null) return;
        String mode = Options.cycleScale(context, direction);
        slides.setScale(mode);
        showHint(context.getString(Options.label(mode)));
    }

    void start() {
        if (running) return;
        running = true;
        if (slides != null) {
            slides.onLoading(() -> showHint(context.getString(R.string.loading)), () -> {
                if (context.getString(R.string.loading).contentEquals(hint.getText())) hideHint.run();
            });
            slides.start();
        }
        if (prints != null) prints.start();
        if (night != null) night.start();
        android.content.IntentFilter filter = new android.content.IntentFilter();
        filter.addAction(android.content.Intent.ACTION_MEDIA_MOUNTED);
        filter.addAction(android.content.Intent.ACTION_MEDIA_UNMOUNTED);
        filter.addAction(android.content.Intent.ACTION_MEDIA_EJECT);
        filter.addDataScheme("file");
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            context.registerReceiver(drives, filter, Context.RECEIVER_NOT_EXPORTED);   // system broadcasts only
        } else {
            context.registerReceiver(drives, filter);
        }
        handler.post(tick);
        if (motion != null) motion.start();
        if (options.weather) {
            network = Executors.newSingleThreadExecutor();
            handler.post(refreshWeather);
        }
    }

    void stop() {
        running = false;
        handler.removeCallbacksAndMessages(null);
        if (lineFade != null) lineFade.cancel();
        if (motion != null) motion.stop();
        if (network != null) network.shutdownNow();
        network = null;
        if (slides != null) slides.stop();
        if (prints != null) prints.stop();
        if (night != null) night.stop();
        try {
            context.unregisterReceiver(drives);
        } catch (IllegalArgumentException ignored) {
            // Not registered (stopped before it started).
        }
    }

    private void showClock() {
        handler.removeCallbacks(hideClock);
        fadeClock(1f, LINE_IN_MS);
        handler.postDelayed(hideClock, LINE_SHOWN_MS);
    }

    /**
     * ObjectAnimators on the holder's alpha: ClockMotion moves the holder and fades only its content (Hop), so the
     * two never cancel each other. A picture can come in while the clock is still fading out (5 s pictures, a short
     * clip): the old fade is cancelled first, or it would outlast the new one and leave the clock hidden.
     */
    private void fadeClock(float alpha, long ms) {
        if (lineFade != null) lineFade.cancel();
        lineFade = new AnimatorSet();
        lineFade.playTogether(ObjectAnimator.ofFloat(clock.holder, View.ALPHA, alpha),
                ObjectAnimator.ofFloat(bottomFade, View.ALPHA, alpha));
        lineFade.setDuration(ms).start();
    }

    /** The cached reading if it is fresh, else a new one; again every 30 minutes while the scene runs. */
    private void refreshWeather() {
        if (!running) return;
        handler.postDelayed(refreshWeather, Weather.REFRESH_MS);
        SharedPreferences cache = context.getSharedPreferences("weather", Context.MODE_PRIVATE);
        String cached = cache.getString("text", "");
        long age = System.currentTimeMillis() - cache.getLong("at", 0);
        if (!cached.isEmpty() && age >= 0 && age < Weather.REFRESH_MS) {
            showWeather(cached);
            return;
        }
        Weather.locate(context, location -> {
            ExecutorService n = network;
            if (location == null || n == null || !running) return;
            double lat = location.getLatitude(), lon = location.getLongitude();
            try {
                n.execute(() -> {
                    String text;
                    try {
                        text = Weather.now(lat, lon);
                    } catch (Exception e) {
                        return;   // offline: keep what shows, try again in half an hour
                    }
                    cache.edit().putString("text", text).putLong("at", System.currentTimeMillis()).apply();
                    handler.post(() -> { if (running) showWeather(text); });
                });
            } catch (java.util.concurrent.RejectedExecutionException ignored) {
                // Stopped meanwhile.
            }
        });
    }

    private void showWeather(String text) {
        if (clock == null) return;
        clock.weather.setText(text);
        clock.weather.setVisibility(View.VISIBLE);
        if (fadeAllowed && text != null && !text.isEmpty()) bottomFade.setVisibility(View.VISIBLE);
    }
}
