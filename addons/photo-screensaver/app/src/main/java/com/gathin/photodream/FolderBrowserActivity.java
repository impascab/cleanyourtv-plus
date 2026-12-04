package com.gathin.photodream;

import android.app.Activity;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.os.storage.StorageManager;
import android.os.storage.StorageVolume;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Choose what the slideshow shows, anywhere on the TV or a USB drive. Drives on the left, the folder's contents on
 * the right; every folder and picture has its own round tick (Left/Right move between the tick and the name, OK
 * ticks or opens). A folder's tick takes everything in it. Every tick is saved at once; Undo puts back what was
 * chosen when the screen opened; Back goes up a folder, and leaves from the top of a drive. Read only.
 */
public class FolderBrowserActivity extends Activity {

    /** Opened by the launcher to pick wallpapers: nothing pre-ticked, the slideshow's selection untouched. */
    static final String PICK_PICTURES = "com.gathin.photodream.action.PICK_PICTURES";
    private static final int PICK_MAX = 50;
    private boolean pickMode;

    private static final int UP = 0, ALL = 1, ONLY_HERE = 2, FOLDER = 3, PICTURE = 4, INFO = 5;
    /** A folder of thousands of photos (DCIM) lists this many, then a "+ N more" line; ticking the folder takes all. */
    private static final int MAX_ROWS = 400;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private final List<Options.Entry> chosen = new ArrayList<>();
    private List<Options.Entry> atOpen;
    private final Map<String, String> counts = new HashMap<>();
    private final Map<String, Boolean> hasSubfolders = new HashMap<>();
    private final Set<String> roots = new HashSet<>();
    private final List<Runnable> rowRefreshers = new ArrayList<>();
    private File current;
    private boolean currentHasPictures, currentHasFolders;

