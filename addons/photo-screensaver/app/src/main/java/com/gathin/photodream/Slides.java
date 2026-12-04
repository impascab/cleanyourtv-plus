package com.gathin.photodream;

import android.animation.Animator;
import android.animation.AnimatorSet;
import android.animation.ObjectAnimator;
import android.animation.PropertyValuesHolder;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Matrix;
import android.graphics.SurfaceTexture;
import android.media.MediaPlayer;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Surface;
import android.view.TextureView;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.LinearInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;

import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Full-screen mode: loops through the chosen pictures (in name order or shuffled), each zooming and drifting (Ken
 * Burns) or still, moving to the next after the configured time with a crossfade, a slide or a cut. Left/Right step
 * at once: the pictures either side of the one on screen are decoded ahead. The list is read again at the end of
 * each round and when a USB drive comes or goes. MP4 clips play once, muted and cropped to fill the stage.
 */
final class Slides {

    /** How far a picture zooms in over its time on screen; it drifts at most half the extra width. */
    private static final float ZOOM = 1.12f;
    /** Left/Right never take longer than this, whatever the transition length. */
    private static final long STEP_MAX_MS = 400L;

    private final Context context;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Random random = new Random();
    private final FrameLayout stage;
    /** The month and year of the picture on screen, or null when the option is off. */
    private final TextView caption;
    private final View empty;
    /** Decodes the picture asked for (a step or the timer): never waits behind a preload. */
    private ExecutorService decoder;
    /** Decodes the neighbours ahead of time, in the background; stale requests are skipped. */
    private ExecutorService preloader;
    /** Bumped whenever the picture on screen changes; a preload for an older generation is dropped. */
    private volatile int preloadGeneration;
    /** Preloads running or queued, by path, so a step for that picture waits for it instead of decoding twice. */
    private final Map<String, java.util.concurrent.Future<?>> inflight = new HashMap<>();
    /** Shown when a step takes a moment (a big picture), hidden when it arrives; set by Scene. */
    private Runnable onLoading, onLoaded;
    private final Runnable loadingHint = () -> { if (onLoading != null && this.stepping) onLoading.run(); };
    private ImageView front;
    private ImageView back;
    private final TextureView video;
    private MediaPlayer player;
    private Surface surface;
    private File pendingClip;
    private int clipGeneration;
    /** The clip's player has finished preparing: pause() and start() are only valid from then on. */
    private boolean clipPrepared;
    private final SharedPreferences preferences;
    private final long interval;
    private final boolean animationEnabled;
    private final boolean shuffle;
    private final String transition;
    private final long transitionMs;
    private String scale;
    private boolean paused;
    private boolean running;
    private Runnable onShown;

    /** The pictures in showing order, and the index of the one on screen (-1 before the first). */
    private volatile List<File> order = new ArrayList<>();
    private volatile int position = -1;
    /** Decoded ahead, by path; only touched on the main thread except inside decodeAhead's lock. */
    private final Map<String, Bitmap> ahead = new HashMap<>();
    private final Object aheadLock = new Object();

    private final Runnable advance = () -> show(1, false);

