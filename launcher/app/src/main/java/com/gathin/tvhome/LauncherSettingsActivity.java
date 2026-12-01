package com.gathin.tvhome;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;
import android.widget.LinearLayout;
import android.widget.Toast;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * The Settings screen's (AppearanceActivity's) pop-ups that need a screen of their own: the theme, the wallpaper
 * (with the Photos app's picker), open on start and the restore steps. Each opens over a plain background and this
 * screen closes when the pop-up does. It used to be a whole settings list; that now lives in AppearanceActivity.
 */
public final class LauncherSettingsActivity extends Activity {
    @Override
    protected void attachBaseContext(android.content.Context base) {
        super.attachBaseContext(LauncherLocale.wrap(base));   // locale
    }

    static final String EXTRA_REORDER = "com.gathin.tvhome.extra.REORDER_FROM_SETTINGS";
    /** Which pop-up to show: theme, wallpaper, open_on_start or restore. */
    static final String EXTRA_ACTION = "com.gathin.tvhome.extra.SETTINGS_ACTION";
    private String action;
    private boolean actionDialogShown;
    private SharedPreferences choices;

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (!hasFocus) actionDialogShown = true;
        else if (actionDialogShown) finish();   // the pop-up closed: back to the Settings screen
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        choices = getSharedPreferences(Config.SETTINGS_NAME, MODE_PRIVATE);
        action = getIntent().getStringExtra(EXTRA_ACTION);
        if (action == null) {
            // Nothing to show here any more: the settings list is the Settings screen.
            startActivity(new Intent(this, AppearanceActivity.class));
            finish();
            return;
        }
        getWindow().getDecorView().setBackgroundColor(0xFF14171D);   // the Settings screen's colour
        getWindow().getDecorView().post(() -> {
            switch (action) {
                case "theme": showThemePicker(); break;
                case "wallpaper": showWallpaperPicker(); break;
                case "open_on_start": showOpenOnStartPicker(); break;
                case "restore": showRestoreInfo(); break;
                default: finish();
            }
        });
    }

    /**
     * "Your TV theme" (the one pushed from the computer), then every theme pack on the TV by name, with a preview of
     * the theme under focus on the right (its screenshot.jpg, else its wallpaper).
     */
    private void showThemePicker() {
        List<ThemePacks.Pack> packs = ThemePacks.list(Config.dir(this));
        String current = choices.getString(ThemePacks.CHOICE_KEY, null);
        String[] labels = new String[packs.size() + 1];
        File[] dirs = new File[packs.size() + 1];
        labels[0] = getString(R.string.theme_base);
        dirs[0] = Config.dir(this);
        int checked = 0;
        for (int i = 0; i < packs.size(); i++) {
            labels[i + 1] = packs.get(i).name;
            dirs[i + 1] = packs.get(i).dir;
            if (packs.get(i).id.equals(current)) checked = i + 1;
        }
        if (packs.isEmpty()) {
            Toast.makeText(this, R.string.theme_none_installed, Toast.LENGTH_LONG).show();
        }
        float dp = getResources().getDisplayMetrics().density;
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.HORIZONTAL);
        content.setPadding(Math.round(16 * dp), Math.round(8 * dp), Math.round(16 * dp), 0);
        android.widget.ListView list = new android.widget.ListView(this);
        list.setChoiceMode(android.widget.ListView.CHOICE_MODE_SINGLE);
        list.setAdapter(new android.widget.ArrayAdapter<>(this,
                android.R.layout.simple_list_item_single_choice, labels));
        list.setItemChecked(checked, true);
        list.setSelection(checked);
        content.addView(list, new LinearLayout.LayoutParams(0, Math.round(300 * dp), 4f));
        android.widget.FrameLayout frame = new android.widget.FrameLayout(this);
        frame.setBackgroundColor(0xFF111214);
        android.widget.ImageView preview = new android.widget.ImageView(this);
        preview.setScaleType(android.widget.ImageView.ScaleType.CENTER_CROP);
        frame.addView(preview, new android.widget.FrameLayout.LayoutParams(-1, -1));
        TextView none = new TextView(this);
        none.setText(R.string.theme_no_preview);
        none.setTextColor(0xFF9AA0A6);
        none.setGravity(android.view.Gravity.CENTER);
        frame.addView(none, new android.widget.FrameLayout.LayoutParams(-1, -1));
        LinearLayout.LayoutParams frameParams = new LinearLayout.LayoutParams(0, Math.round(225 * dp), 6f);
        frameParams.gravity = android.view.Gravity.CENTER_VERTICAL;
        frameParams.setMarginStart(Math.round(16 * dp));
        content.addView(frame, frameParams);

        java.util.concurrent.ExecutorService decoder = java.util.concurrent.Executors.newSingleThreadExecutor();
        int[] shown = {-1};
        java.util.function.IntConsumer show = position -> {
            if (position < 0 || position >= dirs.length || position == shown[0]) return;
            shown[0] = position;
            File dir = dirs[position];
            if (decoder.isShutdown()) return;   // the dialog is gone
            try {
                decoder.execute(() -> {
                    android.graphics.Bitmap bitmap = decodePreview(previewFile(dir), 640);
                    runOnUiThread(() -> {
                        if (shown[0] != position) return;   // focus moved on meanwhile
                        preview.setImageBitmap(bitmap);
                        none.setVisibility(bitmap == null ? View.VISIBLE : View.GONE);
                    });
                });
            } catch (java.util.concurrent.RejectedExecutionException ignored) {
                // Dismissed while focus moved.
            }
        };
        list.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(android.widget.AdapterView<?> parent, View view, int position, long id) {
                show.accept(position);
            }
            @Override public void onNothingSelected(android.widget.AdapterView<?> parent) {}
        });
        show.accept(checked);

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(R.string.theme_label)
                .setView(content)
                .setNegativeButton(android.R.string.cancel, null)
                .create();
        list.setOnItemClickListener((parent, view, which, id) -> {
            dialog.dismiss();
            if (which == 0) choices.edit().remove(ThemePacks.CHOICE_KEY).commit();
            else choices.edit().putString(ThemePacks.CHOICE_KEY, packs.get(which - 1).id).commit();
            changed();
            Toast.makeText(this, getString(R.string.theme_applied, labels[which]), Toast.LENGTH_SHORT).show();
            finish();
        });
        dialog.setOnDismissListener(d -> decoder.shutdownNow());
        dialog.show();
        android.view.Window window = dialog.getWindow();
        if (window != null) window.setLayout(Math.round(Math.min(900 * dp,
                getResources().getDisplayMetrics().widthPixels * 0.9f)), android.view.ViewGroup.LayoutParams.WRAP_CONTENT);
        list.requestFocus();
    }

    /** A theme folder's preview: its screenshot, else its wallpaper, else the first of its wallpapers/. */
    static File previewFile(File dir) {
        if (dir == null) return null;
        for (String name : new String[]{"screenshot.jpg", "screenshot.png", ThemePreview.AUTO_NAME, Config.WALLPAPER_NAME}) {
            File f = new File(dir, name);
            if (f.isFile() && f.length() > 0) return f;
        }
        List<File> pictures = WallpaperRotation.images(new File(dir, "wallpapers"));
        return pictures.isEmpty() ? null : pictures.get(0);
    }

    /** Decodes a picture at about the given width (never larger than needed), or null. */
    private static android.graphics.Bitmap decodePreview(File file, int width) {
        if (file == null) return null;
        try {
            android.graphics.BitmapFactory.Options o = new android.graphics.BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            android.graphics.BitmapFactory.decodeFile(file.getPath(), o);
            if (o.outWidth <= 0) return null;
            int sample = 1;
            while (o.outWidth / (sample * 2) >= width) sample *= 2;
            o = new android.graphics.BitmapFactory.Options();
            o.inSampleSize = sample;
            return android.graphics.BitmapFactory.decodeFile(file.getPath(), o);
        } catch (Exception | OutOfMemoryError e) {
            return null;
        }
    }

    /** What was turned off and how to undo it from a computer. Information only: nothing here changes the TV. */
    private void showRestoreInfo() {
        String ip = tvAddress();
        String address = android.text.TextUtils.htmlEncode(ip != null ? ip : getString(R.string.restore_unknown_ip));
        android.text.SpannableStringBuilder text = new android.text.SpannableStringBuilder(
                android.text.Html.fromHtml(getString(R.string.restore_steps, address), android.text.Html.FROM_HTML_MODE_LEGACY));
        List<String> lines = new ArrayList<>();
        File listFile = new File(Config.dir(this), "restore-list.txt");
        try (java.io.BufferedReader in = new java.io.BufferedReader(new java.io.InputStreamReader(
                new java.io.FileInputStream(listFile), java.nio.charset.StandardCharsets.UTF_8))) {
            String line;
            while ((line = in.readLine()) != null && lines.size() < 200) {
                line = line.trim();
                if (line.isEmpty() || line.startsWith("#")) continue;
                int hash = line.indexOf('#');
                lines.add(hash > 0 ? line.substring(0, hash).trim() + "  \u2014  " + line.substring(hash + 1).trim() : line);
            }
        } catch (Exception ignored) {
            // No list copied to the TV: the overview still applies.
        }
        text.append("\n\n");
        if (lines.isEmpty()) {
            text.append(getString(R.string.restore_no_list));
        } else {
            int headerStart = text.length();
            text.append(getString(R.string.restore_list_header, lines.size()));
            text.setSpan(new android.text.style.StyleSpan(android.graphics.Typeface.BOLD), headerStart, text.length(),
                    android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            for (String l : lines) text.append("\n\u2022 ").append(l);
        }
        float dp = getResources().getDisplayMetrics().density;
        TextView body = new TextView(this);
        body.setText(text);
        body.setTextColor(0xFFE8EAED);
        body.setTextSize(15);
        body.setLineSpacing(0, 1.15f);
        body.setTextIsSelectable(false);
        int pad = Math.round(24 * dp);
        body.setPadding(pad, Math.round(8 * dp), pad, pad);
        android.widget.ScrollView scroll = new android.widget.ScrollView(this);
        scroll.setFocusable(true);   // so the remote's Up/Down scrolls the text
        scroll.addView(body);
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(R.string.restore_title)
                .setView(scroll)
                .setPositiveButton(android.R.string.ok, null)
                .show();
        android.view.Window window = dialog.getWindow();
        if (window != null) window.setLayout(Math.round(Math.min(1000 * dp,
                getResources().getDisplayMetrics().widthPixels * 0.9f)), android.view.ViewGroup.LayoutParams.WRAP_CONTENT);
        scroll.requestFocus();
    }

    /** This TV's IPv4 address on its current network, or null. */
    private String tvAddress() {
        try {
            android.net.ConnectivityManager cm = getSystemService(android.net.ConnectivityManager.class);
            android.net.LinkProperties props = cm == null ? null : cm.getLinkProperties(cm.getActiveNetwork());
            if (props == null) return null;
            for (android.net.LinkAddress a : props.getLinkAddresses()) {
                if (a.getAddress().getAddress().length == 4) return a.getAddress().getHostAddress();   // IPv4
            }
        } catch (Exception ignored) {
            // No network: the steps say "this TV's IP" instead.
        }
        return null;
    }
    private void showWallpaperPicker() {
        File dir = ThemePacks.activeDir(this);   // the active theme's own pictures
        List<File> images = new java.util.ArrayList<>(WallpaperRotation.images(
                dir == null ? null : new File(dir, "wallpapers")));
        // A theme with a single wallpaper.jpg offers that picture too (Config maps the choice back to it).
        File single = dir == null ? null : new File(dir, Config.WALLPAPER_NAME);
        if (single != null && single.isFile()) images.add(0, single);
        // First row: "Your pictures…", any pictures on the TV or a USB drive, picked with the Photos app.
        // With pictures already saved: "Your pictures (N)" reuses them, "Choose new pictures…" opens the picker.
        int mineCount = WallpaperRotation.images(Config.myWallpapers(this)).size();
        int head = mineCount > 0 ? 2 : 1;
        String[] labels = new String[images.size() + head + 1];
        if (mineCount > 0) {
            labels[0] = mineLabel(mineCount);
            labels[1] = getString(R.string.wallpaper_mine_new);
        } else {
            labels[0] = getString(R.string.wallpaper_mine);
        }
        for (int i = 0; i < images.size(); i++) labels[i + head] = images.get(i).getName();
        labels[images.size() + head] = getString(R.string.wallpaper_none);
        String current = choices.getString(Config.WALLPAPER_CHOICE_KEY, null);
        int checked = WallpaperRotation.CHOICE_MINE.equals(current) && mineCount > 0 ? 0
                : "none".equals(current) ? images.size() + head
                : (indexOf(images, current) < 0 ? -1 : indexOf(images, current) + head);
        new AlertDialog.Builder(this)
                .setTitle(R.string.wallpaper_label)
                .setSingleChoiceItems(labels, checked, (dialog, which) -> {
                    dialog.dismiss();
                    if (mineCount > 0 && which == 0) {
                        choices.edit().putString(Config.WALLPAPER_CHOICE_KEY, WallpaperRotation.CHOICE_MINE).apply();
                        changed();
                        Toast.makeText(this, getString(R.string.wallpaper_mine_done, mineCount), Toast.LENGTH_SHORT).show();
                        return;
                    }
                    if (which == head - 1) {
                        pickMyPictures();
                        return;
                    }
                    which -= head;
                    if (which == images.size()) {
                        choices.edit().putString(Config.WALLPAPER_CHOICE_KEY, "none").apply();
                    } else {
                        choices.edit().putString(Config.WALLPAPER_CHOICE_KEY,
                                images.get(which).getName()).apply();
                    }
                    changed();
                    Toast.makeText(this, R.string.wallpaper_applied, Toast.LENGTH_SHORT).show();
                })
                .setNeutralButton(R.string.wallpaper_theme_default, (dialog, which) -> {
                    choices.edit().remove(Config.WALLPAPER_CHOICE_KEY).apply();
                    changed();
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private static final int PICK_PICTURES = 41;
    private static final int MAX_MINE = 50;

    /** Opens the Photos app's picture browser in pick mode; it hands back read access to the chosen pictures. */
    private void pickMyPictures() {
        Intent pick = new Intent("com.gathin.photodream.action.PICK_PICTURES");
        pick.setClassName("com.gathin.photodream", "com.gathin.photodream.FolderBrowserActivity");
        try {
            startActivityForResult(pick, PICK_PICTURES);
        } catch (ActivityNotFoundException | SecurityException e) {
            Toast.makeText(this, R.string.wallpaper_mine_no_photos, Toast.LENGTH_LONG).show();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != PICK_PICTURES || resultCode != RESULT_OK || data == null) return;
        List<android.net.Uri> uris = new ArrayList<>();
        if (data.getClipData() != null) {
            for (int i = 0; i < data.getClipData().getItemCount() && uris.size() < MAX_MINE; i++) {
                android.net.Uri u = data.getClipData().getItemAt(i).getUri();
                if (u != null) uris.add(u);
            }
        } else if (data.getData() != null) {
            uris.add(data.getData());
        }
        if (uris.isEmpty()) return;
        Toast.makeText(this, R.string.wallpaper_mine_copying, Toast.LENGTH_SHORT).show();
        android.util.DisplayMetrics m = getResources().getDisplayMetrics();
        int w = Math.max(m.widthPixels, m.heightPixels), h = Math.min(m.widthPixels, m.heightPixels);
        // The application context: the copy may finish after this screen was left (the Photos app grants the
        // pictures to the launcher itself, not to this screen). Home rebuilds then, through the revision count.
        android.content.Context app = getApplicationContext();
        SharedPreferences prefs = choices;
        COPIER.execute(() -> {
            int n = MyWallpapers.replace(app, uris, w, h);
            if (n > 0) {
                prefs.edit().putString(Config.WALLPAPER_CHOICE_KEY, WallpaperRotation.CHOICE_MINE)
                        .remove(Config.MY_MOODS_KEY)
                        .putLong(Config.SETTINGS_REVISION_KEY, prefs.getLong(Config.SETTINGS_REVISION_KEY, 0) + 1)
                        .commit();
            }
            new android.os.Handler(android.os.Looper.getMainLooper()).post(() -> {
                Toast.makeText(app, n > 0 ? app.getString(R.string.wallpaper_mine_done, n)
                        : app.getString(R.string.wallpaper_mine_failed), Toast.LENGTH_LONG).show();
                if (!isDestroyed()) setResult(RESULT_OK);
            });
        });
    }

    /** One copy of "Your pictures" at a time: a second pick waits for the first instead of sharing its folder. */
    private static final java.util.concurrent.ExecutorService COPIER =
            java.util.concurrent.Executors.newSingleThreadExecutor(r -> new Thread(r, "my-wallpapers"));

    /** Off, then every app with a TV entry point by name. Saved at once; it is read on the next boot. */
    private void showOpenOnStartPicker() {
        PackageManager pm = getPackageManager();
        List<String[]> apps = new ArrayList<>();
        Intent tv = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER);
        for (ResolveInfo r : pm.queryIntentActivities(tv, 0)) {
            String pkg = r.activityInfo.packageName;
            if (pkg.equals(getPackageName())) continue;
            boolean seen = false;
            for (String[] a : apps) seen |= a[1].equals(pkg);
            if (!seen) apps.add(new String[]{r.loadLabel(pm).toString(), pkg});
        }
        Collections.sort(apps, (a, b) -> a[0].compareToIgnoreCase(b[0]));
        String[] labels = new String[apps.size() + 1];
        labels[0] = getString(R.string.off);
        String current = choices.getString(OpenOnStart.KEY, "");
        int checked = 0;
        for (int i = 0; i < apps.size(); i++) {
            labels[i + 1] = apps.get(i)[0];
            if (apps.get(i)[1].equals(current)) checked = i + 1;
        }
        new AlertDialog.Builder(this)
                .setTitle(R.string.open_on_start_label)
                .setSingleChoiceItems(labels, checked, (dialog, which) -> {
                    dialog.dismiss();
                    if (which == 0) choices.edit().remove(OpenOnStart.KEY).apply();
                    else {
                        OpenOnStart.skipThisBoot(this);
                        choices.edit().putString(OpenOnStart.KEY, apps.get(which - 1)[1]).apply();
                    }
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private static int indexOf(List<File> images, String name) {
        if (name == null) return -1;
        for (int i = 0; i < images.size(); i++) {
            if (images.get(i).getName().equals(name)) return i;
        }
        return -1;
    }

    /**
     * A choice was saved. Home rebuilds when it next resumes because the change count moved, whether these
     * settings are left with Back or with the remote's Home button (which cancels the activity result).
     */
    private void changed() {
        setResult(RESULT_OK);
        choices.edit().putLong(Config.SETTINGS_REVISION_KEY,
                choices.getLong(Config.SETTINGS_REVISION_KEY, 0) + 1).apply();
    }

    private String mineLabel(int count) {
        return count == 1 ? getString(R.string.wallpaper_mine_one) : getString(R.string.wallpaper_mine_count, count);
    }
}