    private LinearLayout drives;
    private TextView summary, path, undo;
    private ScrollView scroll;
    private LinearLayout column;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        pickMode = PICK_PICTURES.equals(getIntent().getAction());
        if (!pickMode) chosen.addAll(Options.load(this).selection);
        atOpen = new ArrayList<>(chosen);

        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.HORIZONTAL);
        page.setBackgroundColor(Ui.PAGE);
        int pad = Ui.dp(this, 28);
        page.setPadding(pad * 2, pad, pad * 2, pad);

        drives = new LinearLayout(this);
        drives.setOrientation(LinearLayout.VERTICAL);
        drives.setBackground(Ui.rounded(this, Ui.PANE));
        drives.setPadding(Ui.dp(this, 10), Ui.dp(this, 14), Ui.dp(this, 10), Ui.dp(this, 14));
        TextView storage = Ui.heading(this, getString(R.string.browser_storage));
        storage.setPadding(Ui.dp(this, 10), 0, 0, Ui.dp(this, 8));
        drives.addView(storage);
        LinearLayout.LayoutParams leftLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 0.27f);
        leftLp.rightMargin = Ui.dp(this, 20);
        page.addView(drives, leftLp);

        LinearLayout right = new LinearLayout(this);
        right.setOrientation(LinearLayout.VERTICAL);
        page.addView(right, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 0.73f));

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        summary = Ui.text(this, 18, Ui.TEXT);
        summary.setSingleLine(true);
        summary.setEllipsize(TextUtils.TruncateAt.END);
        top.addView(summary, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        undo = Ui.text(this, 18, Ui.TEXT);
        undo.setText(R.string.browser_undo);
        undo.setFocusable(true);
        undo.setBackground(Ui.rowBackground(this));
        undo.setPadding(Ui.dp(this, 18), Ui.dp(this, 8), Ui.dp(this, 18), Ui.dp(this, 8));
        undo.setOnClickListener(v -> {
            if (pickMode) {
                finishPick();
                return;
            }
            chosen.clear();
            chosen.addAll(atOpen);
            saved();
        });
        top.addView(undo);
        right.addView(top);

        path = Ui.text(this, 15, Ui.MUTED);
        path.setSingleLine(true);
        path.setEllipsize(TextUtils.TruncateAt.START);
        path.setPadding(Ui.dp(this, 4), Ui.dp(this, 10), 0, Ui.dp(this, 8));
        right.addView(path);

        scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(column);
        right.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        if (!Environment.isExternalStorageManager()) {
            TextView note = Ui.text(this, 14, Ui.MUTED);
            note.setText(R.string.browser_no_access);
            note.setPadding(Ui.dp(this, 4), Ui.dp(this, 8), 0, 0);
            right.addView(note);
        }

        setContentView(page);
        addDrives();
        open(startFolder(), null);
        updateSummary();
    }

    @Override
    protected void onDestroy() {
        io.shutdownNow();
        super.onDestroy();
    }

    private File startFolder() {
        for (Options.Entry e : chosen) {
            File folder = new File(e.path).getParentFile();
            if (folder != null && folder.isDirectory() && folder.canRead()) return folder;
        }
        return new File(Options.INTERNAL, "Pictures");
    }

    private void addDrives() {
        StorageManager storage = getSystemService(StorageManager.class);
        if (storage != null) {
            for (StorageVolume volume : storage.getStorageVolumes()) {
                File dir = volume.getDirectory();
                if (dir == null) continue;
                String label = volume.isPrimary() ? getString(R.string.browser_internal)
                        : getString(R.string.browser_usb, volume.getDescription(this));
                addDrive((volume.isPrimary() ? "▣  " : "⏏  ") + label, dir);
                roots.add(dir.getPath());
            }
        }
        addDrive("★  " + getString(R.string.browser_pictures), new File(Options.INTERNAL, "Pictures"));
        File appDir = getExternalFilesDir(null);
        if (appDir != null) {
            File app = new File(appDir, Media.PICTURES);
            addDrive("⚙  " + getString(R.string.browser_app_folder), app);
            roots.add(app.getPath());
        }
    }

    private void addDrive(String label, File dir) {
        TextView t = Ui.text(this, 19, Ui.TEXT);
        t.setText(label);
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        t.setFocusable(true);
        t.setBackground(Ui.quietBackground(this));
        t.setPadding(Ui.dp(this, 14), Ui.dp(this, 12), Ui.dp(this, 14), Ui.dp(this, 12));
        t.setOnClickListener(v -> open(dir, null));
        drives.addView(t);
    }

    /**
     * Shows a folder on the right and puts the focus in it: on the row for `focusOn` (the folder just left, after
     * Back), else on the first tick.
     */
    private void open(File folder, File focusOn) {
        current = folder;
        path.setText(folder.getPath());
        column.removeAllViews();
        rowRefreshers.clear();
        List<File> folders = Media.folders(folder);
        List<File> pictures = pictures(folder);
        currentHasFolders = !folders.isEmpty();
        currentHasPictures = !pictures.isEmpty();
        View firstTick = null, focusTarget = null;
        if (!roots.contains(folder.getPath()) && folder.getParentFile() != null && folder.getParentFile().canRead()) {
            addRow(UP, folder.getParentFile(), getString(R.string.browser_up));
        }
        if (currentHasFolders || currentHasPictures) {
            firstTick = addRow(ALL, folder, getString(currentHasFolders ? R.string.browser_all_here
                    : R.string.browser_all_pictures_here));
            if (currentHasFolders && currentHasPictures) {
                addRow(ONLY_HERE, folder, getString(R.string.browser_only_here));
            }
        }
        for (File f : folders) {
            View tick = addRow(FOLDER, f, f.getName());
            if (f.equals(focusOn)) focusTarget = tick;
        }
        int shown = 0;
        for (File f : pictures) {
            if (shown++ >= MAX_ROWS) break;
            addRow(PICTURE, f, f.getName());
        }
        if (pictures.size() > MAX_ROWS) {
            addRow(INFO, null, getString(R.string.browser_more, pictures.size() - MAX_ROWS));
        }
        if (folders.isEmpty() && pictures.isEmpty()) addRow(INFO, null, getString(R.string.browser_empty));
        View target = focusTarget != null ? focusTarget : firstTick != null ? firstTick
                : column.getChildCount() > 0 ? column.getChildAt(0).findViewWithTag("name") : null;
        scroll.scrollTo(0, 0);
        if (target != null) {
            View t = target;
            column.post(() -> {
                t.requestFocus();
                if (focusOn != null) scroll.requestChildFocus(column, t);
            });
        }
        linkFocus();
        countInBackground(folders);
    }

    /**
     * Up/Down go to the row above/below in the same column (tick to tick, name to name, falling back to the name
     * when that row has no tick); Up from the top row goes to Undo and Down from Undo to the top row. Without this,
     * Up from a row under the tick-less "Up" row jumped to the drive list.
     */
    private void linkFocus() {
        if (undo.getId() == View.NO_ID) assignId(undo);
        int n = column.getChildCount();
        View[] ticks = new View[n], names = new View[n];
        for (int i = 0; i < n; i++) {
            View row = column.getChildAt(i);
            View t = row.findViewWithTag("tick");
            View b = row.findViewWithTag("name");
            ticks[i] = t != null && t.getVisibility() == View.VISIBLE ? t : null;
            names[i] = b != null && b.isFocusable() ? b : null;
            if (ticks[i] != null && ticks[i].getId() == View.NO_ID) assignId(ticks[i]);
            if (names[i] != null && names[i].getId() == View.NO_ID) assignId(names[i]);
        }
        for (int i = 0; i < n; i++) {
            View upTick = null, upName = null, downTick = null, downName = null;
            for (int j = i - 1; j >= 0 && upName == null && upTick == null; j--) { upTick = ticks[j]; upName = names[j]; }
            for (int j = i + 1; j < n && downName == null && downTick == null; j++) { downTick = ticks[j]; downName = names[j]; }
            int upForTick = upTick != null ? upTick.getId() : upName != null ? upName.getId() : undo.getId();
            int upForName = upName != null ? upName.getId() : upTick != null ? upTick.getId() : undo.getId();
            int downForTick = downTick != null ? downTick.getId() : downName != null ? downName.getId() : View.NO_ID;
            int downForName = downName != null ? downName.getId() : downTick != null ? downTick.getId() : View.NO_ID;
            if (ticks[i] != null) {
                ticks[i].setNextFocusUpId(upForTick);
                if (downForTick != View.NO_ID) ticks[i].setNextFocusDownId(downForTick);
            }
            if (names[i] != null) {
                names[i].setNextFocusUpId(upForName);
                if (downForName != View.NO_ID) names[i].setNextFocusDownId(downForName);
            }
        }
        for (int i = 0; i < n; i++) {
            View first = ticks[i] != null ? ticks[i] : names[i];
            if (first != null) { undo.setNextFocusDownId(first.getId()); break; }
        }
    }

    private int assignId(View v) {
        v.setId(View.generateViewId());
        return v.getId();
    }

    /** One row: [round tick] [icon  name ........ count]. Returns the tick (or the name when there is none). */
    private View addRow(int type, File file, String label) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rowLp.topMargin = Ui.dp(this, 4);
        column.addView(row, rowLp);

        Ui.CheckView tick = new Ui.CheckView(this);
        tick.setTag("tick");
        tick.setBackground(Ui.quietBackground(this));
        int t = Ui.dp(this, 52);
        row.addView(tick, new LinearLayout.LayoutParams(t, t));

        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.HORIZONTAL);
        body.setGravity(Gravity.CENTER_VERTICAL);
        body.setTag("name");
        body.setFocusable(type != INFO);
        int h = Ui.dp(this, 16), v = Ui.dp(this, 12);
        body.setPadding(h, v, h, v);
        LinearLayout.LayoutParams bodyLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        bodyLp.leftMargin = Ui.dp(this, 8);
        row.addView(body, bodyLp);
        String icon = type == FOLDER ? "📁   " : type == PICTURE ? "🖼   " : "";
        TextView name = Ui.text(this, 20, type == INFO ? Ui.MUTED : (type == ALL || type == ONLY_HERE) ? Ui.ACCENT : Ui.TEXT);
        name.setText(icon + label);
        name.setSingleLine(true);
        name.setEllipsize(TextUtils.TruncateAt.MIDDLE);
        body.addView(name, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView meta = Ui.text(this, 15, Ui.MUTED);
        meta.setPadding(Ui.dp(this, 12), 0, 0, 0);
        body.addView(meta);
        if (type == FOLDER) {
            TextView chevron = Ui.text(this, 20, Ui.MUTED);
            chevron.setText("  ›");
            body.addView(chevron);
        }

        boolean tickable = type == ALL || type == ONLY_HERE || type == FOLDER || type == PICTURE;
        tick.setVisibility(tickable ? View.VISIBLE : View.INVISIBLE);

        Runnable refresh = () -> {
            int state = state(type, file);
            tick.setState(state);
            tick.setFocusable(tickable && state != Ui.CheckView.COVERED);
            // A chosen row is tinted, so what is selected stands out even without looking at the ticks.
            boolean selected = state == Ui.CheckView.ON || state == Ui.CheckView.COVERED;
            body.setBackground(selected ? tinted() : Ui.quietBackground(this));
            String m = type == FOLDER ? counts.get(file.getPath())
                    : state == Ui.CheckView.COVERED ? getString(R.string.browser_included) : null;
            meta.setText(m == null ? (type == FOLDER ? "…" : "") : m);
        };
        rowRefreshers.add(refresh);
        refresh.run();

        tick.setOnClickListener(x -> onTick(type, file));
        body.setOnClickListener(x -> onName(type, file));
        body.setOnKeyListener((x, keyCode, event) -> {
            if (event.getAction() == KeyEvent.ACTION_DOWN && keyCode == KeyEvent.KEYCODE_DPAD_LEFT && tick.isFocusable()) {
                tick.requestFocus();
                return true;
            }
            return false;
        });
        tick.setOnKeyListener((x, keyCode, event) -> {
            if (event.getAction() == KeyEvent.ACTION_DOWN && keyCode == KeyEvent.KEYCODE_DPAD_RIGHT) {
                body.requestFocus();
                return true;
            }
            return false;
        });
        return tickable ? tick : body;
    }

    /** A selected row: a soft blue tint, and the bright focus colour when focused. */
    private android.graphics.drawable.Drawable tinted() {
        android.graphics.drawable.StateListDrawable s = new android.graphics.drawable.StateListDrawable();
        s.addState(new int[]{android.R.attr.state_focused}, Ui.rounded(this, Ui.FOCUS));
        s.addState(new int[]{}, Ui.rounded(this, Ui.SELECTED_TINT));
        return s;
    }

    private int state(int type, File file) {
        switch (type) {
            case ALL:
                if (currentHasFolders) return folderState(file.getPath());
                if (has(Options.Entry.FOLDER_KIND, file.getPath()) || has(Options.Entry.TREE, file.getPath())) {
                    return Ui.CheckView.ON;
                }
                if (hasTreeAncestor(file.getPath())) return Ui.CheckView.COVERED;
                return anyBelow(file.getPath()) ? Ui.CheckView.PART : Ui.CheckView.OFF;
            case ONLY_HERE: return has(Options.Entry.FOLDER_KIND, file.getPath()) ? Ui.CheckView.ON : Ui.CheckView.OFF;
            case FOLDER: return folderState(file.getPath());
            case PICTURE: return pictureState(file.getPath());
            default: return Ui.CheckView.OFF;
        }
    }

    private void refreshRows() {
        for (Runnable r : rowRefreshers) r.run();
    }

    private void countInBackground(List<File> folders) {
        File shownFolder = current;
        io.execute(() -> {
            for (File f : folders) {
                int pics = pictures(f).size();
                int subs = Media.folders(f).size();
                String text = describe(pics, subs);
                handler.post(() -> {
                    counts.put(f.getPath(), text);
                    hasSubfolders.put(f.getPath(), subs > 0);
                    if (current == shownFolder) refreshRows();
                });
            }
        });
    }

    private String describe(int pictures, int folders) {
        String p = getResources().getQuantityString(R.plurals.selection_pictures, pictures, pictures);
        if (folders == 0) return p;
        return p + "  ·  " + getResources().getQuantityString(R.plurals.browser_folders, folders, folders);
    }

    private static List<File> pictures(File folder) {
        List<File> result = new ArrayList<>();
        File[] entries = folder.listFiles();
        if (entries == null) return result;
        Arrays.sort(entries, Comparator.comparing(File::getName, String.CASE_INSENSITIVE_ORDER));
        for (File entry : entries) if (entry.isFile() && Media.image(entry.getName())) result.add(entry);
        return result;
    }

    // ---- the selection ---------------------------------------------------------------------------------------

    private boolean has(char kind, String p) {
        return chosen.contains(new Options.Entry(kind, p));
    }

    private boolean hasTreeAncestor(String p) {
        for (Options.Entry e : chosen) if (e.kind == Options.Entry.TREE && p.startsWith(e.path + "/")) return true;
        return false;
    }

    private boolean anyBelow(String p) {
        for (Options.Entry e : chosen) if (e.path.startsWith(p + "/")) return true;
        return false;
    }

    private int folderState(String p) {
        if (has(Options.Entry.TREE, p)) return Ui.CheckView.ON;
        if (hasTreeAncestor(p)) return Ui.CheckView.COVERED;
        boolean subs = Boolean.TRUE.equals(hasSubfolders.get(p));
        if (has(Options.Entry.FOLDER_KIND, p)) return subs ? Ui.CheckView.PART : Ui.CheckView.ON;
        return anyBelow(p) ? Ui.CheckView.PART : Ui.CheckView.OFF;
    }

    private int pictureState(String p) {
        if (has(Options.Entry.PICTURE, p)) return Ui.CheckView.ON;
        if (hasTreeAncestor(p)) return Ui.CheckView.COVERED;
        String parent = new File(p).getParent();
        return parent != null && has(Options.Entry.FOLDER_KIND, parent) ? Ui.CheckView.COVERED : Ui.CheckView.OFF;
    }

    private void toggleFolder(File folder, boolean withSubfolders) {
        String p = folder.getPath();
        boolean on = has(Options.Entry.TREE, p) || (!withSubfolders && has(Options.Entry.FOLDER_KIND, p));
        removeAt(p);
        if (!on) {
            chosen.removeIf(e -> e.path.startsWith(p + "/"));
            chosen.add(new Options.Entry(withSubfolders ? Options.Entry.TREE : Options.Entry.FOLDER_KIND, p));
        }
        saved();
    }

    private void toggleOnlyHere(File folder) {
        String p = folder.getPath();
        boolean on = has(Options.Entry.FOLDER_KIND, p);
        removeAt(p);
        if (!on) chosen.add(new Options.Entry(Options.Entry.FOLDER_KIND, p));
        saved();
    }

    private void togglePicture(File picture) {
        Options.Entry e = new Options.Entry(Options.Entry.PICTURE, picture.getPath());
        if (!chosen.remove(e)) chosen.add(e);
        saved();
    }

    private void removeAt(String p) {
        chosen.remove(new Options.Entry(Options.Entry.TREE, p));
        chosen.remove(new Options.Entry(Options.Entry.FOLDER_KIND, p));
    }

    private void saved() {
        if (!pickMode) Options.saveSelection(this, chosen);   // picking wallpapers never changes the slideshow
        refreshRows();
        updateSummary();
    }

    private void updateSummary() {
        String text = Options.summary(this, chosen);
        summary.setText(pickMode ? getString(R.string.pick_title) : getString(R.string.browser_showing, text, "…"));
        if (pickMode) undo.setText(getString(R.string.pick_use, 0));
        List<Options.Entry> snapshot = new ArrayList<>(chosen);
        io.execute(() -> {
            List<File> found = new ArrayList<>(Media.expand(snapshot));
            // Pick mode hands back pictures only: clips would count against the limit and then be dropped.
            if (pickMode) found.removeIf(f -> !Media.image(f.getName()));
            int n = found.size();
            handler.post(() -> {
                if (!snapshot.equals(chosen)) return;
                if (pickMode) {
                    undo.setText(getString(R.string.pick_use, Math.min(n, PICK_MAX)));
                } else {
                    summary.setText(getString(R.string.browser_showing, text,
                            getResources().getQuantityString(R.plurals.selection_pictures, n, n)));
                }
            });
        });
    }

    /**
     * Hands the chosen pictures back to the launcher: content URIs from ShareProvider with read permission for this
     * result only. The launcher copies them into its own files; nothing here is written or changed.
     */
    private void finishPick() {
        List<Options.Entry> snapshot = new ArrayList<>(chosen);
        io.execute(() -> {
            List<File> files = new ArrayList<>(Media.expand(snapshot));
            files.removeIf(f -> !Media.image(f.getName()));
            if (files.size() > PICK_MAX) files = files.subList(0, PICK_MAX);
            List<File> picked = files;
            handler.post(() -> {
                if (picked.isEmpty()) {
                    android.widget.Toast.makeText(this, R.string.pick_none, android.widget.Toast.LENGTH_SHORT).show();
                    return;
                }
                android.content.Intent result = new android.content.Intent();
                android.content.ClipData clip = null;
                // Also granted to the launcher app itself, not only to its settings screen: the launcher copies the
                // pictures on a background thread that may still run after that screen is closed. Read only.
                String caller = getCallingPackage();
                for (File f : picked) {
                    android.net.Uri uri = ShareProvider.uriFor(f);
                    if (caller != null) grantUriPermission(caller, uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    if (clip == null) clip = new android.content.ClipData("pictures", new String[]{"image/*"},
                            new android.content.ClipData.Item(uri));
                    else clip.addItem(new android.content.ClipData.Item(uri));
                }
                result.setClipData(clip);
                result.setData(ShareProvider.uriFor(picked.get(0)));
                result.addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION);
                setResult(RESULT_OK, result);
                finish();
            });
        });
    }

    private void onTick(int type, File file) {
        switch (type) {
            case ALL: toggleFolder(file, currentHasFolders); break;
            case ONLY_HERE: toggleOnlyHere(file); break;
            case FOLDER: toggleFolder(file, !Media.folders(file).isEmpty()); break;
            case PICTURE: if (pictureState(file.getPath()) != Ui.CheckView.COVERED) togglePicture(file); break;
            default: break;
        }
    }

    private void onName(int type, File file) {
        switch (type) {
            case UP: case FOLDER: open(file, null); break;
            case ALL: case ONLY_HERE: case PICTURE: onTick(type, file); break;
            default: break;
        }
    }

    @Override
    public void onBackPressed() {
        if (current == null || roots.contains(current.getPath()) || current.getParentFile() == null
                || !current.getParentFile().canRead()) {
            super.onBackPressed();   // the top of a drive: leave (everything is already saved)
            return;
        }
        File left = current;
        open(current.getParentFile(), left);
    }
}