    Slides(Context context, FrameLayout stage, TextView caption, View empty) {
        this.context = context;
        this.stage = stage;
        this.caption = caption;
        this.empty = empty;
        video = new TextureView(context);
        video.setAlpha(0f);
        video.setSurfaceTextureListener(new TextureView.SurfaceTextureListener() {
            @Override public void onSurfaceTextureAvailable(SurfaceTexture texture, int w, int h) {
                surface = new Surface(texture);
                File clip = pendingClip;
                pendingClip = null;
                if (clip != null && running) playVideo(clip);
            }
            @Override public void onSurfaceTextureSizeChanged(SurfaceTexture texture, int w, int h) {}
            @Override public boolean onSurfaceTextureDestroyed(SurfaceTexture texture) {
                stopVideo();
                if (surface != null) surface.release();
                surface = null;
                return true;
            }
            @Override public void onSurfaceTextureUpdated(SurfaceTexture texture) {}
        });
        stage.addView(video, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        back = image(stage);
        front = image(stage);
        preferences = context.getSharedPreferences("photo_dream", Context.MODE_PRIVATE);
        Options options = Options.load(context);
        SharedPreferences p = Options.preferences(context);
        interval = (long) options.secondsPerPicture * 1000L;
        animationEnabled = options.animation;
        shuffle = "shuffle".equals(Choices.ORDER.get(p));
        transition = Choices.TRANSITION.get(p);
        transitionMs = Long.parseLong(Choices.TRANSITION_LENGTH.get(p));
        scale = options.scale;
        applyScale(back);
        applyScale(front);
        if (caption != null) caption.setAlpha(0f);
    }

    private ImageView image(FrameLayout stage) {
        ImageView view = new ImageView(context);
        view.setScaleType(ImageView.ScaleType.CENTER_CROP);
        view.setAlpha(0f);
        stage.addView(view, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        return view;
    }

    private int width() { return Math.max(1, stage.getWidth() > 0 ? stage.getWidth() : context.getResources().getDisplayMetrics().widthPixels); }
    private int height() { return Math.max(1, stage.getHeight() > 0 ? stage.getHeight() : context.getResources().getDisplayMetrics().heightPixels); }

    void start() {
        running = true;
        if (decoder == null) decoder = Executors.newSingleThreadExecutor();
        if (preloader == null) preloader = Executors.newSingleThreadExecutor();
        decoder.execute(() -> {
            List<File> files = Media.sources(context);
            handler.post(() -> {
                if (!running) return;
                setOrder(files, preferences.getString("path", ""));
                empty.setVisibility(order.isEmpty() ? View.VISIBLE : View.GONE);
                // The first picture waits for the stage's real size: shown before the first layout, it could be
                // drawn at the wrong size for a moment (seen as a small picture in the top-left corner, then growing).
                whenLaidOut(() -> { if (running) show(0, false); });
            });
        });
    }

    /** Runs now when the stage has its size and no layout is pending, else right after its next layout. */
    private void whenLaidOut(Runnable r) {
        if (stage.getWidth() > 0 && stage.getHeight() > 0 && !stage.isLayoutRequested()) {
            r.run();
            return;
        }
        stage.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
            @Override
            public void onLayoutChange(View v, int l, int t, int ri, int b, int ol, int ot, int or, int ob) {
                if (v.getWidth() <= 0 || v.getHeight() <= 0) return;
                v.removeOnLayoutChangeListener(this);
                v.post(r);
            }
        });
    }

