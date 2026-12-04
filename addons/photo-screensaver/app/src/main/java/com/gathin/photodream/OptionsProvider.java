package com.gathin.photodream;

import android.Manifest;
import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;

import java.util.ArrayList;

/**
 * The options for a launcher's own settings screen, so it can show them in its own look (cleanyourtv-plus: Settings ›
 * Screensaver › Photos). The screensaver settings contract, version 1, on the authority "<package>.screensaver_options":
 *
 * call("rows") returns "version" (1), "title" and "rows", a list of Bundles. Each has "section", "key", "label",
 * optional "sub", and "kind":
 * - "choice": "labels" and "values" (String[]) and "index";
 * - "switch": "on";
 * - "open": "intent" (an Intent URI for one of this app's screens, or Android's all-files access screen for it) and
 *   "button" (the pill's text).
 * Optional, for a row that depends on another: "needs" (that row's key: it must be on), or with "needs_in"
 * (String[]) one of those values instead, "needs_why" the note while it isn't; and on a row others depend on, "why",
 * their note while it is off. The rows come from OptionList, the same list this app's own settings screen draws.
 * call("set", key, {"value": String}) saves one value (a switch's is "true" or "false") and returns "ok".
 *
 * Only a caller holding WRITE_SECURE_SETTINGS (granted over ADB, as to the launcher) is answered, the same rule as
 * FilesProvider. Everything is saved in the "options" preferences SettingsActivity and the slideshow read.
 */
public class OptionsProvider extends ContentProvider {
    static final int VERSION = 1;

    @Override
    public Bundle call(String method, String arg, Bundle extras) {
        Context c = getContext();
        if (c == null || c.checkCallingPermission(Manifest.permission.WRITE_SECURE_SETTINGS)
                != PackageManager.PERMISSION_GRANTED) {
            throw new SecurityException("needs WRITE_SECURE_SETTINGS");
        }
        SharedPreferences p = Options.preferences(c);
        Bundle out = new Bundle();
        if ("rows".equals(method)) {
            out.putInt("version", VERSION);
            out.putString("title", c.getString(R.string.options_title));
            out.putParcelableArrayList("rows", rows(c));
        } else if ("set".equals(method)) {
            String value = extras == null ? null : extras.getString("value");
            // Weather needs the location this app asks for itself (AskLocationActivity): until then its row is
            // an "open" row, and a plain "true" would leave the weather on with nothing to show.
            boolean refused = Options.WEATHER.equals(arg) && "true".equals(value) && !Weather.permitted(c);
            out.putBoolean("ok", !refused && OptionRows.set(p, arg, value, OptionList.choices(c)));
        }
        return out;
    }

    /** The rows as Bundles; an "open" row's screen goes as an Intent URI. */
    private static ArrayList<Bundle> rows(Context c) {
        ArrayList<Bundle> out = new ArrayList<>();
        for (OptionRows.Row r : OptionList.build(c)) {
            Bundle b = new Bundle();
            b.putString("section", r.section);
            b.putString("key", r.key);
            b.putString("label", r.label);
            b.putString("kind", r.kind);
            if (r.sub != null) b.putString("sub", r.sub);
            if (r.needs != null) b.putString("needs", r.needs);
            if (r.needsIn != null) b.putStringArray("needs_in", r.needsIn);
            if (r.needsWhy != null) b.putString("needs_why", r.needsWhy);
            if (r.why != null) b.putString("why", r.why);
            if (OptionRows.CHOICE.equals(r.kind)) {
                b.putStringArray("labels", r.labels);
                b.putStringArray("values", r.values);
                b.putInt("index", r.index);
                if (r.asSwitch) b.putBoolean("switch", true);
            } else if (OptionRows.SWITCH.equals(r.kind)) {
                b.putBoolean("on", r.on);
            } else {
                b.putString("intent", r.intent.toUri(Intent.URI_INTENT_SCHEME));
                b.putString("button", r.button);
            }
            out.add(b);
        }
        return out;
    }

    @Override public boolean onCreate() { return true; }
    @Override public Cursor query(Uri uri, String[] p, String s, String[] a, String o) { return null; }
    @Override public String getType(Uri uri) { return null; }
    @Override public Uri insert(Uri uri, ContentValues values) { return null; }
    @Override public int delete(Uri uri, String s, String[] a) { return 0; }
    @Override public int update(Uri uri, ContentValues v, String s, String[] a) { return 0; }
}
