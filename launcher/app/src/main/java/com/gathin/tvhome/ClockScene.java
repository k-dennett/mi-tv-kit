package com.gathin.tvhome;

import android.animation.ArgbEvaluator;
import android.content.Context;
import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.DisplayMetrics;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewPropertyAnimator;
import android.view.Window;
import android.view.WindowManager;
import android.widget.ImageView;
import android.widget.TextView;

import java.io.File;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/**
 * The clock, date and weather share an opaque black background in Mi TV Kit.
 * The group moves every minute. ClockRefresh keeps old Android TV clocks current.
 * Shared by ClockDream (the system screensaver) and ClockActivity (Home left idle).
 */
final class ClockScene {

    private static final long MOVE_MS = 60_000L;
    /** The glow's colour change: 16 steps over 8 s. Animated per frame it redrew the full-screen gradient ~480 times. */
    private static final int GLOW_STEPS = 16;
    private static final long GLOW_STEP_MS = 500L;
    /** Deep, low-brightness glow colours; the glow is drawn at partial alpha on black. */
    private static final int[] PALETTE = {0xFF2B5CFF, 0xFF00A39A, 0xFF8A3FFC, 0xFFE0661B, 0xFFD6336C};

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Random random = new Random();
    private final ViewGroup content;
    private final View cover;
    private final boolean kitOnPie;
    private final TextView weather;
    private final ClockRefresh clockRefresh;
    private final ClockWaiting waiting;
    private final ClockNotice notice;
    private boolean clockReady;
    private boolean reposition;
    private final ImageView ambient;
    private final GradientDrawable glow;
    private int colorIndex;
    private int glowColor;
    /** clock_wallpaper: a picture replaced the coloured glow. */
    private boolean wallpaperShown;
    private boolean started;
    private final Runnable reveal = this::revealClock;
    /** wallpaper_true_color: decode the screensaver's picture in 32-bit colour, as Home does. */
    private boolean trueColor;
    /** clock_wallpaper: the picture start() decodes, its darkening, and the resources to draw it with. */
    private File wallpaperFile;
    private int wallpaperShade;
    private Resources wallpaperRes;
    /** One number per decode request: a result whose number is no longer the current one is dropped. Main thread only. */
    private int wallpaperGeneration;
    /** clock_wallpaper with a collection: the pictures, how long each lasts, and how the next one is picked. */
    private List<File> rotation;
    private long rotationMs;
    private long shownMs;
    private String order;
    private Map<String, Set<String>> moods;
    private String latitude, longitude;

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            if (!started) return;
            // Recheck freshness before fading, using the existing once-per-minute tick.
            if (clockReady) GoWeather.updateClock(weather);
            moveClock();
            shiftGlow();
            advanceWallpaper();
            scheduleMove();
        }
    };

    // Android 9 TextClock redraws on each whole uptime second. Start halfway
    // between ticks and keep the same phase without another wakeup.
    static long nextMove(long now, boolean separateSeconds) {
        return now + MOVE_MS + (separateSeconds ? 500L - now % 1000L : 0L);
    }

    private void scheduleMove() {
        handler.postAtTime(tick, nextMove(SystemClock.uptimeMillis(), kitOnPie));
    }

    static void blackWindow(Window window) {
        window.setBackgroundDrawable(new ColorDrawable(0xFF000000));
        window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        window.setWindowAnimations(0);
    }

    ClockScene(Context ctx, View root) {
        Config cfg = Config.load(ctx);
        ClockFormat.apply(root, cfg.clockFormat);
        content = root.findViewById(R.id.dreamContent);
        weather = content.findViewById(R.id.dreamWeather);
        clockRefresh = new ClockRefresh(content, this::onClockChanged);
        content.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            if (reposition) {
                reposition = false;
                placeClock();
            }
        });
        ambient = root.findViewById(R.id.dreamAmbient);
        boolean dim = KitOptions.on(ctx, KitOptions.DIM_CLOCK);
        if (dim) {
            // Dim only the glyphs. Keep the black surface opaque through each fade.
            ((TextView) root.findViewById(R.id.dreamTime)).setTextColor(0xFF999999);
            ((TextView) root.findViewById(R.id.dreamPeriod)).setTextColor(0xFF747474);
            ((TextView) root.findViewById(R.id.dreamDate)).setTextColor(0xFF696969);
            ((TextView) root.findViewById(R.id.dreamWaiting)).setTextColor(0xFF696969);
            weather.setAlpha(0.47f);
        }
        // The lake is for Home only. Do not allocate a gradient or decode a wallpaper here.
        boolean kit = KitShelf.enabled(cfg);
        waiting = kit ? new ClockWaiting(content.findViewById(R.id.dreamWaiting), () -> reposition = true) : null;
        notice = kit ? new ClockNotice(root.findViewById(R.id.dreamNotice), content, dim) : null;
        kitOnPie = kit && Build.VERSION.SDK_INT == Build.VERSION_CODES.P;
        if (kit || (!cfg.clockGlow && !cfg.clockWallpaper)) {
            ambient.setVisibility(View.GONE);
            glow = null;
            // On black, fading a solid rectangle over the glyphs gives the same blend
            // without allocating a texture for the group. It follows the clock's bounds.
            cover = new View(ctx);
            cover.setBackgroundColor(0xFF000000);
            cover.forceHasOverlappingRendering(false);
            cover.setAlpha(0f);
            content.getOverlay().add(cover);
            content.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) ->
                    cover.layout(0, 0, r - l, b - t));
            return;
        }
        cover = null;
        if (cfg.clockGlow) {
            glow = new GradientDrawable();
            glow.setGradientType(GradientDrawable.RADIAL_GRADIENT);
            ambient.setBackground(glow);
            ambient.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) ->
                    glow.setGradientRadius((r - l) * 0.55f));
            colorIndex = random.nextInt(PALETTE.length);
            setGlow(PALETTE[colorIndex]);
        } else glow = null;
        if (cfg.clockWallpaper) useHomeWallpaper(ctx, cfg);
    }

    private void onClockChanged(boolean valid) {
        // Reposition after measuring the new group. The full clock is wider than the waiting text.
        if (clockReady != valid && content.isLaidOut()) reposition = true;
        clockReady = valid;
        content.findViewById(R.id.dreamTimeRow).setVisibility(valid ? View.VISIBLE : View.GONE);
        content.findViewById(R.id.dreamDate).setVisibility(valid ? View.VISIBLE : View.GONE);
        content.findViewById(R.id.dreamWaiting).setVisibility(valid ? View.GONE : View.VISIBLE);
        if (waiting != null) {
            if (valid) waiting.stop();
            else waiting.start();
        }
        if (valid) GoWeather.updateClock(weather);
        else weather.setVisibility(View.GONE);
    }

    private void revealClock() {
        if (!started) return;
        placeClock();
        // Avoid animating the whole group while Android 9 opens the dream window.
        if (kitOnPie) content.setAlpha(1f);
        else content.animate().alpha(1f).setDuration(1200).start();
    }

    void start() {
        if (started) return;
        started = true;
        NightMode.clockStarted();
        content.setAlpha(0f);
        clockRefresh.start();
        if (notice != null) KitAlerts.attachClock(content.getContext(), notice);
        content.post(reveal);
        handler.removeCallbacks(tick);
        scheduleMove();
        if (wallpaperFile != null && !wallpaperShown) loadWallpaper();
    }

    void stop() {
        if (!started) return;
        started = false;
        content.removeCallbacks(reveal);
        NightMode.clockStopped();
        handler.removeCallbacksAndMessages(null);   // the tick and any glow steps still queued
        clockRefresh.stop();
        if (notice != null) KitAlerts.detachClock(notice);
        if (waiting != null) waiting.stop();
        content.animate().cancel();
        if (cover != null) {
            cover.animate().cancel();
            cover.setAlpha(0f);
        }
        wallpaperGeneration++;   // a decode still running must not attach its picture to a stopped scene
    }

    /**
     * clock_wallpaper: put the picture Home is showing behind the clock, darkened by clock_wallpaper_dim, in
     * place of the glow, and carry a collection's rotation on while the screensaver is up. Decoded off the main
     * thread at screen size in RGB_565 (4 MB at 1080p), like Home's own; until then, or if it cannot be read,
     * the glow stays, unless clock_glow is false.
     * Call before start(), which starts the decode (again after a stop() that dropped an unfinished one).
     */
    private void useHomeWallpaper(Context ctx, Config cfg) {
        // What Home plays, and Config puts the single wallpaper in it when a theme has no collection.
        // Reading cfg.wallpaper first held the screensaver on wallpaper.jpg while Home rotated.
        if (cfg.wallpapers.isEmpty()) {
            wallpaperFile = null;
        } else {
            // Start on the picture Home is showing. WallpaperPlayer records it under the same
            // preferences and the screensaver runs in the same process, so this is just a read.
            rotation = new ArrayList<>(cfg.wallpapers);
            String shown = ctx.getSharedPreferences("wallpaper_rotation", Context.MODE_PRIVATE)
                    .getString("image", "");
            File current = WallpaperRotation.find(rotation, shown);
            wallpaperFile = current != null ? current : rotation.get(0);
            // Home only rotates while it is visible, so the screensaver carries the rotation on
            // itself; without this it holds one picture for as long as it is up.
            rotationMs = cfg.wallpaperRotationMinutes * 60_000L;
            order = cfg.wallpaperOrder;
            moods = cfg.wallpaperMoods;
            latitude = moods.isEmpty() ? "" : ctx.getString(R.string.latitude);
            longitude = moods.isEmpty() ? "" : ctx.getString(R.string.longitude);
        }
        trueColor = cfg.wallpaperTrueColor;
        wallpaperShade = (cfg.clockWallpaperDim * 255 / 100) << 24;
        wallpaperRes = ctx.getResources();
    }

    private void loadWallpaper() {
        File file = wallpaperFile;
        int shade = wallpaperShade;
        boolean deep = trueColor;
        Resources res = wallpaperRes;
        DisplayMetrics dm = res.getDisplayMetrics();
        int w = dm.widthPixels, h = dm.heightPixels;
        int generation = ++wallpaperGeneration;
        new Thread(() -> {
            Bitmap bmp = decode(file, w, h, deep);
            if (bmp == null) return;
            handler.post(() -> {
                if (generation != wallpaperGeneration || wallpaperShown) {
                    bmp.recycle();   // stopped meanwhile (or already shown): this picture was never attached
                    return;
                }
                wallpaperShown = true;
                // As the image, not the background: a background is stretched to the view, so a picture of
                // another shape than the screen would be distorted. centerCrop scales and crops it like Home.
                ambient.setBackground(null);
                ambient.setImageDrawable(new LayerDrawable(new Drawable[]{
                        new BitmapDrawable(res, bmp), new ColorDrawable(shade)}));
            });
        }, "clock-wallpaper").start();
    }

    /** WallpaperPlayer's decode: sampled and scaled down to cover the screen, never bigger than 4K. */
    private static Bitmap decode(File file, int screenW, int screenH, boolean trueColor) {
        try {
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(file.getPath(), options);
            int width = options.outWidth, height = options.outHeight;
            if (width <= 0 || height <= 0) return null;
            int sample = WallpaperSize.sampleSize(width, height, screenW, screenH);
            if (!WallpaperSize.accepted(width / sample, height / sample)) return null;
            options.inJustDecodeBounds = false;
            options.inSampleSize = sample;
            int[] scale = WallpaperSize.coverScale(width / sample, height / sample, screenW, screenH);
            if (scale != null) {
                options.inScaled = true;
                options.inDensity = scale[0];
                options.inTargetDensity = scale[1];
            }
            options.inPreferredConfig = trueColor ? Bitmap.Config.ARGB_8888 : Bitmap.Config.RGB_565;
            // sRGB at decode time, as WallpaperPlayer: a colour-profiled photo would be converted every frame.
            options.inPreferredColorSpace = android.graphics.ColorSpace.get(android.graphics.ColorSpace.Named.SRGB);
            return BitmapFactory.decodeFile(file.getPath(), options);
        } catch (Exception | OutOfMemoryError failure) {
            return null;
        }
    }

    /** Step to the next picture once its turn is up; the tick already runs every minute. */
    private void advanceWallpaper() {
        if (rotation == null || rotationMs <= 0 || rotation.size() < 2) return;
        shownMs += MOVE_MS;
        if (shownMs < rotationMs) return;
        shownMs = 0;
        // The same pick as Home's, so a shuffled collection stays shuffled and wallpaper_moods still
        // decides what may show at this hour.
        File next = WallpaperRotation.pick(playable(), wallpaperFile.getName(), order, random);
        if (next.equals(wallpaperFile)) return;   // a mood group of one
        wallpaperFile = next;
        wallpaperShown = false;
        loadWallpaper();
    }

    /** WallpaperPlayer's filter: the pictures wallpaper_moods allows at this hour, or all of them. */
    private List<File> playable() {
        if (moods.isEmpty()) return rotation;
        ZonedDateTime now = ZonedDateTime.now();
        int[] sun = WallpaperMood.sun(now.toLocalDate(), latitude, longitude, now.getZone());
        return WallpaperMood.select(rotation, moods, now, sun);
    }

    private ViewPropertyAnimator fade(boolean visible) {
        if (cover != null) return cover.animate().alpha(visible ? 0f : 1f);
        // A picture or glow must remain visible underneath the clock.
        return content.animate().alpha(visible ? 1f : 0f).withLayer();
    }

    private void moveClock() {
        fade(false).setDuration(900).withEndAction(() -> {
            if (!started) return;
            placeClock();
            fade(true).setDuration(1200).start();
        }).start();
    }

    /** A random spot that keeps the whole clock on screen, with the glow centred behind it. */
    private void placeClock() {
        View parent = (View) content.getParent();
        int maxX = Math.max(0, parent.getWidth() - content.getWidth());
        int maxY = Math.max(0, parent.getHeight() - content.getHeight());
        float x = maxX * (0.1f + 0.8f * random.nextFloat());
        float y = maxY * (0.1f + 0.8f * random.nextFloat());
        content.setX(x);
        content.setY(y);
        if (notice != null) notice.place();
        if (glow != null && parent.getWidth() > 0 && parent.getHeight() > 0) {
            glow.setGradientCenter((x + content.getWidth() / 2f) / parent.getWidth(),
                    (y + content.getHeight() / 2f) / parent.getHeight());
        }
    }

    private void shiftGlow() {
        if (wallpaperShown || glow == null) return;
        int from = glowColor;
        colorIndex = (colorIndex + 1) % PALETTE.length;
        int to = PALETTE[colorIndex];
        ArgbEvaluator mix = new ArgbEvaluator();
        for (int i = 1; i <= GLOW_STEPS; i++) {
            float f = (float) i / GLOW_STEPS;
            handler.postDelayed(() -> setGlow((int) mix.evaluate(f, from, to)), i * GLOW_STEP_MS);
        }
    }

    private void setGlow(int color) {
        glowColor = color;
        int c = color & 0x00FFFFFF;
        glow.setColors(new int[]{0x40000000 | c, 0x14000000 | c, 0x00000000 | c});
    }
}