    /** The new list in showing order, keeping the picture named by keepPath as the current one if it is still there. */
    private void setOrder(List<File> files, String keepPath) {
        List<File> list = new ArrayList<>(files);
        if (shuffle) java.util.Collections.shuffle(list, random);
        order = list;
        position = -1;
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i).getPath().equals(keepPath)) { position = i; break; }
        }
        if (position < 0 && !list.isEmpty()) position = 0;
    }

    /** Reads the chosen folders again (a drive came or went); the picture on screen stays if it still exists. */
    void rescan() {
        if (!running || decoder == null) return;
        decoder.execute(() -> {
            List<File> files = Media.sources(context);
            handler.post(() -> {
                if (!running) return;
                String keep = position >= 0 && position < order.size() ? order.get(position).getPath() : "";
                setOrder(files, keep);
                empty.setVisibility(order.isEmpty() ? View.VISIBLE : View.GONE);
                clearAhead();
                if (front.getTag() == null) show(0, false);   // nothing showing yet: show what is there now
                else preloadNeighbours();
            });
        });
    }

    /** Fit shows the whole picture, Stretch distorts it to the screen, Fill and the zooms crop the overflow. */
    private void applyScale(ImageView view) {
        switch (scale) {
            case "fit": view.setScaleType(ImageView.ScaleType.FIT_CENTER); break;
            case "stretch": view.setScaleType(ImageView.ScaleType.FIT_XY); break;
            default: view.setScaleType(ImageView.ScaleType.CENTER_CROP); break;
        }
        float base = Options.zoom(scale);
        view.setScaleX(base);
        view.setScaleY(base);
        view.setTranslationX(0f);
        view.setTranslationY(0f);
    }

    /** Fit and Stretch show the whole picture, so a zoom would crop it: they stay still. */
    private boolean drifts() {
        return animationEnabled && !"fit".equals(scale) && !"stretch".equals(scale);
    }

    private ObjectAnimator drift(ImageView view, long durationMs) {
        float base = Options.zoom(scale);
        boolean zoomIn = random.nextBoolean();
        float from = base * (zoomIn ? 1f : ZOOM);
        float to = base * (zoomIn ? ZOOM : 1f);
        float dx = (random.nextFloat() - 0.5f) * width() * (ZOOM - 1f);
        float dy = (random.nextFloat() - 0.5f) * height() * (ZOOM - 1f);
        ObjectAnimator drift = ObjectAnimator.ofPropertyValuesHolder(view,
                PropertyValuesHolder.ofFloat(View.SCALE_X, from, to),
                PropertyValuesHolder.ofFloat(View.SCALE_Y, from, to),
                PropertyValuesHolder.ofFloat(View.TRANSLATION_X, zoomIn ? 0f : dx, zoomIn ? dx : 0f),
                PropertyValuesHolder.ofFloat(View.TRANSLATION_Y, zoomIn ? 0f : dy, zoomIn ? dy : 0f))
                .setDuration(durationMs);
        drift.setInterpolator(new LinearInterpolator());
        return drift;
    }

    private long shownAt;
    private long pausedAt;

    /** Switches the picture size at once; the picture on screen keeps drifting for the time it has left. */
    void setScale(String mode) {
        scale = mode;
        for (ImageView view : new ImageView[] {front, back}) {
            cancel(view);
            applyScale(view);
        }
        if (!drifts() || front.getTag() == null) return;
        long now = SystemClock.uptimeMillis();
        long shownFor = (pausedAt != 0 ? pausedAt : now) - shownAt;
        long left = Math.max(2_000L, interval + 2 * transitionMs - shownFor);
        ObjectAnimator move = drift(front, left);
        front.setTag(R.id.animation, move);
        move.start();
        if (paused) move.pause();
    }

    boolean paused() {
        return paused;
    }

    void pause() {
        if (paused) return;
        paused = true;
        pausedAt = SystemClock.uptimeMillis();
        handler.removeCallbacks(advance);
        Object set = front.getTag(R.id.animation);
        if (set instanceof Animator) ((Animator) set).pause();
        if (player != null && clipPrepared) try { player.pause(); } catch (IllegalStateException ignored) { }
    }

    void resume() {
        if (!paused) return;
        paused = false;
        if (pausedAt != 0) shownAt += SystemClock.uptimeMillis() - pausedAt;
        pausedAt = 0L;
        Object set = front.getTag(R.id.animation);
        if (set instanceof Animator) ((Animator) set).resume();
        if (player != null) {
            if (clipPrepared) try { player.start(); } catch (IllegalStateException ignored) { }
            return;
        }
        handler.removeCallbacks(advance);
        handler.postDelayed(advance, interval);
    }

    /** Left (-1) or Right (+1): the previous or next picture now, paused or not. */
    void step(int direction) {
        handler.removeCallbacks(advance);
        stepDelta += direction;
        if (!stepping) nextStep();
    }

    /** Presses not yet shown: several quick ones while a picture decodes become one jump. */
    private int stepDelta;
    private boolean stepping;

    private void nextStep() {
        int delta = stepDelta;
        stepDelta = 0;
        if (delta == 0) {
            stepping = false;
            return;
        }
        stepping = true;
        handler.removeCallbacks(loadingHint);
        handler.postDelayed(loadingHint, 300);
        show(delta, true);
    }

    void onLoading(Runnable loading, Runnable loaded) {
        onLoading = loading;
        onLoaded = loaded;
    }

    void stop() {
        running = false;
        handler.removeCallbacksAndMessages(null);
        pendingCleanup = null;
        stepDelta = 0;
        stepping = false;
        if (decoder != null) decoder.shutdownNow();
        decoder = null;
        if (preloader != null) preloader.shutdownNow();
        preloader = null;
        synchronized (aheadLock) { inflight.clear(); }
        if (front != null) { cancel(front); release(front); }
        if (back != null) { cancel(back); release(back); }
        clearAhead();
        pendingClip = null;
        stopVideo();
    }

    /**
     * Shows the picture delta places away (0 = the current one, the first time). Uses a picture decoded ahead when
     * there is one, so Left/Right are instant; otherwise decodes it off the main thread. Unreadable files are skipped.
     */
    private void show(int delta, boolean isStep) {
        if (!running || order.isEmpty() || decoder == null) {
            stepping = false;
            return;
        }
        int n = order.size();
        boolean wrapped = !isStep && delta > 0 && position + delta >= n;
        int target = (((position + delta) % n) + n) % n;
        if (wrapped) {
            // End of a round: read the folders again (new pictures, reshuffle), then go on from the start.
            decoder.execute(() -> {
                List<File> files = Media.sources(context);
                handler.post(() -> {
                    if (!running) return;
                    setOrder(files, "");
                    clearAhead();
                    position = -1;
                    empty.setVisibility(order.isEmpty() ? View.VISIBLE : View.GONE);
                    show(1, false);
                });
            });
            return;
        }
        int direction = delta < 0 ? -1 : 1;
        Bitmap ready = takeAhead(order.get(target).getPath());
        if (ready != null) {
            present(target, ready, null, isStep);
            return;
        }
        List<File> snapshot = order;
        String targetPath = order.get(target).getPath();
        decoder.execute(() -> {
            // Already being preloaded: wait for that decode rather than doing it twice.
            java.util.concurrent.Future<?> pending;
            synchronized (aheadLock) { pending = inflight.get(targetPath); }
            if (pending != null) {
                try { pending.get(); } catch (Exception ignored) { }
            }
            Bitmap early = takeAhead(targetPath);
            Bitmap bitmap = early;
            File clip = null;
            int index = target;
            for (int tries = 0; early == null && tries < snapshot.size() && bitmap == null && clip == null; tries++) {
                File file = snapshot.get(index);
                if (Media.video(file.getName())) {
                    clip = file;
                } else {
                    bitmap = decode(file);
                }
                if (bitmap == null && clip == null) index = ((index + direction) % snapshot.size() + snapshot.size()) % snapshot.size();
            }
            Bitmap shown = bitmap;
            File playing = clip;
            int shownIndex = index;
            handler.post(() -> {
                if (!running) {
                    if (shown != null) shown.recycle();
                    stepping = false;
                    return;
                }
                if (snapshot != order) {
                    // The list was read again meanwhile (end of a round, a USB drive): never lose the press,
                    // show the same step on the new list.
                    if (shown != null) shown.recycle();
                    if (isStep) {
                        stepDelta += delta;
                        stepping = false;
                        nextStep();
                    } else {
                        show(delta, false);
                    }
                    return;
                }
                present(shownIndex, shown, playing, isStep);
            });
        });
    }

    /** Puts the picture (or clip) at index on screen and schedules what comes next. */
    private void present(int index, Bitmap bitmap, File clip, boolean isStep) {
        handler.removeCallbacks(loadingHint);
        if (onLoaded != null) onLoaded.run();
        preloadGeneration++;
        int previous = position;
        position = index;
        File file = order.get(index);
        preferences.edit().putString("path", file.getPath()).apply();
        if (clip != null) {
            showCaption("");
            playVideo(clip);
        } else if (bitmap != null) {
            int direction = previous < 0 ? 1 : (index - previous + order.size()) % order.size() <= order.size() / 2 ? 1 : -1;
            transitionTo(bitmap, isStep ? Math.min(STEP_MAX_MS, transitionMs) : transitionMs, direction);
            showCaption(caption != null ? Photos.dateOf(file) : "");
        }
        handler.removeCallbacks(advance);
        if (!paused && clip == null) handler.postDelayed(advance, interval);
        preloadNeighbours();
        if (stepping) nextStep();
    }

    // ---- decoding ahead -------------------------------------------------------------------------------------

    /** Decodes the pictures either side of the one on screen, so the next Left/Right is instant. */
    private void preloadNeighbours() {
        if (decoder == null || order.size() < 2) return;
        int n = order.size();
        List<File> want = new ArrayList<>();
        want.add(order.get((position + 1) % n));
        if (n > 2) want.add(order.get((position - 1 + n) % n));
        synchronized (aheadLock) {
            // Drop what is no longer next to the picture on screen.
            List<String> keep = new ArrayList<>();
            for (File f : want) keep.add(f.getPath());
            for (java.util.Iterator<Map.Entry<String, Bitmap>> it = ahead.entrySet().iterator(); it.hasNext(); ) {
                Map.Entry<String, Bitmap> e = it.next();
                if (!keep.contains(e.getKey())) { e.getValue().recycle(); it.remove(); }
            }
        }
        if (preloader == null) return;
        int generation = preloadGeneration;
        for (File f : want) {
            if (Media.video(f.getName())) continue;
            String key = f.getPath();
            synchronized (aheadLock) {
                java.util.concurrent.Future<?> running = inflight.get(key);
                if (running != null && running.isDone()) inflight.remove(key);
                if (ahead.containsKey(key) || (running != null && !running.isDone())) continue;
            }
            try {
                java.util.concurrent.Future<?> job = preloader.submit(() -> {
                    try {
                        // Moved on since this was asked for (quick presses): skip it, the picture is no longer next.
                        if (generation != preloadGeneration || !isNeighbour(key)) return;
                        Bitmap b = decode(f);
                        if (b == null) return;
                        synchronized (aheadLock) {
                            if (!running || ahead.containsKey(key) || !isNeighbour(key)) b.recycle();
                            else ahead.put(key, b);
                        }
                    } finally {
                        synchronized (aheadLock) { inflight.remove(key); }
                    }
                });
                synchronized (aheadLock) { if (!job.isDone()) inflight.put(key, job); }
            } catch (java.util.concurrent.RejectedExecutionException ignored) {
                // Stopped meanwhile.
            }
        }
    }

    /** True while the picture at this path is next to (or is) the one on screen. */
    private boolean isNeighbour(String path) {
        List<File> o = order;
        int n = o.size(), p = position;
        if (n == 0 || p < 0 || p >= n) return false;
        return o.get(p).getPath().equals(path) || o.get((p + 1) % n).getPath().equals(path)
                || o.get((p - 1 + n) % n).getPath().equals(path);
    }

    private Bitmap takeAhead(String path) {
        synchronized (aheadLock) {
            return ahead.remove(path);
        }
    }

    private void clearAhead() {
        synchronized (aheadLock) {
            for (Bitmap b : ahead.values()) b.recycle();
            ahead.clear();
        }
    }

    // ---- showing ---------------------------------------------------------------------------------------------

    private void showCaption(String date) {
        if (caption == null) return;
        caption.animate().cancel();
        if (date.isEmpty()) {
            caption.animate().alpha(0f).setDuration(400).start();
            return;
        }
        caption.animate().alpha(0f).setDuration(400).withEndAction(() -> {
            caption.setText(date);
            caption.animate().alpha(1f).setDuration(400).start();
        }).start();
    }

    void onShown(Runnable listener) {
        onShown = listener;
    }

    /** Brings the new picture in with the chosen transition: crossfade, slide (in the step's direction) or cut. */
    private void transitionTo(Bitmap bitmap, long ms, int direction) {
        // A clip's delayed "hide the pictures" must not catch the picture coming in now.
        clipGeneration++;
        finishPendingCleanup();
        ImageView incoming = back;
        ImageView outgoing = front;
        back = outgoing;
        front = incoming;
        cancel(incoming);
        release(incoming);
        applyScale(incoming);
        incoming.setImageBitmap(bitmap);
        incoming.setTag(bitmap);
        incoming.bringToFront();

        shownAt = SystemClock.uptimeMillis();
        pausedAt = paused ? shownAt : 0L;
        long driftMs = interval + 2 * ms;
        Animator enter;
        long cleanupAfter;
        if ("cut".equals(transition)) {
            incoming.setAlpha(1f);
            enter = null;
            cleanupAfter = 50;
        } else if ("slide".equals(transition)) {
            incoming.setAlpha(1f);
            float w = width();
            incoming.setTranslationX(direction * w);
            ObjectAnimator in = ObjectAnimator.ofFloat(incoming, View.TRANSLATION_X, direction * w, 0f);
            ObjectAnimator out = ObjectAnimator.ofFloat(outgoing, View.TRANSLATION_X, outgoing.getTranslationX(),
                    outgoing.getTranslationX() - direction * w);
            in.setInterpolator(new DecelerateInterpolator(1.6f));
            out.setInterpolator(new DecelerateInterpolator(1.6f));
            AnimatorSet both = new AnimatorSet();
            both.playTogether(in, out);
            both.setDuration(ms);
            enter = both;
            cleanupAfter = ms + 100;
        } else {
            incoming.setAlpha(0f);
            enter = ObjectAnimator.ofFloat(incoming, View.ALPHA, 0f, 1f).setDuration(ms);
            cleanupAfter = ms + 100;
        }

        if (drifts() && !"slide".equals(transition)) {
            // Ken Burns runs alongside the fade (or from the first frame after a cut).
            ObjectAnimator drift = drift(incoming, driftMs);
            AnimatorSet set = new AnimatorSet();
            if (enter != null) set.playTogether(enter, drift); else set.play(drift);
            incoming.setTag(R.id.animation, set);
            set.start();
            if (paused) handler.postDelayed(() -> { if (paused && front == incoming) set.pause(); }, ms + 50);
        } else if (enter != null) {
            incoming.setTag(R.id.animation, enter);
            enter.start();
            if (drifts()) {
                // Slide: the picture settles first, then starts its slow drift from where it landed.
                handler.postDelayed(() -> {
                    if (front != incoming || !running) return;
                    ObjectAnimator drift = drift(incoming, driftMs);
                    incoming.setTag(R.id.animation, drift);
                    drift.start();
                    if (paused) drift.pause();
                }, ms + 20);
            }
        }
        if (onShown != null) onShown.run();

        boolean afterClip = player != null;
        // Hides and frees the picture that went out; never touches a view a newer transition is using.
        pendingCleanup = () -> {
            pendingCleanup = null;
            if (outgoing != back) return;
            cancel(outgoing);
            outgoing.setAlpha(0f);
            outgoing.setTranslationX(0f);
            release(outgoing);
            if (afterClip) stopVideo();
        };
        handler.postDelayed(pendingCleanup, cleanupAfter);
    }

    private Runnable pendingCleanup;

    private void finishPendingCleanup() {
        Runnable cleanup = pendingCleanup;
        if (cleanup == null) return;
        handler.removeCallbacks(cleanup);
        cleanup.run();
    }

    // ---- clips -----------------------------------------------------------------------------------------------

    private void playVideo(File clip) {
        if (surface == null) {
            pendingClip = clip;
            return;
        }
        boolean clipShowing = player != null;
        stopVideo();
        int generation = ++clipGeneration;
        MediaPlayer mp = new MediaPlayer();
        player = mp;
        clipPrepared = false;
        try {
            mp.setDataSource(clip.getPath());
            mp.setSurface(surface);
            mp.setVolume(0f, 0f);
            mp.setLooping(order.size() == 1);
            mp.setOnVideoSizeChangedListener((p, w, h) -> cover(w, h));
            mp.setOnPreparedListener(p -> {
                if (generation != clipGeneration || !running) return;
                clipPrepared = true;
                p.start();
                if (paused) p.pause();   // paused while it was preparing: show its first frame, held
                video.bringToFront();
                if (onShown != null) onShown.run();
                if (clipShowing) video.setAlpha(1f);
                else video.animate().alpha(1f).setDuration("cut".equals(transition) ? 0 : transitionMs).start();
                handler.postDelayed(() -> {
                    if (generation != clipGeneration) return;
                    for (ImageView view : new ImageView[] {front, back}) {
                        cancel(view);
                        view.setAlpha(0f);
                        release(view);
                    }
                }, transitionMs + 100);
            });
            mp.setOnCompletionListener(p -> {
                if (generation == clipGeneration && running) show(1, false);
            });
            mp.setOnErrorListener((p, what, extra) -> {
                if (generation == clipGeneration && running) {
                    stopVideo();
                    handler.postDelayed(advance, 1000);
                }
                return true;
            });
            mp.prepareAsync();
        } catch (Exception failure) {
            stopVideo();
            handler.postDelayed(advance, 1000);
        }
    }

    private void cover(int videoWidth, int videoHeight) {
        int w = video.getWidth(), h = video.getHeight();
        if (videoWidth <= 0 || videoHeight <= 0 || w <= 0 || h <= 0) return;
        float s = Math.max((float) w / videoWidth, (float) h / videoHeight);
        Matrix matrix = new Matrix();
        matrix.setScale(videoWidth * s / w, videoHeight * s / h, w / 2f, h / 2f);
        video.setTransform(matrix);
    }

    private void stopVideo() {
        clipGeneration++;
        video.animate().cancel();
        video.setAlpha(0f);
        if (player != null) {
            try { player.stop(); } catch (IllegalStateException ignored) { }
            player.release();
            player = null;
        }
    }

    private static void cancel(ImageView view) {
        Object set = view.getTag(R.id.animation);
        if (set instanceof Animator) {
            ((Animator) set).cancel();
            if (view.getAlpha() > 0f) view.setAlpha(1f);
        }
        view.setTag(R.id.animation, null);
    }

    private static void release(ImageView view) {
        Object old = view.getTag();
        view.setImageDrawable(null);
        view.setTag(null);
        if (old instanceof Bitmap) ((Bitmap) old).recycle();
    }

    /** Decodes at about the stage's size (never above the decode limit), upright per EXIF, as a GPU bitmap. */
    private Bitmap decode(File file) {
        try {
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(file.getPath(), options);
            int w = options.outWidth, h = options.outHeight;
            if (w <= 0 || h <= 0) return null;
            int rotation = Photos.rotation(file);
            boolean sideways = rotation % 180 != 0;
            int screenW = sideways ? height() : width(), screenH = sideways ? width() : height();
            int sample = Media.sampleSize(w, h, screenW, screenH);
            if (!Media.accepted(w / sample, h / sample)) return null;
            options.inJustDecodeBounds = false;
            options.inSampleSize = sample;
            int[] cover = Media.coverScale(w / sample, h / sample, screenW, screenH);
            if (cover != null) {
                options.inScaled = true;
                options.inDensity = cover[0];
                options.inTargetDensity = cover[1];
            }
            options.inPreferredConfig = Bitmap.Config.RGB_565;
            Bitmap decoded = BitmapFactory.decodeFile(file.getPath(), options);
            if (decoded == null) return null;
            if (rotation != 0) {
                Matrix turn = new Matrix();
                turn.postRotate(rotation);
                Bitmap upright = Bitmap.createBitmap(decoded, 0, 0, decoded.getWidth(), decoded.getHeight(), turn, true);
                if (upright != decoded) decoded.recycle();
                decoded = upright;
            }
            Bitmap gpu = decoded.copy(Bitmap.Config.HARDWARE, false);
            if (gpu == null) return decoded;
            decoded.recycle();
            return gpu;
        } catch (Exception | OutOfMemoryError failure) {
            return null;
        }
    }
}
